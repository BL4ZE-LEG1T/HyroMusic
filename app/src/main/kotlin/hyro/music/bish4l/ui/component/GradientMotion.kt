package hyro.music.bish4l.ui.component

import kotlin.math.PI
import kotlin.math.cos

/**
 * How one of the two pictures behind a playlist drifts. Where it is depends only on how long it has
 * been moving, so it can stop and go on from the same place.
 */
internal class GradientMotion(
    private val turnMs: Long,
    private val clockwise: Boolean,
    private val scale: Drift,
    private val x: Drift,
    private val y: Drift,
) {
    /** Goes from one value to the other and back, [ms] each way. */
    class Drift(private val from: Float, private val to: Float, private val ms: Long) {
        fun at(timeMs: Long): Float = from + (to - from) * (0.5 - 0.5 * cos(PI * (timeMs % (2 * ms)) / ms)).toFloat()
    }

    /** [scale] against the page's diagonal, [x] and [y] in page widths and heights. */
    data class Place(val rotation: Float, val scale: Float, val x: Float, val y: Float)

    fun at(timeMs: Long): Place {
        val turned = 360f * (timeMs % turnMs) / turnMs
        return Place(if (clockwise) turned else 360f - turned, scale.at(timeMs), x.at(timeMs), y.at(timeMs))
    }

    companion object {
        // Large enough that the pictures' edges stay outside the page at every turn, their soft rim included.
        val FRONT = GradientMotion(90_000, true, Drift(1.46f, 1.82f, 30_000), Drift(-0.10f, 0.10f, 25_000), Drift(-0.10f, 0.10f, 35_000))
        val BACK = GradientMotion(120_000, false, Drift(1.40f, 1.65f, 40_000), Drift(0.12f, -0.12f, 28_000), Drift(0.12f, -0.12f, 32_000))
    }
}
