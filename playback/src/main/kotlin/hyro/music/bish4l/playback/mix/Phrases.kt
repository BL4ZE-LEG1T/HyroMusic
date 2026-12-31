package hyro.music.bish4l.playback.mix

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** Finds where the phrases of a song begin: most music changes every eight bars, and a mix sounds best from there. */
object Phrases {
    private const val BARS = MixPlanner.PHRASE_BARS
    private const val LOOK_BACK_MS = 100_000.0

    /** How much more must change at the starts of phrases than at other bars. */
    private const val CLEAR = 1.6f

    /** @return the start of the last whole phrase, on a bar of [grid]; null when no place stands out */
    fun lastStart(wave: SongWave, grid: BeatGrid, soundEndMs: Double): Double? {
        val from = grid.barAtOrAfter(max(0.0, soundEndMs - LOOK_BACK_MS))
        val count = ((soundEndMs - from) / grid.barMs).toInt()
        if (count < BARS * 3) return null
        // How loud bass, mids and highs are in each bar
        val bars = Array(count) { k ->
            val a = ((from + k * grid.barMs) * SongWave.PER_SECOND / 1000).toInt()
            val b = max(a + 1, ((from + (k + 1) * grid.barMs) * SongWave.PER_SECOND / 1000).toInt())
            FloatArray(3) { band -> var sum = 0f; for (i in a until b) sum += wave.at(i, band); sum / (b - a) }
        }
        val change = FloatArray(count)
        for (k in 2..count - 2) for (band in 0..2) {
            fun mean(range: IntRange): Float { var sum = 0f; for (i in range) sum += bars[i][band]; return sum / range.count() }
            change[k] += abs(mean(k..min(count - 1, k + 3)) - mean(max(0, k - 4)..k - 1))
        }
        val sums = FloatArray(BARS) { p -> var sum = 0f; var n = 0; for (k in p until count step BARS) { sum += change[k]; n++ }; sum / n }
        val best = sums.indices.maxBy { sums[it] }
        val others = sums.filterIndexed { i, _ -> i != best }.average().toFloat()
        if (sums[best] < 0.02f || sums[best] < others * CLEAR) return null
        return from + (best + (count - best - 1) / BARS * BARS) * grid.barMs
    }
}
