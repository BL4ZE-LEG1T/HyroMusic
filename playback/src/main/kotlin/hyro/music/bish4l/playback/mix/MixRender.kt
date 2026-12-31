package hyro.music.bish4l.playback.mix

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** A piece of a song: two channels at [RATE], starting [startMs] into the song. */
class SongPiece(val data: ShortArray, val startMs: Double, ready: Int = data.size / 2) {
    /** How many frames are there already; the rest is still being read. */
    @Volatile var ready: Int = ready
        internal set

    val endMs: Double get() = startMs + data.size / 2 * 1000.0 / RATE

    companion object {
        const val RATE = 48_000

        /** Any rate, one or two channels. */
        fun of(x: ShortArray, channels: Int, rate: Int, startMs: Double): SongPiece {
            val frames = x.size / channels
            if (rate == RATE && channels == 2) return SongPiece(x, startMs)
            val out = ShortArray((frames.toLong() * RATE / rate).toInt() * 2)
            val step = rate.toDouble() / RATE
            fun s(i: Int, c: Int) = x[i.coerceIn(0, frames - 1) * channels + min(c, channels - 1)].toDouble()
            for (i in 0 until out.size / 2) {
                val at = i * step
                val n = at.toInt()
                val t = at - n
                for (c in 0..1) {
                    val a = s(n - 1, c); val b = s(n, c); val d = s(n + 1, c); val e = s(n + 2, c)
                    val v = b + 0.5 * t * (d - a + t * (2 * a - 5 * b + 4 * d - e + t * (3 * (b - d) + e - a)))
                    out[i * 2 + c] = v.roundToInt().coerceIn(-32768, 32767).toShort()
                }
            }
            return SongPiece(out, startMs)
        }
    }
}

/** Makes the sound of one mix, a little at a time, with the same code that mixes songs in the player. */
class MixRender(private val old: SongPiece, private val new: SongPiece, plan: MixPlan, lines: MixLines, beforeMs: Double, afterMs: Double) {
    private class Voice(val sound: MixSound, val piece: SongPiece, startMs: Double) {
        var at = max(0, ((startMs - piece.startMs) * SongPiece.RATE / 1000).roundToInt())
        val out = Samples()
        private val block = ShortArray(960 * 2)

        val ready: Boolean get() = piece.ready >= min(at + AHEAD, piece.data.size / 2)

        /** Makes sure [frames] can be taken; silence once the piece is over. */
        fun fill(frames: Int) {
            while (out.size / 2 < frames) {
                val n = min(960, piece.data.size / 2 - at)
                if (n <= 0) { out.silence((frames - out.size / 2) * 2); return }
                System.arraycopy(piece.data, at * 2, block, 0, n * 2)
                at += sound.process(block, n, out)
            }
        }
    }

    /** How long the old song is heard alone first. */
    val beforeFrames = ((plan.outStartMs - max(old.startMs, plan.outStartMs - beforeMs * plan.outSpeed)) / plan.outSpeed * SongPiece.RATE / 1000).roundToLong()
    val mixFrames = (plan.lengthMs * SongPiece.RATE / 1000).roundToLong()
    val totalFrames = beforeFrames + mixFrames + (afterMs * SongPiece.RATE / 1000).roundToLong()
    var doneFrames = 0L
        private set

    private val a = Voice(MixSound(SongPiece.RATE, 2), old, plan.outStartMs - beforeFrames * plan.outSpeed * 1000.0 / SongPiece.RATE)
    private val b = Voice(MixSound(SongPiece.RATE, 2), new, plan.inStartMs - plan.enterEarlyMs)

    var lines: MixLines = lines
        set(value) {
            if (value === field) return
            field = value
            a.sound.redraw(value); b.sound.redraw(value)
        }

    init {
        // It has the speed of the mix from the first moment that is heard here.
        a.sound.leave(
            (beforeFrames * plan.outSpeed).roundToLong(), (mixFrames * plan.outSpeed).roundToLong(), lines,
            songSpeed = plan.outSpeed, fastAt = 0, echoBeat = if (plan.echo) (plan.beatMs * SongPiece.RATE / 1000).roundToInt() else 0,
        )
        val early = min(beforeFrames, (plan.enterEarlyMs * SongPiece.RATE / 1000).roundToLong())
        b.sound.hold()
        b.sound.begin(beforeFrames - early, early, mixFrames, plan.inSpeed, SongPiece.RATE * 8L, lines)
    }

    /** Whether [next] can go on; false while the songs are still being read. */
    val ready: Boolean get() = a.ready && b.ready

    /** Fills [to] with the next sound. @return frames written, 0 when the round is over */
    fun next(to: ShortArray): Int {
        val n = min(to.size / 2L, totalFrames - doneFrames).toInt()
        if (n <= 0) return 0
        a.fill(n); b.fill(n)
        for (i in 0 until n * 2) to[i] = ((a.out.data[i] + b.out.data[i]) * LEVEL).roundToInt().coerceIn(-32768, 32767).toShort()
        a.out.drop(n * 2); b.out.drop(n * 2)
        doneFrames += n
        return n
    }

    private companion object {
        const val LEVEL = 0.8f
        /** More than one call of [next] can take */
        const val AHEAD = SongPiece.RATE / 5
    }
}
