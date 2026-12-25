package hyro.music.bish4l.ui.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hyro.music.bish4l.ui.utils.LocalPerformanceProfile

private val ButtonInk = Color(0xFF0B0A0B)
private val ButtonOff = Color(0xFF242426)
private val ButtonOffText = Color(0xFFA6A6AC)

/** How far in from the rim, in dp, each dark layer starts. Together they fade the color out softly without a blur. */
private val RimSteps = floatArrayOf(2.5f, 3.75f, 5f, 6.5f, 8f)

/**
 * A black pill with [colors] running around its rim. The light stands still with reduced motion or
 * in battery saver. Everything that moves is drawn, so nothing recomposes while it runs.
 */
@Composable
fun ShinyButton(
    text: String,
    onClick: () -> Unit,
    colors: List<Color>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val haptics = LocalHapticFeedback.current
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed && enabled) 0.98f else 1f, tween(120), label = "press")
    val on by animateFloatAsState(if (enabled) 1f else 0f, tween(250), label = "enabled")

    val moving = enabled && LocalPerformanceProfile.current.allowLiveShaders
    val still = remember { mutableFloatStateOf(0f) }
    val angle: State<Float> = if (moving) {
        rememberInfiniteTransition(label = "rim").animateFloat(
            0f, 360f, infiniteRepeatable(tween(6_000, easing = LinearEasing), RepeatMode.Restart), label = "rimAngle",
        )
    } else still

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .heightIn(min = 54.dp)
            .clip(CircleShape)
            .clickable(interactions, indication = null, enabled = enabled, role = Role.Button) {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onClick()
            }
            .drawWithCache {
                val rim = Brush.sweepGradient(colors + colors.first(), center = Offset(size.width / 2, size.height / 2))
                onDrawBehind {
                    drawRect(ButtonOff)
                    if (on > 0f) {
                        rotate(angle.value) { drawCircle(rim, radius = size.width, alpha = on) }
                        RimSteps.forEachIndexed { i, step ->
                            val inset = step.dp.toPx()
                            drawRoundRect(
                                ButtonInk,
                                topLeft = Offset(inset, inset),
                                size = Size(size.width - inset * 2, size.height - inset * 2),
                                cornerRadius = CornerRadius(size.height / 2 - inset),
                                alpha = on * if (i == RimSteps.lastIndex) 1f else 0.45f,
                            )
                        }
                    }
                }
            }
            .padding(horizontal = 24.dp, vertical = 14.dp),
    ) {
        Text(text, color = lerp(ButtonOffText, Color.White, on), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}
