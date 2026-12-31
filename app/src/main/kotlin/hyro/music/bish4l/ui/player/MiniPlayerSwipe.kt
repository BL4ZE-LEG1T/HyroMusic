package hyro.music.bish4l.ui.player

import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

enum class SwipeTo { NEXT, PREVIOUS }

/** A shorter movement is a slip of the finger, however fast. */
private const val SHORTEST_SWIPE = 50f

/**
 * What letting go of the row at [offset] px does. Both [offset] and [velocity] (px per ms) grow to
 * the right. A far swipe counts at any speed, a short one only when it is fast; [sensitivity] is
 * the one from the settings, where more means easier.
 */
fun swipeResult(offset: Float, velocity: Float, sensitivity: Float, isRtl: Boolean): SwipeTo? {
    val farEnough = 600 / (1f + exp(-(-11.44748f * sensitivity + 9.04945f)))
    val fastEnough = sensitivity * -8.25f + 8.5f
    val isFlung = abs(offset) > SHORTEST_SWIPE && velocity * sign(offset) > fastEnough
    if (offset == 0f || !isFlung && abs(offset) <= farEnough) return null
    return if ((offset < 0) != isRtl) SwipeTo.NEXT else SwipeTo.PREVIOUS
}

/** Where the row may be dragged: never towards a song that isn't there. */
fun swipeRange(width: Float, hasNext: Boolean, hasPrevious: Boolean, isRtl: Boolean): ClosedFloatingPointRange<Float> {
    val left = if (isRtl) hasPrevious else hasNext
    val right = if (isRtl) hasNext else hasPrevious
    return (if (left) -width else 0f)..(if (right) width else 0f)
}

/** The way of the row from where the finger let go back to its place, a little past it and back. */
class Bounce(from: Float, speed: Float) {
    private val way = TargetBasedAnimation(
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 380f, visibilityThreshold = 0.5f),
        typeConverter = Float.VectorConverter,
        initialValue = from,
        targetValue = 0f,
        initialVelocity = speed.coerceIn(-FASTEST, FASTEST),
    )
    private var playedNs = 0L

    val isOver get() = way.isFinishedFromNanos(playedNs)

    /**
     * The player's work for a new song holds up the screen now and then. The row then waits as long
     * and goes on from where it was: catching up is what is seen as a jump.
     */
    fun after(passedNs: Long): Float {
        playedNs += passedNs.coerceIn(0L, LONGEST_STEP_NS)
        return if (isOver) 0f else way.getValueFromNanos(playedNs)
    }

    private companion object {
        /** In px per second. A harder flick wouldn't bounce but leave. */
        const val FASTEST = 4_000f
        const val LONGEST_STEP_NS = 17_000_000L
    }
}

/** Moves the mini player's row with the finger. Let go, it bounces back to its place, with the next song if the swipe was meant so. */
@Stable
class MiniPlayerSwipe(private val scope: CoroutineScope) {
    /** Read only while drawing, so that a swipe rebuilds nothing. */
    var offset by mutableFloatStateOf(0f)
        private set

    private var movement: Job? = null

    suspend fun PointerInputScope.detect(
        isRtl: Boolean,
        sensitivity: () -> Float,
        hasNext: () -> Boolean,
        hasPrevious: () -> Boolean,
        onStart: () -> Unit,
        change: (SwipeTo) -> Unit,
    ) {
        val velocity = VelocityTracker()
        var range = 0f..0f
        detectHorizontalDragGestures(
            onDragStart = {
                movement?.cancel()
                velocity.resetTracking()
                range = swipeRange(size.width.toFloat(), hasNext(), hasPrevious(), isRtl)
                onStart()
            },
            onDragCancel = { movement = scope.launch { bounce(0f) } },
            onHorizontalDrag = { pointer, amount ->
                velocity.addPointerInputChange(pointer)
                offset = (offset + amount).coerceIn(range)
            },
            onDragEnd = {
                val speed = velocity.calculateVelocity().x
                val to = swipeResult(offset, speed / 1000, sensitivity(), isRtl)
                if (to != null) change(to)
                movement = scope.launch { bounce(speed) }
            },
        )
    }

    private suspend fun bounce(speed: Float) {
        val way = Bounce(offset, speed)
        var last = withFrameNanos { it }
        while (!way.isOver) withFrameNanos { now ->
            offset = way.after(now - last)
            last = now
        }
    }
}
