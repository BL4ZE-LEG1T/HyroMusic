

package hyro.music.bish4l.ui.component

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.DraggableState
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import hyro.music.bish4l.constants.NavigationBarAnimationSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.pow


@Composable
fun BottomSheet(
    state: BottomSheetState,
    modifier: Modifier = Modifier,
    background: @Composable (BoxScope.() -> Unit) = { },
    onDismiss: (() -> Unit)? = null,
    collapsedContent: @Composable BoxScope.() -> Unit,
    isExpandable: Boolean = true,
    hazeState: HazeState? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val profile = hyro.music.bish4l.ui.utils.LocalPerformanceProfile.current
    val collapsedCornerPx = with(density) { 16.dp.toPx() }
    val collapsedShape = remember { RoundedCornerShape(16.dp) }

    val renderSheet: @Composable (Modifier) -> Unit = { sheetModifier ->
        Box(
            modifier = sheetModifier
                .graphicsLayer {
                    alpha = (1.4f * (state.progress.coerceAtLeast(0.1f) - 0.1f).pow(0.5f)).coerceIn(0f, 1f)
                }
                .fillMaxSize(),
            content = background
        )
        Box(
            modifier = sheetModifier
                .fillMaxSize()
                .graphicsLayer {
                    val y = (state.expandedBound - state.value)
                        .toPx()
                        .coerceAtLeast(0f)
                    translationY = y
                }
                .pointerInput(state, isExpandable) {
                    if (!isExpandable) return@pointerInput
                    val velocityTracker = VelocityTracker()

                    detectVerticalDragGestures(
                        onVerticalDrag = { change, dragAmount ->
                            velocityTracker.addPointerInputChange(change)
                            state.dispatchRawDelta(dragAmount)
                        },
                        onDragCancel = {
                            velocityTracker.resetTracking()
                            state.snapTo(state.collapsedBound)
                        },
                        onDragEnd = {
                            val velocity = -velocityTracker.calculateVelocity().y
                            velocityTracker.resetTracking()
                            state.performFling(velocity, onDismiss)
                        }
                    )
                }
                .graphicsLayer {
                    val isExp = state.isExpanded
                    shape = if (isExp) androidx.compose.ui.graphics.RectangleShape else collapsedShape
                    clip = !isExp && collapsedCornerPx > 0f
                }
        ) {
            val menuState = LocalMenuState.current
            val bottomSheetPageState = LocalBottomSheetPageState.current
            val isVisiblyExpanded by remember(state) {
                derivedStateOf { state.value > state.collapsedBound + 10.dp }
            }
            BackHandler(
                enabled = isVisiblyExpanded && !menuState.isVisible && !bottomSheetPageState.isVisible,
                onBack = state::collapseSoft
            )

            if ((onDismiss == null || !state.isDismissed) && (state.isOpening || state.isExpanded)) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = ((state.progress - 0.15f) * 4).coerceIn(0f, 1f)
                        },
                    content = content
                )
            }

            if (!state.isExpanded && (onDismiss == null || !state.isDismissed)) {
                Box(
                    modifier =
                    Modifier
                        .graphicsLayer {
                            alpha = 1f - (state.progress * 4).coerceAtMost(1f)
                        }.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            enabled = !isVisiblyExpanded && isExpandable,
                            onClick = { if (isExpandable) state.expandSoft() },
                        ).fillMaxWidth()
                        .height(state.collapsedBound),
                    content = collapsedContent,
                )
            }
        }
    }

    if (hazeState != null && profile.allowBackdropGlass) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .then(
                    if (state.isOpening || state.isExpanded) {
                        Modifier.haze(state = hazeState)
                    } else {
                        Modifier
                    }
                )
        ) {
            renderSheet(Modifier)
        }
    } else {
        renderSheet(modifier)
    }
}

@Stable
class BottomSheetState(
    draggableState: DraggableState,
    private val coroutineScope: CoroutineScope,
    private val animatable: Animatable<Dp, AnimationVector1D>,
    private val onAnchorChanged: (Int) -> Unit,
    val collapsedBound: Dp,
    private val density: androidx.compose.ui.unit.Density? = null,
) : DraggableState by draggableState {
    val dismissedBound: Dp
        get() = animatable.lowerBound!!

    val expandedBound: Dp
        get() = animatable.upperBound!!

    val value by animatable.asState()

    val isDismissed by derivedStateOf {
        value <= (animatable.lowerBound ?: 0.dp) + 1.dp
    }

    val isCollapsed by derivedStateOf {
        value <= collapsedBound + 1.dp
    }

    val isExpanded by derivedStateOf {
        value >= (animatable.upperBound ?: Float.MAX_VALUE.dp) - 1.dp
    }

    val progress by derivedStateOf {
        1f - (animatable.upperBound!! - animatable.value) / (animatable.upperBound!! - collapsedBound)
    }

    /** Changes once when the sheet leaves its place, while [progress] changes in every frame of the way. */
    val isOpening by derivedStateOf { progress > 0f }

    fun collapse(animationSpec: AnimationSpec<Dp> = SpringSpec(), initialVelocity: Dp = 0.dp) {
        onAnchorChanged(collapsedAnchor)
        coroutineScope.launch {
            animatable.animateTo(collapsedBound, animationSpec, initialVelocity = initialVelocity)
        }
    }

    fun expand(animationSpec: AnimationSpec<Dp> = SpringSpec(), initialVelocity: Dp = 0.dp) {
        onAnchorChanged(expandedAnchor)
        coroutineScope.launch {
            animatable.animateTo(animatable.upperBound!!, animationSpec, initialVelocity = initialVelocity)
        }
    }

    fun collapseSoft(initialVelocity: Dp = 0.dp) {
        collapse(spring(stiffness = Spring.StiffnessMediumLow), initialVelocity = initialVelocity)
    }

    fun expandSoft(initialVelocity: Dp = 0.dp) {
        expand(spring(stiffness = Spring.StiffnessMediumLow), initialVelocity = initialVelocity)
    }

    fun dismiss(initialVelocity: Dp = 0.dp) {
        onAnchorChanged(dismissedAnchor)
        coroutineScope.launch {
            animatable.animateTo(animatable.lowerBound!!, initialVelocity = initialVelocity)
        }
    }
    
    suspend fun dismissAndWait() {
        onAnchorChanged(dismissedAnchor)
        animatable.animateTo(animatable.lowerBound!!)
    }

    fun snapTo(value: Dp) {
        coroutineScope.launch {
            animatable.snapTo(value)
        }
    }

    fun performFling(velocity: Float, onDismiss: (() -> Unit)?) {
        val velocityDp = if (density != null) with(density) { velocity.toDp() } else 0.dp
        if (velocity > 250) {
            expand(initialVelocity = velocityDp)
        } else if (velocity < -250) {
            if (value < collapsedBound && onDismiss != null) {
                dismiss(initialVelocity = velocityDp)
                onDismiss.invoke()
            } else {
                collapse(initialVelocity = velocityDp)
            }
        } else {
            val l0 = dismissedBound
            val l1 = (collapsedBound - dismissedBound) / 2
            val l2 = (expandedBound - collapsedBound) / 2
            val l3 = expandedBound

            when (value) {
                in l0..l1 -> {
                    if (onDismiss != null) {
                        dismiss(initialVelocity = velocityDp)
                        onDismiss.invoke()
                    } else {
                        collapse(initialVelocity = velocityDp)
                    }
                }

                in l1..l2 -> collapse(initialVelocity = velocityDp)
                in l2..l3 -> expand(initialVelocity = velocityDp)
                else -> Unit
            }
        }
    }

    val preUpPostDownNestedScrollConnection
        get() = object : NestedScrollConnection {
            var isTopReached = false

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (isExpanded && available.y < 0) {
                    isTopReached = false
                }

                return if (isTopReached && available.y < 0 && source == NestedScrollSource.UserInput) {
                    dispatchRawDelta(available.y)
                    available
                } else {
                    Offset.Zero
                }
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (!isTopReached) {
                    isTopReached = consumed.y == 0f && available.y > 0
                }

                return if (isTopReached && source == NestedScrollSource.UserInput) {
                    dispatchRawDelta(available.y)
                    available
                } else {
                    Offset.Zero
                }
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                return if (isTopReached) {
                    val velocity = -available.y
                    performFling(velocity, null)

                    available
                } else {
                    Velocity.Zero
                }
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                isTopReached = false
                return Velocity.Zero
            }
        }
}

const val expandedAnchor = 2
const val collapsedAnchor = 1
const val dismissedAnchor = 0

@Composable
fun rememberBottomSheetState(
    dismissedBound: Dp,
    expandedBound: Dp,
    collapsedBound: Dp = dismissedBound,
    initialAnchor: Int = dismissedAnchor,
): BottomSheetState {
    val density = LocalDensity.current
    val profile = hyro.music.bish4l.ui.utils.LocalPerformanceProfile.current
    val collapsedCornerPx = with(density) { 16.dp.toPx() }
    val collapsedShape = remember { RoundedCornerShape(16.dp) }
    val coroutineScope = rememberCoroutineScope()

    var previousAnchor by rememberSaveable {
        mutableIntStateOf(initialAnchor)
    }
    val animatable = remember {
        // An open sheet stays open when turning the phone rebuilds the screen: starting from 0 would
        // read as dismissed for a moment, and the player would be shrunk for it.
        Animatable(if (previousAnchor == expandedAnchor) expandedBound else 0.dp, Dp.VectorConverter)
    }

    return remember(dismissedBound, expandedBound, collapsedBound, coroutineScope) {
        val initialValue = when (previousAnchor) {
            expandedAnchor -> expandedBound
            collapsedAnchor -> collapsedBound
            dismissedAnchor -> dismissedBound
            else -> error("Unknown BottomSheet anchor")
        }

        animatable.updateBounds(dismissedBound.coerceAtMost(expandedBound), expandedBound)
        coroutineScope.launch {
            animatable.animateTo(initialValue, NavigationBarAnimationSpec)
        }

        BottomSheetState(
            draggableState = DraggableState { delta ->
                coroutineScope.launch {
                    animatable.snapTo(animatable.value - with(density) { delta.toDp() })
                }
            },
            onAnchorChanged = { previousAnchor = it },
            coroutineScope = coroutineScope,
            animatable = animatable,
            collapsedBound = collapsedBound,
            density = density
        )
    }
}
