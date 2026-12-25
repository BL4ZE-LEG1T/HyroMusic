package hyro.music.desktop.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.ui.LocalApp

/**
 * A thin slider that shows its handle on hover.
 * [value] is read while drawing, so a moving position costs a redraw and nothing more.
 */
@Composable
fun ThinSlider(
    value: () -> Float,
    label: String,
    onDrag: (Float) -> Unit,
    onRelease: () -> Unit,
    onStep: (direction: Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val c = HyroTheme.colors
    val app = LocalApp.current
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    var focused by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    val lit = enabled && (hovered || dragging || (focused && keyboard))
    val knob by animateFloatAsState(if (lit) 1f else 0f, HyroTheme.motion.fast())
    val read by rememberUpdatedState(value)
    val move by rememberUpdatedState(onDrag)
    val release by rememberUpdatedState(onRelease)
    DisposableEffect(Unit) { onDispose { if (focused) app.arrowsTaken = false } }

    Canvas(
        modifier.height(18.dp).hoverable(source)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(read(), 0f..1f)
                setProgress {
                    move(it)
                    release()
                    true
                }
            }
            .onFocusChanged {
                if (it.isFocused != focused) {
                    focused = it.isFocused
                    app.arrowsTaken = focused
                }
            }
            .onKeyEvent {
                val step = when (it.key) {
                    Key.DirectionRight, Key.DirectionUp -> 1
                    Key.DirectionLeft, Key.DirectionDown -> -1
                    else -> return@onKeyEvent false
                }
                if (it.type == KeyEventType.KeyDown) onStep(step)
                true
            }
            .focusable(enabled)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    fun at(x: Float) = (x / size.width).coerceIn(0f, 1f)
                    val down = awaitFirstDown()
                    down.consume()
                    dragging = true
                    try {
                        move(at(down.position.x))
                        drag(down.id) {
                            move(at(it.position.x))
                            it.consume()
                        }
                    } finally {
                        dragging = false
                        release()
                    }
                }
            },
    ) {
        val height = 5.dp.toPx()
        val top = (size.height - height) / 2
        val round = CornerRadius(height / 2)
        val radius = 6.dp.toPx()
        val filled = size.width * read().coerceIn(0f, 1f)
        drawRoundRect(c.track, Offset(0f, top), Size(size.width, height), round)
        drawRoundRect(c.textPrimary, Offset(0f, top), Size(filled, height), round)
        if (knob > 0f && size.width > radius * 2) {
            drawCircle(c.textPrimary, radius * knob, Offset(filled.coerceIn(radius, size.width - radius), size.height / 2))
        }
    }
}
