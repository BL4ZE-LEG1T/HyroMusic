package hyro.music.desktop.ui.video

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import com.music.innertube.video.MusicVideoQuality
import hyro.music.desktop.data.Track
import hyro.music.desktop.player.video.Frames
import hyro.music.desktop.theme.Corner
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.theme.Space
import hyro.music.desktop.ui.AppState
import hyro.music.desktop.ui.MenuEntry
import hyro.music.desktop.ui.OpenMenu
import hyro.music.desktop.ui.components.Art
import hyro.music.desktop.ui.components.Glyph
import hyro.music.desktop.ui.components.HyroIcons
import hyro.music.desktop.ui.components.Tooltip
import hyro.music.desktop.ui.components.tap
import org.jetbrains.skia.Rect

/** The qualities offered on a PC. 144p is left out: it is only worth having on a phone's data. */
val VideoQualities = MusicVideoQuality.entries - MusicVideoQuality.P144

fun videoQualityName(quality: MusicVideoQuality) = quality.maxHeight?.let { "${it}p" } ?: "Auto"

/** The song's cover, and in its place the video while one plays. The width is given; the height follows the picture. */
@Composable
fun CoverOrVideo(app: AppState, track: Track, modifier: Modifier = Modifier) {
    val motion = HyroTheme.motion
    val state = app.videoOf(track)
    val showing = state != null
    // A tall video stays as high as the cover.
    val ratio by animateFloatAsState(if (showing) state.aspect.coerceAtLeast(1f) else 1f, motion.base())
    val seen = animateFloatAsState(if (showing) 1f else 0f, motion.swap())
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Watching(app)
    Box(modifier.aspectRatio(ratio).clip(Corner.card).hoverable(source)) {
        Art(track.thumb, 800, Modifier.fillMaxSize(), Corner.card)
        if (showing) {
            Box(
                Modifier.fillMaxSize().graphicsLayer { alpha = seen.value }.background(Color.Black)
                    .pointerInput(app) { detectTapGestures(onDoubleTap = { app.toggleVideo() }) },
                Alignment.Center,
            ) { app.video?.frames?.let { Picture(it, Modifier.aspectRatio(state.aspect, matchHeightConstraintsFirst = state.aspect < ratio)) } }
            val buttons = animateFloatAsState(if (hovered || app.menu != null) 1f else 0f, motion.fast())
            Row(
                Modifier.align(Alignment.TopEnd).padding(Space.s).graphicsLayer { alpha = buttons.value },
                Arrangement.spacedBy(6.dp),
            ) {
                QualityButton(app)
                OnVideoButton("Full-screen video", shortcut = "F", icon = HyroIcons.Expand) { app.toggleVideo() }
            }
        }
    }
}

/** Tells the player that a place for the picture is on screen. */
@Composable
internal fun Watching(app: AppState) {
    val video = app.video ?: return
    DisposableEffect(video) {
        val gone = video.show()
        onDispose(gone)
    }
}

/** The moving picture. New frames only draw again; nothing is composed or measured for them. */
@Composable
internal fun Picture(frames: Frames, modifier: Modifier = Modifier) {
    val place = remember { Any() }
    DisposableEffect(frames) { onDispose { frames.showAt(place, 0) } }
    Spacer(
        modifier.fillMaxSize().onSizeChanged { frames.showAt(place, it.width) }.drawBehind {
            frames.count
            drawIntoCanvas { frames.draw(it.nativeCanvas, Rect.makeWH(size.width, size.height)) }
        },
    )
}

/** The quality on screen. Opens the list of those this video has. */
@Composable
internal fun QualityButton(app: AppState) {
    val state = app.video?.state ?: return
    val at = remember { arrayOfNulls<LayoutCoordinates>(1) }
    OnVideoButton("Video quality", Modifier.onPlaced { at[0] = it }, text = state.quality?.let { "${it}p" } ?: "Auto") {
        at[0]?.takeIf { it.isAttached }?.let { app.menu = OpenMenu(it.localToRoot(Offset(0f, it.size.height + 4f)), qualityMenu(app)) }
    }
}

private fun qualityMenu(app: AppState): List<MenuEntry> {
    val chosen = app.store.settings.videoQuality
    val offered = app.video?.state?.offered.orEmpty()
    return VideoQualities.filter { it.maxHeight == null || it.maxHeight in offered || it == chosen }.map { quality ->
        MenuEntry(videoQualityName(quality), if (quality == chosen) HyroIcons.Check else HyroIcons.Blank) {
            app.store.updateSettings { it.copy(videoQuality = quality) }
        }
    }
}

/** White on dark in both themes, because it lies on a picture. */
@Composable
internal fun OnVideoButton(label: String, modifier: Modifier = Modifier, shortcut: String? = null, icon: ImageVector? = null, text: String? = null, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Tooltip(if (shortcut != null) "$label ($shortcut)" else label, modifier) {
        Box(
            Modifier.height(32.dp).widthIn(min = 32.dp).background(Color.Black.copy(alpha = if (hovered) 0.8f else 0.58f), Corner.small)
                .tap(source, Corner.small, label, onClick = onClick).padding(horizontal = if (text != null) 10.dp else 0.dp),
            Alignment.Center,
        ) {
            if (icon != null) Glyph(icon, Color.White, 18.dp)
            if (text != null) Text(text, style = HyroTheme.type.footnote, color = Color.White, maxLines = 1)
        }
    }
}
