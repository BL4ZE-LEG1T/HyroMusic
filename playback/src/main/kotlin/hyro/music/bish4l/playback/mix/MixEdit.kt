package hyro.music.bish4l.playback.mix

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** What somebody chose for two songs. The starts are in the songs' own time. [preset] is null for own lines. */
data class MixEdit(
    val outStartMs: Double,
    val inStartMs: Double,
    val bars: Int,
    val preset: MixPreset?,
    val lines: MixLines,
)

/** What can be chosen for two songs, and what it means for the player. */
class MixPair(private val old: SongShape, private val new: SongShape) {
    private val match: Double? = old.tail?.let { a -> new.head?.let { b -> MixPlanner.speedToMatch(a, b) } }

    /** False: the songs are too different in speed, or one has no clear beat. */
    val beatsMeet: Boolean = match != null

    private val speeds = match?.let(MixPlanner::shared) ?: (1.0 to 1.0)

    /** The speeds of both songs during the mix. */
    val outSpeed: Double = speeds.first
    val inSpeed: Double = speeds.second

    /** By itself, one song is filtered out and the other in. */
    private val blends = match == null && old.outGrid() != null
    private val clash = match != null && !MixPlanner.keysFit(old, new)

    // Measured at one end of the song. Good for all of it only when both ends agree.
    private val oldSteady = old.steadyBeat()
    private val newSteady = new.steadyBeat()
    val outGrid: BeatGrid = old.outGrid()?.let { if (oldSteady != null) it.copy(beatMs = oldSteady) else it } ?: STEPS.copy(anchorMs = old.soundStartMs)
    val inGrid: BeatGrid = new.head?.let { if (newSteady != null) it.copy(beatMs = newSteady) else it } ?: STEPS.copy(anchorMs = new.soundStartMs)

    /** The beat of the old song around [ms]. */
    fun outGrid(ms: Double): BeatGrid = if (oldSteady != null || ms >= old.tailFromMs) outGrid else old.beats?.at(ms) ?: outGrid

    /** The beat of the new song around [ms]. */
    fun inGrid(ms: Double): BeatGrid = if (newSteady != null || ms <= new.headToMs) inGrid else new.beats?.at(ms) ?: inGrid

    /** How long so many bars are heard. */
    fun lengthMs(bars: Int): Double = bars * outGrid.barMs / outSpeed

    /** The lines of a ready-made mix for these songs. */
    fun lines(preset: MixPreset, bars: Int): MixLines = when {
        preset != MixPreset.AUTO -> preset.lines(bars, beatsMeet)
        blends -> MixLines.BLEND
        clash -> MixLines.clash(bars)
        else -> preset.lines(bars, beatsMeet)
    }

    /** Where the mix may start in the old song; empty when it doesn't fit. */
    fun outRange(bars: Int): ClosedFloatingPointRange<Double> {
        // Moving to another speed takes a while first.
        val alone = old.soundStartMs + FIRST_MS + if (outSpeed != 1.0) MixPlan.RAMP_MS else 0.0
        val from = if (old.tail == null || oldSteady != null || old.beats != null) alone else max(alone, old.soundEndMs - BeatFinder.WINDOW_MS)
        return outGrid(from).barAtOrAfter(from)..outGrid.barAtOrBefore(old.soundEndMs - bars * outGrid.barMs + outGrid.beatMs / 4)
    }

    /** Where the new song may come in. */
    fun inRange(bars: Int): ClosedFloatingPointRange<Double> {
        val length = lengthMs(bars) * inSpeed
        val free = new.head == null || newSteady != null || new.beats != null
        val to = min(new.soundEndMs - length - ALONE_MS, if (free) Double.MAX_VALUE else new.soundStartMs + BeatFinder.WINDOW_MS - length)
        val from = inGrid.barAtOrAfter(max(0.0, new.soundStartMs - inGrid.beatMs / 4))
        return from..max(from, inGrid(to).barAtOrBefore(to))
    }

    private fun fits(bars: Int) = lengthMs(bars) <= LONGEST_MS && outRange(bars).let { it.start <= it.endInclusive } &&
        new.soundEndMs - inRange(bars).start > lengthMs(bars) * inSpeed

    /** How many bars a mix of these songs can have. Empty: they are too short to mix. */
    val lengths: List<Int> = listOf(1, 2, 4, 8, 16).filter(::fits)

    /** Puts everything on a bar and inside the songs. */
    fun fitted(edit: MixEdit): MixEdit {
        val bars = lengths.minByOrNull { abs(it - edit.bars) } ?: return edit
        return edit.copy(
            bars = bars,
            outStartMs = snap(outGrid(edit.outStartMs), edit.outStartMs, outRange(bars)),
            inStartMs = snap(inGrid(edit.inStartMs), edit.inStartMs, inRange(bars)),
        )
    }

    /**
     * [edit] for somebody who is in the old song already and can hear a mix from [earliestMs] on. It is always heard
     * from its beginning: in time, or on the next bar, with fewer bars when too little of the song is left.
     * @return null when not even one bar is left
     */
    fun from(edit: MixEdit, earliestMs: Double): MixEdit? {
        val first = earliestMs + plan(edit).approachMs
        if (edit.outStartMs >= first && edit.bars in lengths) return edit
        val next = outGrid(first).barAtOrAfter(first)
        val bars = lengths.lastOrNull { it <= edit.bars && next <= outRange(it).endInclusive + 1 } ?: return null
        // Who jumps to long after it doesn't want to leave the song at once.
        val start = if (first <= edit.outStartMs + edit.bars * outGrid(edit.outStartMs).barMs) next else max(next, outRange(bars).endInclusive)
        val redrawn = edit.preset?.takeIf { bars != edit.bars && edit.lines == lines(it, edit.bars) }
        return edit.copy(bars = bars, outStartMs = start, lines = redrawn?.let { lines(it, bars) } ?: edit.lines)
    }

    private fun snap(grid: BeatGrid, ms: Double, range: ClosedFloatingPointRange<Double>): Double {
        val bar = grid.barAtOrBefore(ms + grid.barMs / 2)
        return bar.coerceIn(range.start, max(range.start, range.endInclusive))
    }

    /** What Mix does by itself. */
    fun auto(): MixEdit {
        val plan = MixPlanner.plan(old, new, old.durationMs)
        if (plan != null && plan.onBeat) return fitted(MixEdit(plan.outStartMs, plan.inStartMs, plan.bars, MixPreset.AUTO, lines(MixPreset.AUTO, plan.bars)))
        val bars = lengths.lastOrNull { lengthMs(it) <= 6_500 } ?: lengths.firstOrNull() ?: 1
        return fitted(MixEdit(old.soundEndMs, new.soundStartMs, bars, MixPreset.AUTO, lines(MixPreset.AUTO, bars)))
    }

    /** The echo belongs to its lines: with any others the old song is heard as it goes on. */
    fun plan(edit: MixEdit): MixPlan {
        val a = outGrid(edit.outStartMs)
        val b = inGrid(edit.inStartMs)
        // People who play a little faster in one part than at the end of the song are still met.
        val speed = if (beatsMeet) inSpeed * (b.beatMs / inGrid.beatMs) / (a.beatMs / outGrid.beatMs) else inSpeed
        return MixPlan(
            edit.outStartMs, edit.inStartMs, edit.bars * a.barMs / outSpeed, edit.bars, speed, a.beatMs / outSpeed, outSpeed,
            echo = blends && edit.lines == MixLines.ECHO, clash = clash, beatsMeet = beatsMeet,
        )
    }

    private companion object {
        /** Steps of two seconds for songs without a beat. */
        val STEPS = BeatGrid(0.0, 500.0, 0f)
        const val LONGEST_MS = 45_000.0

        /** The new song is heard alone at least this long after a mix. */
        const val ALONE_MS = 12_000.0

        /** So long after the start of the old song a mix can begin: the player needs that to get the new one ready. */
        const val FIRST_MS = 8_000.0
    }
}

/** Lines as text for the database: ten lines, each "place level place level ...". */
object MixText {
    fun write(lines: MixLines): String = order.joinToString(";") { (old, tool) ->
        lines.line(old, tool).points.joinToString(" ") { (at, level) -> "${number(at)} ${number(level)}" }
    }

    /** @return null when the text is damaged */
    fun read(text: String): MixLines? = runCatching {
        val parts = text.split(";")
        require(parts.size == order.size)
        order.foldIndexed(MixPreset.SMOOTH.lines(1)) { i, lines, (old, tool) ->
            val n = parts[i].split(" ").map { it.toFloat() }
            require(n.size >= 2 && n.size % 2 == 0 && n.all { it in 0f..1f })
            lines.with(old, tool, MixLine(*n.chunked(2) { it[0] to it[1] }.toTypedArray(), even = tool == MixTool.FILTER))
        }
    }.getOrNull()

    private val order = MixTool.entries.flatMap { listOf(true to it, false to it) }
    private fun number(v: Float) = ((v * 10_000).roundToInt() / 10_000f).toString()
}
