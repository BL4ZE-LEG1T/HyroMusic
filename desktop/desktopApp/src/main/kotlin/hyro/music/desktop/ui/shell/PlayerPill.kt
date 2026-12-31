@file:OptIn(ExperimentalComposeUiApi::class)

package hyro.music.desktop.ui.shell

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.util.lerp
import hyro.music.desktop.data.Track
import hyro.music.desktop.data.formatTime
import hyro.music.desktop.theme.Corner
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.theme.IconSize
import hyro.music.desktop.theme.LocalHyroColors
import hyro.music.desktop.theme.Space
import hyro.music.desktop.theme.coverColor
import hyro.music.desktop.theme.onGlass
import hyro.music.desktop.ui.AppState
import hyro.music.desktop.ui.Edges
import hyro.music.desktop.ui.LocalApp
import hyro.music.desktop.ui.MenuEntry
import hyro.music.desktop.ui.PanelTab
import hyro.music.desktop.ui.components.Art
import hyro.music.desktop.ui.components.GlassPainter
import hyro.music.desktop.ui.components.HyroIcons
import hyro.music.desktop.ui.components.IconBtn
import hyro.music.desktop.ui.components.ThinSlider
import hyro.music.desktop.ui.components.Wave
import hyro.music.desktop.ui.components.contextMenu
import hyro.music.desktop.ui.components.pressScale
import hyro.music.desktop.ui.components.tap
import kotlinx.coroutines.delay

private val Tall = 60.dp
private val Short = 52.dp
private val Floor = 18.dp
private val MaxWidth = 720.dp
private val ArtSize = 36.dp
private val SmallArt = 36.dp

/** The cover and the text sit above the middle, to leave room for the timeline under them. */
private val ArtTop = 7.dp
private val TextTop = 5.dp
private val LineMiddle = 51.dp

/** Room to leave at the bottom of everything that scrolls, so the last row ends above the player. */
val PillSpace = Tall + Floor + Space.l

/** Where the player goes: centered between the sidebar and an open side panel, or over the panel when that is too slim. */
internal class PillPlace(val width: Dp, val center: Dp)

internal fun pillPlace(window: Dp, sides: Edges): PillPlace {
    val between = window - sides.start - sides.end
    val room = if (between >= 520.dp) between else window - sides.start
    return PillPlace(min(MaxWidth, room - 32.dp), sides.start + room / 2 - window / 2)
}

/**
 * The floating glass player. It is laid out once at full width; shrinking and growing only redraws
 * the glass outline and moves or fades the controls, so no frame of it costs a new layout.
 * [onArt] hands over the small cover, so the full player can grow out of it.
 */
@Composable
fun BoxScope.PlayerPill(window: Dp, sides: Edges, glass: Boolean, onArt: (LayoutCoordinates) -> Unit) {
    val app = LocalApp.current
    val pill = app.pill
    val motion = HyroTheme.motion
    FollowPlayback(app)

    // Now Playing has its own controls.
    val shown = app.pillShown && !app.expanded
    val presence = animateFloatAsState(if (shown) 1f else 0f, motion.swap())
    val gone by remember { derivedStateOf { presence.value == 0f } }
    var last by remember { mutableStateOf<Track?>(null) }
    app.player.current?.let { last = it }
    val track = last ?: return
    if (!shown && gone) return

    val place = pillPlace(window, sides)
    val slide = remember { Animatable(place.center.value) }
    val settledWindow = remember { mutableStateOf(window) }
    LaunchedEffect(place.center, window) {
        // Follows a window being resized directly, and glides when the side panel moves it.
        if (settledWindow.value != window) slide.snapTo(place.center.value) else slide.animateTo(place.center.value, motion.pill())
        settledWindow.value = window
    }

    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    var lingering by remember { mutableStateOf(false) }
    LaunchedEffect(hovered) {
        if (!hovered) delay(250)
        lingering = hovered
    }
    val small = pill.pinned || (pill.scrolledAway && !hovered && !lingering && !pill.volumeOpen)
    val spread = animateFloatAsState(if (small) 0f else 1f, motion.pill())
    val swap = animateFloatAsState(if (small) 0f else 1f, motion.swap())
    val glow = animateFloatAsState(if (hovered) 1f else 0f, motion.fast())

    val base = HyroTheme.colors
    val density = LocalDensity.current
    val painter = remember(density, base) { GlassPainter(density, Tall, base) }
    val colors = remember(base) { base.onGlass() }
    val shape = PillShape(place.width, min(place.width, if (pill.pinned) 348.dp else 312.dp))

    CompositionLocalProvider(LocalHyroColors provides colors, LocalContentColor provides colors.textPrimary) {
        // A layer of its own: the page scrolling behind it doesn't redraw it, and the other way round.
        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = Floor).graphicsLayer {
                translationX = slide.value.dp.toPx()
                translationY = if (motion.reduced) 0f else (1f - presence.value) * 22.dp.toPx()
            },
        ) {
            Box(
                Modifier.size(if (small) shape.small else shape.width, if (small) Short else Tall)
                    .hoverable(hover)
                    .contextMenu { playerMenu(app, track) }
                    .onPointerEvent(PointerEventType.Scroll) { event ->
                        if (event.changes.any { it.isConsumed }) return@onPointerEvent
                        pill.scrollPage(event.changes.first().scrollDelta.y * 64.dp.toPx())
                    }
                    .pointerInput(Unit) { detectTapGestures {} }
                    .wrapContentSize(Alignment.BottomCenter, unbounded = true),
            ) {
                Box(
                    Modifier.size(shape.width, Tall).drawBehind {
                        painter.draw(this, with(shape) { glassAt(spread.value) }, glass, presence.value, glow.value)
                    },
                ) {
                    val outline = remember { Path() }
                    val bigVisible by remember { derivedStateOf { swap.value > 0.02f } }
                    val smallVisible by remember { derivedStateOf { swap.value < 0.98f } }
                    Box(
                        Modifier.fillMaxSize().graphicsLayer { alpha = presence.value }.drawWithContent {
                            val r = with(shape) { glassAt(spread.value) }
                            outline.rewind()
                            outline.addRoundRect(RoundRect(r, CornerRadius(r.height / 2)))
                            clipPath(outline) { this@drawWithContent.drawContent() }
                        },
                    ) {
                        val seek = rememberSeek(app, track)
                        val line = remember { MutableInteractionSource() }
                        val pointed by line.collectIsHoveredAsState()
                        if (bigVisible) BigControls(app, track, shape) { late(swap.value) }
                        Song(app, track, shape, small, spread, { late(swap.value) }, seek.takeIf { pointed || it.isDragging }, onArt)
                        if (bigVisible) Timeline(app, seek, shape, line) { late(swap.value) }
                        if (smallVisible) SmallControls(app, shape) { late(1f - swap.value) }
                    }
                }
            }
        }
    }
}

/** Leaving controls are gone before the arriving ones show, so they never overlap. */
private fun late(progress: Float) = ((progress - 0.4f) / 0.6f).coerceIn(0f, 1f)

/** Positions inside the full-width player. [small] is the width of the compact capsule. */
private class PillShape(val width: Dp, val small: Dp) {
    /** In a slim player the menu button gives its place to the song. A right-click opens the same menu. */
    val slim = width < 600.dp
    val songLeft = 222.dp
    val songRight = if (slim) 138.dp else 174.dp
    val smallLeft = (width - small) / 2

    fun Density.glassAt(spread: Float): Rect {
        val wide = lerp(small.toPx(), width.toPx(), spread)
        val high = lerp(Short.toPx(), Tall.toPx(), spread)
        val middle = width.toPx() / 2
        return Rect(middle - wide / 2, Tall.toPx() - high, middle + wide / 2, Tall.toPx())
    }
}

/** Brings the player back when music starts, and keeps a song that was still loading from starting after X. */
@Composable
private fun FollowPlayback(app: AppState) {
    val entry = app.player.queue.entries.getOrNull(app.player.queue.index)?.uid
    val playing by app.player.engine.isPlaying.collectAsState()
    val seen = remember { mutableStateOf(entry) }
    LaunchedEffect(entry, playing) {
        val picked = entry != seen.value
        seen.value = entry
        when {
            playing && app.pill.closed && app.pill.closedOn == entry -> app.player.engine.pause()
            picked || playing -> app.showPill()
        }
    }
}

@Composable
private fun BoxScope.BigControls(app: AppState, track: Track, shape: PillShape, alpha: () -> Float) {
    Transport(app, Modifier.align(Alignment.CenterStart).padding(start = Space.sm).graphicsLayer { this.alpha = alpha() })
    Row(
        Modifier.align(Alignment.CenterEnd).padding(end = Space.sm).graphicsLayer { this.alpha = alpha() },
        Arrangement.spacedBy(Space.xs / 2), Alignment.CenterVertically,
    ) {
        if (!shape.slim) MoreButton(app, "More") { playerMenu(app, track) }
        IconBtn(HyroIcons.Lyrics, "Lyrics", { app.togglePanel(PanelTab.LYRICS) }, active = app.panelOpen && app.panelTab == PanelTab.LYRICS)
        IconBtn(
            HyroIcons.Queue, "Queue", { app.togglePanel(PanelTab.QUEUE) },
            active = app.panelOpen && app.panelTab == PanelTab.QUEUE, shortcut = "Q",
        )
        VolumeButton(app)
    }
    val line = Modifier.size(1.dp, 30.dp).graphicsLayer { this.alpha = alpha() * 0.5f }.background(HyroTheme.colors.track)
    Box(Modifier.align(Alignment.CenterStart).padding(start = shape.songLeft - Space.sm).then(line))
    Box(Modifier.align(Alignment.CenterEnd).padding(end = shape.songRight - Space.sm).then(line))
}

/** A hairline under the song that grows into a slider under the pointer. */
@Composable
private fun Timeline(app: AppState, seek: Seek, shape: PillShape, source: MutableInteractionSource, alpha: () -> Float) = ThinSlider(
    seek::value, "Seek", seek::drag, seek::release, seek::step,
    Modifier.offset(shape.songLeft, LineMiddle - 9.dp).width(shape.width - shape.songLeft - shape.songRight)
        .graphicsLayer { this.alpha = alpha() }.hoverable(source),
    enabled = seek.total > 0, line = 2.5.dp, lineLit = 3.5.dp, handle = 5.dp,
    wave = Wave(musicRuns(app), height = 1.8.dp, length = 22.dp, knob = false, sparing = true),
)

@Composable
private fun BoxScope.SmallControls(app: AppState, shape: PillShape, alpha: () -> Float) {
    Row(
        Modifier.align(Alignment.BottomEnd).height(Short).padding(end = shape.smallLeft + Space.sm).graphicsLayer { this.alpha = alpha() },
        Arrangement.spacedBy(Space.xs / 2), Alignment.CenterVertically,
    ) {
        PlayToggle(app, 36.dp, 22.dp)
        IconBtn(
            HyroIcons.Next, "Next", app.player::next, enabled = app.player.current != null, shortcut = "Ctrl + Right",
            tint = HyroTheme.colors.textPrimary,
        )
        if (app.pill.pinned) IconBtn(HyroIcons.Expand, "Full size player", { app.pill.pinned = false }, iconSize = IconSize.small)
    }
}

/**
 * Cover, title and artist. The same cover and title glide between both sizes. With [seek], while
 * the pointer is on the timeline, the times take the artist's place.
 */
@Composable
private fun Song(
    app: AppState, track: Track, shape: PillShape, small: Boolean, spread: State<Float>, alpha: () -> Float, seek: Seek?,
    onArt: (LayoutCoordinates) -> Unit,
) {
    val c = HyroTheme.colors
    val motion = HyroTheme.motion
    val openFull = { app.expanded = true }
    val shift = shape.smallLeft + Space.s - shape.songLeft
    val art = remember { MutableInteractionSource() }
    Art(
        track.thumb, 240,
        Modifier.offset(shape.songLeft, ArtTop).size(ArtSize).graphicsLayer {
            val away = 1f - spread.value
            transformOrigin = TransformOrigin(0f, 0.5f)
            scaleX = 1f - away * (1f - SmallArt / ArtSize)
            scaleY = scaleX
            translationX = shift.toPx() * away
            translationY = (Tall - Short / 2 - ArtTop - ArtSize / 2).toPx() * away
        }.onPlaced(onArt).pressScale(art, 0.95f).tap(art, Corner.small, "Open Now Playing", onClick = openFull),
        Corner.small,
        onLoaded = { app.coverColor = coverColor(it) },
    )
    val textLeft = shape.songLeft + ArtSize + 10.dp
    val text = remember { MutableInteractionSource() }
    Column(
        Modifier.offset(textLeft, TextTop).width(shape.width - textLeft - shape.songRight).graphicsLayer {
            val away = 1f - spread.value
            translationX = (shift - ArtSize + SmallArt).toPx() * away
            // With the artist gone, the title moves to the middle of the smaller capsule.
            translationY = (Tall - Short / 2 - TextTop - 10.dp).toPx() * away
        }.tap(text, Corner.small, "Open ${track.title}", onClick = openFull),
    ) {
        val titleWidth = shape.small - SmallArt - if (app.pill.pinned) 144.dp else 108.dp
        AnimatedContent(
            track, if (small) Modifier.width(titleWidth) else Modifier, contentKey = Track::id,
            transitionSpec = { fadeIn(motion.base()) + slideInVertically(motion.base()) { it / 6 } togetherWith fadeOut(motion.fast()) },
        ) { Text(it.title, style = HyroTheme.type.headline, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        val error = app.player.error
        val times = seek?.takeIf { error == null && it.total > 0 }?.let { "${formatTime(it.second * 1000)} / ${formatTime(it.total)}" }
        Text(
            error ?: times ?: track.subtitle, Modifier.graphicsLayer { this.alpha = alpha() }, if (error != null) c.textPrimary else c.textSecondary,
            style = if (times != null) HyroTheme.type.number else HyroTheme.type.caption, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Everything for the song, plus what to do with the player itself. */
private fun playerMenu(app: AppState, track: Track): List<MenuEntry?> = app.menuFor(track) + listOf(
    null,
    if (app.pill.pinned) MenuEntry("Full size player", HyroIcons.Expand) { app.pill.pinned = false }
    else MenuEntry("Mini player", HyroIcons.MiniPlayer) { app.pill.pinned = true },
    MenuEntry("Pause and close player", HyroIcons.Close) { app.closePill() },
)
