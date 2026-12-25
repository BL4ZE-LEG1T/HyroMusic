package hyro.music.bish4l.ui.component

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import hyro.music.bish4l.ui.utils.LocalPerformanceProfile

// ---- Tuning knobs ---------------------------------------------------------
private const val BLUR_RADIUS_DP = 48        // lower = sharper shapes, higher = smoother
private const val SATURATION = 1.9f          // 1f = original colours, higher = more vivid
private const val MAX_SCROLL_PX = 1200f      // scroll distance where the scrim is fully dark
// ---------------------------------------------------------------------------

@Composable
fun AnimatedPlaylistGradient(
    thumbnailUrl: String?,
    modifier: Modifier = Modifier,
    scrollState: LazyListState? = null,
) {
    val context = LocalContext.current
    val surfaceColor = MaterialTheme.colorScheme.surface
    val lightPage = isLightPage
    val profile = LocalPerformanceProfile.current
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val shouldAnimate = lifecycleState.isAtLeast(Lifecycle.State.RESUMED) && profile.allowLiveShaders
    val isLowEnd = profile.isLowEnd
    val effectiveBlurDp = (if (isLowEnd) 28f else BLUR_RADIUS_DP * profile.blurRadiusScale).dp

    // Saturation boost so the blurred art stays punchy instead of turning grey
    val saturationFilter = remember {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(SATURATION) })
    }

    val staticScaleA = remember { mutableFloatStateOf(1.75f) }
    val staticZero = remember { mutableFloatStateOf(0f) }
    val staticScaleB = remember { mutableFloatStateOf(1.5f) }
    val staticOne = remember { mutableFloatStateOf(360f) }

    val rotationA: State<Float>
    val scaleA: State<Float>
    val offsetXA: State<Float>
    val offsetYA: State<Float>
    val rotationB: State<Float>
    val scaleB: State<Float>
    val offsetXB: State<Float>
    val offsetYB: State<Float>

    if (shouldAnimate) {
        val infiniteTransition = rememberInfiniteTransition(label = "playlist_gradient_transition")
        rotationA = infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(90000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "rotationA"
        )
        scaleA = infiniteTransition.animateFloat(
            initialValue = 1.6f,
            targetValue = 2.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(30000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "scaleA"
        )
        offsetXA = infiniteTransition.animateFloat(
            initialValue = -0.10f,
            targetValue = 0.10f,
            animationSpec = infiniteRepeatable(
                animation = tween(25000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "offsetXA"
        )
        offsetYA = infiniteTransition.animateFloat(
            initialValue = -0.10f,
            targetValue = 0.10f,
            animationSpec = infiniteRepeatable(
                animation = tween(35000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "offsetYA"
        )

        if (!isLowEnd) {
            rotationB = infiniteTransition.animateFloat(
                initialValue = 360f,
                targetValue = 0f,
                animationSpec = infiniteRepeatable(
                    animation = tween(120000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "rotationB"
            )
            scaleB = infiniteTransition.animateFloat(
                initialValue = 1.3f,
                targetValue = 1.7f,
                animationSpec = infiniteRepeatable(
                    animation = tween(40000, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "scaleB"
            )
            offsetXB = infiniteTransition.animateFloat(
                initialValue = 0.12f,
                targetValue = -0.12f,
                animationSpec = infiniteRepeatable(
                    animation = tween(28000, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "offsetXB"
            )
            offsetYB = infiniteTransition.animateFloat(
                initialValue = 0.12f,
                targetValue = -0.12f,
                animationSpec = infiniteRepeatable(
                    animation = tween(32000, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "offsetYB"
            )
        } else {
            rotationB = staticOne
            scaleB = staticScaleB
            offsetXB = staticZero
            offsetYB = staticZero
        }
    } else {
        rotationA = staticZero
        scaleA = staticScaleA
        offsetXA = staticZero
        offsetYA = staticZero
        rotationB = staticOne
        scaleB = staticScaleB
        offsetXB = staticZero
        offsetYB = staticZero
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(surfaceColor)
    ) {
        if (thumbnailUrl != null) {
            val request = remember(thumbnailUrl) {
                ImageRequest.Builder(context)
                    .data(thumbnailUrl)
                    .size(128, 128)
                    .crossfade(false)
                    .build()
            }

            // Layer 1
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = saturationFilter,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scaleA.value
                        scaleY = scaleA.value
                        rotationZ = rotationA.value
                        translationX = offsetXA.value * size.width
                        translationY = offsetYA.value * size.height
                    }
                    .blur(
                        radius = effectiveBlurDp,
                        edgeTreatment = BlurredEdgeTreatment.Unbounded
                    )
            )

            if (!isLowEnd) {
                // Layer 2 (softer, moves the opposite way)
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    colorFilter = saturationFilter,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scaleB.value
                            scaleY = scaleB.value
                            rotationZ = rotationB.value
                            translationX = offsetXB.value * size.width
                            translationY = offsetYB.value * size.height
                            alpha = 0.55f
                        }
                        .blur(
                            radius = effectiveBlurDp,
                            edgeTreatment = BlurredEdgeTreatment.Unbounded
                        )
                )
            }
        }

        // Vertical scrim: top stays vivid, bottom goes dark for text readability.
        // Dark text needs far more of the page colour over the cover than white text does.
        // Scroll state is read inside the draw block so scrolling only redraws,
        // it never recomposes.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val progress = scrollState?.let { s ->
                        if (s.firstVisibleItemIndex > 0) {
                            1f
                        } else {
                            (s.firstVisibleItemScrollOffset / MAX_SCROLL_PX).coerceIn(0f, 1f)
                        }
                    } ?: 0f

                    val top = if (lightPage) 0.55f + 0.17f * progress else 0.05f + 0.20f * progress
                    val middle = if (lightPage) 0.72f + 0.03f * progress else 0.25f + 0.25f * progress
                    val bottom = if (lightPage) 0.80f else 0.60f + 0.15f * progress
                    val brush = Brush.verticalGradient(
                        0f to surfaceColor.copy(alpha = top),
                        0.45f to surfaceColor.copy(alpha = middle),
                        1f to surfaceColor.copy(alpha = bottom),
                        startY = 0f,
                        endY = size.height
                    )
                    drawRect(brush)
                }
        )
    }
}