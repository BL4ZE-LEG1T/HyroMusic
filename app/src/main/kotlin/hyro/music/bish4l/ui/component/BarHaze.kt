package hyro.music.bish4l.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.dp
import hyro.music.bish4l.ui.component.backdrop.drawBackdrop
import hyro.music.bish4l.ui.component.backdrop.effects.blur
import hyro.music.bish4l.ui.utils.LocalPerformanceProfile

/**
 * How much of the haze's own color covers the blurred page: Haze's "regular" and "thin" materials
 * (https://github.com/chrisbanes/haze, Apache License 2.0).
 */
enum class BarHaze(private val onDark: Float, private val onLight: Float) {
    NAV_BAR(onDark = 0.80f, onLight = 0.73f),
    MINI_PLAYER(onDark = 0.65f, onLight = 0.60f);

    fun tint(dark: Boolean): Color = if (dark) Dark.copy(alpha = onDark) else Light.copy(alpha = onLight)

    /** Without a blur, writing behind a bar would show through sharply and compete with its own. */
    fun solid(dark: Boolean): Color =
        tint(dark).let { it.copy(alpha = (it.alpha * 4 / 3).coerceIn(TRANSLUCENT_GLASS_OPACITY, 1f)) }

    private companion object {
        val Dark = Color(0xFF0D0D0F)
        val Light = Color(0xFFF7F7F9)
    }
}

private const val HAZE_BLUR_DP = 24f

/** The page is blurred at a third of its size. A blur this wide hides that, and it is what keeps slow phones smooth. */
private const val HAZE_SCALE = 0.33f
private const val HAZE_NOISE = 0.15f

/**
 * The frosted look of the bars at the bottom when Liquid Glass is off or this phone can't draw it:
 * the page behind, blurred and tinted, with a hairline edge. Needs no shaders. Phones that can't
 * blur at all get the tint alone. [dark] is for bars that stay dark in the light theme.
 */
@Composable
fun Modifier.barHaze(
    haze: BarHaze,
    shape: Shape,
    dark: Boolean = MaterialTheme.colorScheme.surface.luminance() <= 0.5f,
): Modifier {
    val hazed = if (LocalPerformanceProfile.current.allowBarHaze) {
        val blurPx = with(LocalDensity.current) { HAZE_BLUR_DP.dp.toPx() } * HAZE_SCALE
        val noiseTile = ImageBitmap.imageResource(dev.chrisbanes.haze.R.drawable.haze_noise)
        val noise = remember(noiseTile) {
            ShaderBrush(
                ImageShader(noiseTile, TileMode.Repeated, TileMode.Repeated).apply {
                    // As coarse as if it had been blurred and enlarged with the page.
                    setLocalMatrix(android.graphics.Matrix().apply { setScale(1 / HAZE_SCALE, 1 / HAZE_SCALE) })
                },
            )
        }
        val tint = haze.tint(dark)
        drawBackdrop(
            backdrop = LocalAppBackdrop.current,
            shape = { shape },
            effects = { blur(blurPx) },
            highlight = null,
            shadow = null,
            onDrawSurface = {
                drawRect(noise, alpha = HAZE_NOISE)
                drawRect(tint)
            },
            backdropScale = HAZE_SCALE,
        )
    } else {
        background(haze.solid(dark), shape)
    }
    return hazed.border(0.5.dp, Color.White.copy(alpha = 0.10f), shape)
}
