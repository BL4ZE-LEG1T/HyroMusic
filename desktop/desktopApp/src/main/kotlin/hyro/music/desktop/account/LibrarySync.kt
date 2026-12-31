package hyro.music.desktop.account

import hyro.music.desktop.player.PlayerController
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import hyro.music.desktop.data.Collection
import hyro.music.desktop.data.Kind
import hyro.music.desktop.data.Library
import hyro.music.desktop.data.LibraryStore
import hyro.music.desktop.data.LocalPlaylist
import hyro.music.desktop.data.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.security.MessageDigest

/** The library inside the account. Every call either does all of its work or throws. */
interface RemoteLibrary {
    class Offline(cause: Throwable? = null) : Exception("No connection", cause)

    /** The session is no longer accepted. */
    class Refused : Exception("Session refused")

    /** YouTube doesn't take this picture. */
    class PictureRefused : Exception("Picture refused")

    /** [cover] is the address of a picture the person chose. Without [coverKnown] YouTube didn't say whether there is one. */
    class OwnPlaylist(val id: String, val name: String, val cover: String? = null, val coverKnown: Boolean = cover != null)

    /** A null list means YouTube gave no clear answer, which is not the same as an empty one. */
    class Saved(val albums: List<Collection>?, val artists: List<Collection>?, val playlists: List<Collection>?, val own: List<OwnPlaylist>?)

    suspend fun likes(): List<Track>
    suspend fun like(trackId: String, liked: Boolean)
    suspend fun saved(): Saved
    suspend fun save(kind: Kind, id: String, saved: Boolean)
    suspend fun tracks(playlistId: String): List<Track>
    suspend fun createPlaylist(name: String): String
    suspend fun renamePlaylist(playlistId: String, name: String)
    suspend fun deletePlaylist(playlistId: String)
    suspend fun setCover(playlistId: String, picture: ByteArray)
    suspend fun removeCover(playlistId: String)

    /** Null when it can't be fetched right now. */
    suspend fun picture(url: String): ByteArray?
    suspend fun addTrack(playlistId: String, trackId: String)
    suspend fun removeTracks(playlistId: String, trackIds: Set<String>)
    suspend fun history(): List<Track>
    suspend fun registerPlay(trackId: String)
}

/**
 * Keeps the library on this PC and the one in the account the same, in both directions. Changes made
 * here are sent shortly after; changes from other devices are fetched at the start and now and then.
 * The rules for what may be removed are in [mergeFromAccount]. State changes happen on the UI thread.
 */
class LibrarySync(
    private val store: LibraryStore,
    private val remote: RemoteLibrary,
    private val scope: CoroutineScope,
    /** The account has to be checked again. */
    private val onRefused: () -> Unit = {},
    private val say: (String) -> Unit = {},
    private val pause: Long = 250,
    private val now: () -> Long = System::currentTimeMillis,
) {
    var running by mutableStateOf(false)
        private set
    var lastSync by mutableStateOf<Long?>(null)
        private set

    /** Some changes did not go through. They are tried again next time. */
    var incomplete by mutableStateOf(false)
        private set
    var active by mutableStateOf(false)
        private set

    private val turn = Mutex()
    private var timer: Job? = null
    private var sending: Job? = null

    /** When things were removed from here, for as long as YouTube may still show them. */
    private val removedAt = HashMap<String, Long>()

    /** Refused by YouTube for a reason that won't change, such as a video that no longer exists. */
    private val hopeless = HashSet<String>()

    fun start(account: String) {
        val before = store.library.synced.account
        if (before == null) store.backUp(BeforeSync)
        // Another account's likes must never end up in this one.
        if (before != null && before != account) forgetAccount()
        store.sync { it.copy(synced = it.synced.copy(account = account)) }
        active = true
        store.onEdit = ::sendSoon
        timer?.cancel()
        timer = scope.launch {
            while (true) {
                syncAll()
                delay(Every)
            }
        }
    }

    /** [forget] takes the account's things off this PC; nothing changes in the account itself. */
    fun stop(forget: Boolean) {
        active = false
        store.onEdit = null
        timer?.cancel()
        sending?.cancel()
        running = false
        incomplete = false
        lastSync = null
        if (forget) forgetAccount()
    }

    private fun forgetAccount() {
        removedAt.clear()
        hopeless.clear()
        store.sync { l ->
            Library(
                liked = l.liked.filter { it.id !in l.synced.likes },
                playlists = l.playlists.filter { it.remoteId == null },
                saved = l.saved.filter { it.id !in l.synced.saved },
            )
        }
        store.tidyCovers()
    }

    /** Adds what is listened to here to the account's history. */
    fun follow(player: PlayerController) {
        val reporter = PlayReporter { id -> scope.launch { runCatching { remote.registerPlay(id) } } }
        scope.launch {
            while (true) {
                delay(1000)
                if (!active || !store.settings.sendPlays) continue
                val entry = player.queue.entries.getOrNull(player.queue.index)
                reporter.tick(entry?.uid, entry?.track?.id, player.engine.isPlaying.value, player.engine.positionMs.value, 1000)
            }
        }
    }

    /** Looks for changes from other devices, unless that happened a moment ago. */
    fun refresh() {
        if (active && !running && now() - (lastSync ?: 0) > 5 * 60_000) scope.launch { syncAll() }
    }

    fun syncNow() {
        if (active) scope.launch { syncAll() }
    }

    /** A change made here has been sent to the account. */
    var onSentHere: () -> Unit = {}

    private fun sendSoon() {
        sending?.cancel()
        // Only the waiting can be cancelled: a change on its way is finished first.
        sending = scope.launch {
            delay(1200)
            scope.launch {
                attempt { send() }
                // The change is in YouTube Music now: the other devices can fetch it.
                onSentHere()
                // Looking again soon after means a later change on the phone is recognized as one.
                delay(Confirm)
                if (active && sending?.isActive != true && now() - (lastSync ?: 0) >= Confirm) syncAll()
            }
        }
    }

    internal suspend fun syncAll() = attempt {
        val first = store.library.synced.let { it.likes.all.isEmpty() && it.saved.all.isEmpty() && it.playlists.isEmpty() }
        // Fetching first means only what is really missing gets sent.
        fetch()
        val sent = send()
        if (first && sent > 0) say("Added $sent ${if (sent == 1) "item" else "items"} from this PC to your account")
    }

    private suspend fun attempt(work: suspend () -> Unit) = turn.withLock {
        if (!active) return@withLock
        running = true
        incomplete = false
        try {
            work()
            lastSync = now()
        } catch (e: CancellationException) {
            throw e
        } catch (_: RemoteLibrary.Refused) {
            incomplete = true
            onRefused()
        } catch (_: Exception) {
            incomplete = true
        } finally {
            running = false
        }
    }

    // --- From the account ----------------------------------------------------------------------

    private fun justRemoved(kind: String): Set<String> {
        removedAt.values.removeAll { now() - it > 10 * 60_000 }
        return removedAt.keys.filter { it.startsWith("$kind/") }.mapTo(HashSet()) { it.substringAfter('/') }
    }

    private suspend fun fetch() {
        val likes = remote.likes()
        update { l -> mergeFromAccount(l.liked, likes, l.synced.likes, justRemoved("like"), Track::id).let { l.copy(liked = it.items, synced = l.synced.copy(likes = it.known)) } }

        val saved = remote.saved()
        listOf(Kind.ALBUM to saved.albums, Kind.ARTIST to saved.artists, Kind.PLAYLIST to saved.playlists).forEach { (kind, list) ->
            if (list != null) update { l -> l.withSaved(kind, list) }
        }
        saved.own?.let { fetchPlaylists(it) }

        val history = remote.history()
        update { l ->
            val there = history.mapTo(HashSet()) { it.id }
            // Plays from this PC that YouTube doesn't list yet stay on top.
            if (history.isEmpty()) l else l.copy(recent = (l.recent.takeWhile { it.id !in there } + history).distinctBy { it.id }.take(200))
        }
    }

    private fun Library.withSaved(kind: Kind, list: List<Collection>): Library {
        // One set of ids covers all kinds, so only this kind's part of it may be judged by this answer.
        val mine = saved.filter { it.kind == kind }
        val others = saved.filter { it.kind != kind }
        val otherIds = others.mapTo(HashSet()) { it.id }
        val known = Known(synced.saved.seen - otherIds, synced.saved.sent - otherIds)
        val merged = mergeFromAccount(mine, list, Known(known.seen.filterTo(HashSet()) { kindOf(it) == kind }, known.sent.filterTo(HashSet()) { kindOf(it) == kind }), justRemoved("saved"), Collection::id)
        val rest = Known(synced.saved.seen.filterTo(HashSet()) { kindOf(it) != kind }, synced.saved.sent.filterTo(HashSet()) { kindOf(it) != kind })
        // New arrivals go on top; everything else keeps its place.
        val places = saved.map { it.id }
        val arranged = (others + merged.items).sortedBy { places.indexOf(it.id) }
        return copy(saved = arranged, synced = synced.copy(saved = Known(rest.seen + merged.known.seen, rest.sent + merged.known.sent)))
    }

    private suspend fun fetchPlaylists(own: List<RemoteLibrary.OwnPlaylist>) {
        val removedHere = justRemoved("playlist")
        val ids = own.mapTo(HashSet()) { it.id }
        for (list in own) {
            val known = store.library.synced.playlists[list.id]
            val here = store.library.playlists.any { it.remoteId == list.id }
            // Deleted on this PC; sending will delete it there too.
            if (list.id in removedHere || (known != null && !here)) continue
            part {
                val tracks = remote.tracks(list.id).distinctBy { it.id }
                update { l ->
                    val playlist = l.playlists.find { it.remoteId == list.id }
                    val state = l.synced.playlists[list.id]
                    when {
                        playlist == null && state != null -> l
                        playlist == null -> l.copy(
                            playlists = l.playlists + LocalPlaylist("account/${list.id}", list.name, tracks, list.id),
                            synced = l.synced.with(list.id, KnownPlaylist(list.name, Known(tracks.mapTo(HashSet()) { it.id }), seen = true)),
                        )
                        else -> {
                            val before = state ?: KnownPlaylist(playlist.name)
                            val merged = mergeFromAccount(playlist.tracks, tracks, before.tracks, justRemoved(list.id), Track::id)
                            // A name changed here wins over one changed elsewhere.
                            val name = if (playlist.name == before.name) list.name else playlist.name
                            l.copy(
                                playlists = l.playlists.map { if (it.id == playlist.id) it.copy(name = name, tracks = merged.items) else it },
                                synced = l.synced.with(list.id, before.copy(name = list.name, tracks = merged.known, seen = true)),
                            )
                        }
                    }
                }
            }
            part { fetchCover(list) }
        }
        // Gone from the account. The same caution as for likes: not when everything seems gone.
        val gone = store.library.synced.playlists.filter { (id, p) -> id !in ids && p.seen }.keys
        if (own.isNotEmpty() && (gone.size <= 3 || gone.size * 2 <= store.library.synced.playlists.size)) update { l ->
            l.copy(playlists = l.playlists.filter { it.remoteId !in gone }, synced = l.synced.copy(playlists = l.synced.playlists - gone))
        }
        if (active) store.tidyCovers()
    }

    /**
     * A picture chosen on another device. YouTube's addresses change by themselves, so only a picture
     * that looks different counts as a new one, and what was just sent from here isn't taken back.
     */
    private suspend fun fetchCover(list: RemoteLibrary.OwnPlaylist) {
        if (!list.coverKnown) return
        val before = store.library.synced.playlists[list.id] ?: return
        if (list.cover == before.coverUrl) return
        val picture = if (list.cover == null) null else remote.picture(list.cover) ?: return
        val hash = picture?.let { bytes -> MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) } }
        update { l ->
            val playlist = l.playlists.find { it.remoteId == list.id } ?: return@update l
            val known = l.synced.playlists[list.id] ?: return@update l
            // Changed here in the meantime: that goes to the account next.
            if (playlist.cover != known.cover) return@update l
            val justSent = known.coverSentAt != null && now() - known.coverSentAt < 10 * 60_000
            fun agreed(cover: String?) = l.copy(
                playlists = l.playlists.map { if (it.id == playlist.id) it.copy(cover = cover) else it },
                synced = l.synced.with(list.id, known.copy(cover = cover, coverUrl = list.cover, coverHash = hash)),
            )
            when {
                hash != null && hash == known.coverHash -> agreed(playlist.cover)
                // On its way in, or already there.
                justSent && playlist.cover != null -> if (picture == null) l else agreed(playlist.cover)
                justSent && picture != null -> l
                else -> agreed(picture?.let(store::keepCover))
            }
        }
    }

    // --- To the account ------------------------------------------------------------------------

    /** Returns how many things were added. */
    private suspend fun send(): Int {
        var added = 0
        // Oldest first, so the newest like ends up on top in the account as well.
        for (track in store.library.liked.asReversed()) {
            if (track.id in store.library.synced.likes || !store.isLiked(track.id)) continue
            if (change("like/${track.id}") { remote.like(track.id, true) }) {
                update { it.copy(synced = it.synced.copy(likes = it.synced.likes.added(track.id))) }
                added++
            }
        }
        removals("like", store.library.synced.likes.all, { l -> l.liked.map { it.id } }) { id ->
            remote.like(id, false)
            update { it.copy(synced = it.synced.copy(likes = it.synced.likes.removed(id))) }
        }

        for (item in store.library.saved.asReversed()) {
            if (item.id in store.library.synced.saved || !store.isSaved(item.id)) continue
            if (change("saved/${item.id}") { remote.save(item.kind, item.id, true) }) {
                update { it.copy(synced = it.synced.copy(saved = it.synced.saved.added(item.id))) }
                added++
            }
        }
        removals("saved", store.library.synced.saved.all, { l -> l.saved.map { it.id } }) { id ->
            remote.save(kindOf(id), id, false)
            update { it.copy(synced = it.synced.copy(saved = it.synced.saved.removed(id))) }
        }
        return added + sendPlaylists()
    }

    private suspend fun sendPlaylists(): Int {
        var added = 0
        removals("playlist", store.library.synced.playlists.keys, { l -> l.playlists.mapNotNull { it.remoteId } }) { id ->
            remote.deletePlaylist(id)
            update { it.copy(synced = it.synced.copy(playlists = it.synced.playlists - id)) }
        }
        for (id in store.library.playlists.asReversed().map { it.id }) {
            val playlist = store.playlist(id) ?: continue
            part {
                if (playlist.remoteId == null) {
                    val created = remote.createPlaylist(playlist.name)
                    // Written down at once, so nothing that goes wrong later can create it twice.
                    update { l ->
                        l.copy(
                            playlists = l.playlists.map { if (it.id == id) it.copy(remoteId = created) else it },
                            synced = l.synced.with(created, KnownPlaylist(playlist.name)),
                        )
                    }
                    added++
                    delay(pause)
                }
                sendPlaylist(id)
            }
        }
        return added
    }

    private suspend fun sendPlaylist(id: String) {
        val playlist = store.playlist(id) ?: return
        val there = playlist.remoteId ?: return
        fun known() = store.library.synced.playlists[there] ?: KnownPlaylist(playlist.name)
        fun note(change: (KnownPlaylist) -> KnownPlaylist) = update { it.copy(synced = it.synced.with(there, change(known()))) }

        if (playlist.name != known().name) {
            remote.renamePlaylist(there, playlist.name)
            note { it.copy(name = playlist.name) }
        }
        for (track in playlist.tracks) {
            if (track.id in known().tracks || store.playlist(id)?.tracks?.any { it.id == track.id } != true) continue
            if (change("$there/${track.id}") { remote.addTrack(there, track.id) }) note { it.copy(tracks = it.tracks.added(track.id)) }
        }
        sendCover(id, there)
        val here = store.playlist(id)?.tracks?.mapTo(HashSet()) { it.id } ?: return
        val removed = known().tracks.all - here
        if (removed.isEmpty()) return
        if (tooManyRemovals(removed.size, known().tracks.all.size)) {
            incomplete = true
            return
        }
        remote.removeTracks(there, removed)
        removed.forEach { removedAt["$there/$it"] = now() }
        note { p -> p.copy(tracks = Known(p.tracks.seen - removed, p.tracks.sent - removed)) }
    }

    private suspend fun sendCover(id: String, there: String) {
        val cover = store.playlist(id)?.cover
        val known = store.library.synced.playlists[there] ?: return
        if (cover == known.cover) return
        var trouble: Exception? = null
        try {
            if (cover == null) remote.removeCover(there)
            else remote.setCover(there, runCatching { File(store.covers, cover).readBytes() }.getOrNull() ?: return)
        } catch (e: CancellationException) {
            throw e
        } catch (e: RemoteLibrary.Offline) {
            throw e
        } catch (e: RemoteLibrary.Refused) {
            throw e
        } catch (e: Exception) {
            trouble = e
        }
        // Noted either way: sending the same picture again and again wouldn't change YouTube's mind.
        update { l ->
            val noted = l.synced.playlists[there] ?: return@update l
            l.copy(synced = l.synced.with(there, noted.copy(cover = cover, coverSentAt = if (trouble == null) now() else noted.coverSentAt)))
        }
        when {
            trouble == null -> delay(pause)
            cover == null -> say("The picture is gone from this PC, but YouTube Music still shows it")
            trouble is RemoteLibrary.PictureRefused -> say("YouTube refused this picture, so it only shows on this PC. Check that your channel is verified at youtube.com/verify.")
            else -> say("Couldn't send the picture to YouTube Music, so it only shows on this PC")
        }
    }

    private suspend fun removals(kind: String, known: Set<String>, here: (Library) -> List<String>, remove: suspend (String) -> Unit) {
        val gone = known - here(store.library).toSet()
        if (tooManyRemovals(gone.size, known.size)) {
            incomplete = true
            return
        }
        for (id in gone) {
            // Added back in the meantime.
            if (id in here(store.library)) continue
            if (change("$kind/$id") { remove(id) }) removedAt["$kind/$id"] = now()
        }
    }

    /** One change in the account. A refusal of this one thing doesn't stop the others. */
    private suspend fun change(key: String, work: suspend () -> Unit): Boolean {
        if (key in hopeless) return false
        return try {
            work()
            delay(pause)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: RemoteLibrary.Offline) {
            throw e
        } catch (e: RemoteLibrary.Refused) {
            throw e
        } catch (_: Exception) {
            hopeless += key
            incomplete = true
            false
        }
    }

    /** One playlist's share of the work. Trouble with it, such as having been deleted elsewhere, doesn't stop the others. */
    private suspend fun part(work: suspend () -> Unit) {
        try {
            work()
        } catch (e: CancellationException) {
            throw e
        } catch (e: RemoteLibrary.Offline) {
            throw e
        } catch (e: RemoteLibrary.Refused) {
            throw e
        } catch (_: Exception) {
            incomplete = true
        }
    }

    /** Nothing is written once syncing has been switched off. */
    private fun update(change: (Library) -> Library) {
        if (active) store.sync(change)
    }

    private fun SyncState.with(id: String, playlist: KnownPlaylist) = copy(playlists = playlists + (id to playlist))

    internal companion object {
        const val Every = 15 * 60_000L
        const val Confirm = 20_000L
        const val BeforeSync = "library-before-first-sync.json"

        /** YouTube's ids say what they are. */
        fun kindOf(id: String) = when {
            id.startsWith("MPREb") -> Kind.ALBUM
            id.startsWith("UC") || id.startsWith("MPLAUC") -> Kind.ARTIST
            else -> Kind.PLAYLIST
        }
    }
}
