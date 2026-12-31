package hyro.music.bish4l.playback.mix

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The beat in every part of a song whose beat does not simply go on from its start to its end: there is a pause in it,
 * or people play a little faster and slower.
 */
class BeatMap private constructor(private val firstMs: Double, private val stepMs: Double, private val grids: List<BeatGrid>) {
    fun at(ms: Double): BeatGrid = grids[((ms - firstMs) / stepMs).roundToInt().coerceIn(0, grids.lastIndex)]

    companion object {
        /** A look at this many beats, every so many beats. */
        private const val LOOK = 24
        private const val STEP = 8

        /** How finely the place of a beat is told apart at first, in ms. */
        private const val FINE_MS = 5.0

        /** What it costs to think that the beat has jumped. High: a drum that is missing for a while is no jump. */
        private const val JUMP = 6f
        private const val SLIDE = 0.12f

        /** The picture of the sound is not exact to the ms. So close to the beat of the start or end, it is that beat. */
        private const val SAME_MS = 9.0

        /**
         * Follows the beat from the start of the song, where [head] was measured up to [headToMs], to its end,
         * where [tail] was measured from [tailFromMs] on.
         */
        fun of(wave: SongWave, head: BeatGrid, tail: BeatGrid, headToMs: Double, tailFromMs: Double, endMs: Double): BeatMap? {
            val beat = (head.beatMs + tail.beatMs) / 2
            val hits = hits(wave)
            val looks = ((endMs - head.anchorMs) / (beat * STEP)).toInt()
            if (looks < 4 || abs(head.beatMs - tail.beatMs) > beat * 0.03) return null
            val places = (beat / FINE_MS).roundToInt()
            val fine = beat / places
            fun middle(k: Int) = head.anchorMs + k * STEP * beat
            fun wrap(late: Double) = late - Math.floor(late / beat + 0.5) * beat

            /** How far [grid] is behind the even beat that starts with the song, near look [k]. */
            fun lateness(grid: BeatGrid, k: Int): Double {
                val t = middle(k)
                return wrap(grid.anchorMs + Math.rint((t - grid.anchorMs) / grid.beatMs) * grid.beatMs - t)
            }
            fun strength(k: Int, late: Double): Float {
                var sum = 0f
                for (j in -LOOK / 2 until LOOK / 2) sum += hits.near(middle(k) + j * beat + late)
                return sum / LOOK
            }
            val usual = max(1e-4f, hits.average().toFloat())

            // The likeliest way through the song: strong hits, and rarely a jump
            val cost = Array(looks) { FloatArray(places) }
            val came = Array(looks) { IntArray(places) }
            for (k in 0 until looks) {
                val t = middle(k)
                val known = if (t <= headToMs) lateness(head, k) else if (t >= tailFromMs) lateness(tail, k) else null
                val own = if (known != null) FloatArray(places) { if (abs(wrap(it * fine - known)) <= fine * 1.01) 0f else 1_000f }
                else FloatArray(places) { strength(k, it * fine) / usual }.let { all ->
                    val mean = all.average().toFloat()
                    FloatArray(places) { mean - all[it] }
                }
                if (k == 0) { cost[0] = own; continue }
                val before = cost[k - 1]
                val best = before.indices.minBy { before[it] }
                for (p in 0 until places) {
                    var least = before[best] + JUMP
                    var from = best
                    for (d in -4..4) {
                        val q = Math.floorMod(p + d, places)
                        val c = before[q] + abs(d) * SLIDE
                        if (c < least) { least = c; from = q }
                    }
                    cost[k][p] = least + own[p]
                    came[k][p] = from
                }
            }
            val place = IntArray(looks)
            place[looks - 1] = cost[looks - 1].indices.minBy { cost[looks - 1][it] }
            for (k in looks - 1 downTo 1) place[k - 1] = came[k][place[k]]

            // Exactly, and without the jumps back by a whole beat
            val late = DoubleArray(looks)
            for (k in 0 until looks) {
                val around = place[k] * fine
                var weight = 0.0
                var sum = 0.0
                val floor = min(strength(k, around - 15), strength(k, around + 15))
                for (d in -10..10 step 2) {
                    val w = max(0f, strength(k, around + d) - floor).toDouble()
                    weight += w; sum += w * d
                }
                late[k] = around + if (weight > 0) sum / weight else 0.0
            }
            // The picture shows a hit a little late; both ends tell how much.
            val shown = (0 until looks).mapNotNull { k ->
                val t = middle(k)
                if (t <= headToMs) wrap(late[k] - lateness(head, k)) else if (t >= tailFromMs) wrap(late[k] - lateness(tail, k)) else null
            }.sorted()
            val bias = if (shown.isEmpty()) 0.0 else shown[shown.size / 2]
            late[0] -= bias
            for (k in 1 until looks) late[k] = late[k - 1] + wrap(late[k] - bias - late[k - 1])

            // Parts without a jump
            val grids = ArrayList<BeatGrid>(looks)
            var a = 0
            while (a < looks) {
                var b = a
                while (b + 1 < looks && abs(late[b + 1] - late[b]) <= fine * 5) b++
                for (k in a..b) {
                    // A straight line through the places around it
                    val near = max(a, k - 3)..min(b, k + 3)
                    val n = near.count()
                    val mx = near.average()
                    val my = near.sumOf { late[it] } / n
                    val across = near.sumOf { (it - mx) * (it - mx) }
                    val slope = if (n < 4) 0.0 else near.sumOf { (it - mx) * (late[it] - my) } / across
                    val t = middle(k)
                    val here = BeatGrid(t + my + slope * (k - mx), beat + slope / STEP, head.strength)
                    // The bars go on from the nearer end, if the same beat leads there.
                    val ends = listOf(head to a, tail to looks - 1 - b).filter { it.second == 0 }.map { it.first }
                        .sortedBy { if (it === head) k else looks - 1 - k }
                    val same = ends.firstOrNull { end -> abs(wrap(here.anchorMs - nearest(end, here.anchorMs))) <= SAME_MS }
                    val bars = ends.firstOrNull() ?: head
                    grids += same ?: here.copy(anchorMs = here.anchorMs - Math.floorMod(Math.rint((here.anchorMs - bars.anchorMs) / beat).toInt(), 4) * here.beatMs)
                }
                a = b + 1
            }
            return BeatMap(head.anchorMs, beat * STEP, grids)
        }

        private fun nearest(grid: BeatGrid, ms: Double) = grid.anchorMs + Math.rint((ms - grid.anchorMs) / grid.beatMs) * grid.beatMs

        /** How much louder it gets, for every value of the picture. */
        private fun hits(wave: SongWave) = FloatArray(wave.size) { i ->
            var sum = 0f
            for (band in 0..2) sum += max(0f, wave.at(i, band) - wave.at(i - 1, band))
            sum
        }

        private fun FloatArray.near(ms: Double): Float {
            // A value stands for the time from it to the next one.
            val at = ms * SongWave.PER_SECOND / 1000 - 0.5
            val i = Math.floor(at).toInt()
            if (i < 0 || i + 1 >= size) return 0f
            val t = (at - i).toFloat()
            return this[i] * (1 - t) + this[i + 1] * t
        }
    }
}
