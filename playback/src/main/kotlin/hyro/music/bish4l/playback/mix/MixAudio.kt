package hyro.music.bish4l.playback.mix

import android.media.AudioTimestamp
import android.media.AudioTrack
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessorChain
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToLong

/**
 * Puts a [MixSound] into one player. Does nothing to the sound until a mix asks for it.
 *
 * Times called "song" are positions in the song. Times called "heard" are System.nanoTime() / 1000.
 */
@UnstableApi
class MixAudioProcessor(private val nowUs: () -> Long = { System.nanoTime() / 1000 }) : BaseAudioProcessor() {
    private val lock = Any()
    private var sound: MixSound? = null
    private var rate = 0
    private var channels = 0
    private val clock = MixClock()

    // The player asks the phone for the time once in 10 s and works out the rest. With wireless headphones one answer
    // can be 30 ms off, and each song has its own. So before a mix both songs ask for themselves, many times:
    // what is wrong with the answers is then wrong for both alike.
    private val exact = MixClock()
    private var track: TrackTime? = null
    private var trackFrames = 0L
    private var trackKnown = false

    /** Ask the phone itself what is heard now. Costs a little power, so only around a mix. */
    @Volatile var precise = false
        set(value) = synchronized(lock) { if (field != value) { field = value; exact.clear() } }

    /** The player plays through a new track of the phone. */
    fun onTrack(time: TrackTime) = synchronized(lock) { track = time; trackFrames = 0; trackKnown = true; exact.clear() }
    private val out = Samples()
    private var input = ShortArray(0)

    /** Position in the song of the first sample since the last reset. */
    private var firstUs = 0L

    /** Set by [MixAudioSink] just before a piece of sound comes in. */
    @Volatile var pieceUs = 0L

    /** The person's own speed setting, which works on the sound after this. */
    @Volatile internal var ownSpeed = 1f

    private var waiting = false

    /** Keeps the song silent, at its first sample, until [begin]. Call before the player is prepared. */
    fun waitForBegin() = synchronized(lock) { waiting = true; sound?.hold(); Unit }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT && inputAudioFormat.channelCount in 1..2) inputAudioFormat
        else AudioProcessor.AudioFormat.NOT_SET

    override fun onFlush() = synchronized(lock) {
        // The same track goes on after what it was given before. Not known exactly with another speed setting after this.
        sound?.let { trackFrames += it.totalOut; if (ownSpeed != 1f && it.totalOut > 0) trackKnown = false }
        exact.clear()
        rate = inputAudioFormat.sampleRate
        channels = inputAudioFormat.channelCount
        sound = MixSound(rate, channels).also { if (waiting) it.hold() }
        firstUs = pieceUs
        clock.clear()
    }

    override fun onReset() = synchronized(lock) {
        sound = null
        clock.clear()
    }

    override fun queueInput(inputBuffer: ByteBuffer) = synchronized(lock) {
        val sound = sound ?: return
        val frames = inputBuffer.remaining() / (2 * channels)
        if (frames == 0) return
        if (sound.idle) {
            val size = frames * 2 * channels
            val end = inputBuffer.limit()
            inputBuffer.limit(inputBuffer.position() + size)
            replaceOutputBuffer(size).put(inputBuffer).flip()
            inputBuffer.limit(end)
            sound.passed(frames)
            return
        }
        val count = frames * channels
        if (input.size < count) input = ShortArray(count)
        inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(input, 0, count)
        out.clear()
        val taken = sound.process(input, frames, out)
        inputBuffer.position(inputBuffer.position() + taken * channels * 2)
        if (!sound.waitsForBegin) waiting = false
        give()
    }

    override fun onQueueEndOfStream() = synchronized(lock) {
        out.clear()
        sound?.finish(out)
        if (out.size > 0) give()
    }

    private fun give() {
        val to = replaceOutputBuffer(out.size * 2)
        to.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(out.data, 0, out.size)
        to.position(0)
        to.limit(out.size * 2)
    }

    /** The player asks how far the song has got, after [playedUs] of sound was heard. */
    fun songUs(playedUs: Long): Long = synchronized(lock) {
        val sound = sound ?: return playedUs
        clock.add((playedUs / ownSpeed).roundToLong(), nowUs())
        if (precise && trackKnown) track?.let { if (it.read()) exact.add(((it.frames - trackFrames) * 1e6 / rate).roundToLong(), it.atUs) }
        if (sound.untouched) return playedUs
        sound.inAt(playedUs * rate / C.MICROS_PER_SECOND) * C.MICROS_PER_SECOND / rate
    }

    /** When the song's position [songUs] will be heard; null if that can't be said yet. */
    fun heardAt(songUs: Long): Long? = synchronized(lock) {
        val frame = sound?.outAt((songUs - firstUs) * rate / C.MICROS_PER_SECOND) ?: return null
        playedAt((frame * 1e6 / rate / ownSpeed).roundToLong())
    }

    /** What is heard at [heardUs]: a position in the song. */
    fun songAt(heardUs: Long): Long? = synchronized(lock) {
        val sound = sound ?: return null
        val zero = playedAt(0) ?: return null
        firstUs + sound.inAt(((heardUs - zero) * ownSpeed.toDouble() * rate / 1e6).roundToLong()) * C.MICROS_PER_SECOND / rate
    }

    val clockReady: Boolean get() = synchronized(lock) { playedAt(0) != null }

    /** Whether the phone itself says what is heard. */
    val clockExact: Boolean get() = synchronized(lock) { clock.heardAt(0) != null && playedAt(0) == exact.heardAt(0) }

    /** When [playedUs] of the sound is heard. */
    private fun playedAt(playedUs: Long): Long? {
        val rough = clock.heardAt(playedUs)
        val fine = exact.heardAt(playedUs) ?: return rough
        // Far from what the player says: then something else is wrong, and the player is right.
        return if (rough == null || kotlin.math.abs(fine - rough) < 100_000) fine else rough
    }

    /** Starts the waiting song, so that [plan]'s first beat is heard at [heardUs]. False: too late for that. */
    fun begin(plan: MixPlan, lines: MixLines, heardUs: Long): Boolean = synchronized(lock) {
        val sound = sound ?: return false
        val zero = playedAt(0) ?: return false
        val mixFrame = (heardUs - zero) * ownSpeed.toDouble() * rate / 1e6
        // Decoding rarely starts exactly at the place asked for.
        val late = (firstUs - plan.inStartMs * 1000) / plan.inSpeed * rate / 1e6
        val frame = (mixFrame + late).roundToLong()
        sound.begin(frame, -late.roundToLong(), frames(plan.lengthMs), plan.inSpeed, frames(BACK_TO_OWN_SPEED_MS), lines)
    }

    /** When [plan]'s first beat will be heard, if [leave] is called for it; null if that can't be said yet. */
    fun mixHeardAt(plan: MixPlan): Long? =
        heardAt(((plan.outStartMs - plan.approachMs) * 1000).roundToLong())?.let { it + (plan.approachHeardMs * 1000 / ownSpeed).roundToLong() }

    /**
     * The old song starts leaving at [plan]'s first beat, or at [fromMs] when the mix is joined later.
     * @return false: too late for that
     */
    fun leave(plan: MixPlan, lines: MixLines, fromMs: Double = plan.outStartMs): Boolean = synchronized(lock) {
        fun frame(ms: Double) = ((ms * 1000 - firstUs) * rate / 1e6).roundToLong()
        sound?.leave(
            frame(plan.outStartMs), frames(plan.outLengthMs), lines, frame(fromMs),
            songSpeed = plan.outSpeed, rampFrames = frames(MixPlan.RAMP_MS),
            echoBeat = if (plan.echo) frames(plan.beatMs).toInt() else 0,
        ) ?: false
    }

    /** Takes back [leave]. */
    fun stay() = synchronized(lock) { sound?.stay(); Unit }

    private fun frames(ms: Double) = (ms * rate / 1000).roundToLong()

    private companion object { const val BACK_TO_OWN_SPEED_MS = 8_000.0 }
}

/** How much of its sound a track of the phone has let out, and when that was. */
interface TrackTime {
    val frames: Long
    val atUs: Long

    /** @return false when there is nothing new */
    fun read(): Boolean
}

private class PhoneTrackTime(private val track: AudioTrack) : TrackTime {
    private val stamp = AudioTimestamp()
    override var frames = 0L
        private set
    override var atUs = 0L
        private set

    override fun read(): Boolean {
        val known = try { track.getTimestamp(stamp) } catch (e: IllegalStateException) { false }
        if (!known || stamp.nanoTime / 1000 == atUs || stamp.framePosition <= 0) return false
        frames = stamp.framePosition
        atUs = stamp.nanoTime / 1000
        return true
    }
}

/** Makes the player's tracks as usual, and tells the mix about them. */
@UnstableApi
class MixTrackProvider(private val mix: MixAudioProcessor) : DefaultAudioSink.AudioTrackProvider {
    override fun getAudioTrack(config: AudioSink.AudioTrackConfig, attributes: AudioAttributes, sessionId: Int): AudioTrack =
        DefaultAudioSink.AudioTrackProvider.DEFAULT.getAudioTrack(config, attributes, sessionId).also { mix.onTrack(PhoneTrackTime(it)) }
}

/** The sound's way through one player: first [before], then silence skipping, the mix, and the speed setting. */
@UnstableApi
class MixAudioChain(
    private val mix: MixAudioProcessor,
    private val silence: SilenceSkippingAudioProcessor,
    private val speed: SonicAudioProcessor,
    vararg before: AudioProcessor,
) : AudioProcessorChain {
    private val all = arrayOf(*before, silence, mix, speed)

    override fun getAudioProcessors(): Array<AudioProcessor> = all

    override fun applyPlaybackParameters(playbackParameters: PlaybackParameters): PlaybackParameters {
        speed.setSpeed(playbackParameters.speed)
        speed.setPitch(playbackParameters.pitch)
        mix.ownSpeed = playbackParameters.speed
        return playbackParameters
    }

    override fun applySkipSilenceEnabled(skipSilenceEnabled: Boolean): Boolean {
        silence.setEnabled(skipSilenceEnabled)
        return skipSilenceEnabled
    }

    override fun getMediaDuration(playoutDuration: Long): Long {
        val before = if (speed.isActive) speed.getMediaDuration(playoutDuration) else playoutDuration
        return if (mix.isActive) mix.songUs(before) else before
    }

    override fun getSkippedOutputFrameCount(): Long = silence.skippedFrames
}

/** Tells the mix where in the song each piece of sound belongs. */
@UnstableApi
class MixAudioSink(sink: AudioSink, private val mix: MixAudioProcessor) : ForwardingAudioSink(sink) {
    private var offsetUs = 0L

    override fun setOutputStreamOffsetUs(outputStreamOffsetUs: Long) {
        offsetUs = outputStreamOffsetUs
        super.setOutputStreamOffsetUs(outputStreamOffsetUs)
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        mix.pieceUs = presentationTimeUs - offsetUs
        return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
    }
}
