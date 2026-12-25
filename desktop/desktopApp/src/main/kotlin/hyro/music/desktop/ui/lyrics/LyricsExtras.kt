package hyro.music.desktop.ui.lyrics

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import hyro.music.desktop.data.Found
import hyro.music.desktop.data.KeyStore
import hyro.music.desktop.data.Languages
import hyro.music.desktop.data.LibraryStore
import hyro.music.desktop.data.Lyrics
import hyro.music.desktop.data.Romanized
import hyro.music.desktop.data.Romanizer
import hyro.music.desktop.data.Singing
import hyro.music.desktop.data.SongReader
import hyro.music.desktop.data.SyncFix
import hyro.music.desktop.data.SyncFixes
import hyro.music.desktop.data.Track
import hyro.music.desktop.data.TranslationCache
import hyro.music.desktop.data.TranslationService
import hyro.music.desktop.data.TranslationServices
import hyro.music.desktop.data.allLyrics
import hyro.music.desktop.data.steadyShift
import hyro.music.desktop.data.translate
import hyro.music.desktop.ui.AppState
import hyro.music.desktop.ui.Dialog
import hyro.music.desktop.ui.MenuEntry
import hyro.music.desktop.ui.Route
import hyro.music.desktop.ui.components.HyroIcons
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Romanized text, translations and choosing lines to share. */
@Stable
class LyricsExtras internal constructor(
    private val app: AppState,
    private val store: LibraryStore,
    private val scope: CoroutineScope,
    /** Both are replaced in tests. */
    private val ask: suspend (Track) -> List<Found>? = { allLyrics(it) },
    private val listen: suspend (Track) -> ShortArray? = SongReader::read,
) {
    private val keys = KeyStore(File(store.folder, "keys.bin"))
    private val cache = TranslationCache(File(store.folder, "translations"))

    private val fixes = SyncFixes(File(store.folder, "lyrics-sync.json"))

    /** Lyrics that were refreshed since the app started, by song. */
    private var fresh by mutableStateOf<Map<String, Lyrics>>(emptyMap())
    private var syncing by mutableStateOf<Set<String>>(emptySet())

    /** The song whose lyrics are being moved by hand. */
    private var adjusted by mutableStateOf<String?>(null)

    /** The buttons for moving the lyrics are showing. They belong to one song and go with it. */
    var adjusting: Boolean
        get() = adjusted != null && adjusted == app.player.current?.id
        set(on) {
            adjusted = if (on) app.player.current?.id else null
        }

    /** Counts changes to [keys], which aren't observable themselves. */
    private var keyChanges by mutableIntStateOf(0)

    /** Translations by [name], with one entry for every line of the lyrics. */
    private var translated by mutableStateOf<Map<String, List<String>>>(emptyMap())
    private var hidden by mutableStateOf<Set<String>>(emptySet())
    private var working by mutableStateOf<Set<String>>(emptySet())

    /** The lyrics on screen. */
    private var track by mutableStateOf<Track?>(null)
    private var lyrics by mutableStateOf<Lyrics?>(null)

    /** Lines chosen for sharing, or null when nobody is choosing. */
    var picked by mutableStateOf<Set<Int>?>(null)

    val service: TranslationService get() = serviceNamed(store.settings.translateWith)
    val languageName: String get() = store.settings.translateTo.let { code -> Languages.firstOrNull { it.first == code }?.second ?: code }

    fun serviceNamed(name: String) = TranslationServices.firstOrNull { it.name == name } ?: TranslationServices.first()

    fun hasKey(service: String): Boolean {
        keyChanges
        return keys.get(service) != null
    }

    fun saveKey(service: String, key: String?): Boolean = keys.set(service, key).also { keyChanges++ }

    /** Your own server can work without a key, the others can't. */
    val ready: Boolean get() = if (service.name == "Custom") store.settings.translateAt.isNotBlank() else hasKey(service.name)

    private fun name(lyrics: Lyrics) = store.settings.let { cache.name(lyrics.lines.map { it.text }, it.translateTo, it.translateMode) }

    fun translationOf(lyrics: Lyrics): List<String>? = name(lyrics).takeIf { it !in hidden }?.let { translated[it] }

    fun isTranslating(lyrics: Lyrics) = working.isNotEmpty() && name(lyrics) in working

    /** Called for the lyrics that are on screen. Brings back an earlier translation. */
    suspend fun show(track: Track, lyrics: Lyrics) {
        if (track.id != this.track?.id) picked = null
        this.track = track
        this.lyrics = lyrics
        val name = name(lyrics)
        if (name in translated) return
        val saved = withContext(Dispatchers.IO) { cache.read(name) }?.takeIf { it.size == lyrics.lines.size }
        if (saved != null) translated = translated + (name to saved) else if (store.settings.autoTranslate && ready) translate(lyrics)
    }

    fun translate(lyrics: Lyrics) {
        if (!ready) {
            app.dialog = Dialog.Translation
            return
        }
        val settings = store.settings
        val name = name(lyrics)
        hidden = hidden - name
        if (name in translated || name in working) return
        val service = service
        val language = languageName
        val filled = lyrics.lines.indices.filter { lyrics.lines[it].text.isNotBlank() }
        val texts = filled.map { lyrics.lines[it].text }
        working = working + name
        scope.launch {
            translate(
                texts, settings.translateTo, settings.translateMode, service, keys.get(service.name).orEmpty(),
                settings.translateModels[service.name] ?: service.models.firstOrNull().orEmpty(),
                if (service.name == "Custom") settings.translateAt else service.url,
            ).onSuccess { answer ->
                val lines = MutableList(lyrics.lines.size) { "" }
                filled.forEachIndexed { i, line -> lines[line] = answer[i] }
                translated = translated + (name to lines)
                if (texts.indices.all { answer[it].equals(texts[it], ignoreCase = true) }) app.say("These lyrics are already in $language")
                withContext(Dispatchers.IO) { cache.write(name, lines) }
            }.onFailure { app.say(it.message ?: "Couldn't translate these lyrics") }
            working = working - name
        }
    }

    // --- Keeping in step with the song -----------------------------------------------------------

    /** The source whose timing was set right for this song. */
    fun sourceOf(track: Track): String? = fixes.of(track.id)?.source

    fun refreshed(track: Track): Lyrics? = fresh[track.id]

    /** Milliseconds to show these lyrics later than their own timing says. */
    fun delay(track: Track, lyrics: Lyrics): Int = fixes.delay(track.id, lyrics.source)

    fun isSyncing(track: Track) = track.id in syncing

    private fun fixFor(track: Track, source: String) = fixes.of(track.id)?.takeIf { it.source == source } ?: SyncFix(source)

    /** The song on screen, unless the player has already moved on and the new lyrics are still loading. */
    private val current: Track? get() = track?.takeIf { it.id == app.player.current?.id }

    /** What the user added by hand for the lyrics on screen. */
    val chosenDelay: Int get() = lyrics?.source?.let { source -> current?.let { fixFor(it, source).chosen } } ?: 0

    fun adjust(by: Int) = choose { (it + by).coerceIn(-MostDelay, MostDelay) }

    fun resetAdjust() = choose { 0 }

    private fun choose(change: (Int) -> Int) {
        val track = current ?: return
        val source = lyrics?.source ?: return
        val fix = fixFor(track, source)
        fixes.set(track.id, fix.copy(chosen = change(fix.chosen)))
    }

    /**
     * Fetches the lyrics again from every source and keeps the ones that fit the song best. What fits
     * is heard in the song itself where possible, and otherwise judged by comparing the sources.
     */
    fun refresh(track: Track) {
        if (track.id in syncing) return
        syncing = syncing + track.id
        scope.launch {
            try {
                val heard = async(Dispatchers.Default) { runCatching { listen(track) }.getOrNull()?.let(Singing::changes) }
                val found = ask(track)
                if (found.isNullOrEmpty()) {
                    heard.cancel()
                    app.say(if (found == null) "Couldn't refresh the lyrics. Check your connection." else "No lyrics found for this song")
                    return@launch
                }
                val timed = found.filter { it.timed }
                if (timed.isEmpty()) heard.cancel()
                val (best, delay, sure) = if (timed.isEmpty()) Triple(found.first(), 0, false) else {
                    val sound = heard.await()
                    withContext(Dispatchers.Default) { judge(timed, sound) }
                }
                val lyrics = Lyrics(best.lines, best.source.name)
                app.repo.keepLyrics(track, lyrics)
                // Moving it by hand belonged to the timing before.
                if (best.timed) fixes.set(track.id, SyncFix(best.source.name, found = delay))
                fresh = fresh + (track.id to lyrics)
                app.say(if (sure) "Lyrics synced" else if (best.timed) "Lyrics refreshed. Adjust sync if they're still off." else "Lyrics refreshed")
            } finally {
                syncing = syncing - track.id
            }
        }
    }

    /** Refreshing and moving, for every menu that belongs to the playing song. */
    fun syncMenu(): List<MenuEntry> {
        val playing = app.player.current ?: return emptyList()
        val timed = lyrics?.lines?.firstOrNull()?.timeMs != null && track?.id == playing.id
        return listOfNotNull(
            MenuEntry("Refresh lyrics", HyroIcons.Refresh) { refresh(playing) },
            if (timed) MenuEntry("Adjust sync", HyroIcons.Clock) {
                picked = null
                adjusting = true
            } else null,
        )
    }

    /** What can be done with the lyrics on screen. */
    fun menu(): List<MenuEntry?> {
        val shown = lyrics?.takeIf { it.lines.isNotEmpty() && track?.id == app.player.current?.id }
        val settings = MenuEntry("Lyrics settings", HyroIcons.Settings) {
            app.go(Route.Settings)
        }
        if (shown == null) return syncMenu() + listOf(null, settings)
        val romanized = store.settings.romanized
        val letters = Romanizer.applies(shown.lines.map { it.text })
        return listOfNotNull(
            when {
                !letters -> null
                romanized == Romanized.OFF -> MenuEntry("Show romanized text", HyroIcons.Letters) { store.updateSettings { it.copy(romanized = Romanized.BELOW) } }
                else -> MenuEntry("Hide romanized text", HyroIcons.Letters) { store.updateSettings { it.copy(romanized = Romanized.OFF) } }
            },
            if (translationOf(shown) != null) MenuEntry("Hide translation", HyroIcons.Globe) { hidden = hidden + name(shown) }
            else MenuEntry("Translate lyrics", HyroIcons.Globe) { translate(shown) },
            MenuEntry("Share lyrics", HyroIcons.Picture) {
                adjusting = false
                picked = emptySet()
            },
        ) + listOf(null) + syncMenu() + listOf(null, settings)
    }

    /** Chooses or drops a line. Returns false when there are already enough. */
    fun pick(line: Int): Boolean {
        val now = picked ?: return false
        when {
            line in now -> picked = now - line
            now.size < MostLines -> picked = now + line
            else -> {
                app.say("You can share up to $MostLines lines")
                return false
            }
        }
        return true
    }

    companion object {
        /** As on the phone. */
        const val MostLines = 5

        /** One press of Earlier or Later, in milliseconds. */
        const val Step = 250
        private const val MostDelay = 10_000
    }
}

/** Delays up to this many milliseconds are not noticed, and may be chance. */
private const val Unnoticed = 80

/**
 * Picks the lyrics whose timing the song itself confirms, the best ranked first, with the delay it
 * asks for. Without a clear answer the best ranked ones stay as they are.
 */
internal fun judge(timed: List<Found>, changes: FloatArray?): Triple<Found, Int, Boolean> {
    val first = timed.first()
    if (changes == null) return Triple(first, 0, false)
    val matches = timed.associateWith { found -> Singing.match(changes, if (found.words) found.lines.flatMap { line -> line.words.map { it.fromMs } } else found.starts) }
    for (found in timed) {
        // Lines alone don't replace timing for every word.
        if (first.words && !found.words) continue
        val match = matches[found]
        val delay = when {
            match != null && match.clear -> match.delay
            // Wrong timing rarely fits best just where it already is.
            match != null && match.score >= 2.4f && abs(match.delay) <= Unnoticed -> 0
            // Sources often share one timing, and lines can be heard more clearly than words.
            else -> timed.firstNotNullOfOrNull { other ->
                val heard = matches[other]?.takeIf { it.clear && other !== found } ?: return@firstNotNullOfOrNull null
                steadyShift(found, other)?.takeIf { it.second >= 0.9f }?.let { heard.delay + it.first }
            } ?: continue
        }
        return Triple(found, if (abs(delay) <= Unnoticed) 0 else delay, true)
    }
    return Triple(first, 0, false)
}
