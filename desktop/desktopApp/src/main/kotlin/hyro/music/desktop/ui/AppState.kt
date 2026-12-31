package hyro.music.desktop.ui

import androidx.compose.ui.graphics.ImageBitmap
import hyro.music.desktop.together.TogetherSession
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import hyro.music.desktop.account.AccountManager
import hyro.music.desktop.account.Handoff
import hyro.music.desktop.account.LibrarySync
import hyro.music.desktop.account.LinkedDevices
import hyro.music.desktop.account.PhoneLogin
import hyro.music.desktop.data.Collection
import hyro.music.desktop.data.Kind
import hyro.music.desktop.data.LibraryStore
import hyro.music.desktop.data.Media
import hyro.music.desktop.data.Mood
import hyro.music.desktop.data.MusicRepository
import hyro.music.desktop.data.SearchTab
import hyro.music.desktop.data.Section
import hyro.music.desktop.data.Track
import hyro.music.desktop.data.songCount
import hyro.music.desktop.download.Downloads
import com.music.innertube.video.MusicVideoMode
import hyro.music.desktop.player.PlayerController
import hyro.music.desktop.player.video.SongVersions
import hyro.music.desktop.player.video.VideoController
import hyro.music.desktop.player.video.VideoState
import hyro.music.desktop.ui.components.GlassState
import hyro.music.desktop.ui.components.HyroIcons
import hyro.music.desktop.ui.lyrics.LyricsExtras
import hyro.music.desktop.update.Updater
import hyro.music.desktop.ui.video.versionMenu
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection

sealed interface Route {
    data object Home : Route
    data object Search : Route
    data object Library : Route
    data object Playlists : Route
    data object New : Route
    data object Radio : Route
    data object Artists : Route
    data object Albums : Route
    data object Songs : Route
    data object Downloaded : Route
    data class DownloadedList(val id: String) : Route
    data object Settings : Route
    data object Together : Route
    data object Liked : Route
    data object History : Route
    data class Album(val id: String) : Route
    data class Artist(val id: String) : Route
    data class Playlist(val id: String) : Route
    data class LocalPlaylist(val id: String) : Route
    data class Items(val section: Section) : Route
    data class MoodPage(val mood: Mood) : Route
}

data class NavEntry(val uid: Int, val route: Route)

class Navigator {
    private var nextUid = 1
    private var entries by mutableStateOf(listOf(NavEntry(0, Route.Home)))
    private var index by mutableIntStateOf(0)

    val current: NavEntry get() = entries[index]
    val canGoBack: Boolean get() = index > 0
    val canGoForward: Boolean get() = index < entries.lastIndex
    val uids: Set<Int> get() = entries.mapTo(HashSet()) { it.uid }

    fun go(route: Route) {
        if (route == current.route) return
        val kept = (entries.take(index + 1) + NavEntry(nextUid++, route)).takeLast(50)
        index = 0
        entries = kept
        index = kept.lastIndex
    }

    fun back() { if (canGoBack) index-- }
    fun forward() { if (canGoForward) index++ }

    /** Leaves pages that no longer exist, such as a deleted playlist. */
    fun drop(route: Route) {
        val kept = entries.filter { it.route != route }.ifEmpty { listOf(NavEntry(nextUid++, Route.Home)) }
        val target = (index - entries.take(index + 1).count { it.route == route }).coerceIn(kept.indices)
        index = 0
        entries = kept
        index = target
    }
}

/** With [enabled] off it only tells something, and can't be clicked. */
class MenuEntry(val label: String, val icon: ImageVector, val enabled: Boolean = true, val action: () -> Unit)

/** null entries draw a divider. */
class OpenMenu(val at: Offset, val entries: List<MenuEntry?>)

sealed interface Dialog {
    data class NewPlaylist(val tracks: List<Track> = emptyList()) : Dialog
    data class Rename(val id: String, val name: String) : Dialog
    data class Delete(val id: String, val name: String, val inAccount: Boolean) : Dialog
    class CropCover(val playlistId: String, val picture: ImageBitmap) : Dialog
    data class AddToPlaylist(val tracks: List<Track>) : Dialog
    /** [name] is null for every download. [item] is the album or playlist that goes with its songs. */
    data class RemoveDownloads(val name: String?, val ids: Set<String>, val item: Collection? = null) : Dialog
    data object SignOut : Dialog
    data object Phone : Dialog
    data object TogetherBeta : Dialog
    data object TogetherReport : Dialog
    data class RemoveDevice(val id: String, val name: String) : Dialog
    data object Translation : Dialog
    data object Update : Dialog
    data class FindVideo(val track: Track) : Dialog
    data class ShareLyrics(val track: Track, val text: String) : Dialog
}

enum class PanelTab(val label: String) { QUEUE("Queue"), LYRICS("Lyrics"), NOW_PLAYING("Now playing") }

/** Everything the window needs besides audio and files: where you are and what is open. */
class AppState(
    val store: LibraryStore,
    val repo: MusicRepository,
    val player: PlayerController,
    val account: AccountManager,
    val sync: LibrarySync,
    internal val scope: CoroutineScope,
    /** "Log in with your phone"; null where the app is put together without it. */
    val phoneLogin: PhoneLogin? = null,
    /** "Linked devices"; null where the app is put together without it. */
    val linked: LinkedDevices? = null,
    /** "Continue on desktop" and faster library sync. */
    val handoff: Handoff? = null,
    /** Listen Together rooms. */
    val together: TogetherSession? = null,
    /** New versions; null where the app is put together without it. */
    val updater: Updater? = null,
    /** Music videos; null where the app is put together without them. */
    val video: VideoController? = null,
    /** Converting songs to their video and back; null where the app is put together without it. */
    val versions: SongVersions? = null,
    /** Songs kept on this PC; null where the app is put together without them. */
    val downloads: Downloads? = null,
) {
    val nav = Navigator()
    var menu by mutableStateOf<OpenMenu?>(null)

    /** Where the last menu was, for one that follows from what was clicked in it. */
    var menuPlace = Offset.Zero
    var dialog by mutableStateOf<Dialog?>(null)
    var toast by mutableStateOf<String?>(null)
        private set
    private var toastJob: Job? = null

    val pill = PillState()
    val glass = GlassState()

    /** Whether panels, menus and the player are drawn as glass right now. */
    val showsGlass: Boolean get() = store.settings.glass && glass.available
    val page = PageState()

    /** Taken from the current cover. Null for black-and-white art, which adds no glow. */
    var coverColor by mutableStateOf<Color?>(null)

    /** The sidebar's width while it is being dragged. */
    var sidebarDrag by mutableStateOf<Int?>(null)
    val pillShown: Boolean get() = player.current != null && !pill.closed

    var expanded by mutableStateOf(false)

    /** Nobody sees a minimized window, so nothing in it has to move. */
    var minimized by mutableStateOf(false)

    /** Now Playing or the full-screen video hide everything behind them, which then isn't drawn. */
    var nowPlayingCovers by mutableStateOf(false)
    var videoCovers by mutableStateOf(false)

    /** The music video over the whole screen. */
    var videoFull by mutableStateOf(false)
    val lyrics = LyricsExtras(this, store, scope)
    var panelTab by mutableStateOf(PanelTab.QUEUE)

    /** In small windows the panel covers the page, so it starts closed there. */
    var isNarrow by mutableStateOf(false)
    private var narrowPanelOpen by mutableStateOf(false)
    val panelOpen: Boolean get() = if (isNarrow) narrowPanelOpen else store.settings.panelOpen

    var query by mutableStateOf(TextFieldValue())
        private set
    var searchTab by mutableStateOf(SearchTab.ALL)
    val searchFocus = FocusRequester()
    var searchField: LayoutCoordinates? = null

    /** Set by Ctrl + F until the search page has shown its field. */
    var wantsSearch by mutableStateOf(false)

    /** Set by text fields and sliders while they have focus, so shortcuts leave their keys alone. */
    var typing by mutableStateOf(false)
    var arrowsTaken by mutableStateOf(false)

    fun go(route: Route) {
        expanded = false
        narrowPanelOpen = false
        nav.go(route)
    }

    fun open(item: Collection) = go(
        when (item.kind) {
            Kind.ALBUM -> Route.Album(item.id)
            Kind.ARTIST -> Route.Artist(item.id)
            Kind.PLAYLIST -> Route.Playlist(item.id)
        },
    )

    fun openOrPlay(item: Media) = when (item) {
        is Track -> player.play(listOf(item))
        is Collection -> open(item)
    }

    fun say(message: String) {
        toastJob?.cancel()
        toast = message
        toastJob = scope.launch {
            delay(2200)
            toast = null
        }
    }

    fun showPill() {
        pill.closed = false
        pill.closedOn = null
    }

    /** X on the player: pauses and puts it away. The queue stays. */
    fun closePill() {
        expanded = false
        videoFull = false
        pill.closedOn = player.queue.entries.getOrNull(player.queue.index)?.uid
        if (player.engine.isPlaying.value) player.engine.pause()
        pill.closed = true
    }

    /** Space and the media key. With the player closed they always mean play. */
    fun playOrPause() {
        // A song that finished loading after X reports itself as playing while it is held paused.
        val heldPaused = pill.closed && player.engine.isPlaying.value
        showPill()
        if (heldPaused) player.engine.resume() else player.toggle()
    }

    /** The picture that shows for [track], if it is the song playing now and has one on screen. */
    fun videoOf(track: Track): VideoState? =
        video?.state?.takeIf { it.showing && track.id == player.current?.id && it.videoId == player.playing?.id }

    /** Opens the video over the whole screen, or closes it. Says why when there is none. */
    fun toggleVideo() {
        val song = player.playing ?: return
        when {
            videoFull -> videoFull = false
            video?.state?.expected == true || video?.mayHaveVideo(song) == true -> {
                showPill()
                videoFull = true
            }
            else -> say(if (store.settings.video == MusicVideoMode.OFF) "Video is off in Settings" else "No video to show for this song")
        }
    }

    fun setPanel(open: Boolean) {
        if (isNarrow) narrowPanelOpen = open else store.updateSettings { it.copy(panelOpen = open) }
    }

    /** Opens the panel on [tab], or closes it when that tab is already showing. */
    fun togglePanel(tab: PanelTab) {
        val showing = panelOpen && panelTab == tab
        panelTab = tab
        setPanel(!showing)
    }

    fun search(value: TextFieldValue) {
        val changed = value.text != query.text
        query = value
        if (changed && value.text.isNotBlank()) go(Route.Search)
    }

    fun searchFor(text: String) {
        search(TextFieldValue(text, TextRange(text.length)))
        go(Route.Search)
    }

    fun focusSearch() {
        go(Route.Search)
        query = query.copy(selection = TextRange(0, query.text.length))
        wantsSearch = true
    }

    /** Loads the songs behind a card, then hands them to [use]. */
    fun withTracks(item: Collection, use: (List<Track>) -> Unit) {
        scope.launch {
            repo.tracksOf(item)
                .onSuccess { if (it.isEmpty()) say("No songs found in ${item.title}") else use(it) }
                .onFailure { say("Couldn't load ${item.title}. Check your connection.") }
        }
    }

    /** Like [withTracks], with every song of a long playlist. */
    fun withAllTracks(item: Collection, use: (List<Track>) -> Unit) {
        scope.launch {
            repo.allTracksOf(item)
                .onSuccess { if (it.isEmpty()) say("No songs found in ${item.title}") else use(it) }
                .onFailure { say("Couldn't load ${item.title}. Check your connection.") }
        }
    }

    fun play(item: Media) = when (item) {
        is Track -> player.play(listOf(item))
        is Collection -> withTracks(item) { player.play(it) }
    }

    fun startRadio(track: Track) {
        scope.launch {
            repo.radio(track.id)
                .onSuccess { player.play(listOf(track) + it); say("Radio started from ${track.title}") }
                .onFailure { say("Couldn't start radio. Check your connection.") }
        }
    }

    /** A station around an artist starts from their best known song. */
    fun startRadio(artist: Collection) = withTracks(artist) { startRadio(it.first()) }

    /** True while My station is being put together. */
    var mixing by mutableStateOf(false)
        private set

    /** Mixes the radios of a few songs you like and played lately, different every time. */
    fun startMix() {
        if (mixing) return
        val library = store.library
        val seeds = (library.liked.shuffled().take(3) + library.recent.take(12).shuffled()).distinctBy { it.id }.take(5)
        if (seeds.isEmpty()) return
        mixing = true
        scope.launch {
            val radios = seeds.map { async { repo.radio(it.id).getOrNull().orEmpty() } }.awaitAll()
            mixing = false
            if (radios.all { it.isEmpty() }) return@launch say("Couldn't start My station. Check your connection.")
            player.play(blend(seeds, radios))
            say("My station started")
        }
    }

    fun toggleLike(track: Track) =
        say(if (store.toggleLike(track)) "Added to liked songs" else "Removed from liked songs")

    fun toggleSaved(item: Collection) =
        say(if (store.toggleSaved(item)) "Saved to library" else "Removed from library")

    fun menuFor(item: Media, extra: List<MenuEntry> = emptyList()): List<MenuEntry?> = when (item) {
        is Track -> listOf(
            MenuEntry("Play", HyroIcons.Play) { player.play(listOf(item)) },
            MenuEntry("Play next", HyroIcons.Playlist) { player.playNext(listOf(item)); say("Plays next") },
            MenuEntry("Add to queue", HyroIcons.Plus) { player.addToQueue(listOf(item)); say("Added to queue") },
            MenuEntry("Start radio", HyroIcons.Radio) { startRadio(item) },
            null,
            if (store.isLiked(item.id)) MenuEntry("Remove from liked songs", HyroIcons.HeartFilled) { toggleLike(item) }
            else MenuEntry("Like", HyroIcons.Heart) { toggleLike(item) },
            MenuEntry("Add to playlist", HyroIcons.Library) { dialog = Dialog.AddToPlaylist(listOf(item)) },
        ) + downloadMenu(item) + versionMenu(this, scope, item) + extra + listOfNotNull(
            item.artists.firstOrNull { it.id != null }
                ?.let { a -> MenuEntry("Go to artist", HyroIcons.Person) { go(Route.Artist(a.id!!)) } },
            item.albumId?.let { id -> MenuEntry("Go to album", HyroIcons.Album) { go(Route.Album(id)) } },
            MenuEntry("Copy link", HyroIcons.Link) { copyLink("watch?v=${item.id}") },
        )

        is Collection -> listOf(
            MenuEntry("Play", HyroIcons.Play) { play(item) },
            MenuEntry("Shuffle", HyroIcons.Shuffle) { withTracks(item) { player.playShuffled(it) } },
            MenuEntry("Play next", HyroIcons.Playlist) {
                withTracks(item) { player.playNext(it); say("${songCount(it.size)} up next") }
            },
            MenuEntry("Add to queue", HyroIcons.Plus) {
                withTracks(item) { player.addToQueue(it); say("Added ${songCount(it.size)} to queue") }
            },
            null,
            MenuEntry("Open", HyroIcons.Album) { open(item) },
            if (store.isSaved(item.id)) MenuEntry("Remove from library", HyroIcons.Check) { toggleSaved(item) }
            else MenuEntry("Save to library", HyroIcons.Library) { toggleSaved(item) },
        ) + downloadMenu(item) + listOf(
            MenuEntry("Copy link", HyroIcons.Link) {
                copyLink(
                    when (item.kind) {
                        Kind.PLAYLIST -> "playlist?list="
                        Kind.ARTIST -> "channel/"
                        Kind.ALBUM -> "browse/"
                    } + item.id,
                )
            },
        )
    }

    private fun copyLink(path: String) {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection("https://music.youtube.com/$path"), null)
        say("Link copied")
    }

    /** Closes the topmost open layer. Returns false when there is nothing to close. */
    fun escape(): Boolean {
        when {
            menu != null -> menu = null
            dialog != null -> dialog = null
            account.error != null -> account.clearError()
            lyrics.picked != null -> lyrics.picked = null
            lyrics.adjusting -> lyrics.adjusting = false
            videoFull -> videoFull = false
            expanded -> expanded = false
            isNarrow && narrowPanelOpen -> narrowPanelOpen = false
            else -> return false
        }
        return true
    }

    /** Shortcuts for the whole window. Runs before focused controls see the key. */
    fun onKey(event: KeyEvent): Boolean {
        val key = event.key
        // Swallow the release too, or a focused button would still react to Space.
        if (event.type != KeyEventType.KeyDown) {
            return key == Key.Spacebar && !typing && menu == null && dialog == null
        }
        val ctrl = event.isCtrlPressed || event.isMetaPressed
        if (key == Key.Escape) return escape()
        if (dialog != null) return false
        if (ctrl && key == Key.F) {
            menu = null
            focusSearch()
            return true
        }
        if (typing || menu != null) return false
        when {
            event.isAltPressed && key == Key.DirectionLeft -> nav.back()
            event.isAltPressed && key == Key.DirectionRight -> nav.forward()
            ctrl && key == Key.DirectionLeft -> player.previous()
            ctrl && key == Key.DirectionRight -> player.next()
            ctrl && key == Key.DirectionUp -> player.changeVolume(player.volume + 5)
            ctrl && key == Key.DirectionDown -> player.changeVolume(player.volume - 5)
            ctrl && key == Key.Comma -> go(Route.Settings)
            ctrl || event.isAltPressed -> return false
            key == Key.Spacebar || key == Key.MediaPlayPause -> playOrPause()
            key == Key.MediaNext -> player.next()
            key == Key.MediaPrevious -> player.previous()
            key == Key.DirectionLeft && !arrowsTaken -> player.seekBy(-5000)
            key == Key.DirectionRight && !arrowsTaken -> player.seekBy(5000)
            key == Key.M -> player.toggleMute()
            key == Key.S -> player.toggleShuffle()
            key == Key.R -> player.cycleRepeat()
            key == Key.L -> player.current?.let { toggleLike(it) }
            key == Key.F || key == Key.F11 -> toggleVideo()
            key == Key.Q -> togglePanel(PanelTab.QUEUE)
            key == Key.E -> if (player.current != null) { showPill(); expanded = !expanded }
            else -> return false
        }
        return true
    }

    companion object {
        val Shortcuts = listOf(
            "Play or pause" to "Space",
            "Back or forward 5 seconds" to "Left / Right",
            "Previous or next song" to "Ctrl + Left / Right",
            "Volume" to "Ctrl + Up / Down",
            "Mute" to "M",
            "Shuffle" to "S",
            "Repeat" to "R",
            "Like the current song" to "L",
            "Show the queue" to "Q",
            "Open Now Playing" to "E",
            "Full-screen video" to "F or F11",
            "Search" to "Ctrl + F",
            "Page back or forward" to "Alt + Left / Right",
            "Settings" to "Ctrl + ,",
            "Close a menu, dialog or Now Playing" to "Esc",
        )
    }
}

/** Takes turns: each seed song first, then one song from each radio at a time, never the same song twice. */
internal fun blend(seeds: List<Track>, radios: List<List<Track>>): List<Track> {
    val longest = radios.maxOfOrNull { it.size } ?: 0
    return (seeds + (0 until longest).flatMap { i -> radios.mapNotNull { it.getOrNull(i) } }).distinctBy { it.id }
}

val LocalApp = staticCompositionLocalOf<AppState> { error("AppState is missing") }
