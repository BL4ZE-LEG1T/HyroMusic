package hyro.music.bish4l.playback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTimestamp
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import hyro.music.bish4l.playback.mix.MixLines
import hyro.music.bish4l.playback.mix.MixPlan
import hyro.music.bish4l.playback.mix.MixRender
import hyro.music.bish4l.playback.mix.SongPiece
import timber.log.Timber
import kotlin.concurrent.thread
import kotlin.math.max

/**
 * Plays one mix over and over in the mix editor. Asking for the sound pauses what plays in the app;
 * it goes on when the editor gives the sound back with [release].
 */
class MixPreview(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener({ if (it < 0) { hasFocus = false; onLost?.invoke() } }, main)
        .build()
    private var hasFocus = false

    /** A call came in, or another app plays now. */
    var onLost: (() -> Unit)? = null

    /** The lines that are heard. Can be changed at any time. */
    @Volatile var lines: MixLines? = null

    var playing by mutableStateOf(false)
        private set

    private class Round(val firstFrame: Long, val before: Long, val mix: Long)

    private class Run(val track: AudioTrack) {
        @Volatile var stopped = false
        @Volatile var round: Round? = null
        @Volatile var nextRound: Round? = null
        val stamp = AudioTimestamp()
        var stampAskedAt = 0L
        /** How many frames lie between what was handed over and what is heard */
        var behind = SongPiece.RATE / 10L
    }

    private var run: Run? = null

    /** @return false when the sound can't be had now, for example during a call */
    fun start(old: SongPiece, new: SongPiece, plan: MixPlan, lines: MixLines): Boolean {
        stop()
        if (!hasFocus) hasFocus = audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        if (!hasFocus) return false
        this.lines = lines
        val format = AudioFormat.Builder().setSampleRate(SongPiece.RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()
        val least = AudioTrack.getMinBufferSize(SongPiece.RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        val track = try {
            AudioTrack.Builder().setAudioAttributes(attributes).setAudioFormat(format)
                .setBufferSizeInBytes(max(least, SongPiece.RATE * 4 / 5)).build()
        } catch (e: UnsupportedOperationException) {
            return false
        }
        val run = Run(track)
        this.run = run
        playing = true
        thread(name = "mix-preview", priority = Thread.MAX_PRIORITY) {
            try {
                track.play()
                play(run, old, new, plan)
            } catch (e: Throwable) {
                Timber.tag("Mix").w("preview stopped: %s", e.javaClass.simpleName)
                main.post { if (this.run === run) stop() }
            } finally {
                runCatching { track.pause(); track.flush() }
                track.release()
            }
        }
        return true
    }

    private fun play(run: Run, old: SongPiece, new: SongPiece, plan: MixPlan) {
        val barMs = plan.beatMs * 4
        val block = ShortArray(960)
        val ease = SongPiece.RATE * 3 / 100
        var written = 0L
        while (!run.stopped) {
            val render = MixRender(old, new, plan, lines ?: return, leadMs(plan), barMs * 2)
            val round = Round(written, render.beforeFrames, render.mixFrames)
            if (run.round == null) run.round = round else run.nextRound = round
            while (!run.stopped) {
                // Still being read
                if (!render.ready) { Thread.sleep(4); continue }
                lines?.let { render.lines = it }
                val at = render.doneFrames
                val n = render.next(block)
                if (n == 0) break
                // The round starts and ends in the middle of a song: no click there.
                if (at < ease || at + n > render.totalFrames - ease) for (i in 0 until n) {
                    val g = minOf(at + i, render.totalFrames - at - i, ease.toLong()) / ease.toFloat()
                    block[i * 2] = (block[i * 2] * g).toInt().toShort()
                    block[i * 2 + 1] = (block[i * 2 + 1] * g).toInt().toShort()
                }
                if (run.track.write(block, 0, n * 2) < 0) return
                written += n
            }
        }
    }

    /** How far the mix is: 0 where it starts, 1 where it is over, below or above outside it. Null when silent. */
    fun progress(): Float? {
        val run = run ?: return null
        val at = try { heard(run) } catch (e: IllegalStateException) { return null }
        val next = run.nextRound
        if (next != null && at >= next.firstFrame) { run.round = next; run.nextRound = null }
        val round = run.round ?: return null
        return (at - round.firstFrame - round.before).toFloat() / round.mix
    }

    /**
     * The frame that leaves the speaker now. What the track calls its position has only been handed over by then:
     * it is heard a tenth of a second later, with wireless headphones even more.
     */
    private fun heard(run: Run): Long {
        val given = run.track.playbackHeadPosition.toLong() and 0xFFFFFFFFL
        val now = System.nanoTime()
        if (now - run.stampAskedAt > 200_000_000) {
            run.stampAskedAt = now
            if (run.track.getTimestamp(run.stamp) && run.stamp.framePosition > 0) {
                val out = run.stamp.framePosition + (now - run.stamp.nanoTime) * SongPiece.RATE / 1_000_000_000
                // Two seconds at most: some devices give nonsense at first.
                run.behind = (given - out).coerceIn(0L, SongPiece.RATE * 2L)
            }
        }
        return max(0L, given - run.behind)
    }

    fun stop() {
        run?.stopped = true
        run = null
        playing = false
    }

    /** Stops, and lets the app's music go on. */
    fun release() {
        stop()
        if (hasFocus) audio.abandonAudioFocusRequest(focus)
        hasFocus = false
    }

    companion object {
        /** How long the first song is heard before the mix: a beat, so that the line can be seen from the start. */
        fun leadMs(plan: MixPlan): Double = plan.beatMs * max(1, plan.bars / 8) + if (plan.echo) 20 else 0
    }
}
