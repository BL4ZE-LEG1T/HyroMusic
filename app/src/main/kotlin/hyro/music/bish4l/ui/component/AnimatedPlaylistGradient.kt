package hyro.music.bish4l.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.decode.DataSource
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import hyro.music.bish4l.LocalIsPlayerExpanded
import hyro.music.bish4l.ui.utils.LocalPerformanceProfile
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

// ---- Tuning knobs ---------------------------------------------------------
private const val BLUR_RADIUS_DP = 48        // lower = sharper shapes, higher = smoother
private const val SATURATION = 1.9f          // 1f = original colours, higher = more vivid
private const val MAX_SCROLL_PX = 1200f      // scroll distance where the scrim is fully dark
private const val FADE_MS = 700               // from one cover to the next
// ---------------------------------------------------------------------------

@Composable
fun AnimatedPlaylistGradient(
    thumbnailUrl: String?,
    modifier: Modifier = Modifier,
    scrollState: LazyListState? = null,
    /** Off while something covers the page: what nobody sees needn't move. */
    moving: Boolean = true,
) {
    val context = LocalContext.current
    val surfaceColor = MaterialTheme.colorScheme.surface
    val lightPage = isLightPage
    val profile = LocalPerformanceProfile.current
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val isPlayerExpanded = LocalIsPlayerExpanded.current
    val isCovered by remember(isPlayerExpanded) { derivedStateOf { isPlayerExpanded() } }
    val shouldAnimate = moving && !isCovered && lifecycleState.isAtLeast(Lifecycle.State.RESUMED) && profile.allowLiveShaders
    val isLowEnd = profile.isLowEnd
    val effectiveBlurDp = (if (isLowEnd) 28f else BLUR_RADIUS_DP * profile.blurRadiusScale).dp

    // Saturation boost so the blurred art stays punchy instead of turning grey
    val saturationFilter = remember {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(SATURATION) })
    }

    // Counts only while the pictures move. They stand still during a page change, and must go on from
    // where they stood: starting over is seen as a jump.
    var movedNs by rememberSaveable { mutableLongStateOf(0L) }
    LaunchedEffect(shouldAnimate) {
        if (!shouldAnimate) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) withFrameNanos { now ->
            movedNs += (now - last).coerceIn(0L, LONGEST_STEP_NS)
            last = now
        }
    }

    // A new cover fades in over the old one, once it is there.
    var cover by remember { mutableStateOf<ImageBitmap?>(null) }
    var coverBefore by remember { mutableStateOf<ImageBitmap?>(null) }
    val fade = remember { Animatable(1f) }
    LaunchedEffect(thumbnailUrl) {
        thumbnailUrl ?: return@LaunchedEffect
        val result = context.imageLoader.execute(ImageRequest.Builder(context).data(thumbnailUrl).size(128, 128).build())
        val next = (result as? SuccessResult)?.image?.toBitmap()?.asImageBitmap() ?: return@LaunchedEffect
        if (fade.value < 1f) fade.animateTo(1f, tween(FADE_MS / 3))
        // At hand already, as when going back to a page: it belongs to the page from its first moment.
        if (cover == null && (result as SuccessResult).dataSource == DataSource.MEMORY_CACHE) {
            cover = next
            return@LaunchedEffect
        }
        fade.snapTo(0f)
        coverBefore = cover
        cover = next
        fade.animateTo(1f, tween(FADE_MS))
        coverBefore = null
    }
    val drawCovers: DrawScope.() -> Unit = {
        coverBefore?.let { drawCover(it, 1f, saturationFilter) }
        cover?.let { drawCover(it, fade.value, saturationFilter) }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(surfaceColor)
    ) {
        DriftingCover(GradientMotion.FRONT, { movedNs / 1_000_000 }, 1f, effectiveBlurDp, drawCovers)
        // Softer, moves the opposite way
        if (!isLowEnd) DriftingCover(GradientMotion.BACK, { movedNs / 1_000_000 }, 0.55f, effectiveBlurDp, drawCovers)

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
                            // Fully dark by the end of a short first item, too: otherwise it gets dark at once there.
                            val first = s.layoutInfo.visibleItemsInfo.firstOrNull()?.size?.takeIf { it > 0 }?.toFloat() ?: MAX_SCROLL_PX
                            (s.firstVisibleItemScrollOffset / min(first, MAX_SCROLL_PX)).coerceIn(0f, 1f)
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

/** After a hitch the pictures go on slowly instead of catching up. */
private const val LONGEST_STEP_NS = 50_000_000L

/** The layer is drawn small and scaled up; it is blurred anyway. */
private const val SMALLER = 2

/** The cover as a blurred square that drifts over the page and is always larger than it. */
@Composable
private fun DriftingCover(motion: GradientMotion, timeMs: () -> Long, opacity: Float, blur: Dp, draw: DrawScope.() -> Unit) {
    Spacer(
        Modifier
            .layout { measurable, constraints ->
                val width = constraints.maxWidth
                val height = constraints.maxHeight
                val side = (hypot(width.toFloat(), height.toFloat()) / SMALLER).roundToInt()
                val square = measurable.measure(Constraints.fixed(side, side))
                layout(width, height) {
                    square.placeWithLayer((width - side) / 2, (height - side) / 2) {
                        val place = motion.at(timeMs())
                        scaleX = place.scale * SMALLER
                        scaleY = place.scale * SMALLER
                        rotationZ = place.rotation
                        translationX = place.x * width
                        translationY = place.y * height
                        alpha = opacity
                    }
                }
            }
            .blur(blur / SMALLER, BlurredEdgeTreatment.Unbounded)
            .drawBehind(draw),
    )
}

/** Fills the square with the middle of the picture. */
private fun DrawScope.drawCover(image: ImageBitmap, alpha: Float, filter: ColorFilter) {
    val side = min(image.width, image.height)
    drawImage(
        image, IntOffset((image.width - side) / 2, (image.height - side) / 2), IntSize(side, side),
        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), alpha = alpha, colorFilter = filter,
    )
}
