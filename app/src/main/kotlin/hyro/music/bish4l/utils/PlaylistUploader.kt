package hyro.music.bish4l.utils

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import java.io.IOException

/** A playlist that is only on this phone. [phoneFiles] are songs that can't go to YouTube: files on the phone. */
class PhonePlaylist(val id: String, val name: String, val songIds: List<String>, val phoneFiles: Set<String> = emptySet(), val cover: String? = null)

interface PhonePlaylists {
    /** Null when it is gone, or already in the account. */
    suspend fun playlist(id: String): PhonePlaylist?

    /** Without files on the phone; also of a linked playlist. */
    suspend fun songIds(id: String): List<String>

    /** From here on the playlist is the same one as [accountId]; a null [cover] leaves the cover as it is. */
    suspend fun link(id: String, accountId: String, cover: String?)
}

/** Every call either does its work or throws; an [IOException] means there is no connection. */
interface AccountPlaylists {
    suspend fun create(name: String): String
    suspend fun add(playlistId: String, songIds: List<String>)
    suspend fun songs(playlistId: String): List<String>
    suspend fun cover(playlistId: String, cover: String): String?
}

/** What has to be remembered about uploads, also when the app is closed halfway. */
@Serializable
data class UploadNotes(
    /** Whose account [wanted] was agreed to for. */
    val owner: String = "",
    /** Playlists still to finish: the phone's id, and the account's id once it is made there ("" before). */
    val wanted: Map<String, String> = emptyMap(),
    /** Per account playlist: songs YouTube doesn't have. A sync must not take them off the phone. */
    val phoneOnly: Map<String, Set<String>> = emptyMap(),
    /** Account playlists whose own cover YouTube didn't take; the phone keeps showing it. */
    val ownCover: Set<String> = emptySet(),
    /** When a playlist was made in the account. YouTube's list of playlists can be a little behind. */
    val fresh: Map<String, Long> = emptyMap(),
) {
    /** Half-made playlists in the account; a sync leaves them alone. */
    val unfinished: Set<String> get() = wanted.values.filterTo(HashSet()) { it.isNotEmpty() }

    fun isFresh(accountId: String, now: Long) = fresh[accountId]?.let { now - it < FRESH_MS } == true

    fun withFresh(accountId: String, now: Long) = copy(fresh = fresh.filterValues { now - it < FRESH_MS } + (accountId to now))

    private companion object {
        const val FRESH_MS = 60 * 60_000L
    }
}

/** How an upload is going, for the screen. */
data class PlaylistUpload(
    val playlists: Int,
    val finished: Int = 0,
    val songs: Int = 0,
    val songsDone: Int = 0,
    /** Names of playlists that didn't make it yet; they are tried again at the next sync. */
    val failed: List<String> = emptyList(),
    val running: Boolean = true,
)

/** The phone's songs after a sync: the account's, then the ones YouTube doesn't have. */
fun afterSync(account: List<String>, phone: List<String>, phoneOnly: Set<String>): List<String> {
    val there = account.toHashSet()
    return account + phone.filter { it in phoneOnly && it !in there }
}

/**
 * Puts playlists that are only on this phone into the account. A playlist is linked to the account's
 * copy only after its songs are really there, because from then on a sync makes the phone's copy
 * equal to the account's.
 */
class PlaylistUploader(
    private val phone: PhonePlaylists,
    private val account: AccountPlaylists,
    private val notes: () -> UploadNotes,
    /** Changes the notes in one step; others write in them too. */
    private val change: ((UploadNotes) -> UploadNotes) -> Unit,
    private val owner: suspend () -> String,
    private val pause: Long = 1_500,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val turn = Mutex()
    private val _state = MutableStateFlow<PlaylistUpload?>(null)
    val state: StateFlow<PlaylistUpload?> = _state

    /** Playlists the person agreed to that aren't finished. */
    suspend fun left(): Set<String> = notes().let { if (it.owner == owner()) it.wanted.keys else emptySet() }

    suspend fun upload(ids: Collection<String>): PlaylistUpload = turn.withLock {
        val me = owner()
        change {
            val kept = if (it.owner == me) it.wanted else emptyMap()
            it.copy(owner = me, wanted = ids.associateWith { "" } + kept)
        }
        var progress = PlaylistUpload(ids.size, songs = ids.sumOf { phone.playlist(it)?.songIds?.distinct()?.size ?: 0 })
        fun show(next: PlaylistUpload) {
            progress = next
            _state.value = next
        }
        show(progress)
        try {
            for (id in ids) {
                val list = phone.playlist(id)
                if (list == null || (list.songIds.isEmpty() && list.phoneFiles.isNotEmpty())) {
                    change { it.copy(wanted = it.wanted - id) }
                    show(progress.copy(finished = progress.finished + 1))
                    continue
                }
                val start = progress.songsDone
                try {
                    one(list) { show(progress.copy(songsDone = start + it)) }
                    show(progress.copy(finished = progress.finished + 1, songsDone = start + list.songIds.distinct().size))
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    show(progress.copy(failed = progress.failed + list.name))
                }
            }
        } finally {
            show(progress.copy(running = false))
        }
        progress
    }

    private suspend fun one(first: PhonePlaylist, done: (Int) -> Unit) {
        val begun = notes().wanted[first.id].orEmpty()
        val there = begun.ifEmpty {
            account.create(first.name).also { made -> change { it.copy(wanted = it.wanted + (first.id to made)) } }
        }
        var list = first
        var arrived = if (begun.isEmpty()) emptySet() else account.songs(there).toHashSet()
        val refused = HashSet<String>()
        var rounds = 0
        while (true) {
            val missing = list.songIds.distinct().filter { it !in arrived && it !in refused }
            if (missing.isEmpty()) break
            if (rounds == ROUNDS) {
                if (arrived.isEmpty()) error("Nothing arrived")
                refused += missing
                break
            }
            var count = arrived.size
            for (group in missing.chunked(if (rounds == 0) GROUP else 1)) {
                add(there, group, refused)
                count += group.size
                done(count)
            }
            rounds++
            // YouTube needs a moment to list them; asking again beats adding a song twice.
            for (look in 1..LOOKS) {
                delay(pause)
                arrived = account.songs(there).toHashSet()
                if (missing.all { it in arrived || it in refused }) break
            }
            // Songs can be added on the phone in the meantime.
            list = phone.playlist(first.id) ?: list
        }
        val cover = list.cover?.let { own ->
            try {
                account.cover(there, own)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                change { it.copy(ownCover = it.ownCover + there) }
                null
            }
        }
        val phoneOnly = refused + list.phoneFiles
        change { it.withFresh(there, now()).copy(phoneOnly = if (phoneOnly.isEmpty()) it.phoneOnly else it.phoneOnly + (there to phoneOnly)) }
        phone.link(first.id, there, cover)
        change { it.copy(wanted = it.wanted - first.id) }
        lateSongs(first.id, there, arrived + refused)
    }

    /** A song added at the moment of linking went to neither side's list; the next sync would drop it. */
    private suspend fun lateSongs(id: String, accountId: String, known: Set<String>) {
        delay(pause)
        if (phone.songIds(id).all { it in known }) return
        var missing = emptyList<String>()
        for (look in 1..LOOKS) {
            val there = account.songs(accountId).toHashSet()
            missing = phone.songIds(id).filter { it !in there && it !in known }
            if (missing.isEmpty()) return
            delay(pause)
        }
        add(accountId, missing, HashSet())
    }

    /** One song YouTube doesn't have can refuse a whole group; then they go one at a time. */
    private suspend fun add(playlistId: String, songs: List<String>, refused: MutableSet<String>) {
        try {
            account.add(playlistId, songs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            throw e
        } catch (_: Exception) {
            if (songs.size == 1) refused += songs else songs.forEach { add(playlistId, listOf(it), refused) }
        }
    }

    private companion object {
        const val GROUP = 50
        const val ROUNDS = 2
        const val LOOKS = 4
    }
}
