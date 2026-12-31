package hyro.music.bish4l.ui.component

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import hyro.music.bish4l.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Where a [ReadySheet] is. */
@Stable
class ReadySheetState(private val scope: CoroutineScope, private val flickPx: Float) {
    var isOpen by mutableStateOf(false)
        private set

    /** 0 when the sheet is all there, 1 when it is all gone. */
    var away by mutableFloatStateOf(1f)
        private set

    /** Whether any of it can be seen, or is about to be. */
    val isShown by derivedStateOf { isOpen || away < 1f }

    /**
     * Drawn once ahead of time, too faint to see. The phone gets its blur, its letters and its icons ready when they are
     * first drawn; at the first opening that would be in the middle of the movement.
     */
    var isWarmingUp by mutableStateOf(false)
        internal set

    /** Open, and no longer moving. */
    val isSettled by derivedStateOf { isOpen && away == 0f }

    internal var height = 1
    private var moving: Job? = null

    fun open() {
        isOpen = true
        moving?.cancel()
        moving = scope.launch {
            // It is put in place first; the time that takes must not be missing from the movement.
            repeat(2) { withFrameNanos { } }
            animate(away, 0f, animationSpec = tween(300, easing = FastOutSlowInEasing)) { value, _ -> away = value }
        }
    }

    /** @param speed in px a second, down is positive */
    fun close(speed: Float = 0f) {
        isOpen = false
        moving?.cancel()
        if (away >= 1f) return
        moving = scope.launch {
            animate(away, 1f, speed / height, spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 0.001f)) { value, _ ->
                away = value.coerceIn(0f, 1f)
            }
        }
    }

    /** Follows a finger. @return how much of [px] was used */
    internal fun drag(px: Float): Float {
        if (!isOpen) return 0f
        moving?.cancel()
        val before = away
        away = (before + px / height).coerceIn(0f, 1f)
        return (away - before) * height
    }

    /** The finger is gone: on to the nearer place, or where it was flicked to. */
    internal fun release(speed: Float) {
        if (!isOpen || away == 0f) return
        if (speed > flickPx || (away > 0.5f && speed > -flickPx)) close(speed) else {
            moving?.cancel()
            moving = scope.launch {
                animate(away, 0f, speed / height, spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 0.001f)) { value, _ ->
                    away = value.coerceIn(0f, 1f)
                }
                away = 0f
            }
        }
    }
}

@Composable
fun rememberReadySheetState(): ReadySheetState {
    val scope = rememberCoroutineScope()
    val flickPx = with(LocalDensity.current) { 125.dp.toPx() }
    return remember(scope, flickPx) { ReadySheetState(scope, flickPx) }
}

/**
 * A sheet that comes up from the bottom at once. A usual one builds a new window with everything in it in the moment
 * of the tap, and the app stands still for that long. This one is part of the page, is built a moment after
 * [prepare] turns true and then waits, not drawn and out of reach, until it is opened.
 *
 * Put it on top of the page, but not inside of what [LocalHazeState] blurs.
 */
@Composable
fun ReadySheet(state: ReadySheetState, prepare: Boolean, content: @Composable BoxScope.() -> Unit) {
    var prepared by remember { mutableStateOf(false) }
    LaunchedEffect(prepare) {
        if (!prepare || prepared) return@LaunchedEffect
        // Not while the page itself is still on its way.
        delay(1_000)
        prepared = true
        // Built and measured first, then drawn: two short pauses are less than one long.
        repeat(3) { withFrameNanos { } }
        try {
            state.isWarmingUp = true
            repeat(4) { withFrameNanos { } }
        } finally {
            state.isWarmingUp = false
        }
    }
    if (!prepared && !state.isShown) return

    // Added when it opens, so that it comes before everything else that listens to the back button.
    if (state.isOpen) BackHandler { state.close() }

    val closeName = stringResource(R.string.close)
    Box(
        Modifier
            .fillMaxSize()
            // Built and measured, but only placed while it is shown.
            .layout { measurable, constraints ->
                val page = measurable.measure(constraints)
                layout(page.width, page.height) {
                    if (state.isShown) page.place(0, 0) else if (state.isWarmingUp) page.placeWithLayer(0, 0) { alpha = 0.004f }
                }
            },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind { drawRect(FrostedGlass.ScrimColor, alpha = 1f - state.away) }
                .pointerInput(state) { detectTapGestures { state.close() } }
                .semantics {
                    contentDescription = closeName
                    onClick { state.close(); true }
                },
        )
        val scrolling = remember(state) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
                    if (available.y < 0 && state.away > 0f && source == NestedScrollSource.UserInput) Offset(0f, state.drag(available.y)) else Offset.Zero

                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                    if (available.y > 0 && source == NestedScrollSource.UserInput) Offset(0f, state.drag(available.y)) else Offset.Zero

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (state.away == 0f) return Velocity.Zero
                    state.release(available.y)
                    return available
                }
            }
        }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .statusBarsPadding()
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .layout { measurable, constraints ->
                    val sheet = measurable.measure(constraints)
                    state.height = sheet.height.coerceAtLeast(1)
                    layout(sheet.width, sheet.height) { sheet.placeWithLayer(0, if (state.isWarmingUp && !state.isShown) 0 else (sheet.height * state.away).roundToInt()) }
                }
                .nestedScroll(scrolling)
                .draggable(
                    rememberDraggableState { state.drag(it) }, Orientation.Vertical,
                    onDragStopped = { state.release(it) },
                )
                // A tap beside a button is no tap on the page behind.
                .pointerInput(Unit) { detectTapGestures { } }
                .semantics { isTraversalGroup = true },
            content = content,
        )
    }
}
