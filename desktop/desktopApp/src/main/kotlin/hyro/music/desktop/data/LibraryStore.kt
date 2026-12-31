package hyro.music.desktop.data

import com.music.innertube.video.MusicVideoMode
import com.music.innertube.video.MusicVideoQuality
import hyro.music.desktop.account.SyncState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.UUID

enum class ThemeMode { DARK, LIGHT }

enum class RepeatMode { OFF, ALL, ONE }

/** Lyrics in Latin letters: under each line, or in its place. */
enum class Romanized(val label: String) { OFF("Off"), BELOW("Below"), INSTEAD("Instead") }

@Serializable
data class Settings(
    val theme: ThemeMode = ThemeMode.DARK,
    /** null follows the Windows "animation effects" setting. */
    val reduceMotion: Boolean? = null,
    val glass: Boolean = true,
    val autoplay: Boolean = true,
    /** When the picture of a music video plays, and how sharp. */
    val video: MusicVideoMode = MusicVideoMode.WIFI_ONLY,
    val videoQuality: MusicVideoQuality = MusicVideoQuality.AUTO,
    val volume: Int = 80,
    val shuffle: Boolean = false,
    val repeat: RepeatMode = RepeatMode.OFF,
    val sidebarWidth: Int = 248,
    val panelOpen: Boolean = false,
    val libraryFolded: Boolean = false,
    val playlistsFolded: Boolean = false,
    /** Plays also count in the account's history. */
    val sendPlays: Boolean = true,
    val recentSearches: List<String> = emptyList(),
    val romanized: Romanized = Romanized.OFF,
    /** Name of the service. Its key is kept apart, encrypted. */
    val translateWith: String = "OpenRouter",
    val translateTo: String = "en",
    val translateMode: TranslateMode = TranslateMode.MEANING,
    /** The chosen model of each service. */
    val translateModels: Map<String, String> = emptyMap(),
    /** Address of the user's own service. */
    val translateAt: String = "",
    val autoTranslate: Boolean = false,
    /** The name others see in Listen Together rooms, and this install's ID there. */
    val togetherName: String = "",
    val togetherDevice: String = "",
    /** The note that Listen Together is in beta has been shown. */
    val togetherBetaSeen: Boolean = false,
    /** Looks for a new version at startup and once a day. */
    val checkUpdates: Boolean = true,
    /** The version the person chose to skip. */
    val skippedUpdate: String = "",
)

@Serializable
data class Library(
    val liked: List<Track> = emptyList(),
    val recent: List<Track> = emptyList(),
    val playlists: List<LocalPlaylist> = emptyList(),
    val saved: List<Collection> = emptyList(),
    val synced: SyncState = SyncState(),
)

/**
 * Likes, history, playlists and settings, kept as two JSON files on this PC.
 * State is read and changed on the UI thread; files are written in the background.
 */
class LibraryStore(private val dir: File, private val scope: CoroutineScope) {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; prettyPrint = true; encodeDefaults = true }
    private val libraryFile = File(dir, "library.json")
    private val settingsFile = File(dir, "settings.json")
    private val writeLock = Any()
    private var pending: Job? = null

    var library by mutableStateOf(read(libraryFile, Library.serializer()) ?: Library())
        private set
    var settings by mutableStateOf(read(settingsFile, Settings.serializer()) ?: Settings())
        private set

    val folder: File get() = dir

    /** Pictures of playlists. */
    val covers = File(dir, "playlist-covers")

    fun updateSettings(change: (Settings) -> Settings) {
        settings = change(settings)
        saveSoon()
    }

    /** Called after a change made by the user, which the account may have to learn about. */
    var onEdit: (() -> Unit)? = null

    private fun updateLibrary(change: (Library) -> Library) {
        sync(change)
        onEdit?.invoke()
    }

    /** A change that comes from the account, or only notes what the account knows. */
    fun sync(change: (Library) -> Library) {
        library = change(library)
        saveSoon()
    }

    fun isLiked(id: String) = library.liked.any { it.id == id }

    /** Returns true when the song is liked afterwards. */
    fun toggleLike(track: Track): Boolean {
        val liked = isLiked(track.id)
        updateLibrary {
            it.copy(liked = if (liked) it.liked.filter { t -> t.id != track.id } else listOf(track) + it.liked)
        }
        return !liked
    }

    fun addRecent(track: Track) = sync {
        it.copy(recent = (listOf(track) + it.recent.filter { t -> t.id != track.id }).take(200))
    }

    fun clearRecent() = sync { it.copy(recent = emptyList()) }

    fun isSaved(id: String) = library.saved.any { it.id == id }

    fun toggleSaved(item: Collection): Boolean {
        val saved = isSaved(item.id)
        updateLibrary {
            it.copy(saved = if (saved) it.saved.filter { c -> c.id != item.id } else listOf(item) + it.saved)
        }
        return !saved
    }

    fun playlist(id: String) = library.playlists.find { it.id == id }

    fun createPlaylist(name: String, tracks: List<Track> = emptyList()): LocalPlaylist {
        val playlist = LocalPlaylist(UUID.randomUUID().toString(), name.trim(), tracks.distinctBy { it.id })
        updateLibrary { it.copy(playlists = listOf(playlist) + it.playlists) }
        return playlist
    }

    fun renamePlaylist(id: String, name: String) = editPlaylist(id) { it.copy(name = name.trim()) }

    fun deletePlaylist(id: String) {
        updateLibrary { it.copy(playlists = it.playlists.filter { p -> p.id != id }) }
        tidyCovers()
    }

    /** Gives a playlist a [picture] of its own, or takes it away. */
    fun setCover(id: String, picture: ByteArray?) {
        val name = picture?.let(::keepCover)
        editPlaylist(id) { it.copy(cover = name) }
        tidyCovers()
    }

    /** Writes a picture and returns its name. The same picture always gets the same name. */
    fun keepCover(picture: ByteArray): String {
        val name = MessageDigest.getInstance("SHA-256").digest(picture).take(12).joinToString("") { "%02x".format(it) } + ".jpg"
        covers.mkdirs()
        val temp = File(covers, "$name.tmp")
        temp.writeBytes(picture)
        Files.move(temp.toPath(), File(covers, name).toPath(), StandardCopyOption.REPLACE_EXISTING)
        return name
    }

    /** The address of a playlist's own picture, for [ArtLoader]. */
    fun coverOf(playlist: LocalPlaylist): String? = playlist.cover?.let { ArtLoader.address(File(covers, it)) }

    /** Deletes pictures no playlist uses. */
    fun tidyCovers() {
        // A library that couldn't be read was set aside, and still needs its pictures.
        if (dir.list().orEmpty().any { it.startsWith("library.unreadable") }) return
        val used = library.playlists.mapNotNullTo(HashSet()) { it.cover }
        covers.listFiles().orEmpty().forEach { if (it.name !in used) it.delete() }
    }

    /** Returns how many songs were new to the playlist. */
    fun addToPlaylist(id: String, tracks: List<Track>): Int {
        val known = playlist(id)?.tracks.orEmpty().mapTo(HashSet()) { it.id }
        val new = tracks.filter { known.add(it.id) }
        if (new.isNotEmpty()) editPlaylist(id) { it.copy(tracks = it.tracks + new) }
        return new.size
    }

    fun removeFromPlaylist(id: String, trackId: String) =
        editPlaylist(id) { it.copy(tracks = it.tracks.filter { t -> t.id != trackId }) }

    private fun editPlaylist(id: String, change: (LocalPlaylist) -> LocalPlaylist) = updateLibrary {
        it.copy(playlists = it.playlists.map { p -> if (p.id == id) change(p) else p })
    }

    fun addSearch(query: String) {
        val q = query.trim().ifEmpty { return }
        updateSettings { s ->
            s.copy(recentSearches = (listOf(q) + s.recentSearches.filter { !it.equals(q, true) }).take(10))
        }
    }

    private fun saveSoon() {
        pending?.cancel()
        pending = scope.launch {
            delay(400)
            val l = library
            val s = settings
            launch(Dispatchers.IO) { write(l, s) }
        }
    }

    /** Keeps a copy of the library as it is now. An earlier copy is never replaced. */
    fun backUp(name: String) {
        flush()
        val copy = File(dir, name)
        if (libraryFile.exists() && !copy.exists()) runCatching { Files.copy(libraryFile.toPath(), copy.toPath()) }
    }

    /** Writes right away; called when the window closes. */
    fun flush() {
        pending?.cancel()
        write(library, settings)
    }

    private fun write(library: Library, settings: Settings) = synchronized(writeLock) {
        runCatching {
            dir.mkdirs()
            replace(libraryFile, json.encodeToString(Library.serializer(), library))
            replace(settingsFile, json.encodeToString(Settings.serializer(), settings))
        }.onFailure { System.err.println("Could not save library: ${it.message}") }
    }

    /** Writes a temp file first, so a crash halfway never leaves a broken library. */
    private fun replace(file: File, text: String) {
        val temp = File(dir, file.name + ".tmp")
        temp.writeText(text)
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    private fun <T> read(file: File, serializer: KSerializer<T>): T? {
        if (!file.exists()) return null
        return runCatching { json.decodeFromString(serializer, file.readText()) }.getOrElse {
            // Keep the unreadable file so nothing is lost, then start clean.
            runCatching {
                Files.move(
                    file.toPath(),
                    File(dir, "${file.nameWithoutExtension}.unreadable-${System.currentTimeMillis()}.json").toPath(),
                )
            }
            null
        }
    }

    companion object {
        fun defaultDir(): File {
            System.getProperty("hyro.data.dir")?.let { return File(it) }
            val home = System.getProperty("user.home")
            val os = System.getProperty("os.name").lowercase()
            return when {
                "win" in os && "darwin" !in os -> File(System.getenv("APPDATA") ?: "$home/AppData/Roaming", "Hyro Music")
                "mac" in os -> File(home, "Library/Application Support/Hyro Music")
                else -> File(System.getenv("XDG_DATA_HOME") ?: "$home/.local/share", "hyro-music")
            }
        }
    }
}
