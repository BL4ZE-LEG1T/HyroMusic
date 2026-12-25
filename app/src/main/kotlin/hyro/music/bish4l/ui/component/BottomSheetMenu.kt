

package hyro.music.bish4l.ui.component

import hyro.music.bish4l.ui.theme.OnDarkGlass
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetDefaults
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetState
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import kotlin.math.roundToInt

val LocalMenuState = compositionLocalOf { MenuState() }

@Stable
class MenuState(
    isVisible: Boolean = false,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    var isVisible by mutableStateOf(isVisible)
    var content by mutableStateOf(content)
    var anchorPosition by mutableStateOf<Offset?>(null)
    var hazeState: HazeState? by mutableStateOf<HazeState?>(null)

    fun show(content: @Composable ColumnScope.() -> Unit) {
        anchorPosition = lastTapPosition
        this.hazeState = null
        this.content = content
        isVisible = true
    }

    fun show(anchor: Offset?, content: @Composable ColumnScope.() -> Unit) {
        anchorPosition = anchor ?: lastTapPosition
        this.hazeState = null
        this.content = content
        isVisible = true
    }

    fun show(anchor: Offset? = null, hazeState: HazeState? = null, content: @Composable ColumnScope.() -> Unit) {
        anchorPosition = anchor ?: lastTapPosition
        this.hazeState = hazeState
        this.content = content
        isVisible = true
    }

    fun dismiss() {
        isVisible = false
        anchorPosition = null
        hazeState = null
    }

    companion object {
        var lastTapPosition: Offset? = null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnimatedBottomSheet(
    isVisible: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
    sheetMaxWidth: Dp = BottomSheetDefaults.SheetMaxWidth,
    shape: Shape = BottomSheetDefaults.ExpandedShape,
    containerColor: Color = BottomSheetDefaults.ContainerColor,
    contentColor: Color = contentColorFor(containerColor),
    tonalElevation: Dp = 0.dp,
    scrimColor: Color = BottomSheetDefaults.ScrimColor,
    dragHandle: @Composable (() -> Unit)? = { BottomSheetDefaults.DragHandle() },
    contentWindowInsets: @Composable () -> WindowInsets = { BottomSheetDefaults.windowInsets },
    properties: ModalBottomSheetProperties = ModalBottomSheetDefaults.properties,
    content: @Composable ColumnScope.() -> Unit,
) {
    var lastContent by remember { mutableStateOf(content) }

    LaunchedEffect(content) {
        if (isVisible) {
            lastContent = content
        }
    }

    LaunchedEffect(isVisible) {
        if (isVisible) {
            sheetState.show()
        } else {
            sheetState.hide()
        }
    }

    if (!sheetState.isVisible && !isVisible) {
        return
    }

    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        sheetMaxWidth = sheetMaxWidth,
        shape = shape,
        containerColor = containerColor,
        contentColor = contentColor,
        tonalElevation = tonalElevation,
        scrimColor = scrimColor,
        dragHandle = dragHandle,
        contentWindowInsets = contentWindowInsets,
        properties = properties,
        content = lastContent,
    )
}

@Composable
fun BottomSheetMenu(
    modifier: Modifier = Modifier,
    state: MenuState,
    background: Color = Color.Unspecified,
) {
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val defaultHazeState = LocalHazeState.current

    var lastContent by remember { mutableStateOf(state.content) }
    var lastAnchor by remember { mutableStateOf(state.anchorPosition) }
    var lastHazeState by remember { mutableStateOf(state.hazeState) }

    LaunchedEffect(state.content, state.isVisible, state.hazeState) {
        if (state.isVisible) {
            lastContent = state.content
            lastHazeState = state.hazeState
        }
    }

    LaunchedEffect(state.anchorPosition) {
        if (state.anchorPosition != null) {
            lastAnchor = state.anchorPosition
        }
    }

    val activeHazeState = if (state.isVisible) state.hazeState else lastHazeState
    val hazeState = activeHazeState ?: defaultHazeState

    AnimatedVisibility(
        visible = state.isVisible,
        modifier = Modifier.fillMaxSize(),
        enter = fadeIn(animationSpec = tween(durationMillis = 150)),
        exit = fadeOut(animationSpec = tween(durationMillis = 150))
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize()
        ) {
            val screenWidthPx = with(density) { maxWidth.toPx() }
            val screenHeightPx = with(density) { maxHeight.toPx() }

            val statusBarInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val statusBarInsetPx = with(density) { statusBarInset.toPx() }
            val navBarInsetPx = with(density) { navBarInset.toPx() }

            val margin = 12.dp
            val marginPx = with(density) { margin.toPx() }

            val cardWidth = (maxWidth * 0.65f).coerceIn(240.dp, 340.dp)
            val cardWidthPx = with(density) { cardWidth.toPx() }

            val maxCardHeight = (maxHeight - statusBarInset - navBarInset - 24.dp).coerceAtLeast(200.dp)

            var cardSize by remember { mutableStateOf(IntSize.Zero) }
            val cardHeightPx = if (cardSize.height > 0) {
                cardSize.height.toFloat()
            } else {
                with(density) { 260.dp.toPx() }
            }

            val anchor = lastAnchor
            val targetX: Float
            val targetY: Float
            val pivotX: Float
            val pivotY: Float

            if (anchor != null) {
                val anchorX = anchor.x
                val anchorY = anchor.y

                if (anchorX > screenWidthPx / 2f) {
                    targetX = (screenWidthPx - cardWidthPx - marginPx).coerceAtLeast(marginPx)
                    pivotX = if (cardWidthPx > 0) ((anchorX - targetX) / cardWidthPx).coerceIn(0f, 1f) else 1f
                } else {
                    targetX = marginPx
                    pivotX = if (cardWidthPx > 0) ((anchorX - targetX) / cardWidthPx).coerceIn(0f, 1f) else 0f
                }

                val spaceBelow = screenHeightPx - navBarInsetPx - marginPx - anchorY
                val spaceAbove = anchorY - statusBarInsetPx - marginPx

                val minY = statusBarInsetPx + marginPx
                val maxY = (screenHeightPx - navBarInsetPx - marginPx - cardHeightPx).coerceAtLeast(minY)

                if (spaceBelow >= cardHeightPx || spaceBelow >= spaceAbove) {
                    val rawY = anchorY + with(density) { 6.dp.toPx() }
                    targetY = rawY.coerceIn(minY, maxY)
                    pivotY = if (cardHeightPx > 0) ((anchorY - targetY) / cardHeightPx).coerceIn(0f, 1f) else 0f
                } else {
                    val rawY = anchorY - cardHeightPx - with(density) { 6.dp.toPx() }
                    targetY = rawY.coerceIn(minY, maxY)
                    pivotY = if (cardHeightPx > 0) ((anchorY - targetY) / cardHeightPx).coerceIn(0f, 1f) else 1f
                }
            } else {
                targetX = ((screenWidthPx - cardWidthPx) / 2f).coerceAtLeast(marginPx)
                val rawY = (screenHeightPx - cardHeightPx) / 2f
                val minY = statusBarInsetPx + marginPx
                val maxY = (screenHeightPx - navBarInsetPx - marginPx - cardHeightPx).coerceAtLeast(minY)
                targetY = rawY.coerceIn(minY, maxY)
                pivotX = 0.5f
                pivotY = 0.5f
            }

            val transformOrigin = TransformOrigin(pivotX, pivotY)

            // Dimmed backdrop scrim (tap outside to dismiss)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(FrostedGlass.ScrimColor)
                    .pointerInput(Unit) {
                        detectTapGestures {
                            focusManager.clearFocus()
                            state.dismiss()
                        }
                    }
            )

            // Floating Card container
            Box(
                modifier = Modifier.fillMaxSize()
            ) {
                val cardShape = RoundedCornerShape(28.dp)

                AnimatedVisibility(
                    visible = state.isVisible,
                    enter = fadeIn(animationSpec = tween(180, easing = FastOutSlowInEasing)) +
                            scaleIn(
                                initialScale = 0.85f,
                                transformOrigin = transformOrigin,
                                animationSpec = tween(220, easing = FastOutSlowInEasing)
                            ),
                    exit = fadeOut(animationSpec = tween(150, easing = FastOutLinearInEasing)) +
                           scaleOut(
                               targetScale = 0.85f,
                               transformOrigin = transformOrigin,
                               animationSpec = tween(150, easing = FastOutLinearInEasing)
                           ),
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                targetX.roundToInt(),
                                targetY.roundToInt()
                            )
                        }
                        .onSizeChanged { cardSize = it }
                ) {
                    Box(
                        modifier = Modifier
                            .width(cardWidth)
                            .heightIn(max = maxCardHeight)
                            .clip(cardShape)
                            .border(
                                width = 1.dp,
                                color = FrostedGlass.BorderColor,
                                shape = cardShape
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {}
                            )
                    ) {
                        with(FrostedGlass) { Background(hazeState) }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 6.dp)
                        ) {
                            OnDarkGlass {
                                CompositionLocalProvider(
                                    LocalHazeState provides hazeState,
                                    // The glass is dark in the light theme too.
                                    LocalContentColor provides Color.White,
                                ) {
                                    lastContent(this)
                                }
                            }
                        }
                    }
                }
            }

            BackHandler(enabled = state.isVisible) {
                focusManager.clearFocus()
                state.dismiss()
            }
        }
    }
}
