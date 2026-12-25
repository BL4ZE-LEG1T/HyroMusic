package hyro.music.desktop.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import hyro.music.desktop.data.Collection
import hyro.music.desktop.data.Section
import hyro.music.desktop.data.Track
import hyro.music.desktop.theme.Corner
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.theme.Space
import hyro.music.desktop.ui.LocalApp
import hyro.music.desktop.ui.components.Collage
import hyro.music.desktop.ui.components.HyroIcons
import hyro.music.desktop.ui.components.LoadFailed
import hyro.music.desktop.ui.components.MediaCard
import hyro.music.desktop.ui.components.Message
import hyro.music.desktop.ui.components.Page
import hyro.music.desktop.ui.components.PlayButton
import hyro.music.desktop.ui.components.SectionHeader
import hyro.music.desktop.ui.components.ShelfSkeleton
import hyro.music.desktop.ui.components.cardGrid
import hyro.music.desktop.ui.components.pressScale
import hyro.music.desktop.ui.components.rememberLoad
import hyro.music.desktop.ui.components.shelf
import hyro.music.desktop.ui.components.tap

/** The newest releases large, the rest as a grid. */
@Composable
fun NewScreen() {
    val app = LocalApp.current
    val explore = rememberLoad("explore") { app.repo.explore() }
    Page("New") { width ->
        val state = explore.state
        when {
            state == null -> items(3) { ShelfSkeleton(width) }
            state.isFailure -> item { LoadFailed("new releases", explore.retry) }
            else -> {
                val releases = state.getOrThrow().newReleases.distinctBy { it.id }
                if (releases.isEmpty()) item { Message(HyroIcons.Album, "Nothing new right now", "Check back later for new releases.") }
                shelf(Section("Just released", releases.take(8)), width, "latest", opens = false, size = if (width < 720.dp) 220.dp else 280.dp)
                if (releases.size > 8) {
                    item("more") { SectionHeader("More new releases") }
                    cardGrid(releases.drop(8), width, "new")
                }
            }
        }
    }
}

/** Endless music that starts from what you like: one mix of everything, then one station per artist or song. */
@Composable
fun RadioScreen() {
    val app = LocalApp.current
    // Fixed while the page is open, so starting a station doesn't reorder the rest.
    val songs = remember { (app.store.library.recent + app.store.library.liked).distinctBy { it.id } }
    val artists = rememberTopArtists(app)
    Page("Radio") { width ->
        if (songs.isEmpty()) {
            item {
                Box(Modifier.fillMaxWidth(), Alignment.Center) {
                    Message(
                        HyroIcons.Radio, "Play a song first", "Stations are built around songs you play or like.",
                        action = "Find songs", onAction = app::focusSearch,
                    )
                }
            }
            return@Page
        }
        item("mine") { MyStation(songs, app.mixing, app::startMix) }
        artists.state?.getOrNull()?.takeIf { it.isNotEmpty() }?.let { found ->
            shelf(Section("Artist stations", found), width, "artists", opens = false) { item, at ->
                MediaCard(item, at) { app.startRadio(item as Collection) }
            }
        }
        shelf(Section("Stations from your songs", songs.take(24)), width, "songs", opens = false) { item, at ->
            MediaCard(item, at) { app.startRadio(item as Track) }
        }
    }
}

@Composable
private fun MyStation(songs: List<Track>, loading: Boolean, onPlay: () -> Unit) {
    val c = HyroTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Row(
        Modifier.padding(bottom = Space.xl).widthIn(max = 720.dp).fillMaxWidth().pressScale(source).clip(Corner.card)
            .background(if (hovered) c.raised else c.surface).tap(source, Corner.card, "Start My station", enabled = !loading, onClick = onPlay)
            .padding(Space.m),
        Arrangement.spacedBy(Space.l), Alignment.CenterVertically,
    ) {
        Collage(songs, Modifier.size(144.dp), Corner.control)
        Column(Modifier.weight(1f), Arrangement.spacedBy(Space.xs)) {
            Text("My station", style = HyroTheme.type.title)
            Text(
                if (loading) "Finding songs for you" else "A fresh mix of songs you like and others close to them.",
                style = HyroTheme.type.body, color = c.textSecondary,
            )
        }
        PlayButton(48.dp, "Play My station", onPlay, Modifier.padding(end = Space.s), loading = loading)
    }
}
