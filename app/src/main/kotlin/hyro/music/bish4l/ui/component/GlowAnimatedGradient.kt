/**
 * vivimusic Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package hyro.music.bish4l.ui.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import hyro.music.bish4l.ui.utils.LocalPerformanceProfile
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

/**
 * Animated multi-color radial gradient: six rotating glows behind the full player.
 *
 * @param colors The palette colors driving the gradient layers.
 * @param modifier Composable layout modifier.
 * @param baseColor The background canvas fill behind the glow.
 * @param isAnimated When false (e.g. battery saver, reduced motion, or offscreen),
 *                   renders a static gradient without running any animation loop.
 * @param alpha Overall opacity for crossfades and scroll transitions.
 */
@Composable
fun GlowAnimatedGradient(
    colors: List<Color>,
    modifier: Modifier = Modifier,
    baseColor: Color = Color(0xFF050505),
    isAnimated: Boolean = true,
    alpha: Float = 1f,
) {
    if (colors.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .drawWithCache {
                    onDrawBehind { drawRect(color = baseColor) }
                }
        )
        return
    }

    PlayerGlowGradient(
        colors = colors,
        modifier = modifier,
        baseColor = baseColor,
        isAnimated = isAnimated,
        alpha = alpha,
    )
}

@Composable
private fun PlayerGlowGradient(
    colors: List<Color>,
    modifier: Modifier,
    baseColor: Color,
    isAnimated: Boolean,
    alpha: Float,
) {
    val profile = LocalPerformanceProfile.current
    val layerCount = profile.glowLayerCount
    val staticProgress = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val progressState: State<Float> = if (isAnimated) {
        val infiniteTransition = rememberInfiniteTransition(label = "PlayerGlowAnimation")
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(20000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "playerGlowProgress"
        )
    } else {
        staticProgress
    }
    val alphaState = rememberUpdatedState(alpha)

    fun rotatedColorAt(index: Int, progress: Float): Color {
        val size = colors.size
        val idx = index.toFloat() + progress * size
        val a = (floor(idx).toInt() % size + size) % size
        val b = (a + 1) % size
        val frac = idx - floor(idx)
        return lerp(
            colors.getOrElse(a) { Color.DarkGray },
            colors.getOrElse(b) { Color.DarkGray },
            frac
        )
    }

    fun oscillate(
        progress: Float,
        min: Float,
        max: Float,
        phase: Float,
        speed: Float = 1f
    ): Float {
        val v = sin(2f * PI.toFloat() * (progress * speed + phase))
        return min + (max - min) * ((v + 1f) * 0.5f)
    }

    Box(
        modifier = modifier
            .graphicsLayer { this.alpha = alphaState.value.coerceIn(0f, 1f) }
            .drawWithCache {
                val width = size.width
                val height = size.height

                onDrawBehind {
                    val progress = progressState.value
                    drawRect(color = baseColor)

                    val c1 = rotatedColorAt(0, progress)
                    val o1x = oscillate(progress, 0.0f, 1.0f, 0.00f)
                    val o1y = oscillate(progress, 0.0f, 0.5f, 0.07f)
                    val r1 = oscillate(progress, 0.8f, 1.6f, 0.12f)
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(c1.copy(alpha = 0.85f), c1.copy(alpha = 0.50f), Color.Transparent),
                            center = Offset(width * o1x, height * o1y),
                            radius = width * r1
                        )
                    )

                    if (layerCount >= 2) {
                        val c2 = rotatedColorAt(1, progress)
                        val o2x = oscillate(progress, 1.0f, 0.0f, 0.20f)
                        val o2y = oscillate(progress, 0.5f, 1.0f, 0.25f)
                        val r2 = oscillate(progress, 0.7f, 1.5f, 0.18f)
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(c2.copy(alpha = 0.80f), c2.copy(alpha = 0.45f), Color.Transparent),
                                center = Offset(width * o2x, height * o2y),
                                radius = width * r2
                            )
                        )
                    }

                    if (layerCount >= 3) {
                        val c3 = rotatedColorAt(2, progress)
                        val o3x = oscillate(progress, 0.2f, 0.8f, 0.33f)
                        val o3y = oscillate(progress, 0.8f, 0.2f, 0.36f)
                        val r3 = oscillate(progress, 0.6f, 1.4f, 0.29f)
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(c3.copy(alpha = 0.75f), c3.copy(alpha = 0.40f), Color.Transparent),
                                center = Offset(width * o3x, height * o3y),
                                radius = width * r3
                            )
                        )
                    }

                    if (layerCount >= 4) {
                        val c4 = rotatedColorAt(3, progress)
                        val o4x = oscillate(progress, 0.3f, 0.7f, 0.44f)
                        val o4y = oscillate(progress, 0.2f, 0.8f, 0.41f)
                        val r4 = oscillate(progress, 0.9f, 1.7f, 0.47f)
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(c4.copy(alpha = 0.70f), c4.copy(alpha = 0.35f), Color.Transparent),
                                center = Offset(width * o4x, height * o4y),
                                radius = width * r4
                            )
                        )
                    }

                    if (layerCount >= 5) {
                        val c5 = rotatedColorAt(4, progress)
                        val o5x = oscillate(progress, 0.4f, 0.6f, 0.55f)
                        val o5y = oscillate(progress, 0.0f, 1.0f, 0.51f)
                        val r5 = oscillate(progress, 0.7f, 1.5f, 0.58f)
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(c5.copy(alpha = 0.65f), c5.copy(alpha = 0.30f), Color.Transparent),
                                center = Offset(width * o5x, height * o5y),
                                radius = width * r5
                            )
                        )
                    }

                    if (layerCount >= 6) {
                        val c6 = rotatedColorAt(5, progress)
                        val o6x = oscillate(progress, 0.0f, 1.0f, 0.66f)
                        val o6y = oscillate(progress, 0.5f, 0.7f, 0.62f)
                        val r6 = oscillate(progress, 0.8f, 1.8f, 0.69f)
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(c6.copy(alpha = 0.60f), c6.copy(alpha = 0.25f), Color.Transparent),
                                center = Offset(width * o6x, height * o6y),
                                radius = width * r6
                            )
                        )
                    }
                }
            }
    )
}
