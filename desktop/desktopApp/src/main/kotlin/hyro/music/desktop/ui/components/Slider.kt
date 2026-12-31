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
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import hyro.music.desktop.theme.HyroTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlin.math.PI
import kotlin.math.sin
import hyro.music.desktop.ui.LocalApp

/** The played part as a wave, like on the phone: it runs while [moving] and lies flat when it isn't. */
class Wave(
    val moving: Boolean,
    val height: Dp = 3.dp,
    val length: Dp = 40.dp,
    /** Whether the handle also shows away from the pointer. */
    val knob: Boolean = true,
    /**
     * For a small one that is always on screen: 20 steps a second, and none while another window is in use.
     * Every step draws the window again, glass included, for as long as music plays.
     */
    val sparing: Boolean = false,
)

/**
 * A thin slider that shows its handle on hover.
 * [value] is read while drawing, so a moving position costs a redraw and nothing more.
 * A [vertical] one fills from the bottom. [line] is how thick it is at rest, [lineLit] under the pointer.
 * With a [wave] the played part moves, and the rest starts after a small gap.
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
    vertical: Boolean = false,
    line: Dp = 5.dp,
    lineLit: Dp = line,
    handle: Dp = 6.dp,
    wave: Wave? = null,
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
    val swing = animateFloatAsState(if (wave?.moving == true) 1f else 0f, HyroTheme.motion.swap())
    // How many waves have passed. Read only while drawing.
    val passed = remember { mutableFloatStateOf(0f) }
    val path = remember { Path() }
    val runs = wave != null && wave.moving && !HyroTheme.motion.reduced
    val window = LocalWindowInfo.current
    val sparing = wave?.sparing == true
    LaunchedEffect(runs, sparing, window) {
        if (!runs) return@LaunchedEffect
        fun unseen() = app.minimized || (sparing && !window.isWindowFocused)
        var last = System.nanoTime()
        while (true) {
            if (unseen()) {
                snapshotFlow(::unseen).first { !it }
                last = System.nanoTime()
            }
            if (sparing) delay(50) else withFrameNanos { }
            val now = System.nanoTime()
            passed.floatValue = (passed.floatValue + (now - last) / 1e9f) % 1f
            last = now
        }
    }
    val read by rememberUpdatedState(value)
    val move by rememberUpdatedState(onDrag)
    val release by rememberUpdatedState(onRelease)
    DisposableEffect(Unit) { onDispose { if (focused) app.arrowsTaken = false } }

    Canvas(
        (if (vertical) modifier.width(18.dp) else modifier.height(18.dp)).hoverable(source)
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
            .pointerInput(enabled, vertical) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    fun at(p: Offset) = (if (vertical) 1f - p.y / size.height else p.x / size.width).coerceIn(0f, 1f)
                    val down = awaitFirstDown()
                    down.consume()
                    dragging = true
                    try {
                        move(at(down.position))
                        drag(down.id) {
                            move(at(it.position))
                            it.consume()
                        }
                    } finally {
                        dragging = false
                        release()
                    }
                }
            },
    ) {
        val thick = lerp(line.toPx(), lineLit.toPx(), knob)
        val length = if (vertical) size.height else size.width
        val side = ((if (vertical) size.width else size.height) - thick) / 2
        val round = CornerRadius(thick / 2)
        val radius = handle.toPx()
        val filled = length * read().coerceIn(0f, 1f)
        fun bar(color: Color, long: Float) =
            if (vertical) drawRoundRect(color, Offset(side, length - long), Size(thick, long), round)
            else drawRoundRect(color, Offset(0f, side), Size(long, thick), round)
        val grown = if (wave?.knob == true) lerp(0.85f, 1f, knob) else knob
        if (wave == null) {
            bar(c.track, length)
            bar(c.textPrimary, filled)
        } else {
            val middle = size.height / 2
            val end = if (grown > 0f) filled.coerceIn(radius, length - radius) else filled
            val rest = end + radius * grown + 4.dp.toPx() + thick / 2
            if (rest < length - thick / 2) drawLine(c.track, Offset(rest, middle), Offset(length - thick / 2, middle), thick, StrokeCap.Round)
            drawCircle(c.textPrimary, thick / 2, Offset(length - thick / 2, middle))
            if (end > thick) {
                val high = wave.height.toPx() * swing.value
                val long = wave.length.toPx()
                val calm = 10.dp.toPx()
                val from = thick / 2
                path.rewind()
                var x = from
                while (true) {
                    // It settles towards the handle, so the two always meet.
                    val y = middle + high * ((end - x) / calm).coerceIn(0f, 1f) * sin((x / long - passed.floatValue) * 2 * PI.toFloat())
                    if (x == from) path.moveTo(x, y) else path.lineTo(x, y)
                    if (x >= end) break
                    x = (x + 1.5.dp.toPx()).coerceAtMost(end)
                }
                drawPath(path, c.textPrimary, style = Stroke(thick, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        if (grown > 0f && length > radius * 2) {
            val at = filled.coerceIn(radius, length - radius)
            drawCircle(c.textPrimary, radius * grown, if (vertical) Offset(size.width / 2, length - at) else Offset(at, size.height / 2))
        }
    }
}
