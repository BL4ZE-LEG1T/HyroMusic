package hyro.music.desktop.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import hyro.music.desktop.data.Collection
import hyro.music.desktop.data.Kind
import hyro.music.desktop.data.Library
import hyro.music.desktop.data.LocalPlaylist
import hyro.music.desktop.data.Romanized
import hyro.music.desktop.data.ThemeMode
import hyro.music.desktop.data.Track
import hyro.music.desktop.data.songCount
import hyro.music.desktop.data.summary
import hyro.music.desktop.theme.Corner
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.theme.Space
import hyro.music.desktop.ui.AppState
import hyro.music.desktop.ui.Dialog
import com.music.innertube.video.MusicVideoMode
import hyro.music.desktop.ui.LocalApp
import hyro.music.desktop.ui.video.VideoQualities
import hyro.music.desktop.ui.video.videoQualityName
import hyro.music.desktop.ui.MenuEntry
import hyro.music.desktop.ui.Route
import hyro.music.desktop.ui.components.Art
import hyro.music.desktop.ui.components.CardGap
import hyro.music.desktop.ui.components.CellRow
import hyro.music.desktop.ui.components.CircleBtn
import hyro.music.desktop.ui.components.Collage
import hyro.music.desktop.ui.components.CoverCard
import hyro.music.desktop.ui.components.Glyph
import hyro.music.desktop.ui.components.HyroIcons
import hyro.music.desktop.ui.components.IconBtn
import hyro.music.desktop.ui.components.IconTile
import hyro.music.desktop.ui.components.MediaCard
import hyro.music.desktop.ui.components.Message
import hyro.music.desktop.ui.components.Page
import hyro.music.desktop.ui.components.SectionHeader
import hyro.music.desktop.ui.components.Segmented
import hyro.music.desktop.ui.components.TextBtn
import hyro.music.desktop.ui.components.TextInput
import hyro.music.desktop.ui.components.TrackRow
import hyro.music.desktop.ui.components.bleed
import hyro.music.desktop.ui.components.cardColumns
import hyro.music.desktop.ui.components.cardGrid
import hyro.music.desktop.ui.components.columnsFor
import hyro.music.desktop.ui.components.contextMenu
import hyro.music.desktop.ui.components.coverShadow
import hyro.music.desktop.ui.components.rememberLoad
import hyro.music.desktop.ui.components.tap
import hyro.music.desktop.ui.shell.localPlaylistMenu
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import hyro.music.desktop.update.Updater
import java.awt.Desktop

private enum class Sort(val label: String) { RECENT("Recent"), TITLE("A to Z") }

// Everything in your library counts: what you saved, and what comes with songs you liked or put in a playlist.

internal fun Library.allSongs(): List<Track> = (liked + playlists.flatMap { it.tracks }).distinctBy { it.id }

internal fun Library.allArtists(): List<Collection> {
    val fromSongs = allSongs().flatMap { it.artists }.mapNotNull { a -> a.id?.let { Collection(Kind.ARTIST, it, a.name, "Artist") } }
    return (saved.filter { it.kind == Kind.ARTIST } + fromSongs).distinctBy { it.id }.distinctBy { it.title.lowercase() }
}

internal fun Library.allAlbums(): List<Collection> {
    val fromSongs = allSongs().mapNotNull { t ->
        if (t.albumId == null || t.album == null) null else Collection(Kind.ALBUM, t.albumId, t.album, t.artists.firstOrNull()?.name ?: "Album", t.thumb)
    }
    return (saved.filter { it.kind == Kind.ALBUM } + fromSongs).distinctBy { it.id }
}

@Composable
fun RecentlyAddedScreen() {
    val app = LocalApp.current
    val saved = app.store.library.saved
    Page("Recently added", actions = { CircleBtn(HyroIcons.Clock, "History", { app.go(Route.History) }) }) { width ->
        if (saved.isEmpty()) item {
            Nothing(
                HyroIcons.Library, "Nothing saved yet", "Open an album, artist or playlist and press + at the top.", "Browse music",
            ) { app.go(Route.Search) }
        }
        cardGrid(saved, width, "saved")
    }
}

/** How many of your songs each artist sings on, by lowercase name. */
internal fun Library.songsByArtist(): Map<String, Int> =
    allSongs().flatMap { song -> song.artists.map { it.name.lowercase() }.distinct() }.groupingBy { it }.eachCount()

/** The heading a name belongs under: its first letter, or # for anything else. */
internal fun initial(name: String): String = name.trim().firstOrNull()?.takeIf { it.isLetter() }?.uppercase() ?: "#"

/** Names in order under their letters, with # at the end. */
internal fun byInitial(items: List<Collection>): List<Pair<String, List<Collection>>> =
    items.sortedBy { it.title.trim().lowercase() }.groupBy { initial(it.title) }.toList().sortedWith(compareBy({ it.first == "#" }, { it.first }))

/** Who made an album. Its second line can also carry the year. */
internal val Collection.madeBy: String get() = subtitle.substringBefore(" · ")

private enum class AlbumSort(val label: String) { RECENT("Recent"), TITLE("A to Z"), ARTIST("Artist") }

/** Pictures for browsing, or names under their letters for finding someone. */
@Composable
fun ArtistsScreen() {
    val app = LocalApp.current
    val library = app.store.library
    val artists = remember(library) { library.allArtists() }
    val songs = remember(library) { library.songsByArtist() }
    var sort by rememberSaveable { mutableStateOf(Sort.RECENT) }
    var filter by remember { mutableStateOf(TextFieldValue()) }
    val shown = remember(artists, filter.text) { artists.matching(filter.text) }
    fun count(artist: Collection) = songs[artist.title.lowercase()]?.let(::songCount) ?: "Saved"
    Page("Artists") { width ->
        if (artists.isEmpty()) return@Page nothingSaved(app, HyroIcons.Person, "No artists yet")
        item("controls") { Controls(width, "Filter artists", filter, { filter = it }) { Segmented(Sort.entries, sort, Sort::label, { sort = it }) } }
        if (shown.isEmpty()) return@Page noMatch(filter.text)
        if (sort == Sort.RECENT) {
            val columns = columnsFor(width, 148.dp, CardGap)
            itemsIndexed(shown.chunked(columns), key = { _, cells -> cells.first().id }) { _, cells ->
                CellRow(cells, columns, CardGap, Modifier.padding(bottom = Space.l)) { _, item ->
                    key(item.id) { MediaCard(withPicture(app, item), Modifier.weight(1f), note = count(item)) }
                }
            }
        } else {
            val columns = columnsFor(width, 260.dp, Space.m)
            byInitial(shown).forEach { (letter, group) ->
                item("letter $letter") { SectionHeader(letter, Modifier.padding(top = Space.xs)) }
                itemsIndexed(group.chunked(columns), key = { _, cells -> "name ${cells.first().id}" }) { _, cells ->
                    CellRow(cells, columns, Space.m, Modifier.padding(bottom = Space.s)) { _, item ->
                        key(item.id) { ArtistRow(app, withPicture(app, item), count(item), Modifier.weight(1f)) }
                    }
                }
                item("after $letter") { Spacer(Modifier.height(Space.m)) }
            }
        }
    }
}

@Composable
private fun ArtistRow(app: AppState, artist: Collection, note: String, modifier: Modifier) {
    val c = HyroTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Row(
        modifier.clip(Corner.card).background(if (hovered) c.raised else c.surface).contextMenu { app.menuFor(artist) }
            .tap(source, Corner.card, "${artist.title}, $note") { app.open(artist) }.padding(Space.s),
        Arrangement.spacedBy(Space.sm), Alignment.CenterVertically,
    ) {
        Art(artist.thumb, 120, Modifier.size(48.dp), Corner.round, HyroIcons.Person)
        Column(Modifier.weight(1f)) {
            Text(artist.title, style = HyroTheme.type.headline, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(note, style = HyroTheme.type.caption, color = c.textSecondary, maxLines = 1)
        }
    }
}

@Composable
fun AlbumsScreen() {
    val app = LocalApp.current
    val library = app.store.library
    val albums = remember(library) { library.allAlbums() }
    var sort by rememberSaveable { mutableStateOf(AlbumSort.RECENT) }
    var filter by remember { mutableStateOf(TextFieldValue()) }
    val shown = remember(albums, sort, filter.text) {
        val found = albums.matching(filter.text)
        when (sort) {
            AlbumSort.RECENT -> found
            AlbumSort.TITLE -> found.sortedBy { it.title.lowercase() }
            AlbumSort.ARTIST -> found.sortedWith(compareBy({ it.madeBy.lowercase() }, { it.title.lowercase() }))
        }
    }
    Page("Albums") { width ->
        if (albums.isEmpty()) return@Page nothingSaved(app, HyroIcons.Album, "No albums yet")
        item("controls") { Controls(width, "Filter albums", filter, { filter = it }) { Segmented(AlbumSort.entries, sort, AlbumSort::label, { sort = it }) } }
        if (shown.isEmpty()) return@Page noMatch(filter.text)
        cardGrid(shown, width, "album")
    }
}

private fun List<Collection>.matching(text: String) =
    text.trim().let { wanted -> if (wanted.isEmpty()) this else filter { it.title.contains(wanted, ignoreCase = true) || it.subtitle.contains(wanted, ignoreCase = true) } }

private fun LazyListScope.nothingSaved(app: AppState, icon: ImageVector, title: String) =
    item("empty") { Nothing(icon, title, "They show up here when you like songs, or save something with +.", "Find music", app::focusSearch) }

private fun LazyListScope.noMatch(text: String) = item("no match") {
    Text("Nothing in your library matches \u201C${text.trim()}\u201D.", Modifier.padding(top = Space.m), HyroTheme.colors.textSecondary, style = HyroTheme.type.body)
}

/** How to sort on the left, and a field that narrows the page down on the right. */
@Composable
private fun Controls(width: Dp, hint: String, filter: TextFieldValue, onFilter: (TextFieldValue) -> Unit, sorting: @Composable () -> Unit) {
    val c = HyroTheme.colors
    Row(Modifier.fillMaxWidth().padding(bottom = Space.l), Arrangement.spacedBy(Space.m), Alignment.CenterVertically) {
        sorting()
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.width(if (width < 640.dp) 168.dp else 240.dp).height(36.dp).background(c.surface, Corner.control).padding(horizontal = 10.dp),
            Arrangement.spacedBy(Space.s), Alignment.CenterVertically,
        ) {
            Glyph(HyroIcons.Search, c.textSecondary, 16.dp)
            TextInput(filter, onFilter, hint, Modifier.weight(1f))
            if (filter.text.isNotEmpty()) IconBtn(HyroIcons.Close, "Clear the filter", { onFilter(TextFieldValue()) }, size = 24.dp, iconSize = 12.dp)
        }
    }
}

/** Songs only carry artist names, so pictures are looked up as cards scroll into view, a few at a time. */
private val PictureSlots = Semaphore(4)

@Composable
private fun withPicture(app: AppState, artist: Collection): Collection {
    if (artist.thumb != null) return artist
    val found = rememberLoad("picture/${artist.id}") { PictureSlots.withPermit { app.repo.artist(artist.id) }.map { it.item.thumb } }
    return artist.copy(thumb = found.state?.getOrNull())
}

@Composable
fun SongsScreen() {
    val app = LocalApp.current
    var sort by rememberSaveable { mutableStateOf(Sort.RECENT) }
    val library = app.store.library
    val songs = remember(library, sort) { library.allSongs().let { if (sort == Sort.TITLE) it.sortedBy { t -> t.title.lowercase() } else it } }
    Page("Songs") { width ->
        if (songs.isEmpty()) {
            item { Nothing(HyroIcons.Note, "No songs yet", "Songs you like or add to a playlist show up here.", "Find songs", app::focusSearch) }
            return@Page
        }
        item("controls") {
            Row(Modifier.fillMaxWidth().padding(bottom = Space.m), verticalAlignment = Alignment.CenterVertically) {
                PlayAndShuffle("all songs", songs)
                Spacer(Modifier.weight(1f))
                if (width > 640.dp) Text(songs.summary(), Modifier.padding(end = Space.m), HyroTheme.colors.textSecondary, style = HyroTheme.type.caption)
                Segmented(Sort.entries, sort, Sort::label, { sort = it }, segment = 72.dp)
            }
        }
        itemsIndexed(songs, key = { _, t -> t.id }) { i, t ->
            TrackRow(t, { app.player.play(songs, i) }, Modifier.animateItem().bleed(), showAlbum = width > 700.dp, divider = i > 0)
        }
    }
}

@Composable
fun DownloadedScreen() {
    val app = LocalApp.current
    Page("Downloaded") {
        item { Nothing(HyroIcons.Download, "Downloads are coming soon", "For now, songs play over the internet.", "Go to Home") { app.go(Route.Home) } }
    }
}

@Composable
private fun Nothing(icon: ImageVector, title: String, text: String, action: String, onAction: () -> Unit) =
    Box(Modifier.fillMaxWidth(), Alignment.Center) { Message(icon, title, text, action = action, onAction = onAction) }

/** Liked songs and playlists made here first, then the ones saved from the catalog. */
@Composable
fun PlaylistsScreen() {
    val app = LocalApp.current
    val library = app.store.library
    val saved = library.saved.filter { it.kind == Kind.PLAYLIST }
    Page("Playlists", actions = { CircleBtn(HyroIcons.Plus, "Create a playlist", { app.dialog = Dialog.NewPlaylist() }) }) { width ->
        if (library.playlists.isEmpty() && saved.isEmpty() && library.liked.isEmpty()) {
            item {
                Nothing(HyroIcons.Playlist, "Create your first playlist", if (app.sync.active) "Playlists you create here show up on your phone too." else "Playlists are stored on this PC.", "Create playlist") { app.dialog = Dialog.NewPlaylist() }
            }
            return@Page
        }
        val columns = cardColumns(width)
        // null stands for Liked songs.
        val mine = (if (library.liked.isEmpty()) emptyList() else listOf<LocalPlaylist?>(null)) + library.playlists
        if (saved.isNotEmpty() && mine.isNotEmpty()) item("mine") { SectionHeader("Yours") }
        itemsIndexed(mine.chunked(columns)) { _, cells ->
            CellRow(cells, columns, CardGap, Modifier.padding(bottom = Space.l)) { _, playlist ->
                if (playlist == null) LikedCard(app, Modifier.weight(1f)) else PlaylistCard(app, playlist, Modifier.weight(1f))
            }
        }
        if (saved.isNotEmpty()) {
            if (mine.isNotEmpty()) item("saved") { SectionHeader("Saved") }
            cardGrid(saved, width, "saved")
        }
    }
}

@Composable
private fun LikedCard(app: AppState, modifier: Modifier) {
    val liked = app.store.library.liked
    CoverCard(
        "Liked songs", songCount(liked.size), modifier,
        menu = {
            listOf(
                MenuEntry("Play", HyroIcons.Play) { app.player.play(liked) },
                MenuEntry("Shuffle", HyroIcons.Shuffle) { app.player.playShuffled(liked) },
            )
        },
        onPlay = { app.player.play(liked) }, onClick = { app.go(Route.Liked) },
    ) { IconTile(HyroIcons.HeartFilled, it) }
}

@Composable
private fun PlaylistCard(app: AppState, playlist: LocalPlaylist, modifier: Modifier) = CoverCard(
    playlist.name, songCount(playlist.tracks.size), modifier, menu = { app.localPlaylistMenu(playlist) },
    onPlay = { app.player.play(playlist.tracks) }.takeIf { playlist.tracks.isNotEmpty() }, onClick = { app.go(Route.LocalPlaylist(playlist.id)) },
) { Collage(playlist.tracks, it.coverShadow()) }

@Composable
fun SettingsScreen() {
    val app = LocalApp.current
    val settings = app.store.settings
    val c = HyroTheme.colors
    Page("Settings") { _ ->
        if (app.account.supported) item("account") { AccountGroup(app) }
        if (app.linked?.group != null) item("devices") { LinkedGroup(app) }
        item("look") {
            Group("Appearance") {
                Setting("Theme", "Dark is pure black, which saves power on OLED screens.", first = true) {
                    Pick(listOf(ThemeMode.DARK to "Dark", ThemeMode.LIGHT to "Light"), settings.theme) { mode ->
                            app.store.updateSettings { it.copy(theme = mode) }
                        }
                }
                val glass = app.glass
                val glassNote = when {
                    !settings.glass || glass.available -> "The sidebar, player and menus blur what is behind them. Turn this off on slow laptops."
                    !glass.windowsAllows -> "Off for now, because Transparency effects are off in Windows settings."
                    else -> "Off for now, because this PC is drawing without a graphics card."
                }
                Setting("Glass effects", glassNote) {
                    Pick(listOf(true to "On", false to "Off"), settings.glass) { value ->
                            app.store.updateSettings { it.copy(glass = value) }
                            if (value) glass.insist()
                        }
                }
                Setting("Animations", "Windows follows the Animation effects switch in Windows settings.") {
                    Pick(listOf(null to "Windows", false to "On", true to "Off"), settings.reduceMotion) { value ->
                            app.store.updateSettings { it.copy(reduceMotion = value) }
                        }
                }
            }
        }
        item("playback") {
            Group("Playback") {
                Setting("Keep playing", "Adds similar songs when the queue reaches its last song.", first = true) {
                    Pick(listOf(true to "On", false to "Off"), settings.autoplay) { value ->
                            app.store.updateSettings { it.copy(autoplay = value) }
                        }
                }
                Setting("Video", "Shows the video for songs that have one, only while it is on screen. Wi-Fi only skips connections Windows marks as metered.") {
                    Pick(listOf(MusicVideoMode.ALWAYS to "Always", MusicVideoMode.WIFI_ONLY to "Wi-Fi only", MusicVideoMode.OFF to "Off"), settings.video) { value ->
                            app.store.updateSettings { it.copy(video = value) }
                        }
                }
                if (settings.video != MusicVideoMode.OFF) Setting("Video quality", "Auto goes up to 1080p, and stays at 480p on a metered connection.") {
                    Pick(VideoQualities.map { it to videoQualityName(it) }, settings.videoQuality) { value ->
                            app.store.updateSettings { it.copy(videoQuality = value) }
                        }
                }
            }
        }
        item("lyrics") {
            Group("Lyrics") {
                Setting("Romanized text", "Writes Hindi, Punjabi, Japanese, Korean, Chinese and Cyrillic lyrics in Latin letters.", first = true) {
                    Pick(Romanized.entries.map { it to it.label }, settings.romanized) { value -> app.store.updateSettings { it.copy(romanized = value) } }
                }
                val ready = app.lyrics.ready
                Setting("Translation", if (ready) "Into ${app.lyrics.languageName}, by ${app.lyrics.service.name}." else "Works with your own key for a translation service, as on the phone.") {
                    TextBtn(if (ready) "Change" else "Set up", { app.dialog = Dialog.Translation }, label = "Set up translation")
                }
                if (ready) Setting("Translate automatically", "Translates every song whose lyrics you open. This uses your plan with ${app.lyrics.service.name}.") {
                    Pick(listOf(true to "On", false to "Off"), settings.autoTranslate) { value ->
                            app.store.updateSettings { it.copy(autoTranslate = value) }
                        }
                }
            }
        }
        item("data") {
            Group("Your data") {
                Setting("History", if (app.sync.active) "This comes from your account, so a cleared history returns at the next sync." else "${songCount(app.store.library.recent.size)} played on this PC.", first = true) {
                    TextBtn("Clear history", { app.store.clearRecent(); app.say("History cleared") }, enabled = app.store.library.recent.isNotEmpty())
                }
                Setting("Library files", if (app.sync.active) "A copy of your library and your settings, kept on this PC." else "Likes, playlists and settings are stored on this PC only.") {
                    TextBtn("Open folder", {
                        runCatching { app.store.flush(); Desktop.getDesktop().open(app.store.folder) }
                            .onFailure { app.say("Couldn't open ${app.store.folder}") }
                    })
                }
            }
        }
        app.updater?.let { updater -> item("updates") { UpdateGroup(app, updater) } }
        item("keys") {
            Group("Keyboard shortcuts") {
                AppState.Shortcuts.forEachIndexed { i, (what, keys) ->
                    Row(Modifier.fillMaxWidth().rowLine(i == 0, c.border).padding(horizontal = 18.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(what, Modifier.weight(1f), style = HyroTheme.type.body)
                        Text(
                            keys, style = HyroTheme.type.footnote, color = c.textSecondary,
                            modifier = Modifier.border(1.dp, c.borderStrong, Corner.small).padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

/** The phone that logged this PC in, and the other devices in its group. */
@Composable
private fun UpdateGroup(app: AppState, updater: Updater) {
    val state = updater.state
    Group("About and updates") {
        Setting(
            "Hyro Music ${updater.current ?: "(development build)"}",
            when (state) {
                Updater.State.Idle -> "Updates come from Hyro Music's releases on GitHub."
                Updater.State.Checking -> "Checking for updates"
                Updater.State.UpToDate -> "This is the newest version."
                is Updater.State.Available -> "Version ${state.update.version} is available."
                is Updater.State.Downloading -> "Downloading version ${state.update.version}, ${(updater.progress * 100).toInt()}%"
                is Updater.State.Ready -> "Version ${state.update.version} is ready to install."
                is Updater.State.Installing -> "Closing to install version ${state.update.version}"
                is Updater.State.Failed -> state.message
            } + if (updater.source.isTest) " Test source: ${updater.source.name}." else "",
            first = true,
        ) {
            when (state) {
                is Updater.State.Available, is Updater.State.Downloading, is Updater.State.Ready ->
                    TextBtn(if (state is Updater.State.Downloading) "Show" else "Show update", { app.dialog = Dialog.Update }, primary = state !is Updater.State.Downloading)
                else -> TextBtn("Check for updates", updater::check, enabled = !updater.busy)
            }
        }
        Setting("Check automatically", "Looks for a new version when Hyro starts and once a day. Nothing is installed without asking.") {
            Pick(listOf(true to "On", false to "Off"), app.store.settings.checkUpdates) { value ->
                app.store.updateSettings { it.copy(checkUpdates = value) }
            }
        }
    }
}

@Composable
private fun LinkedGroup(app: AppState) {
    val linked = app.linked ?: return
    val group = linked.group ?: return
    LaunchedEffect(group) { linked.refresh() }
    Group("Linked devices") {
        val devices = linked.devices
        when {
            devices == null && linked.error != null -> Setting("Couldn't load your devices", linked.error.orEmpty(), first = true) { TextBtn("Try again", linked::refresh) }
            devices == null -> Setting("Linked devices", "Loading…", first = true) {}
            else -> devices.forEachIndexed { i, device ->
                val mine = device.id == linked.me
                val kind = if (mine) "This PC" else if (device.kind == "phone") "Phone" else "Computer"
                Setting(device.name, "$kind, ${lastActive(device.seen, mine)}", first = i == 0) {
                    if (!mine) TextBtn("Log out", { app.dialog = Dialog.RemoveDevice(device.id, device.name) }, label = "Log out ${device.name}")
                }
            }
        }
    }
}

/** "active now", "active 5 min ago", "active 3 days ago". */
internal fun lastActive(seen: Long?, mine: Boolean, now: Long = System.currentTimeMillis()): String {
    if (mine) return "active now"
    val minutes = (now - (seen ?: return "not active yet")).coerceAtLeast(0) / 60_000
    return when {
        minutes < 2 -> "active now"
        minutes < 60 -> "active $minutes min ago"
        minutes < 48 * 60 -> "active ${minutes / 60} h ago"
        else -> "active ${minutes / (24 * 60)} days ago"
    }
}

@Composable
private fun AccountGroup(app: AppState) {
    val account = app.account
    val profile = account.profile
    Group("Account") {
        when {
            account.signingIn -> Setting("Signing in", "Finish in the Google window that just opened.", first = true) { TextBtn("Cancel", account::cancelSignIn) }
            profile == null -> Setting(
                "YouTube Music", "Sign in with the Google account you use in Hyro Music on your phone. You type your password on Google's own page.",
                first = true,
            ) { TextBtn("Sign in with Google", account::signIn, primary = true) }
            account.expired -> Setting(
                profile.name, "Google ended this session. Sign in again to see your account." + (account.ended?.let { "\nWhy: $it" } ?: ""), first = true,
            ) {
                TextBtn("Sign in again", account::signIn, primary = true)
                TextBtn("Sign out", { app.dialog = Dialog.SignOut })
            }
            else -> Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), Arrangement.spacedBy(Space.m), Alignment.CenterVertically,
            ) {
                Art(profile.avatar, 120, Modifier.size(48.dp), Corner.round, HyroIcons.Person)
                Column(Modifier.weight(1f)) {
                    Text(profile.name, style = HyroTheme.type.headline)
                    Text(
                        listOfNotNull(profile.email, syncNote(app)).joinToString("\n"),
                        Modifier.padding(top = 2.dp), HyroTheme.colors.textSecondary, style = HyroTheme.type.caption,
                    )
                }
                TextBtn("Sync now", app.sync::syncNow, enabled = app.sync.active && !app.sync.running, label = "Sync now")
                TextBtn("Sign out", { app.dialog = Dialog.SignOut })
            }
        }
        // Signing in by scanning a code with the phone, where Google's own page isn't needed.
        if ((profile == null || account.expired) && !account.signingIn && app.phoneLogin?.available == true) Setting(
            "Log in with your phone", "Scan a QR code with Hyro Music on your phone. Your password never leaves your phone.",
        ) { TextBtn("Show QR code", { app.dialog = Dialog.Phone }, primary = profile == null) }
        if (profile != null && !account.expired) Setting("Save plays to your account", "Songs you listen to here show up in your YouTube Music history.") {
            Pick(listOf(true to "On", false to "Off"), app.store.settings.sendPlays) { value ->
                    app.store.updateSettings { it.copy(sendPlays = value) }
                }
        }
    }
}

@Composable
private fun syncNote(app: AppState): String {
    val sync = app.sync
    // Keeps "minutes ago" honest while the page stays open.
    var minute by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            minute++
        }
    }
    val last = sync.lastSync
    return when {
        sync.running -> "Syncing your library"
        !sync.active -> "Waiting for a connection to sync"
        sync.incomplete -> "Some changes couldn't be synced. They'll be tried again."
        last == null -> "Not synced yet"
        else -> minute.let { (System.currentTimeMillis() - last) / 60_000 }.let { if (it < 1) "Synced just now" else if (it == 1L) "Synced 1 minute ago" else "Synced $it minutes ago" }
    }
}

/** A small grey title over rounded rows, like iOS Settings. */
@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    val c = HyroTheme.colors
    val shape = Corner.card
    Column(Modifier.padding(bottom = 28.dp).widthIn(max = 820.dp)) {
        Text(title, Modifier.padding(start = 18.dp, bottom = 8.dp), style = HyroTheme.type.headline, color = c.textSecondary)
        Column(Modifier.fillMaxWidth().background(c.surface, shape).border(1.dp, c.border, shape)) { content() }
    }
}

/** A choice between a few values, in one segmented control. */
@Composable
private fun <T> Pick(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    val names = options.toMap()
    // Every part as wide as the longest name needs.
    val segment = (options.maxOf { it.second.length } * 8 + 28).coerceAtLeast(56).dp
    Segmented(options.map { it.first }, selected, { names.getValue(it) }, onSelect, segment = segment)
}

/** A thin line between rows, starting where their text does. */
private fun Modifier.rowLine(first: Boolean, color: Color): Modifier = if (first) this else drawBehind {
    drawLine(color, Offset(18.dp.toPx(), 0f), Offset(size.width, 0f), 1.dp.toPx())
}

@Composable
private fun Setting(title: String, text: String, first: Boolean = false, control: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().rowLine(first, HyroTheme.colors.border).padding(horizontal = 18.dp, vertical = 14.dp), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = HyroTheme.type.headline)
            Text(text, Modifier.padding(top = 2.dp), style = HyroTheme.type.caption, color = HyroTheme.colors.textSecondary)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { control() }
    }
}
