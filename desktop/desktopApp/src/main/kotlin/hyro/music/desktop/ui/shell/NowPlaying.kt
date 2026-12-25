package hyro.music.desktop.ui.shell

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.compose.ui.window.WindowScope
import androidx.compose.ui.window.WindowState
import hyro.music.desktop.data.Track
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.theme.LocalHyroColors
import hyro.music.desktop.theme.Space
import hyro.music.desktop.theme.onGlass
import hyro.music.desktop.ui.LocalApp
import hyro.music.desktop.ui.components.CircleBtn
import hyro.music.desktop.ui.components.GlowImage
import hyro.music.desktop.ui.components.HyroIcons
import hyro.music.desktop.ui.lyrics.LyricsView
import hyro.music.desktop.ui.video.CoverOrVideo
import hyro.music.desktop.ui.video.VideoFrom

/**
 * Large cover, controls and lyrics over the whole window. The cover grows out of the small one in
 * the floating player at [miniArt] and shrinks back into it, which is Motion's `layoutId`
 * transition done by hand: one animated value drives everything, so reversing halfway stays smooth.
 */
@Composable
fun WindowScope.NowPlaying(window: WindowState, miniArt: () -> Rect) {
    val app = LocalApp.current
    val motion = HyroTheme.motion
    val open = app.expanded && app.player.current != null
    val progress = animateFloatAsState(if (open) 1f else 0f, motion.expand())
    val visible by remember { derivedStateOf { progress.value > 0.001f } }
    var last by remember { mutableStateOf<Track?>(null) }
    app.player.current?.let { last = it }
    val track = last
    if (track == null || (!open && !visible)) return
    Covering(progress) { app.nowPlayingCovers = it }

    // Text gets the colors made for moving, colorful backgrounds.
    val c = HyroTheme.colors.let { if (app.glass.noGpu) it else it.onGlass() }
    CompositionLocalProvider(LocalHyroColors provides c) { BoxWithConstraints(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = progress.value }.background(c.base)
                // Without a graphics card even a still glow is slow to draw.
                .then(if (app.glass.noGpu) Modifier.background((app.coverColor ?: c.surface).copy(alpha = if (c.isDark) 0.17f else 0.12f)) else Modifier)
                // Clicks must not reach the page underneath, except while closing.
                .then(if (open) Modifier.pointerInput(Unit) { detectTapGestures {} } else Modifier),
        ) { if (!app.glass.noGpu) GlowImage(Modifier.fillMaxSize()) }
        DragSpace(window, Modifier.fillMaxWidth().height(TopBarHeight)) { Box(Modifier.fillMaxSize()) }
        val size = min(min(maxWidth * 0.32f, maxHeight - 330.dp), 460.dp).coerceIn(200.dp, 460.dp)
        val text = (maxWidth.value * 0.022f).coerceIn(22f, 34f)
        // A video is wider than a cover, so it gets more room.
        val video = app.videoOf(track)
        val wide = min(min(maxWidth * 0.44f, (maxHeight - 330.dp) * (video?.aspect ?: 1f)), 860.dp).coerceAtLeast(size)
        val width by animateDpAsState(if (video != null) wide else size, motion.base())
        Row(
            Modifier.fillMaxSize().padding(horizontal = maxWidth * 0.06f),
            Arrangement.spacedBy(maxWidth * 0.06f, Alignment.CenterHorizontally), Alignment.CenterVertically,
        ) {
            Column(Modifier.width(width)) {
                var target by remember { mutableStateOf<Offset?>(null) }
                CoverOrVideo(
                    app, track,
                    Modifier.fillMaxWidth().onPlaced { target = it.positionInRoot() }.graphicsLayer {
                        val to = target
                        val from = miniArt()
                        val p = progress.value
                        // Hidden for the one frame before its place is known; fades when there is nothing to grow from.
                        if (to == null || from.width <= 0f) {
                            alpha = if (to == null) 0f else p.coerceIn(0f, 1f)
                            return@graphicsLayer
                        }
                        transformOrigin = TransformOrigin(0f, 0f)
                        val scale = lerp(from.width / this.size.width, 1f, p)
                        scaleX = scale
                        scaleY = scale
                        translationX = lerp(from.left - to.x, 0f, p)
                        translationY = lerp(from.top - to.y, 0f, p)
                    },
                )
                Column(Modifier.rise(progress::value)) {
                    Row(
                        Modifier.padding(top = Space.l, bottom = Space.sm), Arrangement.spacedBy(Space.s), Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(track.title, style = HyroTheme.type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                app.player.error ?: track.subtitle, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = HyroTheme.type.body.copy(fontSize = 16.sp, lineHeight = 22.sp),
                            )
                            VideoFrom(app, track, Modifier.padding(top = 2.dp))
                        }
                        val liked = app.store.isLiked(track.id)
                        CircleBtn(
                            if (liked) HyroIcons.HeartFilled else HyroIcons.Heart, if (liked) "Remove from liked songs" else "Like",
                            { app.toggleLike(track) }, shortcut = "L",
                        )
                        MoreButton(app, "More for this song", round = true) { app.menuFor(track) + listOf(null) + app.lyrics.syncMenu() }
                    }
                    SeekBar(app, track)
                    Box(Modifier.fillMaxWidth().padding(vertical = Space.s), Alignment.Center) {
                        Transport(app, gap = size * 0.045f, scale = 1.45f)
                    }
                    VolumeRow(app, Modifier.fillMaxWidth())
                }
            }
            LyricsView(
                track, HyroTheme.type.lyric.copy(fontSize = text.sp, lineHeight = (text * 1.28f).sp), side = 12.dp, gap = 10.dp,
                modifier = Modifier.widthIn(max = 660.dp).fillMaxHeight().weight(1f, fill = false).rise(progress::value),
            )
        }
        CircleBtn(
            HyroIcons.ChevronDown, "Close Now Playing", { app.expanded = false },
            Modifier.align(Alignment.TopStart).padding(Space.l, 20.dp).graphicsLayer { alpha = progress.value }, shortcut = "Esc",
        )
        MoreButton(
            app, "Lyrics options", Modifier.align(Alignment.TopEnd).padding(end = 146.dp, top = 20.dp).graphicsLayer { alpha = progress.value },
            round = true, entries = app.lyrics::menu,
        )
    } }
}

private fun Modifier.rise(progress: () -> Float) = graphicsLayer {
    alpha = progress().coerceIn(0f, 1f)
    translationY = (1f - progress()) * 14.dp.toPx()
}
