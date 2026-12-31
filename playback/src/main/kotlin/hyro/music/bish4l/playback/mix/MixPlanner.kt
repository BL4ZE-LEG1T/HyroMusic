package hyro.music.bish4l.playback.mix

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * How one song goes over into the next. Times are in the songs' own time, except [lengthMs],
 * which is how long the mix is heard, and [beatMs], a beat as it is heard then. [bars] is 0 for a soft fade.
 */
data class MixPlan(
    val outStartMs: Double,
    val inStartMs: Double,
    val lengthMs: Double,
    val bars: Int,
    /** How fast the new song runs during the mix, so that its beats match the old song's. */
    val inSpeed: Double,
    val beatMs: Double,
    /** How fast the old song runs during the mix. Not 1 when both songs change a little to meet. */
    val outSpeed: Double = 1.0,
    /** The old song stops at the start of the mix and ends in an echo, while the new one begins. Only in mixes saved with one. */
    val echo: Boolean = false,
    /** The keys don't go together, so the melodies should not be heard at the same time. */
    val clash: Boolean = false,
    /** False: the speeds are too far apart, or one song has no clear beat. The mix still starts on a bar. */
    val beatsMeet: Boolean = true,
) {
    /** Starts on an exact beat. A soft fade doesn't. */
    val onBeat: Boolean get() = bars > 0

    /** How much of the old song the mix takes. */
    val outLengthMs: Double get() = lengthMs * outSpeed

    /** How much of the new song the mix takes. */
    val inLengthMs: Double get() = lengthMs * inSpeed

    /** A bar of the old song. */
    val outBarMs: Double get() = beatMs * 4 * outSpeed

    /** How much of the old song before the mix already takes part in it. */
    val approachMs: Double get() = if (outSpeed != 1.0) RAMP_MS else if (echo) ECHO_LEAD_MS else 0.0

    /** How long that is heard. */
    val approachHeardMs: Double get() = if (outSpeed != 1.0) MixSound.rampOut(RAMP_MS, outSpeed) else approachMs

    /** What comes before the new song's first beat is let in too, so that this beat is heard in full. */
    val enterEarlyMs: Double get() = if (echo) min(ENTER_EARLY_MS, inStartMs) else 0.0

    companion object {
        /** Over this much of itself the old song changes its speed. */
        const val RAMP_MS = 8_000.0
        /** The sound for the echo must be collected before the song stops. */
        const val ECHO_LEAD_MS = 2_500.0
        const val ENTER_EARLY_MS = 30.0
    }
}

object MixPlanner {
    /** More than this and a changed speed is heard. */
    const val MAX_STRETCH = 0.08

    /** Up to here both songs change, each by half. */
    const val MAX_APART = 0.16
    private const val LONGEST_MS = 20_000.0
    private const val SHORTEST_MS = 3_500.0
    private const val MOST_CUT_MS = 45_000.0
    private const val MOST_CUT_BLEND_MS = 20_000.0
    private const val SOFT_MS = 5_000.0

    /** The speed [new] needs to run on [old]'s beat, or null when they are too far apart. */
    fun speedToMatch(old: BeatGrid, new: BeatGrid): Double? {
        var speed = new.beatMs / old.beatMs
        // Two beats of one song may fall on one beat of the other.
        while (speed > 1.42) speed /= 2
        while (speed < 0.71) speed *= 2
        return speed.takeIf { abs(it - 1) <= MAX_APART }
    }

    /** How fast the old and the new song run during a mix, given what [speedToMatch] says. */
    fun shared(match: Double): Pair<Double, Double> = if (abs(match - 1) <= MAX_STRETCH) 1.0 to match else 1 / sqrt(match) to sqrt(match)

    /**
     * @param earliestMs the first moment in the old song at which something may start to change
     * @param softEarliestMs the same for a soft fade, which needs less time to get ready
     * @return null when there is no room left in the old song
     */
    fun plan(old: SongShape?, new: SongShape?, oldDurationMs: Double, earliestMs: Double = 0.0, softEarliestMs: Double = earliestMs): MixPlan? {
        val a = old?.tail
        val b = new?.head
        val match = if (a != null && b != null) speedToMatch(a, b) else null
        if (old != null && new != null && a != null && b != null && match != null) {
            val (outSpeed, inSpeed) = shared(match)
            val clash = !keysFit(old, new)
            for (bars in if (clash) CLASH_BARS else BARS) {
                val out = bars * a.barMs
                val length = out / outSpeed
                if (length > LONGEST_MS || length < SHORTEST_MS) continue
                val latest = a.barAtOrBefore(old.soundEndMs - out)
                val outro = a.barAtOrAfter(old.bodyEndMs - a.beatMs / 2)
                var start = min(outro, latest)
                start = max(start, a.barAtOrAfter(old.soundEndMs - MOST_CUT_MS))
                old.phraseMs?.let { start = phraseNear(it, a.barMs, start, latest) }
                val plan = MixPlan(start, newStart(new, b, length * inSpeed), length, bars, inSpeed, a.beatMs / outSpeed, outSpeed, clash = clash)
                val earliest = earliestMs + plan.approachMs
                if (start < earliest) start = a.barAtOrAfter(earliest)
                if (start > latest + 1 || start < 0) continue
                return plan.copy(outStartMs = start)
            }
        }
        if (old != null && new != null) blend(old, new, earliestMs)?.let { return it }
        val end = old?.soundEndMs ?: oldDurationMs
        val start = max(end - SOFT_MS, softEarliestMs)
        val length = end - start
        if (length < 1_500) return null
        return MixPlan(start, new?.soundStartMs ?: 0.0, length, 0, 1.0, 0.0)
    }

    /** For songs whose beats can't meet: see [MixLines.BLEND]. Shorter when their keys don't go together either. */
    private fun blend(old: SongShape, new: SongShape, earliestMs: Double): MixPlan? {
        val grid = old.outGrid() ?: return null
        val longest = if (keysFit(old, new)) LONGEST_BLEND_MS else LONGEST_CLASH_MS
        for (bars in BARS) {
            val length = bars * grid.barMs
            if (length > longest || length < SHORTEST_MS) continue
            val latest = grid.barAtOrBefore(old.soundEndMs - length)
            var start = min(grid.barAtOrAfter(old.bodyEndMs - grid.beatMs / 2), latest)
            start = max(start, grid.barAtOrAfter(old.soundEndMs - MOST_CUT_BLEND_MS))
            old.phraseMs?.let { start = phraseNear(it, grid.barMs, start, latest) }
            if (start < earliestMs) start = grid.barAtOrAfter(earliestMs)
            if (start > latest + 1 || start < 0) continue
            val inStart = new.head?.let { newStart(new, it, length) } ?: new.soundStartMs
            return MixPlan(start, inStart, length, bars, 1.0, grid.beatMs, beatsMeet = false)
        }
        return null
    }

    /** The start of a phrase next to [start]: eight bars belong together in most songs. */
    private fun phraseNear(phraseMs: Double, barMs: Double, start: Double, latest: Double): Double {
        val phrase = barMs * PHRASE_BARS
        val near = phraseMs + Math.round((start - phraseMs) / phrase) * phrase
        return if (near <= latest + 1) near else if (near > phrase) near - phrase else start
    }

    const val PHRASE_BARS = 8
    private const val LONGEST_BLEND_MS = 13_500.0
    private const val LONGEST_CLASH_MS = 8_500.0
    private val BARS = intArrayOf(8, 4, 2)
    private val CLASH_BARS = intArrayOf(4, 2)

    /** Whether two melodies can be heard together: the same or a neighbouring place on the wheel DJs use. */
    fun keysFit(old: SongShape, new: SongShape): Boolean {
        val a = wheel(old.keyPitchClass ?: return true, old.keyIsMinor ?: return true)
        val b = wheel(new.keyPitchClass ?: return true, new.keyIsMinor ?: return true)
        val apart = (a - b + 12) % 12
        return apart == 0 || (old.keyIsMinor == new.keyIsMinor && (apart == 1 || apart == 11))
    }

    /** The mix ends where the new song's intro does. A song without a long intro starts at its first bar. */
    private fun newStart(new: SongShape, grid: BeatGrid, lengthInSong: Double): Double {
        val body = grid.barAtOrBefore(new.bodyStartMs + grid.beatMs)
        val back = grid.barAtOrAfter(body - lengthInSong - grid.beatMs / 2)
        return max(back, grid.barAtOrAfter(max(0.0, new.soundStartMs - grid.beatMs / 4)))
    }

    /** A key the way DJs write it, such as 8B. Neighbouring numbers go well together. */
    fun camelot(pitchClass: Int, minor: Boolean): String {
        return "${wheel(pitchClass, minor) + 1}${if (minor) "A" else "B"}"
    }

    /** A key's first note the way it is mostly written, such as F♯ in F♯ minor. */
    fun keyName(pitchClass: Int, minor: Boolean): String = (if (minor) MINOR_NAMES else MAJOR_NAMES)[pitchClass]

    private val MAJOR_NAMES = listOf("C", "D♭", "D", "E♭", "E", "F", "F♯", "G", "A♭", "A", "B♭", "B")
    private val MINOR_NAMES = listOf("C", "C♯", "D", "E♭", "E", "F", "F♯", "G", "G♯", "A", "B♭", "B")

    private fun wheel(pitchClass: Int, minor: Boolean): Int {
        val major = if (minor) (pitchClass + 3) % 12 else pitchClass
        // Up a fifth is one step on; C major is 8B.
        return (major * 7 + 7) % 12
    }
}
