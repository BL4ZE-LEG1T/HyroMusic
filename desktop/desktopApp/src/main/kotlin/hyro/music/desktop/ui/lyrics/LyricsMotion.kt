package hyro.music.desktop.ui.lyrics

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import kotlin.math.abs
import kotlin.math.ln

/**
 * How the lines move when the next one is sung, with the numbers of the Android app's "Metro" style.
 * The list itself scrolls in 750 ms. Each line then lags behind or runs ahead of it a little, more so
 * the further away it is, which makes the lyrics flow instead of moving as one block.
 */
internal class LyricsFlow {
    var active by mutableIntStateOf(-1)
        private set
    private var previous by mutableIntStateOf(-1)
    private var distance by mutableFloatStateOf(0f)

    /** Milliseconds into the move. Only drawing reads it, so a move costs no new layout. */
    var time by mutableFloatStateOf(Total)
    private val carried = HashMap<Int, Float>()

    /** Ends any move at once, such as when someone scrolls by hand. */
    fun settle(line: Int = active) {
        carried.clear()
        distance = 0f
        previous = line
        active = line
        time = Total
    }

    /** Starts a move by [by] pixels. Lines still moving keep their place and drift into the new move. */
    fun begin(line: Int, by: Float) {
        val now = (line - Reach..line + Reach).associateWith(::shift).filterValues { abs(it) > 0.5f }
        carried.clear()
        carried.putAll(now)
        previous = active
        active = line
        distance = by
        time = 0f
    }

    /** How far the list has scrolled, from 0 to 1. */
    fun scrolled(): Float = Easing.transform((time / Scroll).coerceIn(0f, 1f))

    private fun duration(line: Int): Float {
        val far = abs(line - active).toFloat()
        val ahead = if (distance < 0f) line > active else line < active
        return when {
            far == 0f -> Scroll
            ahead -> 650f + ln(far + 1f) * 10f
            else -> Scroll + ln(far + 1f) * 80f + far * 20f
        }
    }

    private fun progress(line: Int) = Easing.transform((time / duration(line)).coerceIn(0f, 1f))

    /** Where [line] is drawn, relative to its place in the list. */
    fun shift(line: Int): Float {
        if (active < 0 || time >= Total || abs(line - active) > Reach) return 0f
        val list = scrolled()
        return (1f - list) * (carried[line] ?: 0f) + distance * (list - progress(line))
    }

    /** Lines fade with their distance from the one being sung. */
    fun alpha(line: Int): Float {
        if (active < 0) return Far[1]
        val to = resting(line - active)
        if (time >= Total) return to
        val from = resting(line - previous)
        return from + (to - from) * progress(line)
    }

    companion object {
        private const val Scroll = 750f
        private const val Reach = 8
        val Total = Scroll + ln(7f) * 80f + 120f
        private val Easing = CubicBezierEasing(0.86f, 0f, 0.2f, 1f)
        private val Far = floatArrayOf(1f, 0.2f, 0.2f, 0.15f, 0.1f, 0.08f)
        fun resting(distance: Int) = Far[abs(distance).coerceAtMost(Far.lastIndex)]
    }
}

/**
 * The song's position for every drawn frame. The audio engine reports it only now and then, and not
 * evenly; taking each report as it comes would make words stutter. Small differences are worked off
 * gradually and the position never runs backwards, while a seek is followed at once.
 */
internal class SongClock {
    private var anchor = 0L
    private var anchoredAt = 0L
    private var report = Long.MIN_VALUE
    private var shown = 0L
    private var running = false

    /** [reported] is the engine's latest position, [now] a steady clock in milliseconds. */
    fun at(reported: Long, playing: Boolean, now: Long): Long {
        if (!playing) {
            running = false
            report = reported
            shown = reported
            return shown
        }
        val fresh = reported != report
        report = reported
        if (!running) {
            // Starting or resuming: nothing is heard yet until the engine reports progress.
            if (fresh) start(reported, now) else shown = reported
            return shown
        }
        if (fresh) {
            val expected = anchor + (now - anchoredAt)
            val off = reported - expected
            // Reports wobble by a few milliseconds, which is smoothed. More than that is a seek or a gap.
            if (abs(off) > Wobble) {
                start(reported, now)
                return shown
            }
            anchor = expected + off / 4
            anchoredAt = now
        }
        // Without news for a while the sound has probably stopped to load.
        if (now - anchoredAt > 600) return shown
        shown = maxOf(shown, anchor + (now - anchoredAt))
        return shown
    }

    private fun start(reported: Long, now: Long) {
        running = true
        anchor = reported
        anchoredAt = now
        shown = reported
    }

    private companion object {
        const val Wobble = 90
    }
}

/**
 * How strongly words still to be sung are drawn in a line at [shown], which rises from [quiet] to 1 as the line arrives.
 * They only ever get brighter, so the next line doesn't dip before it lights up.
 */
internal fun unsung(shown: Float, quiet: Float): Float {
    val top = maxOf(0.3f, quiet)
    return (quiet + (shown - quiet) / (1f - quiet) * (top - quiet)).coerceIn(0f, shown)
}

/** Reports when the mouse itself moves. Lines that pass under a resting mouse send the same events. */
@OptIn(ExperimentalComposeUiApi::class)
internal fun Modifier.onMouseMoved(report: () -> Unit) = composed {
    val last = remember { arrayOf(Offset.Unspecified) }
    val check: AwaitPointerEventScope.(PointerEvent) -> Unit = { event ->
        val at = event.changes.first().position
        if (at != last[0]) {
            last[0] = at
            report()
        }
    }
    onPointerEvent(PointerEventType.Move, onEvent = check).onPointerEvent(PointerEventType.Enter, onEvent = check)
}
