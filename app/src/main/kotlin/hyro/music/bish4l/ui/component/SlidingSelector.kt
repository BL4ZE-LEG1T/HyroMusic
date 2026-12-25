package hyro.music.bish4l.ui.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** A few options side by side, with a pill that slides to the chosen one. Tap an option, or drag the pill. */
@Composable
fun SlidingSelector(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    /** A light veil with a thin outline, for pages without grey. */
    frosted: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // Where the pill is, counted in options; read while drawing, so a slide redraws only the pill.
    val pill = remember { Animatable(selected.toFloat()) }
    val slide = spring<Float>(dampingRatio = 0.78f, stiffness = 420f)
    var width by remember { mutableIntStateOf(0) }
    val under by remember(options.size) { derivedStateOf { pill.value.roundToInt().coerceIn(options.indices) } }

    LaunchedEffect(selected) { pill.animateTo(selected.toFloat(), slide) }

    val pillColor = if (frosted) pageInk.copy(alpha = 0.16f) else MaterialTheme.colorScheme.primary
    val chosenColor = if (frosted) pageInk else MaterialTheme.colorScheme.onPrimary
    val otherColor = if (frosted) pageInk.copy(alpha = 0.65f) else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .then(
                if (frosted) Modifier.frosted(CircleShape)
                else Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape)
            )
            .padding(4.dp)
            .onSizeChanged { width = it.width }
            .drawBehind {
                val slot = size.width / options.size
                val x = pill.value * slot
                drawRoundRect(
                    color = pillColor,
                    topLeft = Offset(if (rtl) size.width - slot - x else x, 0f),
                    size = Size(slot, size.height),
                    cornerRadius = CornerRadius(size.height / 2),
                )
            }
            .draggable(
                orientation = Orientation.Horizontal,
                reverseDirection = rtl,
                state = rememberDraggableState { moved ->
                    if (width > 0) scope.launch {
                        val to = pill.value + moved * options.size / width
                        pill.snapTo(to.coerceIn(0f, options.lastIndex.toFloat()))
                    }
                },
                onDragStopped = {
                    val to = under
                    if (to != selected) onSelect(to)
                    pill.animateTo(to.toFloat(), slide)
                },
            )
            .selectableGroup(),
    ) {
        options.forEachIndexed { index, option ->
            val color by animateColorAsState(
                if (index == under) chosenColor else otherColor,
                label = "option",
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .selectable(
                        selected = index == selected,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.RadioButton,
                        onClick = { onSelect(index) },
                    ),
            ) {
                Text(option, color = color, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
}
