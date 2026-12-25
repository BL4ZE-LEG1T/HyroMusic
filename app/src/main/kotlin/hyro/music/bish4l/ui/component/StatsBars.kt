package hyro.music.bish4l.ui.component

import android.text.format.DateFormat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hyro.music.bish4l.R
import hyro.music.bish4l.utils.formatListeningDuration
import hyro.music.bish4l.viewmodels.StatsBar
import hyro.music.bish4l.viewmodels.StatsChart
import hyro.music.bish4l.viewmodels.StatsSpan
import hyro.music.bish4l.viewmodels.StatsStep
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** The dashed line through the chart. */
val averageColor: Color
    @Composable
    @ReadOnlyComposable
    get() = if (isLightPage) Color(0xFFD8323A) else Color(0xFFFF5A5F)

private val ChartHeight = 150.dp
private val LabelHeight = 24.dp

/** One bar per day, month or year. A tap picks one; the average runs across as a dashed line. */
@Composable
fun StatsBars(
    chart: StatsChart,
    selected: Int?,
    onTap: (Int) -> Unit,
    name: @Composable (StatsSpan) -> String,
    modifier: Modifier = Modifier,
) {
    val ink = pageInk
    val line = averageColor
    val most = chart.bars.maxOfOrNull { it.playTime }?.coerceAtLeast(1L) ?: 1L
    val average by animateFloatAsState((chart.average ?: 0L) / most.toFloat(), tween(350), label = "average")
    val anyToday = chart.bars.any { it.isToday }

    Row(
        modifier
            .fillMaxWidth()
            .height(ChartHeight + LabelHeight)
            .drawWithContent {
                drawContent()
                if (average > 0f) {
                    val y = ChartHeight.toPx() * (1f - average)
                    drawLine(
                        color = line,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
                    )
                }
            }
    ) {
        chart.bars.forEachIndexed { index, bar ->
            key(index) {
                val strong = when {
                    selected != null -> index == selected
                    else -> bar.isToday
                }
                val part by animateFloatAsState(bar.playTime / most.toFloat(), tween(350), label = "bar")
                val shade by animateFloatAsState(
                    when {
                        bar.isFuture -> 0.10f
                        strong -> 1f
                        selected == null && !anyToday -> 0.55f
                        else -> 0.28f
                    },
                    tween(200),
                    label = "shade",
                )
                val description = name(bar.span) + ", " + formatListeningDuration(bar.playTime)
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(
                            selected = index == selected,
                            enabled = !bar.isFuture,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onTap(index) },
                        )
                        .semantics { contentDescription = description }
                ) {
                    Spacer(
                        Modifier.fillMaxWidth().height(ChartHeight).drawBehind {
                            val width = minOf(size.width * 0.62f, 26.dp.toPx())
                            val height = (size.height * part).coerceAtLeast(4.dp.toPx())
                            val round = minOf(width / 3, 6.dp.toPx())
                            drawRoundRect(
                                color = ink.copy(alpha = shade),
                                topLeft = Offset((size.width - width) / 2, size.height - height),
                                size = Size(width, height),
                                cornerRadius = CornerRadius(round),
                            )
                        }
                    )
                    BarLabel(label(index, bar, chart), strong)
                }
            }
        }
    }
}

@Composable
private fun BarLabel(text: String, strong: Boolean) {
    Text(
        text = text,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = if (strong) FontWeight.SemiBold else FontWeight.Normal,
        color = pageInk.copy(alpha = if (strong) 1f else 0.6f),
        textAlign = TextAlign.Center,
        maxLines = 1,
        softWrap = false,
        // A day of the month is wider than its bar.
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentWidth(unbounded = true)
            .padding(top = 8.dp)
            .clearAndSetSemantics {},
    )
}

@Composable
private fun label(index: Int, bar: StatsBar, chart: StatsChart): String {
    val locale = LocalConfiguration.current.locales[0]
    val start = bar.span.start
    return when (chart.step) {
        StatsStep.DAY -> when {
            chart.bars.size <= 7 -> start.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
            index % 7 == 0 -> start.dayOfMonth.toString()
            else -> ""
        }
        StatsStep.MONTH -> start.month.getDisplayName(
            if (chart.bars.size <= 6) TextStyle.SHORT_STANDALONE else TextStyle.NARROW_STANDALONE,
            locale,
        )
        StatsStep.YEAR -> start.year.toString()
    }
}

/** The 24 hours of the day, with the busiest one named above them. */
@Composable
fun StatsHours(hours: List<Long>, modifier: Modifier = Modifier) {
    val ink = pageInk
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val is24Hour = DateFormat.is24HourFormat(context)
    val clock = remember(locale, is24Hour) {
        val pattern = DateFormat.getBestDateTimePattern(locale, if (is24Hour) "Hm" else "ha")
        DateTimeFormatter.ofPattern(pattern, locale)
    }
    fun name(hour: Int) = clock.format(LocalTime.of(hour, 0)).lowercase(Locale.ROOT)

    val most = hours.max().coerceAtLeast(1L)
    val busiest = hours.indexOf(hours.max())
    val summary = stringResource(R.string.stats_mostly, name(busiest))
    Column(modifier) {
        Text(
            text = summary,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = ink,
        )
        Row(Modifier.padding(top = 16.dp).fillMaxWidth().clearAndSetSemantics {}) {
            hours.forEachIndexed { hour, time ->
                val part by animateFloatAsState(time / most.toFloat(), tween(350), label = "hour")
                Spacer(
                    Modifier.weight(1f).height(56.dp).drawBehind {
                        val width = size.width * 0.66f
                        val height = (size.height * part).coerceAtLeast(3.dp.toPx())
                        drawRoundRect(
                            color = ink.copy(alpha = if (hour == busiest) 1f else 0.28f),
                            topLeft = Offset((size.width - width) / 2, size.height - height),
                            size = Size(width, height),
                            cornerRadius = CornerRadius(width / 3),
                        )
                    }
                )
            }
        }
        Row(Modifier.padding(top = 6.dp).fillMaxWidth().clearAndSetSemantics {}) {
            listOf(0, 6, 12, 18).forEach { hour ->
                Box(Modifier.weight(1f)) {
                    Text(
                        text = name(hour),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = ink.copy(alpha = 0.6f),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
