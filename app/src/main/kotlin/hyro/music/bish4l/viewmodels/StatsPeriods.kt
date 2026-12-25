package hyro.music.bish4l.viewmodels

import hyro.music.bish4l.db.entities.DayPlayTime
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

enum class StatsRange { WEEK, MONTH, YEAR, ALL }

/** What one bar of the chart stands for. */
enum class StatsStep { DAY, MONTH, YEAR }

/** The days from [start] up to, but without, [end]. */
data class StatsSpan(val start: LocalDate, val end: LocalDate) {
    // Events keep the local time of day, so a day is a whole number of these.
    val fromMillis: Long get() = start.toEpochDay() * DAY_MILLIS
    val lastMillis: Long get() = end.toEpochDay() * DAY_MILLIS - 1

    operator fun contains(day: LocalDate) = day >= start && day < end
}

data class StatsBar(val span: StatsSpan, val playTime: Long, val isToday: Boolean, val isFuture: Boolean)

data class StatsChart(
    val span: StatsSpan,
    val step: StatsStep,
    val bars: List<StatsBar>,
    val total: Long,
    /** Time per bar, or null when there are too few of them to say anything. */
    val average: Long?,
    /** Compared with the period before; null when nothing was played then. */
    val change: Long?,
    /** The period is still running, so [change] is against the same number of days of the one before. */
    val isRunning: Boolean,
    val hasEarlier: Boolean,
    val firstDay: LocalDate,
)

private const val DAY_MILLIS = 86_400_000L
private const val MINUTE_MILLIS = 60_000L

/** The period [back] steps before the one that holds [today]. A week is the seven days up to its last one. */
internal fun statsSpan(range: StatsRange, back: Int, today: LocalDate, firstDay: LocalDate): StatsSpan =
    when (range) {
        StatsRange.WEEK -> today.plusDays(1 - 7L * back).let { StatsSpan(it.minusDays(7), it) }
        StatsRange.MONTH -> today.withDayOfMonth(1).minusMonths(back.toLong()).let { StatsSpan(it, it.plusMonths(1)) }
        StatsRange.YEAR -> today.withDayOfYear(1).minusYears(back.toLong()).let { StatsSpan(it, it.plusYears(1)) }
        StatsRange.ALL -> StatsSpan(minOf(firstDay, today.minusDays(6)), today.plusDays(1))
    }

internal fun statsStep(range: StatsRange, span: StatsSpan): StatsStep =
    when (range) {
        StatsRange.WEEK, StatsRange.MONTH -> StatsStep.DAY
        StatsRange.YEAR -> StatsStep.MONTH
        StatsRange.ALL -> {
            val lastDay = span.end.minusDays(1)
            when {
                ChronoUnit.DAYS.between(span.start, span.end) <= 31 -> StatsStep.DAY
                ChronoUnit.MONTHS.between(span.start.withDayOfMonth(1), lastDay) < 12 -> StatsStep.MONTH
                else -> StatsStep.YEAR
            }
        }
    }

internal fun statsChart(range: StatsRange, back: Int, perDay: List<DayPlayTime>, today: LocalDate): StatsChart {
    val byDay = perDay.associate { it.day to it.playTime }
    fun timeIn(span: StatsSpan) =
        (span.start.toEpochDay() until span.end.toEpochDay()).sumOf { byDay[it] ?: 0L }

    val firstDay = perDay.minOfOrNull { it.day }?.let(LocalDate::ofEpochDay) ?: today
    val span = statsSpan(range, back, today, firstDay)
    val step = statsStep(range, span)

    val firstBar = when (step) {
        StatsStep.DAY -> span.start
        StatsStep.MONTH -> span.start.withDayOfMonth(1)
        StatsStep.YEAR -> span.start.withDayOfYear(1)
    }
    val bars = generateSequence(0L) { it + 1 }
        .map { n ->
            when (step) {
                StatsStep.DAY -> StatsSpan(firstBar.plusDays(n), firstBar.plusDays(n + 1))
                StatsStep.MONTH -> StatsSpan(firstBar.plusMonths(n), firstBar.plusMonths(n + 1))
                StatsStep.YEAR -> StatsSpan(firstBar.plusYears(n), firstBar.plusYears(n + 1))
            }
        }
        .takeWhile { it.start < span.end }
        .map { StatsBar(it, timeIn(it), isToday = today in it, isFuture = it.start > today) }
        .toList()

    val total = timeIn(span)
    // Days before the first song and days still to come would pull the average down.
    val counted = bars.count { !it.isFuture && it.span.end > firstDay }

    val isRunning = range != StatsRange.ALL && span.end > today.plusDays(1)
    val change = if (range == StatsRange.ALL) {
        null
    } else {
        val before = statsSpan(range, back + 1, today, firstDay)
        val sameLength = if (isRunning) {
            minOf(before.start.plusDays(ChronoUnit.DAYS.between(span.start, today) + 1), before.end)
        } else {
            before.end
        }
        timeIn(StatsSpan(before.start, sameLength))
            .takeIf { it > 0 }
            ?.let { total - it }
            ?.takeIf { abs(it) >= MINUTE_MILLIS }
    }

    return StatsChart(
        span = span,
        step = step,
        bars = bars,
        total = total,
        average = if (counted > 1 && total > 0) total / counted else null,
        change = change,
        isRunning = isRunning,
        hasEarlier = range != StatsRange.ALL && firstDay < span.start,
        firstDay = firstDay,
    )
}
