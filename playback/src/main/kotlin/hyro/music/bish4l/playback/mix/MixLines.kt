package hyro.music.bish4l.playback.mix

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * One line of a mix, such as the volume of the old song: points from 0 (the mix starts) to 1 (it is
 * over), each with a level from 0 to 1. Between two points the loudness, not the number, moves
 * evenly, so two crossing volume lines are never louder than one song. An [even] line is straight.
 */
class MixLine(vararg points: Pair<Float, Float>, val even: Boolean = false) {
    private val at = FloatArray(points.size) { points[it].first }
    private val level = FloatArray(points.size) { points[it].second }

    val points: List<Pair<Float, Float>> = points.toList()

    init {
        require(at.isNotEmpty() && at.indices.drop(1).all { at[it] >= at[it - 1] }) { "points must be in order" }
    }

    fun valueAt(p: Double): Float {
        if (p <= at[0]) return level[0]
        for (i in 1 until at.size) if (p < at[i]) {
            val t = ((p - at[i - 1]) / (at[i] - at[i - 1])).toFloat()
            if (even) return level[i - 1] + (level[i] - level[i - 1]) * t
            val s = t * t * (3 - 2 * t)
            val a = level[i - 1] * level[i - 1]
            val b = level[i] * level[i]
            return sqrt(a + (b - a) * s)
        }
        return level.last()
    }

    override fun equals(other: Any?) = other is MixLine && other.points == points && other.even == even
    override fun hashCode() = points.hashCode()
}

/** What a line moves. A filter in the middle does nothing, above it takes bass away, below it treble. */
enum class MixTool { VOLUME, BASS, MID, HIGH, FILTER }

/** The lines of both songs. */
data class MixLines(
    val outVolume: MixLine,
    val inVolume: MixLine,
    val outBass: MixLine = FULL,
    val inBass: MixLine = FULL,
    val outMid: MixLine = FULL,
    val inMid: MixLine = FULL,
    val outHigh: MixLine = FULL,
    val inHigh: MixLine = FULL,
    val outFilter: MixLine = OPEN,
    val inFilter: MixLine = OPEN,
) {
    fun line(old: Boolean, tool: MixTool): MixLine = when (tool) {
        MixTool.VOLUME -> if (old) outVolume else inVolume
        MixTool.BASS -> if (old) outBass else inBass
        MixTool.MID -> if (old) outMid else inMid
        MixTool.HIGH -> if (old) outHigh else inHigh
        MixTool.FILTER -> if (old) outFilter else inFilter
    }

    fun with(old: Boolean, tool: MixTool, line: MixLine): MixLines = when (tool) {
        MixTool.VOLUME -> if (old) copy(outVolume = line) else copy(inVolume = line)
        MixTool.BASS -> if (old) copy(outBass = line) else copy(inBass = line)
        MixTool.MID -> if (old) copy(outMid = line) else copy(inMid = line)
        MixTool.HIGH -> if (old) copy(outHigh = line) else copy(inHigh = line)
        MixTool.FILTER -> if (old) copy(outFilter = line) else copy(inFilter = line)
    }

    /** The volume of one song at [p], held back where both together would be louder than one song alone. */
    fun volumeAt(old: Boolean, p: Double): Float {
        val a = outVolume.valueAt(p)
        val b = inVolume.valueAt(p)
        val both = sqrt(a * a + b * b)
        val mine = if (old) a else b
        if (both <= 1f) return mine
        // Eased only where this song is heard alone just before or after, so that it doesn't jump.
        val hold = min(1.0, max(0.0, if (old) p else 1 - p) / 0.02).toFloat()
        return mine * (1 + (1 / both - 1) * hold)
    }

    companion object {
        val FULL = MixLine(0f to 1f, 1f to 1f)
        val OPEN = MixLine(0f to 0.5f, 1f to 0.5f, even = true)

        /** For a song that ends in an echo, in mixes saved with one: it gets thin and fades fast, while the new one is there from the first beat. */
        val ECHO = MixLines(
            outVolume = MixLine(0f to 0.6f, 0.5f to 0.22f, 1f to 0f), inVolume = FULL,
            outBass = MixLine(0f to 0f, 1f to 0f),
            outFilter = MixLine(0f to 0.5f, 1f to 0.75f, even = true),
        )

        /**
         * For songs whose beats can't meet. The old song gets thin and the new one opens up from its bass and mids, so
         * that two drum kits are never both heard in full. The bass changes over quickly, halfway.
         */
        val BLEND = MixLines(
            outVolume = MixLine(0f to 1f, 0.5f to 0.8f, 1f to 0f), inVolume = MixLine(0f to 0f, 0.5f to 0.6f, 1f to 1f),
            outBass = MixLine(0f to 1f, 0.45f to 1f, 0.55f to 0f, 1f to 0f), inBass = MixLine(0f to 0f, 0.45f to 0f, 0.55f to 1f, 1f to 1f),
            outFilter = MixLine(0f to 0.5f, 1f to 0.9f, even = true), inFilter = MixLine(0f to 0.1f, 0.7f to 0.5f, 1f to 0.5f, even = true),
        )

        fun auto(plan: MixPlan): MixLines = when {
            plan.echo -> ECHO
            plan.onBeat && !plan.beatsMeet -> BLEND
            plan.clash -> clash(plan.bars)
            else -> MixPreset.AUTO.lines(plan.bars, plan.onBeat)
        }

        /** Voices and melodies live in the middle: the old song's is gone before the new one's is loud. */
        fun clash(bars: Int): MixLines = MixPreset.AUTO.lines(bars).copy(outMid = MixLine(0f to 1f, 0.3f to 0.1f, 1f to 0.1f))
    }
}

/** Ready-made mixes. */
enum class MixPreset {
    AUTO, SMOOTH, BUILD_UP, BASS_SWAP, QUICK_CUT;

    fun lines(bars: Int, beatsMeet: Boolean = true): MixLines {
        val beat = 1f / (max(1, bars) * 4)
        val bassOut = MixLine(0f to 1f, 0.5f - beat to 1f, 0.5f to 0f, 1f to 0f)
        val bassIn = MixLine(0f to 0f, 0.5f - beat to 0f, 0.5f to 1f, 1f to 1f)
        val smooth = MixLines(MixLine(0f to 1f, 1f to 0f), MixLine(0f to 0f, 1f to 1f))
        return when (this) {
            // Both songs are clearly heard in the middle, and the bass changes over in one beat.
            AUTO -> if (!beatsMeet) smooth else MixLines(
                outVolume = MixLine(0f to 1f, 0.35f to HALF, 0.65f to HALF, 1f to 0f),
                inVolume = MixLine(0f to 0f, 0.35f to HALF, 0.65f to HALF, 1f to 1f),
                outBass = bassOut, inBass = bassIn,
            )
            SMOOTH -> smooth
            BUILD_UP -> MixLines(
                outVolume = MixLine(0f to 1f, 0.92f to 0.85f, 1f to 0f),
                inVolume = MixLine(0f to 0f, 0.75f to 0.7f, 1f to 1f),
                inBass = MixLine(0f to 0f, 0.9f to 0f, 1f to 1f),
                outFilter = MixLine(0f to 0.5f, 0.2f to 0.5f, 1f to 0.92f, even = true),
            )
            BASS_SWAP -> MixLines(
                outVolume = MixLine(0f to 1f, 0.75f to 0.8f, 1f to 0f),
                inVolume = MixLine(0f to 0f, 0.25f to 0.8f, 1f to 1f),
                outBass = bassOut, inBass = bassIn,
            )
            QUICK_CUT -> MixLines(MixLine(0f to 1f, 0.97f to 1f, 1f to 0f), MixLine(0f to 0f, 0.97f to 0f, 1f to 1f))
        }
    }

    private companion object { const val HALF = 0.70710677f }
}

/** How loud bass, mids and highs of a song are at one moment of a mix; for drawing its wave. */
class BandLevels {
    private val v = FloatArray(3)

    operator fun get(band: Int): Float = v[band]

    fun read(lines: MixLines, old: Boolean, p: Double) {
        // Outside the mix only one of the songs is heard, as it is.
        if (p < 0 || p > 1) return v.fill(if (old == p < 0) 1f else 0f)
        val volume = lines.volumeAt(old, p)
        val filter = lines.line(old, MixTool.FILTER).valueAt(p)
        val up = max(0f, filter - 0.5f) * 2
        val down = max(0f, 0.5f - filter) * 2
        v[0] = volume * lines.line(old, MixTool.BASS).valueAt(p) * (1 - min(1f, up * 2.5f))
        v[1] = volume * lines.line(old, MixTool.MID).valueAt(p) * (1 - max(up * 0.7f, down * 0.75f))
        v[2] = volume * lines.line(old, MixTool.HIGH).valueAt(p) * (1 - min(1f, down * 2f))
    }
}
