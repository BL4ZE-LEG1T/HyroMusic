package hyro.music.desktop.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import hyro.music.desktop.data.LocalPlaylist
import hyro.music.desktop.ui.pickCover
import hyro.music.desktop.ui.components.Glyph
import hyro.music.desktop.ui.components.PlaylistCover
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import hyro.music.desktop.data.ArtistRef
import hyro.music.desktop.data.Collection
import hyro.music.desktop.data.Kind
import hyro.music.desktop.data.Section
import hyro.music.desktop.data.Track
import hyro.music.desktop.data.summary
import hyro.music.desktop.download.DownloadedList
import hyro.music.desktop.theme.Corner
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.theme.Space
import hyro.music.desktop.ui.AppState
import hyro.music.desktop.ui.DownloadBtn
import hyro.music.desktop.ui.LocalApp
import hyro.music.desktop.ui.MenuEntry
import hyro.music.desktop.ui.Route
import hyro.music.desktop.ui.components.Art
import hyro.music.desktop.ui.components.CircleBtn
import hyro.music.desktop.ui.components.Collage
import hyro.music.desktop.ui.components.HyroIcons
import hyro.music.desktop.ui.components.IconTile
import hyro.music.desktop.ui.components.LoadFailed
import hyro.music.desktop.ui.components.Message
import hyro.music.desktop.ui.components.Page
import hyro.music.desktop.ui.components.RowsSkeleton
import hyro.music.desktop.ui.components.SectionHeader
import hyro.music.desktop.ui.components.Skeleton
import hyro.music.desktop.ui.components.TextBtn
import hyro.music.desktop.ui.components.TrackRow
import hyro.music.desktop.ui.components.bleed
import hyro.music.desktop.ui.components.coverShadow
import hyro.music.desktop.ui.components.loadMore
import hyro.music.desktop.ui.components.rememberLoad
import hyro.music.desktop.ui.components.shelf
import hyro.music.desktop.ui.components.tap
import hyro.music.desktop.ui.shell.MoreButton
import hyro.music.desktop.ui.shell.localPlaylistMenu

/** Cover, name, and Play and Shuffle at the top of album, artist and playlist pages. */
@Composable
private fun Header(
    title: String, info: String, width: Dp, tracks: List<Track>, artists: List<ArtistRef> = emptyList(), cover: @Composable (Modifier) -> Unit,
) {
    val app = LocalApp.current
    val c = HyroTheme.colors
    val small = width < 720.dp
    Row(Modifier.padding(bottom = Space.l), Arrangement.spacedBy(if (small) Space.l else Space.xl), Alignment.CenterVertically) {
        cover(Modifier.size(if (small) 168.dp else 232.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = HyroTheme.type.largeTitle, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (artists.isNotEmpty()) {
                Row(Modifier.padding(top = Space.xs)) {
                    artists.forEachIndexed { i, artist ->
                        if (i > 0) Text(", ", style = HyroTheme.type.title, color = c.textSecondary)
                        ArtistLink(artist) { app.go(Route.Artist(it)) }
                    }
                }
            }
            Text(info, Modifier.padding(top = Space.xs), c.textSecondary, style = HyroTheme.type.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (tracks.isNotEmpty()) PlayAndShuffle(title, tracks, Modifier.padding(top = Space.l))
        }
    }
}

@Composable
internal fun PlayAndShuffle(title: String, tracks: List<Track>, modifier: Modifier = Modifier) {
    val app = LocalApp.current
    Row(modifier, Arrangement.spacedBy(Space.sm)) {
        TextBtn("Play", { app.player.play(tracks) }, Modifier.width(128.dp), icon = HyroIcons.Play, primary = true, label = "Play $title")
        TextBtn("Shuffle", { app.player.playShuffled(tracks) }, Modifier.width(128.dp), icon = HyroIcons.Shuffle, label = "Shuffle $title")
    }
}

/** Save and "..." for something from the online catalog. Empty while the page loads. */
@Composable
private fun CollectionActions(app: AppState, item: Collection?, tracks: List<Track> = emptyList()) {
    if (item == null) return
    DownloadBtn(app, item.title, tracks, item)
    val saved = app.store.isSaved(item.id)
    CircleBtn(if (saved) HyroIcons.Check else HyroIcons.Plus, if (saved) "Remove from library" else "Save to library", { app.toggleSaved(item) })
    MoreButton(app, "More for ${item.title}", round = true) { app.menuFor(item) }
}

@Composable
private fun ArtistLink(artist: ArtistRef, open: (String) -> Unit) {
    val c = HyroTheme.colors
    val id = artist.id ?: return Text(artist.name, style = HyroTheme.type.title, color = c.textSecondary)
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Text(
        artist.name, style = HyroTheme.type.title, color = if (hovered) c.textPrimary else c.textSecondary,
        modifier = Modifier.tap(source, Corner.small, "Open ${artist.name}") { open(id) },
    )
}

@Composable
private fun HeaderSkeleton(width: Dp) {
    Row(Modifier.padding(bottom = Space.l), Arrangement.spacedBy(Space.xl), Alignment.CenterVertically) {
        Skeleton(Modifier.size(if (width < 720.dp) 168.dp else 232.dp), Corner.card)
        Column(Modifier.weight(1f)) {
            Skeleton(Modifier.fillMaxWidth(0.4f).height(34.dp))
            Skeleton(Modifier.padding(top = 14.dp).fillMaxWidth(0.25f).height(14.dp))
            Skeleton(Modifier.padding(top = 24.dp).size(170.dp, 44.dp), Corner.control)
        }
    }
}

/** Songs with covers, or numbered on an album, where every cover would be the same. Wide windows add the album name. */
private fun LazyListScope.trackTable(
    tracks: List<Track>,
    width: Dp,
    numbered: Boolean = false,
    menu: (Track) -> List<MenuEntry> = { emptyList() },
) {
    itemsIndexed(tracks, key = { _, t -> "track/${t.id}" }) { i, track ->
        val app = LocalApp.current
        TrackRow(
            track, { app.player.play(tracks, i) }, Modifier.animateItem().bleed(), number = if (numbered) i + 1 else null,
            showAlbum = !numbered && width > 700.dp, showArt = !numbered, divider = i > 0, extraMenu = menu(track),
        )
    }
}

private fun LazyListScope.gap() = item("gap") { Spacer(Modifier.height(36.dp)) }

@Composable
fun AlbumScreen(id: String) {
    val app = LocalApp.current
    val load = rememberLoad(id) { app.repo.album(id) }
    val item = load.state?.getOrNull()?.item
    Page(name = item?.title.orEmpty(), actions = { CollectionActions(app, item, load.state?.getOrNull()?.tracks.orEmpty()) }) { width ->
        val state = load.state
        when {
            state == null -> item { HeaderSkeleton(width); RowsSkeleton(6) }
            state.isFailure -> app.downloads?.list(id)?.let { downloaded(it, width) } ?: item { LoadFailed("this album", load.retry) }
            else -> {
                val album = state.getOrThrow()
                item("header") {
                    val year = album.item.subtitle.substringAfterLast(" · ", "").takeIf { it.toIntOrNull() != null }
                    Header(
                        album.item.title, listOfNotNull(year, album.tracks.summary()).joinToString(" · "), width, album.tracks, album.artists,
                    ) { Art(album.item.thumb, 400, it.coverShadow(), Corner.card, HyroIcons.Album) }
                }
                trackTable(album.tracks, width, numbered = true)
                gap()
                album.more.forEachIndexed { i, s -> shelf(s, width, "more $i") }
            }
        }
    }
}

@Composable
fun ArtistScreen(id: String) {
    val app = LocalApp.current
    val load = rememberLoad(id) { app.repo.artist(id) }
    val item = load.state?.getOrNull()?.item
    Page(name = item?.title.orEmpty(), actions = { CollectionActions(app, item) }) { width ->
        val state = load.state
        when {
            state == null -> item { HeaderSkeleton(width); RowsSkeleton(5) }
            state.isFailure -> item { LoadFailed("this artist", load.retry) }
            else -> {
                val artist = state.getOrThrow()
                item("header") {
                    Header(
                        artist.item.title, artist.listeners ?: "Artist", width, artist.songs,
                    ) { Art(artist.item.thumb, 400, it.coverShadow(CircleShape), CircleShape, HyroIcons.Person) }
                }
                if (artist.songs.isNotEmpty()) {
                    item("songs") { SectionHeader("Top songs") }
                    itemsIndexed(artist.songs.take(5), key = { _, t -> "top/${t.id}" }) { i, t ->
                        TrackRow(t, { app.player.play(artist.songs, i) }, Modifier.bleed(), number = i + 1, showAlbum = width > 700.dp, divider = i > 0)
                    }
                    gap()
                }
                artist.sections.forEachIndexed { i, s -> shelf(s, width, "section $i") }
            }
        }
    }
}

@Composable
fun PlaylistScreen(id: String) {
    val app = LocalApp.current
    val load = rememberLoad(id) { app.repo.playlist(id) }
    val item = load.state?.getOrNull()?.item
    Page(name = item?.title.orEmpty(), actions = { CollectionActions(app, item, load.state?.getOrNull()?.tracks.orEmpty()) }) { width ->
        val state = load.state
        when {
            state == null -> item { HeaderSkeleton(width); RowsSkeleton(6) }
            state.isFailure -> app.downloads?.list(id)?.let { downloaded(it, width) } ?: item { LoadFailed("this playlist", load.retry) }
            else -> {
                val playlist = state.getOrThrow()
                item("header") {
                    Header(
                        playlist.item.title, playlist.item.subtitle, width, playlist.tracks,
                    ) { Art(playlist.item.thumb, 400, it.coverShadow(), Corner.card, HyroIcons.Playlist) }
                }
                trackTable(playlist.tracks, width)
                loadMore(playlist.continuation) { load.update(app.repo.extendPlaylist(id, playlist)) }
                if (playlist.related.isNotEmpty()) {
                    gap()
                    shelf(Section("You might also like", playlist.related), width, "related")
                }
            }
        }
    }
}

/** The copy that is kept with a download, for when there is no internet. */
private fun LazyListScope.downloaded(list: DownloadedList, width: Dp) {
    val album = list.item.kind == Kind.ALBUM
    item("header") {
        Header(list.item.title, list.tracks.summary(), width, list.tracks) {
            Art(list.item.thumb, 400, it.coverShadow(), Corner.card, if (album) HyroIcons.Album else HyroIcons.Playlist)
        }
    }
    trackTable(list.tracks, width, numbered = album)
}

@Composable
fun DownloadedListScreen(id: String) {
    val app = LocalApp.current
    val list = app.downloads?.list(id)
    Page(
        name = list?.item?.title.orEmpty(),
        actions = {
            if (list != null) {
                DownloadBtn(app, list.item.title, list.tracks, list.item)
                MoreButton(app, "More for ${list.item.title}", round = true) { app.menuFor(list.item) }
            }
        },
    ) { width ->
        if (list == null) item { Message(HyroIcons.Download, "This download is gone", "It was removed from this PC.") } else downloaded(list, width)
    }
}

@Composable
fun LocalPlaylistScreen(id: String) {
    val app = LocalApp.current
    val playlist = app.store.playlist(id)
    Page(
        name = playlist?.name.orEmpty(),
        actions = {
            if (playlist != null) {
                DownloadBtn(app, playlist.name, playlist.tracks)
                MoreButton(app, "More for ${playlist.name}", round = true) { app.localPlaylistMenu(playlist) }
            }
        },
    ) { width ->
        if (playlist == null) {
            item { Message(HyroIcons.Playlist, "This playlist is gone", "It was deleted from this PC.") }
            return@Page
        }
        item("header") {
            Header(playlist.name, playlist.tracks.summary(), width, playlist.tracks) { OwnCover(app, playlist, it) }
        }
        if (playlist.tracks.isEmpty()) {
            item {
                Box(Modifier.fillMaxWidth(), Alignment.Center) {
                    Message(
                        HyroIcons.Playlist, "Add the first song", "Find a song, right-click it and choose Add to playlist.",
                        action = "Find songs", onAction = app::focusSearch,
                    )
                }
            }
        } else {
            trackTable(playlist.tracks, width) { t ->
                listOf(MenuEntry("Remove from playlist", HyroIcons.Trash) { app.store.removeFromPlaylist(id, t.id) })
            }
        }
    }
}

/** The cover of the person's own playlist. A click changes its picture. */
@Composable
private fun OwnCover(app: AppState, playlist: LocalPlaylist, modifier: Modifier) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val focused by source.collectIsFocusedAsState()
    val text = if (playlist.cover == null) "Add a picture" else "Change picture"
    val shown by animateFloatAsState(if (hovered || focused) 1f else 0f, HyroTheme.motion.fast())
    Box(modifier.tap(source, Corner.card, text) { app.pickCover(playlist.id) }) {
        PlaylistCover(playlist, Modifier.fillMaxSize().coverShadow())
        if (shown > 0f) Column(
            Modifier.fillMaxSize().graphicsLayer { alpha = shown }.background(Color.Black.copy(alpha = 0.55f), Corner.card),
            Arrangement.spacedBy(Space.s, Alignment.CenterVertically), Alignment.CenterHorizontally,
        ) {
            Glyph(HyroIcons.Picture, Color.White, 26.dp)
            Text(text, style = HyroTheme.type.headline, color = Color.White)
        }
    }
}

@Composable
fun LikedScreen() {
    val app = LocalApp.current
    val liked = app.store.library.liked
    Page(name = "Liked songs", actions = { DownloadBtn(app, "Liked songs", liked) }) { width ->
        item("header") { Header("Liked songs", liked.summary(), width, liked) { IconTile(HyroIcons.HeartFilled, it) } }
        if (liked.isEmpty()) {
            item {
                Box(Modifier.fillMaxWidth(), Alignment.Center) {
                    Message(
                        HyroIcons.Heart, "Like a song to keep it here", "Press L while a song plays, or click the heart next to its title.",
                        action = "Find songs", onAction = app::focusSearch,
                    )
                }
            }
        } else {
            trackTable(liked, width)
        }
    }
}

@Composable
fun HistoryScreen() {
    val app = LocalApp.current
    // A snapshot, so playing a song from here doesn't move rows under the pointer.
    val recent = remember { app.store.library.recent }
    Page(name = "History") { width ->
        item("header") { Header("History", recent.summary(), width, recent) { IconTile(HyroIcons.Clock, it) } }
        if (recent.isEmpty()) item { NoHistory() } else trackTable(recent, width)
    }
}

@Composable
private fun NoHistory() {
    Box(Modifier.fillMaxWidth(), Alignment.Center) {
        Message(HyroIcons.Clock, "No history yet", "Songs you play show up here.")
    }
}
