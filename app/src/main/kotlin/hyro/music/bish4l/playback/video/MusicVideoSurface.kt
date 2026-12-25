package hyro.music.bish4l.playback.video

import android.view.TextureView
import android.view.ViewGroup
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

const val VIDEO_FADE_MS = 320

/**
 * The playing song's picture, whole and in its own shape, centred in [modifier]'s space. It is
 * see-through until the first frame arrives, so the artwork stays in place underneath.
 *
 * @param visible false while something covers it: the picture then stops loading.
 */
@Composable
fun MusicVideoSurface(
    state: VideoUiState,
    visible: Boolean,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    corner: Dp = 20.dp,
) {
    var view by remember { mutableStateOf<TextureView?>(null) }
    DisposableEffect(view, visible) {
        val release = view?.takeIf { visible }?.let(MusicVideoEngine::claim)
        onDispose { release?.invoke() }
    }

    val shown = visible && state.showing
    val alpha by animateFloatAsState(if (shown) 1f else 0f, tween(VIDEO_FADE_MS), label = "musicVideoAlpha")

    // Set on the view, not the window: the player and lyrics screens clear the window's own flag.
    val awake = shown && isPlaying
    LaunchedEffect(view, awake) { view?.keepScreenOn = awake }

    Box(modifier, contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { context ->
                TextureView(context).apply {
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    isOpaque = false
                    view = this
                }
            },
            onRelease = { if (view === it) view = null },
            modifier = Modifier
                .aspectRatio(state.aspect.coerceIn(0.3f, 4f))
                .graphicsLayer { this.alpha = if (visible) alpha else 0f }
                .clip(RoundedCornerShape(corner))
                .fillMaxSize(),
        )
    }
}
