package hyro.music.bish4l.playback.mix

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.tan

/** A picture of a song's sound: how loud bass, mids and highs are, [PER_SECOND] times a second, each 0 to 1. */
class SongWave(val bytes: ByteArray) {
    val size: Int get() = bytes.size / 3

    /** @param band 0 bass, 1 mids, 2 highs */
    fun at(i: Int, band: Int): Float = if (i < 0 || i >= size) 0f else (bytes[i * 3 + band].toInt() and 255) / 255f

    companion object {
        const val PER_SECOND = 50

        /** @param startMs where in the song the first sample lies */
        fun of(x: FloatArray, rate: Int, startMs: Double): SongWave {
            val lead = max(0, (startMs * PER_SECOND / 1000).roundToInt())
            val slots = (x.size.toLong() * PER_SECOND / rate).toInt()
            val peaks = Array(3) { FloatArray(slots) }
            val low = Split(200.0, rate)
            val high = Split(2_500.0, rate)
            for (i in 0 until slots) {
                for (j in (i.toLong() * rate / PER_SECOND).toInt() until ((i + 1L) * rate / PER_SECOND).toInt()) {
                    val b = low.run(x[j])
                    val m = high.run(x[j] - b)
                    val h = x[j] - b - m
                    if (abs(b) > peaks[0][i]) peaks[0][i] = abs(b)
                    if (abs(m) > peaks[1][i]) peaks[1][i] = abs(m)
                    if (abs(h) > peaks[2][i]) peaks[2][i] = abs(h)
                }
            }
            // A few loud moments must not make everything else look small.
            val tops = FloatArray(3) { b -> peaks[b].copyOf().also { it.sort() }.let { if (it.isEmpty()) 0f else it[(it.size - 1) * 995 / 1000] } }
            val floor = max(1e-4f, tops.max() * 0.05f)
            val out = ByteArray((lead + slots) * 3)
            for (i in 0 until slots) for (b in 0..2) {
                out[(lead + i) * 3 + b] = (peaks[b][i] / max(tops[b], floor) * 255).roundToInt().coerceIn(0, 255).toByte()
            }
            return SongWave(out)
        }
    }

    /** Lets through what lies below [hz]. */
    private class Split(hz: Double, rate: Int) {
        private val g = tan(PI * hz / rate)
        private val a1 = 1 / (1 + g * (g + K)); private val a2 = g * a1; private val a3 = g * a2
        private var s1 = 0.0; private var s2 = 0.0
        fun run(x: Float): Float {
            val v3 = x - s2
            val v1 = a1 * s1 + a2 * v3
            val v2 = s2 + a2 * s1 + a3 * v3
            s1 = 2 * v1 - s1; s2 = 2 * v2 - s2
            return v2.toFloat()
        }
        private companion object { const val K = 1.4142135623730951 }
    }
}
