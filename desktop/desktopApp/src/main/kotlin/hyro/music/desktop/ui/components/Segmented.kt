package hyro.music.desktop.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import hyro.music.desktop.theme.Corner
import hyro.music.desktop.theme.HyroTheme

/** Equal choices side by side. The highlight slides to the chosen one instead of jumping. */
@Composable
fun <T> Segmented(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier, segment: Dp = 88.dp) {
    val c = HyroTheme.colors
    val at = animateFloatAsState(options.indexOf(selected).toFloat(), HyroTheme.motion.base())
    Box(modifier.height(36.dp).background(c.surface, Corner.control).padding(3.dp)) {
        Box(
            Modifier.width(segment).fillMaxHeight().graphicsLayer { translationX = at.value * segment.toPx() }
                .background(if (c.isDark) c.fill else c.base, Corner.small),
        )
        Row(Modifier.width(segment * options.size)) {
            options.forEach { option ->
                val source = remember { MutableInteractionSource() }
                val hovered by source.collectIsHoveredAsState()
                val on = option == selected
                Box(
                    Modifier.width(segment).fillMaxHeight().semantics { this.selected = on }
                        .tap(source, Corner.small, label(option), Role.Tab) { onSelect(option) },
                    Alignment.Center,
                ) {
                    Text(
                        label(option), color = if (on || hovered) c.textPrimary else c.textSecondary, maxLines = 1,
                        style = if (on) HyroTheme.type.headline else HyroTheme.type.nav,
                    )
                }
            }
        }
    }
}
