package hyro.music.desktop.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import com.sun.jna.Function
import com.sun.jna.ptr.IntByReference

/**
 * Motion's timings as Compose specs. Everything stays between 150 and 350 ms.
 * With reduced motion everything jumps to its end state, except the player's short fades.
 */
@Immutable
class HyroMotion(val reduced: Boolean) {
    /** Hover, menus and anything leaving the screen. */
    fun <T> fast(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(150, easing = LinearOutSlowInEasing)

    /** Pages, panels and folding sections: Motion's spring with visualDuration 0.28 and no bounce. */
    fun <T> base(): FiniteAnimationSpec<T> = if (reduced) snap() else spring(dampingRatio = 1f, stiffness = 350f)

    /** The cover growing into Now Playing: visualDuration 0.34, no bounce. */
    fun <T> expand(): FiniteAnimationSpec<T> = if (reduced) snap() else spring(dampingRatio = 1f, stiffness = 237f)

    /** The player changing size: Motion's spring with visualDuration 0.25 and bounce 0.15. */
    fun <T> pill(): FiniteAnimationSpec<T> = if (reduced) snap() else spring(dampingRatio = 0.85f, stiffness = 439f)

    /** The player's controls swapping. Stays on with reduced motion, because nothing moves. */
    fun <T> swap(): FiniteAnimationSpec<T> = tween(if (reduced) 110 else 200, easing = LinearOutSlowInEasing)

    /** Press feedback: Motion's spring with visualDuration 0.16 and bounce 0.25. */
    fun <T> press(): FiniteAnimationSpec<T> = if (reduced) snap() else spring(dampingRatio = 0.75f, stiffness = 1070f)

    companion object {
        /** Windows' "Animation effects" switch; true when it is off. */
        fun systemPrefersReduced(): Boolean = runCatching {
            val enabled = IntByReference(1)
            val getClientAreaAnimation = 0x1042
            Function.getFunction("user32", "SystemParametersInfoW")
                .invokeInt(arrayOf<Any>(getClientAreaAnimation, 0, enabled, 0))
            enabled.value == 0
        }.getOrDefault(false)
    }
}

val LocalHyroMotion = staticCompositionLocalOf { HyroMotion(reduced = false) }
