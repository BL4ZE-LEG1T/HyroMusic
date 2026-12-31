package hyro.music.bish4l.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

internal val SettingsRowInset = 16.dp
internal val SettingsSymbolSize = 24.dp
internal val SettingsSymbolGap = 16.dp
internal const val SettingsQuietAlpha = 0.55f

/** The large name at the top of a settings page. Scrolls away with it, see [SettingsBarTitle]. */
@Composable
fun SettingsTitle(text: String, modifier: Modifier = Modifier, bottom: Dp = 4.dp, badge: (@Composable () -> Unit)? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.padding(start = 8.dp, top = 8.dp, bottom = bottom),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.SemiBold),
            color = pageInk,
            modifier = Modifier.weight(1f, fill = false).semantics { heading() },
        )
        badge?.invoke()
    }
}

/** The small name in the bar, once the large one is out of sight. */
@Composable
fun SettingsBarTitle(text: String, scrolledAway: () -> Boolean) {
    val currentScrolledAway by rememberUpdatedState(scrolledAway)
    val visible by remember { derivedStateOf { currentScrolledAway() } }
    AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) {
        Text(text, style = MaterialTheme.typography.titleLarge, maxLines = 1)
    }
}

/** The name of a group of settings, above its card. */
@Composable
fun SettingsHeading(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = pageInk.copy(alpha = SettingsQuietAlpha),
        modifier = modifier.padding(start = SettingsRowInset, top = 8.dp, bottom = 8.dp).semantics { heading() },
    )
}

/** Between two lines of a card; starts where their text does. */
@Composable
fun SettingsDivider(underText: Boolean = true) {
    HorizontalDivider(
        modifier = Modifier.padding(start = if (underText) SettingsRowInset + SettingsSymbolSize + SettingsSymbolGap else SettingsRowInset),
        thickness = 1.dp,
        color = pageInk.copy(alpha = 0.08f),
    )
}

/** A plain switch: filled when on, a thin outline when off. */
@Composable
fun SettingsSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val on by animateFloatAsState(if (checked) 1f else 0f, tween(180), label = "switch")
    val track by animateColorAsState(pageInk.copy(alpha = if (checked) 1f else 0.08f), tween(180), label = "switchTrack")
    val edge by animateColorAsState(pageInk.copy(alpha = if (checked) 1f else 0.22f), tween(180), label = "switchEdge")
    val thumb by animateColorAsState(
        if (checked) MaterialTheme.colorScheme.surface else pageInk.copy(alpha = 0.6f), tween(180), label = "switchThumb",
    )
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        modifier
            .alpha(if (enabled) 1f else 0.4f)
            .size(width = 46.dp, height = 28.dp)
            .clip(CircleShape)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onValueChange = onCheckedChange,
            )
            .drawBehind { drawRect(track) }
            .border(1.dp, edge, CircleShape)
            .drawBehind {
                val radius = 10.dp.toPx()
                val inset = size.height / 2
                val x = inset + (size.width - 2 * inset) * on
                drawCircle(thumb, radius, Offset(if (rtl) size.width - x else x, inset))
            },
    )
}

/** A slider with a thin line and a round knob, to go with the thin cards. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val ink = pageInk
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        steps = steps,
        onValueChangeFinished = onValueChangeFinished,
        thumb = { Box(Modifier.size(20.dp).background(ink, CircleShape)) },
        track = { state ->
            val range = state.valueRange.endInclusive - state.valueRange.start
            val filled = if (range > 0f) ((state.value - state.valueRange.start) / range).coerceIn(0f, 1f) else 0f
            Box(
                Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).drawBehind {
                    drawRect(ink.copy(alpha = 0.18f))
                    val width = size.width * filled
                    drawRoundRect(ink, Offset(if (rtl) size.width - width else 0f, 0f), Size(width, size.height), CornerRadius(size.height / 2))
                },
            )
        },
        modifier = modifier,
    )
}
