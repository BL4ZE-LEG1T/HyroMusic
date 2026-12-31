package hyro.music.bish4l.ui.component

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.progressSemantics
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import hyro.music.bish4l.R

/** Where a slider at [value] is after the finger moved [dx] on a bar of [width]. */
internal fun slid(value: Float, dx: Float, width: Float): Float =
    if (width <= 0f) value else (value + dx / width).coerceIn(0f, 1f)

/**
 * A volume bar like the one in Apple Music: no knob, and it grows while it is held. The volume follows the
 * finger from where it was, so touching the bar never makes the music suddenly loud.
 */
@Composable
fun AppleVolumeSlider(
    value: Float,
    label: String,
    onChange: (Float) -> Unit,
    onHold: () -> Unit,
    onRelease: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    val hold by rememberUpdatedState(onHold)
    val release by rememberUpdatedState(onRelease)
    var held by remember { mutableStateOf(false) }

    val thickness by animateDpAsState(
        if (held) 16.dp else 8.dp,
        spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
        label = "volume thickness",
    )
    val side by animateDpAsState(if (held) 0.dp else 6.dp, spring(stiffness = Spring.StiffnessMediumLow), label = "volume side")
    val strength by animateFloatAsState(if (held) 1f else 0.72f, label = "volume strength")
    // The bar follows the finger at once, and glides when the phone's buttons change the volume.
    val glide by animateFloatAsState(value, if (held) snap() else spring(stiffness = Spring.StiffnessMediumLow), label = "volume")

    val ink = pageInk
    // Louder is to the right in every language.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = modifier.fillMaxWidth().height(48.dp).padding(horizontal = side),
        ) {
            Icon(painterResource(R.drawable.volume_mute), null, Modifier.size(20.dp), tint = ink.copy(alpha = strength))
            Canvas(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .progressSemantics(value)
                    .semantics {
                        contentDescription = label
                        setProgress {
                            hold()
                            change(it.coerceIn(0f, 1f))
                            release()
                            true
                        }
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            down.consume()
                            var at = current
                            held = true
                            hold()
                            try {
                                drag(down.id) {
                                    at = slid(at, it.positionChange().x, size.width.toFloat())
                                    it.consume()
                                    change(at)
                                }
                            } finally {
                                held = false
                                release()
                            }
                        }
                    },
            ) {
                val high = thickness.toPx()
                val top = (size.height - high) / 2
                val bar = Path().apply {
                    addRoundRect(RoundRect(0f, top, size.width, top + high, CornerRadius(high / 2)))
                }
                clipPath(bar) {
                    drawRect(ink.copy(alpha = 0.2f), Offset(0f, top), Size(size.width, high))
                    val filled = size.width * glide.coerceIn(0f, 1f)
                    drawRect(ink.copy(alpha = strength), Offset(0f, top), Size(filled, high))
                }
            }
            Icon(painterResource(R.drawable.volume_up), null, Modifier.size(20.dp), tint = ink.copy(alpha = strength))
        }
    }
}
