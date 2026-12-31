package hyro.music.bish4l.playback.mix

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** How much of a song is let through at one moment. 1 is all of it; [filter] does nothing at 0.5. */
internal class Levels {
    var volume = 1f; var bass = 1f; var mid = 1f; var high = 1f; var filter = 0.5f

    fun neutral() { volume = 1f; bass = 1f; mid = 1f; high = 1f; filter = 0.5f }

    fun read(lines: MixLines, old: Boolean, p: Double) {
        volume = lines.volumeAt(old, p)
        bass = lines.line(old, MixTool.BASS).valueAt(p)
        mid = lines.line(old, MixTool.MID).valueAt(p)
        high = lines.line(old, MixTool.HIGH).valueAt(p)
        filter = lines.line(old, MixTool.FILTER).valueAt(p)
    }

    /** Moves everything towards neutral: 0 changes nothing, 1 is neutral. */
    fun ease(t: Float) {
        volume += (1 - volume) * t; bass += (1 - bass) * t; mid += (1 - mid) * t
        high += (1 - high) * t; filter += (0.5f - filter) * t
    }
}

/**
 * Takes bass, mids or highs out of a song, and filters it as a whole. With everything at neutral the
 * song comes out exactly as it went in, so the filters can be put in and taken away unheard.
 */
internal class SongTone(private val rate: Int, private val channels: Int) {
    private val z = Array(channels) { DoubleArray(12) }

    // Bass: high pass at 180 Hz, blended with the song itself
    private val b0: Double; private val b1: Double
    private val a1: Double; private val a2: Double

    // The other three keep working while their settings move
    private val mid = Cell()
    private val high = Cell().also { it.set(2_800.0, SOFT) }
    private val low = Cell()
    private val pass = Cell()
    private var midGain = 0.0
    private var lowWet = 0.0
    private var passWet = 0.0

    private inner class Cell {
        var k = SOFT; var c1 = 0.0; var c2 = 0.0; var c3 = 0.0
        fun set(hz: Double, k: Double) {
            val g = tan(PI * min(hz, rate * 0.45) / rate)
            this.k = k
            c1 = 1 / (1 + g * (g + k)); c2 = g * c1; c3 = g * c2
        }
    }

    init {
        val w = 2 * PI * 180 / rate
        val alpha = sin(w) / sqrt(2.0)
        val a0 = 1 + alpha
        b0 = (1 + cos(w)) / 2 / a0; b1 = -(1 + cos(w)) / a0
        a1 = -2 * cos(w) / a0; a2 = (1 - alpha) / a0
        set(1f, 0.5f)
    }

    fun reset() = z.forEach { it.fill(0.0) }

    /** Called every few samples, with where mids and filter are now. */
    fun set(midKeep: Float, filter: Float) {
        val gain = max(0.04, midKeep.toDouble())
        val k = 1 / (0.9 * sqrt(gain))
        mid.set(800.0, k)
        midGain = k * (gain - 1)
        val amount = min(1.0, abs(filter - 0.5) * 2.0)
        val up = if (filter > 0.5f) amount else 0.0
        val down = if (filter < 0.5f) amount else 0.0
        low.set(20 * 200.0.pow(up), SOFT); lowWet = min(1.0, up * 12)
        pass.set(20_000 * 0.01.pow(down), SOFT); passWet = min(1.0, down * 12)
    }

    fun run(x: Float, c: Int, bassKeep: Float, highKeep: Float): Float {
        val s = z[c]
        val into = x.toDouble()
        var y = b0 * into + b1 * s[0] + b0 * s[1] - a1 * s[2] - a2 * s[3]
        s[1] = s[0]; s[0] = into; s[3] = s[2]; s[2] = y
        y += (into - y) * bassKeep

        var v3 = y - s[5]
        var v1 = mid.c1 * s[4] + mid.c2 * v3
        var v2 = s[5] + mid.c2 * s[4] + mid.c3 * v3
        s[4] = 2 * v1 - s[4]; s[5] = 2 * v2 - s[5]
        y += midGain * v1

        v3 = y - s[7]
        v1 = high.c1 * s[6] + high.c2 * v3
        v2 = s[7] + high.c2 * s[6] + high.c3 * v3
        s[6] = 2 * v1 - s[6]; s[7] = 2 * v2 - s[7]
        y = v2 + (y - v2) * highKeep

        v3 = y - s[9]
        v1 = low.c1 * s[8] + low.c2 * v3
        v2 = s[9] + low.c2 * s[8] + low.c3 * v3
        s[8] = 2 * v1 - s[8]; s[9] = 2 * v2 - s[9]
        y -= (low.k * v1 + v2) * lowWet

        v3 = y - s[11]
        v1 = pass.c1 * s[10] + pass.c2 * v3
        v2 = s[11] + pass.c2 * s[10] + pass.c3 * v3
        s[10] = 2 * v1 - s[10]; s[11] = 2 * v2 - s[11]
        y += (v2 - y) * passWet
        return y.toFloat()
    }

    private companion object { const val SOFT = 1.4142135623730951 }
}
