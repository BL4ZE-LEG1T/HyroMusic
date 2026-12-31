package hyro.music.bish4l.playback.mix

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Lets a song end in an echo: from [cut] on its last beat is heard over and over, whatever still comes in.
 * How it fades is up to the lines of the mix.
 *
 * @param cut in-frame at which the song stops
 * @param beat length of what is repeated, in frames
 */
internal class EchoOut(private val rate: Int, private val channels: Int, private val cut: Long, private val beat: Int) {
    private val lap = min(rate / 100, beat / 4)
    private val heard = Samples()
    private var loop: ShortArray? = null

    /** Takes [frames] frames of the song, the first of which is in-frame [first], and adds as many to [to]. */
    fun run(x: ShortArray, frames: Int, first: Long, to: Samples) {
        val before = (cut - first).coerceIn(0L, frames.toLong()).toInt()
        if (before > 0) {
            to.add(x, 0, before * channels)
            heard.add(x, 0, before * channels)
            val keep = (beat + lap) * channels
            if (heard.size > keep * 3) heard.drop(heard.size - keep)
        }
        if (before == frames) return
        val again = loop ?: prepare().also { loop = it }
        for (i in before until frames) {
            val d = first + i - cut
            val at = (d % beat).toInt() * channels
            // What the song would have gone on with leaves within a hundredth of a second.
            val g = if (d < lap) (d + 0.5f) / lap else 1f
            for (c in 0 until channels) {
                val e = again[at + c]
                to.add(if (g == 1f) e.toInt() else (x[i * channels + c] * (1 - g) + e * g).roundToInt())
            }
        }
    }

    /** The last beat, its end laid over what was heard just before it, so that it can start again without a click. */
    private fun prepare(): ShortArray {
        val end = heard.size / channels
        fun at(frame: Int, c: Int): Int = if (frame < 0) 0 else heard.data[frame * channels + c].toInt()
        val out = ShortArray(beat * channels)
        for (j in 0 until beat) for (c in 0 until channels) {
            val g = max(0f, (j - (beat - lap) + 0.5f) / lap)
            val v = at(end - beat + j, c)
            out[j * channels + c] = (if (g == 0f) v.toFloat() else v * (1 - g) + at(end - 2 * beat + j, c) * g).roundToInt().toShort()
        }
        return out
    }
}
