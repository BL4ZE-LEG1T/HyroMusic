package hyro.music.desktop.ui.video

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import hyro.music.desktop.data.ThemeMode
import hyro.music.desktop.data.Track
import hyro.music.desktop.theme.Corner
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.theme.LocalHyroColors
import hyro.music.desktop.theme.Space
import hyro.music.desktop.theme.colors
import hyro.music.desktop.theme.onGlass
import hyro.music.desktop.ui.LocalApp
import hyro.music.desktop.ui.components.Art
import hyro.music.desktop.ui.components.CircleBtn
import hyro.music.desktop.ui.components.HyroIcons
import hyro.music.desktop.ui.lyrics.onMouseMoved
import hyro.music.desktop.ui.shell.Covering
import hyro.music.desktop.ui.shell.SeekBar
import hyro.music.desktop.ui.shell.Transport
import kotlinx.coroutines.delay
import java.awt.Point
import java.awt.Toolkit
import java.awt.image.BufferedImage

private val NoPointer by lazy {
    PointerIcon(Toolkit.getDefaultToolkit().createCustomCursor(BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB), Point(0, 0), "hidden"))
}

/** The music video over the whole screen. The controls, and the mouse pointer, show while the mouse moves. */
@Composable
fun FullVideo() {
    val app = LocalApp.current
    val video = app.video ?: return
    val motion = HyroTheme.motion
    val current = app.player.current
    val open = app.videoFull && current != null
    val shown = animateFloatAsState(if (open) 1f else 0f, motion.base())
    val visible by remember { derivedStateOf { shown.value > 0.001f } }
    var last by remember { mutableStateOf<Track?>(null) }
    current?.let { last = it }
    val track = last
    if (track == null || (!open && !visible)) return
    val state = video.state

    // Leaves when a song without a video comes on, but not between two that have one.
    val hopeless = open && !state.expected && app.player.playing?.let(video::mayHaveVideo) != true
    LaunchedEffect(hopeless, app.player.playing?.id) {
        if (!hopeless) return@LaunchedEffect
        delay(1500)
        app.videoFull = false
    }
    if (open) Watching(app)
    Covering(shown) { app.videoCovers = it }

    val c = remember { ThemeMode.DARK.colors.onGlass() }
    var moved by remember { mutableIntStateOf(0) }
    var awake by remember { mutableStateOf(true) }
    LaunchedEffect(moved, app.menu != null) {
        awake = true
        if (app.menu != null) return@LaunchedEffect
        delay(2800)
        awake = false
    }
    val controls = animateFloatAsState(if (awake) 1f else 0f, motion.swap())
    val showing = app.videoOf(track) != null
    CompositionLocalProvider(LocalHyroColors provides c) { BoxWithConstraints(
        Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }.background(Color.Black)
            .then(if (awake) Modifier else Modifier.pointerHoverIcon(NoPointer, overrideDescendants = true))
            .onMouseMoved { moved++ }.pointerInput(app) { detectTapGestures(onDoubleTap = { app.videoFull = false }) },
        Alignment.Center,
    ) {
        val frames = video.frames
        if (showing && frames != null) {
            Picture(frames, Modifier.aspectRatio(state.aspect, matchHeightConstraintsFirst = maxWidth / maxHeight > state.aspect))
        } else {
            Art(track.thumb, 800, Modifier.size(minOf(maxWidth, maxHeight) * 0.42f), Corner.card)
        }
        val controlsShown by remember { derivedStateOf { controls.value > 0.01f } }
        if (controlsShown) Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().graphicsLayer { alpha = controls.value }
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.45f to Color.Black.copy(alpha = 0.6f), 1f to Color.Black.copy(alpha = 0.88f)))
                .padding(Space.xl, 80.dp, Space.xl, Space.l),
        ) {
            Column(Modifier.align(Alignment.Center).widthIn(max = 1180.dp), Arrangement.spacedBy(Space.s)) {
                SeekBar(app, track)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(track.title, style = HyroTheme.type.headline, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(app.player.error ?: track.subtitle, style = HyroTheme.type.caption, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        VideoFrom(app, track)
                    }
                    Transport(app, gap = Space.sm, scale = 1.15f)
                    Row(Modifier.weight(1f), Arrangement.spacedBy(Space.s, Alignment.End), Alignment.CenterVertically) {
                        if (showing) QualityButton(app)
                        CircleBtn(HyroIcons.Shrink, "Leave full screen", { app.videoFull = false }, shortcut = "F or Esc")
                    }
                }
            }
        }
    } }
}
