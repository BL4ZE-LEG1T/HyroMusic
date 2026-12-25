/**
 * vivimusic Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package hyro.music.bish4l.ui.component

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import hyro.music.bish4l.ui.component.backdrop.Backdrop
import hyro.music.bish4l.ui.component.backdrop.drawBackdrop
import hyro.music.bish4l.ui.component.backdrop.effects.blur
import hyro.music.bish4l.ui.component.backdrop.effects.colorControls
import hyro.music.bish4l.ui.component.backdrop.effects.lens
import hyro.music.bish4l.ui.component.backdrop.highlight.Highlight
import hyro.music.bish4l.ui.component.backdrop.shadow.Shadow
import hyro.music.bish4l.ui.utils.GlassTier
import hyro.music.bish4l.ui.utils.LocalPerformanceProfile

import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeChild
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint

val LocalHazeState = staticCompositionLocalOf<HazeState> { error("No HazeState provided") }

val AppGlassStyle: HazeStyle
    @Composable
    get() {
        val surfaceTintColor = if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
            Color(0xFFFAFAFA)
        } else {
            Color(0xFF121212)
        }
        return HazeStyle(
            backgroundColor = surfaceTintColor,
            tint = HazeTint(surfaceTintColor.copy(alpha = 0.4f)),
            blurRadius = 18.dp,
            noiseFactor = 0f
        )
    }

@Composable
fun Modifier.frostBlur(
    shape: CornerBasedShape = RoundedCornerShape(0.dp),
    blurRadiusDp: Float = 45f,
    surfaceOpacity: Float = 0.15f,
    tintColor: Color = Color.Unspecified,
): Modifier {
    if (!isGlassSupported()) return this
    val profile = LocalPerformanceProfile.current
    if (!profile.allowBackdropGlass) return this
    val effectiveBlurDp = (blurRadiusDp * profile.blurRadiusScale).coerceIn(0f, 28f)
    val hazeState = LocalHazeState.current
    val surfaceTintColor = if (tintColor.isSpecified) {
        tintColor
    } else if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
        Color(0xFFFAFAFA)
    } else {
        Color(0xFF121212)
    }
    
    return this.hazeChild(
        state = hazeState,
        shape = shape,
        style = HazeStyle(backgroundColor = surfaceTintColor.copy(alpha = surfaceOpacity), blurRadius = effectiveBlurDp.dp, tint = HazeTint(surfaceTintColor.copy(alpha = surfaceOpacity)), noiseFactor = 0f)
    )
}

/**
 * User-configurable parameters of the liquid glass effect, sourced from DataStore
 * preferences in [hyro.music.bish4l.MainActivity] and distributed through
 * [LocalGlassEffectConfig].
 */
@Stable
data class GlassEffectConfig(
    val globalEnabled: Boolean = false,
    val glassStyle: String = "liquid_glass",
    val vibrancy: Float = 1f,
    /** Blur in dp applied to glass pills. Defaults follow Kyant's Apple-matched recipe. */
    val blurRadius: Float = 8f,
    /** 0..1, mapped to 0..[LENS_MAX_DP] dp of lens refraction height. 0.5 = Apple's 24dp. */
    val lensHeight: Float = 0.5f,
    /** 0..1, mapped to 0..[LENS_MAX_DP] dp of lens refraction amount. 0.5 = Apple's 24dp. */
    val lensAmount: Float = 0.5f,
    val chromaticAberration: Boolean = true,
    val depthEffect: Boolean = true,
    /** [Color.Unspecified] means adaptive: light glass on light theme, dark on dark. */
    val surfaceTintColor: Color = Color.Unspecified,
    val surfaceOpacity: Float = 0.4f,
    val textColor: Color = Color.Unspecified,
    val playerEnabled: Boolean = true,
    /** The navigation bar and the mini player: they sit together, so they always match. */
    val navBarEnabled: Boolean = true,
)

/**
 * Maximum lens refraction in dp when the 0..1 preference sliders are at 1. The
 * defaults (0.5) land on the 24dp height/amount used by the library author's
 * Apple-matched LiquidBottomTabs recipe.
 */
internal const val LENS_MAX_DP = 48f

/**
 * The full screen player uses a much heavier blur than the glass pills, matching
 * Apple Music where the now playing background is a deep-blurred material while
 * only the small controls are clear liquid glass.
 */
internal const val PLAYER_BLUR_MULTIPLIER = 4f

/** Lowest resolution fraction glass surfaces are rendered at (heavy blur hides it). */
internal const val MIN_GLASS_RESOLUTION_SCALE = 0.33f

/** Blur radius (dp) at or above which the minimum resolution scale is safe to use. */
internal const val FULL_QUALITY_BLUR_DP = 8f

/**
 * Resolution fraction at which a glass surface records and processes its backdrop.
 * Blur masks the upscaling, so the more blur, the lower the resolution can go: at
 * [FULL_QUALITY_BLUR_DP]+ dp of blur the surface renders at
 * [MIN_GLASS_RESOLUTION_SCALE]; with no blur it stays at full resolution so the
 * clear glass center remains crisp.
 */
fun glassResolutionScale(blurRadiusDp: Float): Float {
    val t = (blurRadiusDp / FULL_QUALITY_BLUR_DP).coerceIn(0f, 1f)
    return 1f - t * (1f - MIN_GLASS_RESOLUTION_SCALE)
}

/**
 * The backdrop blur pipeline requires [android.graphics.RenderEffect] on a
 * [android.graphics.RenderNode], which is available from Android 12 (API 31).
 */
fun isGlassSupported(sdkInt: Int = Build.VERSION.SDK_INT): Boolean = sdkInt >= Build.VERSION_CODES.S

/**
 * Maps the user-facing vibrancy preference (0..2, default 1) to a saturation multiplier.
 * A value of 1 matches the library's built-in vibrancy effect (saturation x1.5), 0 leaves
 * colors untouched and 2 doubles the saturation.
 */
fun glassSaturation(vibrancy: Float): Float = 1f + 0.5f * vibrancy.coerceIn(0f, 2f)

val LocalGlassEffectConfig = staticCompositionLocalOf { GlassEffectConfig() }

/** The backdrop content (app UI) that glass surfaces sample from. */
val LocalAppBackdrop = staticCompositionLocalOf<Backdrop> { error("No AppBackdrop provided") }

/**
 * Renders this composable as a liquid glass surface sampling [LocalAppBackdrop].
 *
 * Applies the configured vibrancy, blur and lens refraction effects, then draws the
 * surface tint (theme-adaptive unless the user picked a color). Effects whose
 * parameters make them a no-op are skipped entirely to keep the RenderEffect chain
 * as short as possible, and the backdrop is processed at [glassResolutionScale] of
 * the surface resolution. On [GlassTier.TRANSLUCENT] it draws [translucentGlass]
 * instead, and on [GlassTier.OPAQUE] it returns the receiver unchanged (callers
 * keep their opaque branch for that tier).
 *
 * [applyEdgeEffects] controls the edge treatment that makes small pills read as
 * physical glass: lens refraction, the specular highlight rim and the drop shadow.
 * It should be false for large surfaces such as the full screen player, where the
 * rim renders as a stray band of light.
 *
 * [blurRadiusDp] overrides the configured blur; the full screen player passes a
 * heavier value ([PLAYER_BLUR_MULTIPLIER]x) than the clear glass pills.
 *
 * [shape] is restricted to [CornerBasedShape] because the backdrop lens effect throws
 * [UnsupportedOperationException] for any other shape type.
 */
@Composable
fun Modifier.liquidGlass(
    config: GlassEffectConfig,
    shape: CornerBasedShape = RoundedCornerShape(0.dp),
    applyEdgeEffects: Boolean = true,
    drawHighlightAndShadow: Boolean = applyEdgeEffects,
    blurRadiusDp: Float = config.blurRadius,
): Modifier {
    val profile = LocalPerformanceProfile.current
    when (profile.glassTier) {
        GlassTier.OPAQUE -> return this
        GlassTier.TRANSLUCENT -> return translucentGlass(
            shape = shape,
            tintColor = config.surfaceTintColor,
            drawRim = drawHighlightAndShadow,
        )
        GlassTier.FULL -> Unit
    }
    if (!isGlassSupported()) return this
    val backdrop = LocalAppBackdrop.current
    val density = LocalDensity.current
    val effectiveBlurDp = (blurRadiusDp * profile.blurRadiusScale).let {
        if (applyEdgeEffects) it.coerceAtMost(24f) else it.coerceAtMost(32f)
    }
    val resolutionScale = glassResolutionScale(effectiveBlurDp)
    // Pixel-sized effect parameters operate on the downscaled backdrop layer, so
    // they are pre-multiplied by the resolution scale to keep the same visual size.
    val blurPx = with(density) { effectiveBlurDp.dp.toPx() } * resolutionScale
    val saturation = glassSaturation(config.vibrancy)
    val lensHeightPx = with(density) { (config.lensHeight * LENS_MAX_DP).dp.toPx() } * resolutionScale
    val lensAmountPx = with(density) { (config.lensAmount * LENS_MAX_DP).dp.toPx() } * resolutionScale
    // Apple's glass is a light material on light content and dark on dark; honor an
    // explicit user color, otherwise follow the theme.
    val surfaceTintColor = if (config.surfaceTintColor.isSpecified) {
        config.surfaceTintColor
    } else if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
        Color(0xFFFAFAFA)
    } else {
        Color(0xFF121212)
    }

    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            if (saturation != 1f) {
                colorControls(saturation = saturation)
            }
            if (blurPx > 0f) {
                blur(blurPx)
            }
            if (applyEdgeEffects &&
                profile.allowGlassLens &&
                (lensHeightPx > 0f || lensAmountPx > 0f)
            ) {
                lens(
                    refractionHeight = lensHeightPx,
                    refractionAmount = lensAmountPx,
                    depthEffect = config.depthEffect,
                    chromaticAberration = config.chromaticAberration && profile.allowChromaticAberration,
                )
            }
        },
        highlight = if (drawHighlightAndShadow && profile.allowGlassHighlight) ({ Highlight.Default }) else null,
        shadow = if (drawHighlightAndShadow) ({ Shadow.Default }) else null,
        onDrawSurface = {
            if (config.surfaceOpacity > 0f) {
                drawRect(
                    color = surfaceTintColor.copy(alpha = config.surfaceOpacity),
                    size = size,
                )
            }
        },
        backdropScale = resolutionScale,
    )
}

/**
 * Shared frosted glass effect for navigation bar elements (pills, standalone buttons).
 * Reuses the floating navigation bar's frosted glass implementation:
 * samples the app backdrop with matching blur radius, neutral dark/light tint,
 * lens refraction, inner highlight, and a thin 1dp light outline.
 *
 * Uses the translucent material on [GlassTier.TRANSLUCENT] and falls back to an
 * opaque neutral tint when glass is turned off or the tier is [GlassTier.OPAQUE].
 */
@Composable
fun Modifier.navBarGlass(
    shape: CornerBasedShape = RoundedCornerShape(percent = 50),
    pureBlack: Boolean = false,
    useGlass: Boolean = true,
): Modifier {
    val glassConfig = LocalGlassEffectConfig.current
    val profile = LocalPerformanceProfile.current
    val isGlass = useGlass && profile.glassTier != GlassTier.OPAQUE

    val outlineColor = if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
        Color.Black.copy(alpha = 0.08f)
    } else {
        Color.White.copy(alpha = 0.12f)
    }

    return if (isGlass) {
        val glassModifier = if (glassConfig.glassStyle == "frost_blur" && profile.glassTier == GlassTier.FULL) {
            this.frostBlur(shape = shape, blurRadiusDp = glassConfig.blurRadius, surfaceOpacity = glassConfig.surfaceOpacity)
        } else {
            this.liquidGlass(
                config = glassConfig,
                shape = shape,
                applyEdgeEffects = true,
                drawHighlightAndShadow = true,
            )
        }
        glassModifier.border(1.dp, outlineColor, shape)
    } else {
        val fallbackColor = if (pureBlack) {
            Color.Black
        } else {
            val surfaceTintColor = if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
                Color(0xFFFAFAFA)
            } else {
                Color(0xFF121212)
            }
            surfaceTintColor.copy(alpha = 0.95f)
        }
        this
            .background(fallbackColor, shape)
            .border(1.dp, outlineColor, shape)
    }
}

/**
 * Fill opacity of [translucentGlass]. Without blur, content behind the surface shows
 * through unsoftened: at 0.85 white text behind a dark pill competed with the pill's own
 * labels, and at 0.92 large headings still ghosted through, so the fill is denser while
 * staying translucent.
 */
internal const val TRANSLUCENT_GLASS_OPACITY = 0.94f

/**
 * Translucent glass material for [GlassTier.TRANSLUCENT]: a dense theme-adaptive tint,
 * a soft top sheen and a light rim, so surfaces keep the Liquid Glass look on devices
 * that do not render live blur. Uses only ordinary draw calls (no RenderEffect or
 * RuntimeShader), so it is safe on every supported API level.
 *
 * [tintColor] [Color.Unspecified] follows the theme, like [liquidGlass]. [drawRim] adds the
 * 1dp highlight stroke that stands in for the specular rim.
 */
@Composable
fun Modifier.translucentGlass(
    shape: Shape,
    tintColor: Color = Color.Unspecified,
    drawRim: Boolean = true,
): Modifier {
    val isLightTheme = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val fill = when {
        tintColor.isSpecified -> tintColor
        isLightTheme -> Color(0xFFFAFAFA)
        else -> Color(0xFF121212)
    }.copy(alpha = TRANSLUCENT_GLASS_OPACITY)
    // Sheen and rim follow the fill, not the theme: some surfaces (the non-floating pill)
    // force a dark tint even in light themes.
    val isLightFill = fill.copy(alpha = 1f).luminance() > 0.5f
    val sheenTop = Color.White.copy(alpha = if (isLightFill) 0.45f else 0.10f)
    // A white rim vanishes against light fills, so they use a faint dark hairline instead
    // to keep the edge defined (the surface draws no shadow).
    val rimTop = if (isLightFill) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.22f)
    val rimBottom = if (isLightFill) Color.Black.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.05f)
    return drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val sheen = Brush.verticalGradient(
            0f to sheenTop,
            0.55f to Color.Transparent,
        )
        val rimWidth = 1.dp.toPx()
        val rim = Brush.verticalGradient(listOf(rimTop, rimBottom))
        onDrawBehind {
            drawOutline(outline, fill)
            drawOutline(outline, sheen)
            if (drawRim) {
                drawOutline(outline, rim, style = Stroke(width = rimWidth))
            }
        }
    }
}
