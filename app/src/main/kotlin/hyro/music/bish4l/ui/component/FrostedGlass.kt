package hyro.music.bish4l.ui.component

import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild
import hyro.music.bish4l.ui.utils.LocalPerformanceProfile

/**
 * The frosted glass of menus, sheets and pop-ups.
 *
 * There is no grey tint over the blur: that is what made it look flat. The blurred page
 * is made more colourful and then darkened by multiplying, which keeps its colours.
 */
internal object FrostedGlass {
    private const val BLUR_DP = 40f

    /** Above 1 the colours of the page behind get stronger. */
    const val SATURATION = 1.7f

    /** How much of the page's brightness stays. With [LIFT], white text stays readable (4.5:1). */
    const val BRIGHTNESS = 0.40f

    /** Keeps the glass visible on a black page. */
    const val LIFT = 0.055f

    val ScrimColor = Color.Black.copy(alpha = 0.35f)
    val BorderColor = Color.White.copy(alpha = 0.14f)

    /** For devices without live blur, and while there is nothing to blur yet. */
    val FallbackColor = Color(0xFF161618).copy(alpha = 0.94f)

    /** Secondary text on the glass. */
    val SecondaryTextColor = Color.White.copy(alpha = 0.72f)

    private val Sheen = Brush.verticalGradient(
        0f to Color.White.copy(alpha = 0.03f),
        0.35f to Color.Transparent,
    )

    /** Frosted surfaces on screen right now; the page behind is only captured while there are any. */
    var visibleSurfaces by mutableIntStateOf(0)
        private set

    /** 4x5 colour matrix (offsets in 0..255): saturation around the luminance, brightness, lift. */
    fun colorMatrix(saturation: Float = SATURATION, brightness: Float = BRIGHTNESS): FloatArray {
        val r = 0.213f * (1f - saturation) * brightness
        val g = 0.715f * (1f - saturation) * brightness
        val b = 0.072f * (1f - saturation) * brightness
        val own = saturation * brightness
        val lift = LIFT * 255f
        return floatArrayOf(
            r + own, g, b, 0f, lift,
            r, g + own, b, 0f, lift,
            r, g, b + own, 0f, lift,
            0f, 0f, 0f, 1f, 0f,
        )
    }

    /**
     * Fills the parent [Box] with the glass; put it first, so the content is drawn on top
     * and keeps its own colours. The parent does the clipping. [liveBlur] false gives the
     * plain dark surface.
     */
    @Composable
    fun BoxScope.Background(hazeState: HazeState, liveBlur: Boolean = true) {
        val profile = LocalPerformanceProfile.current
        if (!liveBlur || Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !profile.allowBackdropGlass) {
            Box(Modifier.matchParentSize().background(FallbackColor))
            return
        }
        DisposableEffect(Unit) {
            visibleSurfaces++
            onDispose { visibleSurfaces-- }
        }
        val colors = remember {
            RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(colorMatrix())).asComposeRenderEffect()
        }
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer {
                    renderEffect = colors
                    clip = true
                }
                .hazeChild(
                    state = hazeState,
                    style = HazeStyle(
                        // Opaque: anything less lets the sharp page show through the blur.
                        backgroundColor = MaterialTheme.colorScheme.surface.copy(alpha = 1f),
                        tints = emptyList(),
                        blurRadius = (BLUR_DP * profile.blurRadiusScale).dp,
                        noiseFactor = 0f,
                        fallbackTint = HazeTint(FallbackColor),
                    ),
                )
        )
        Box(Modifier.matchParentSize().background(Sheen))
    }
}
