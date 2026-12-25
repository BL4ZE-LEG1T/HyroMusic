@file:OptIn(ExperimentalComposeUiApi::class)

package hyro.music.desktop.ui.shell

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hyro.music.desktop.data.Track
import hyro.music.desktop.data.formatTime
import hyro.music.desktop.theme.Corner
import hyro.music.desktop.theme.HyroMotion
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.ui.AppState
import hyro.music.desktop.ui.LocalApp
import hyro.music.desktop.ui.MenuEntry
import hyro.music.desktop.ui.PanelTab
import hyro.music.desktop.ui.Route
import hyro.music.desktop.ui.components.HyroIcons
import hyro.music.desktop.ui.components.IconBtn
import hyro.music.desktop.ui.components.LinkBtn
import hyro.music.desktop.ui.components.Message
import hyro.music.desktop.ui.components.TrackRow
import hyro.music.desktop.ui.components.frostedPanel
import hyro.music.desktop.ui.components.tap
import hyro.music.desktop.ui.lyrics.LyricsView
import hyro.music.desktop.ui.video.CoverOrVideo
import hyro.music.desktop.ui.video.VideoFrom

@Composable
fun SidePanel(modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val motion = HyroTheme.motion
    val c = HyroTheme.colors
    // Frosted glass like the sidebar: the page and its glow show through, blurred and tinted.
    Box(
        modifier.frostedPanel(app.showsGlass, c, Corner.panelRadius, flat = c.surface).clip(Corner.panel)
            .pointerInput(Unit) { detectTapGestures {} },
    ) { PanelBody(app, motion) }
}

@Composable
private fun PanelBody(app: AppState, motion: HyroMotion) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(12.dp, 12.dp, 10.dp, 8.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            PanelTab.entries.forEach { tab -> Tab(tab.label, tab == app.panelTab) { app.panelTab = tab } }
            Spacer(Modifier.weight(1f))
            IconBtn(HyroIcons.Close, "Close panel", { app.setPanel(false) }, iconSize = 16.dp)
        }
        AnimatedContent(
            app.panelTab, Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = { fadeIn(motion.fast()) togetherWith fadeOut(motion.fast()) },
        ) { tab ->
            val track = app.player.current
            Box(Modifier.fillMaxSize()) {
                when {
                    track == null -> Message(
                        HyroIcons.Playlist, "Nothing playing", "Play a song and what's next shows up here.", Modifier.align(Alignment.Center),
                    )
                    tab == PanelTab.QUEUE -> Queue(app)
                    tab == PanelTab.LYRICS -> Lyrics(app, track)
                    else -> NowPlaying(app, track)
                }
            }
        }
    }
}

/** The button gets a row of its own, so it never covers a line. Lines fade out as they pass under it. */
@Composable
private fun Lyrics(app: AppState, track: Track) = Column(Modifier.fillMaxSize()) {
    Row(Modifier.fillMaxWidth().padding(end = 12.dp, bottom = 2.dp), Arrangement.End) {
        MoreButton(app, "Lyrics options", round = true, entries = app.lyrics::menu)
    }
    if (!app.expanded) LyricsView(
        track, HyroTheme.type.lyric.copy(fontSize = 24.sp, lineHeight = 31.sp), side = 18.dp, gap = 8.dp,
        Modifier.weight(1f).fadeAtTop(28.dp), bottom = PillSpace,
    )
}

/** Content becomes see-through over its top [height]. */
private fun Modifier.fadeAtTop(height: Dp) = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, endY = height.toPx()), blendMode = BlendMode.DstIn)
}

@Composable
private fun Tab(label: String, selected: Boolean, onClick: () -> Unit) {
    val c = HyroTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val shape = Corner.small
    Text(
        label, style = HyroTheme.type.headline, color = if (selected || hovered) c.textPrimary else c.textSecondary, maxLines = 1,
        modifier = Modifier.clip(shape).background(if (selected) c.raised else Color.Transparent)
            .semantics { this.selected = selected }
            .tap(source, shape, role = Role.Tab, onClick = onClick).padding(horizontal = 11.dp, vertical = 6.dp),
    )
}

@Composable
private fun Queue(app: AppState) {
    val c = HyroTheme.colors
    val queue = app.player.queue
    val now = queue.entries.getOrNull(queue.index) ?: return
    val upNext = queue.upNext
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(10.dp, 0.dp, 10.dp, PillSpace)) {
        item("now label") { Label("Now playing") }
        item("now") { TrackRow(now.track, {}, isCurrent = true) }
        item("next label") {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Label(if (upNext.isEmpty()) "Nothing up next" else "Next up", Modifier.weight(1f))
                if (upNext.isNotEmpty()) LinkBtn("Clear", "Clear the queue", app.player::clearUpNext)
            }
        }
        if (upNext.isEmpty()) {
            item("hint") {
                Text(
                    "Right-click any song and choose Add to queue.", Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    style = HyroTheme.type.body, color = c.textSecondary,
                )
            }
        }
        items(upNext, key = { it.uid }) { entry ->
            TrackRow(
                entry.track, { app.player.jumpTo(entry.uid) }, Modifier.animateItem(), isCurrent = false,
                extraMenu = listOf(MenuEntry("Remove from queue", HyroIcons.Close) { app.player.removeFromQueue(entry.uid) }),
            )
        }
    }
}

@Composable
private fun Label(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(horizontal = 8.dp, vertical = 8.dp), style = HyroTheme.type.footnote, color = HyroTheme.colors.textSecondary)

@Composable
private fun NowPlaying(app: AppState, track: Track) {
    val c = HyroTheme.colors
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp, 6.dp, 16.dp, PillSpace)) {
        CoverOrVideo(app, track, Modifier.fillMaxWidth())
        Text(track.title, Modifier.padding(top = 16.dp), style = HyroTheme.type.title)
        Text(track.subtitle, Modifier.padding(top = 2.dp), style = HyroTheme.type.body, color = c.textSecondary)
        VideoFrom(app, track, Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(18.dp))
        val artist = track.artists.firstOrNull { it.id != null }
        if (artist != null) Fact("Artist", artist.name) { app.go(Route.Artist(artist.id!!)) }
        if (track.album != null) Fact("Album", track.album, track.albumId?.let { id -> { app.go(Route.Album(id)) } })
        track.durationSec?.let { Fact("Length", formatTime(it * 1000L)) }
        val next = app.player.queue.upNext.firstOrNull()
        if (next != null) {
            Label("Next up", Modifier.padding(top = 8.dp))
            TrackRow(next.track, { app.player.jumpTo(next.uid) }, isCurrent = false)
        }
    }
}

@Composable
private fun Fact(name: String, value: String, onClick: (() -> Unit)? = null) {
    val c = HyroTheme.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), Arrangement.spacedBy(16.dp)) {
        Text(name, style = HyroTheme.type.body, color = c.textSecondary)
        Spacer(Modifier.weight(1f))
        if (onClick == null) {
            Text(value, style = HyroTheme.type.headline)
        } else {
            val source = remember { MutableInteractionSource() }
            val hovered by source.collectIsHoveredAsState()
            Text(
                value, style = HyroTheme.type.headline, color = if (hovered) c.textPrimary else c.textPrimary,
                modifier = Modifier.tap(source, Corner.small, "$name: $value", onClick = onClick),
            )
        }
    }
}
