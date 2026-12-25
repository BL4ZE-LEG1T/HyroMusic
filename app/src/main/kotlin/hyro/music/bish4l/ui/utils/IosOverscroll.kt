package hyro.music.bish4l.ui.utils

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference
import kotlin.math.abs
import kotlin.math.sign

private const val rubberBandConstant = 0.55f
private const val fallbackContainerPx = 2_000f
private const val maxBounceVelocity = 10_000f
private const val highVelocityThreshold = 5_000f
private const val normalBounceStiffness = 247f
private const val fastBounceStiffness = 130f

/**
 * Converts raw pull distance to UIKit's self-limiting rubber-band curve.
 */
private fun rubberBand(rawDistance: Float, containerPx: Float): Float {
    val dimension = containerPx.takeIf { it > 0f } ?: fallbackContainerPx
    val distance = abs(rawDistance)
    val banded = (1f - 1f / (distance * rubberBandConstant / dimension + 1f)) *
        dimension / rubberBandConstant
    return banded * sign(rawDistance)
}

/**
 * An iOS-style overscroll effect for Compose scroll containers.
 *
 * Replaces Android's stretch/glow with a rubber band during a
 * drag, then critically damps the content back to its resting position on release.
 */
@OptIn(ExperimentalFoundationApi::class)
class IosOverscrollEffect(
    private val isTransitionRunning: () -> Boolean = { false },
) : OverscrollEffect {
    private val rawPullX = mutableFloatStateOf(0f)
    private val rawPullY = mutableFloatStateOf(0f)
    private var containerWidthPx = 0f
    private var containerHeightPx = 0f

    private var settleJobs: List<Job> = emptyList()
    private var isUserDragging = false

    override val isInProgress: Boolean
        get() = abs(rawPullX.floatValue) > 0.01f || abs(rawPullY.floatValue) > 0.01f

    fun reset() {
        stopSettling()
        rawPullX.floatValue = 0f
        rawPullY.floatValue = 0f
        isUserDragging = false
    }

    override fun applyToScroll(
        delta: Offset,
        source: NestedScrollSource,
        performScroll: (Offset) -> Offset,
    ): Offset {
        if (isTransitionRunning()) {
            isUserDragging = false
            reset()
            return performScroll(delta)
        }

        if (source != NestedScrollSource.UserInput) {
            // Non-user scroll (e.g. during fling or side effects).
            // Do NOT reset overscroll; allow delta in opposite direction to pay down overscroll.
            if (isInProgress) {
                val paidX = payDown(rawPullX, delta.x)
                val paidY = payDown(rawPullY, delta.y)
                val remaining = Offset(delta.x - paidX, delta.y - paidY)
                val consumed = performScroll(remaining)
                return Offset(consumed.x + paidX, consumed.y + paidY)
            }
            return performScroll(delta)
        }

        isUserDragging = true
        stopSettling()

        val paidX = payDown(rawPullX, delta.x)
        val paidY = payDown(rawPullY, delta.y)
        val remaining = Offset(delta.x - paidX, delta.y - paidY)
        val consumed = performScroll(remaining)
        val leftover = remaining - consumed

        var stretchedX = 0f
        var stretchedY = 0f
        if (leftover.x != 0f) {
            rawPullX.floatValue += leftover.x
            stretchedX = leftover.x
        }
        if (leftover.y != 0f) {
            rawPullY.floatValue += leftover.y
            stretchedY = if (leftover.y > 0f) 0f else leftover.y
        }
        return Offset(consumed.x + paidX + stretchedX, consumed.y + paidY + stretchedY)
    }

    override suspend fun applyToFling(
        velocity: Velocity,
        performFling: suspend (Velocity) -> Velocity,
    ) {
        val wasDragging = isUserDragging
        isUserDragging = false

        val consumed = performFling(velocity)
        val leftover = velocity - consumed

        if (isTransitionRunning()) {
            reset()
            return
        }

        if (!isInProgress && leftover == Velocity.Zero) {
            return
        }

        stopSettling()
        coroutineScope {
            val jobs = listOf(
                launch { settle(rawPullX, leftover.x) },
                launch { settle(rawPullY, leftover.y) },
            )
            settleJobs = jobs
            jobs.forEach { it.join() }
            if (settleJobs === jobs) settleJobs = emptyList()
        }
    }

    private fun stopSettling() {
        if (settleJobs.isEmpty()) return
        settleJobs.forEach { it.cancel() }
        settleJobs = emptyList()
    }

    private fun payDown(pull: MutableFloatState, delta: Float): Float {
        val current = pull.floatValue
        if (current == 0f || delta == 0f || sign(current) == sign(delta)) return 0f
        val target = current + delta
        val next = if (sign(target) != sign(current)) 0f else target
        pull.floatValue = next
        return next - current
    }

    private suspend fun settle(pull: MutableFloatState, leftoverVelocity: Float) {
        if (abs(pull.floatValue) < 0.5f && abs(leftoverVelocity) < 1f) {
            pull.floatValue = 0f
            return
        }
        val velocity = leftoverVelocity.coerceIn(-maxBounceVelocity, maxBounceVelocity)
        val job = currentCoroutineContext()[Job]
        try {
            animate(
                initialValue = pull.floatValue,
                targetValue = 0f,
                initialVelocity = velocity,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = if (abs(velocity) > highVelocityThreshold) {
                        fastBounceStiffness
                    } else {
                        normalBounceStiffness
                    },
                ),
            ) { value, _ ->
                if (job?.isActive != false) pull.floatValue = value
            }
        } finally {
            if (job?.isActive != false && !isUserDragging) {
                pull.floatValue = 0f
            }
        }
    }

    override val node: DelegatableNode = IosOverscrollNode(
        offsetX = { rubberBand(rawPullX.floatValue, containerWidthPx) },
        offsetY = { rubberBand(rawPullY.floatValue, containerHeightPx) },
        onMeasured = { width, height ->
            containerWidthPx = width
            containerHeightPx = height
        },
    )
}

private class IosOverscrollNode(
    private val offsetX: () -> Float,
    private val offsetY: () -> Float,
    private val onMeasured: (Float, Float) -> Unit,
) : Modifier.Node(), LayoutModifierNode {
    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        onMeasured(
            (if (constraints.hasBoundedWidth) constraints.maxWidth else placeable.width).toFloat(),
            (if (constraints.hasBoundedHeight) constraints.maxHeight else placeable.height).toFloat(),
        )
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                translationX = offsetX()
                translationY = offsetY()
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
class IosOverscrollFactory(
    private val density: Density,
    private val scope: CoroutineScope,
    private val isTransitionRunning: () -> Boolean = { false },
) : OverscrollFactory {
    private val effects = mutableListOf<WeakReference<IosOverscrollEffect>>()

    override fun createOverscrollEffect(): OverscrollEffect {
        effects.removeAll { it.get() == null }
        val newEffect = IosOverscrollEffect(isTransitionRunning)
        effects.add(WeakReference(newEffect))
        return newEffect
    }

    fun reset() {
        val iterator = effects.iterator()
        while (iterator.hasNext()) {
            val item = iterator.next().get()
            if (item == null) {
                iterator.remove()
            } else {
                item.reset()
            }
        }
    }

    override fun equals(other: Any?): Boolean =
        other is IosOverscrollFactory && other.density == density && other.scope === scope

    override fun hashCode(): Int = 31 * density.hashCode() + scope.hashCode()
}

/** Provides iOS-style rubber-band overscroll to every descendant scroll container. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rememberIosOverscrollFactory(
    isTransitionRunning: () -> Boolean = { false },
): IosOverscrollFactory {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val currentIsTransitionRunning by rememberUpdatedState(isTransitionRunning)
    return remember(density, scope) {
        IosOverscrollFactory(density, scope) { currentIsTransitionRunning() }
    }
}
