package hyro.music.desktop.download

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import hyro.music.desktop.data.ArtLoader
import hyro.music.desktop.data.Collection
import hyro.music.desktop.data.Track
import hyro.music.desktop.data.songCount
import hyro.music.desktop.player.ResolvedStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** A song on this PC. [file] is its name in the songs folder. */
@Serializable
data class DownloadedSong(val track: Track, val file: String, val bytes: Long)

/** An album or playlist that was downloaded as one, with its songs in order. */
@Serializable
data class DownloadedList(val item: Collection, val tracks: List<Track>)

@Serializable
data class DownloadIndex(
    /** Newest first. */
    val songs: List<DownloadedSong> = emptyList(),
    val lists: List<DownloadedList> = emptyList(),
    /** Still to come, also after a restart. */
    val waiting: List<Track> = emptyList(),
)

enum class DownloadState { NONE, WAITING, RUNNING, FAILED, DONE }

/** How far a group of songs is. */
data class DownloadProgress(val done: Int, val busy: Int, val total: Int, val fraction: Float) {
    val complete: Boolean get() = total > 0 && done == total
}

/**
 * Songs kept inside Hyro, to play without internet: files in a folder of the app's own and a JSON
 * list of what they are. State is read and changed on the UI thread; files are handled in the background.
 */
class Downloads(
    private val folder: File,
    private val scope: CoroutineScope,
    private val resolve: suspend (String) -> Result<ResolvedStream>,
    private val songFile: SongFile = SongFile(),
    private val saveCover: (url: String, to: File) -> Unit = ArtLoader::save,
) {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val indexFile = File(folder, "downloads.json")
    private val songsFolder = File(folder, "songs")
    private val coversFolder = File(folder, "covers")
    private val disk = Any()

    /** Off when the list couldn't be read: then nothing may be cleaned up, because every file would look unknown. */
    private var known = true
    private var ready = false

    var index by mutableStateOf(read())
        private set
    private var written = index
    private val songs by derivedStateOf { index.songs.associateBy { it.track.id } }
    private val waitingIds by derivedStateOf { index.waiting.mapTo(HashSet()) { it.id } }
    private val running = mutableStateMapOf<String, Float>()
    private val failed = mutableStateMapOf<String, Boolean>()
    private val jobs = HashMap<String, Job>()

    // Since the last time everything was finished, for the message at the end.
    private var finished = 0
    private var lost = 0
    private var full = false
    private var failedInRow = 0

    var say: (String) -> Unit = {}

    val bytes: Long get() = index.songs.sumOf { it.bytes }

    /** Being downloaded now or next, without the ones that failed. */
    val pending: List<Track> get() = index.waiting.filter { it.id !in failed }
    val failures: List<Track> get() = index.waiting.filter { it.id in failed }
    val runningNow: List<Track> get() = index.waiting.filter { it.id in running }

    fun stateOf(id: String): DownloadState = when (id) {
        in songs -> DownloadState.DONE
        in running -> DownloadState.RUNNING
        in failed -> DownloadState.FAILED
        in waitingIds -> DownloadState.WAITING
        else -> DownloadState.NONE
    }

    fun fractionOf(id: String): Float = running[id] ?: 0f

    fun progressOf(tracks: List<Track>): DownloadProgress {
        var done = 0
        var busy = 0
        var sum = 0f
        tracks.forEach {
            when (stateOf(it.id)) {
                DownloadState.DONE -> { done++; sum++ }
                DownloadState.RUNNING -> { busy++; sum += fractionOf(it.id) }
                DownloadState.WAITING -> busy++
                else -> {}
            }
        }
        return DownloadProgress(done, busy, tracks.size, if (tracks.isEmpty()) 0f else sum / tracks.size)
    }

    fun list(id: String): DownloadedList? = index.lists.find { it.item.id == id }

    /** The song's file for the player, or null when it isn't on this PC. */
    suspend fun streamOf(id: String): ResolvedStream? {
        val file = File(songsFolder, songs[id]?.file ?: return null)
        // As an address in plain letters, because the player reads other alphabets in folder names differently.
        return withContext(Dispatchers.IO) { if (file.length() > 0) ResolvedStream(file.toURI().toASCIIString().replaceFirst("file:/", "file:///"), emptyMap()) else null }
    }

    /** Clears what an earlier run left half done, then goes on with the songs that were still to come. */
    fun start() {
        if (ready) return
        scope.launch {
            val found = withContext(Dispatchers.IO) { songsFolder.list()?.toSet() }
            if (known && found != null) {
                val mine = index.songs.mapTo(HashSet()) { it.file }
                val gone = index.songs.filter { it.file !in found }.mapTo(HashSet()) { it.track.id }
                if (gone.isNotEmpty()) change { it.copy(songs = it.songs.filter { s -> s.track.id !in gone }) }
                val left = found - mine
                withContext(Dispatchers.IO) { left.forEach { File(songsFolder, it).delete() } }
            }
            ready = true
            startNext()
        }
    }

    /** Downloads what isn't here yet. [item] keeps the songs together as an album or playlist. Returns how many are new. */
    fun add(tracks: List<Track>, item: Collection? = null): Int {
        val all = tracks.distinctBy { it.id }
        val new = all.filter { stateOf(it.id) in listOf(DownloadState.NONE, DownloadState.FAILED) }
        new.forEach { failed.remove(it.id) }
        failedInRow = 0
        change { old ->
            val lists = if (item == null || all.isEmpty()) old.lists
            else if (old.lists.any { it.item.id == item.id }) old.lists.map { if (it.item.id == item.id) DownloadedList(item, all) else it }
            else listOf(DownloadedList(item, all)) + old.lists
            old.copy(lists = lists, waiting = old.waiting + new.filter { n -> old.waiting.none { it.id == n.id } })
        }
        item?.thumb?.let { url -> scope.launch { keepCover(url) } }
        startNext()
        return new.size
    }

    fun retry() {
        failed.clear()
        failedInRow = 0
        startNext()
    }

    /** Stops the downloads of these songs. The ones already here stay. */
    fun cancel(ids: Set<String>) {
        ids.forEach { id ->
            jobs.remove(id)?.cancel()
            running.remove(id)
            failed.remove(id)
        }
        change { it.copy(waiting = it.waiting.filter { t -> t.id !in ids }) }
        sweepCovers()
        startNext()
    }

    /** Deletes these songs from this PC. */
    fun remove(ids: Set<String>) {
        val files = index.songs.filter { it.track.id in ids }.map { it.file }
        change { it.copy(songs = it.songs.filter { s -> s.track.id !in ids }) }
        // A file that is playing may refuse; the next start clears it.
        scope.launch(Dispatchers.IO) { files.forEach { File(songsFolder, it).delete() } }
        cancel(ids)
    }

    /** Which songs go when this album or playlist is removed: another one may need some of them too. */
    fun onlyIn(item: Collection): Set<String> {
        val others = index.lists.filter { it.item.id != item.id }.flatMapTo(HashSet()) { l -> l.tracks.map { it.id } }
        return list(item.id)?.tracks.orEmpty().map { it.id }.filterTo(HashSet()) { it !in others }
    }

    fun removeList(item: Collection) {
        val ids = onlyIn(item)
        change { it.copy(lists = it.lists.filter { l -> l.item.id != item.id }) }
        remove(ids)
    }

    fun removeAll() {
        change { it.copy(lists = emptyList()) }
        remove(index.songs.map { it.track.id }.toSet() + index.waiting.map { it.id })
    }

    /** The picture kept for this address, at whatever size it is asked for. */
    fun coverFor(url: String): File? = File(coversFolder, ArtLoader.fileName(url)).takeIf { it.length() > 0 }

    private fun startNext() {
        if (!ready) return
        while (jobs.size < AtOnce) {
            val track = index.waiting.firstOrNull { it.id !in jobs && it.id !in failed } ?: break
            running[track.id] = 0f
            val job = scope.launch(start = CoroutineStart.LAZY) { download(track) }
            jobs[track.id] = job
            job.start()
        }
        if (jobs.isEmpty()) sayHowItWent()
    }

    private suspend fun download(track: Track) {
        val id = track.id
        // A name of its own, so a download that was cancelled and started again never meets its old self.
        val part = File(songsFolder, "${safeName(id)}-${System.nanoTime()}.part")
        var error: Exception? = null
        try {
            withContext(Dispatchers.IO) { songsFolder.mkdirs() }
            var shown = 0f
            val stream = songFile.fetch(part, { resolve(id) }) { at ->
                if (at - shown >= 0.02f && id in running) { shown = at; running[id] = at }
            }
            track.thumb?.let { keepCover(it) }
            val file = File(songsFolder, safeName(id) + if ("webm" in stream.mimeType) ".webm" else ".m4a")
            val size = withContext(Dispatchers.IO) {
                Files.move(part.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
                file.length()
            }
            change { it.copy(songs = listOf(DownloadedSong(track, file.name, size)) + it.songs.filter { s -> s.track.id != id }, waiting = it.waiting.filter { t -> t.id != id }) }
            finished++
            failedInRow = 0
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { part.delete() }
        }
        jobs.remove(id)
        running.remove(id)
        if (error != null) {
            failedInRow++
            failed[id] = true
            lost++
            // To the back, so trying again begins with songs that had no turn yet.
            change { it.copy(waiting = it.waiting.filter { t -> t.id != id } + it.waiting.filter { t -> t.id == id }) }
            // Without space or a connection the rest would fail one by one.
            if (error is NoSpace || failedInRow >= GiveUpAfter) pending.forEach { if (it.id !in jobs) { failed[it.id] = true; lost++ } }
            if (error is NoSpace) full = true
        }
        startNext()
    }

    private fun sayHowItWent() {
        when {
            full -> say("There isn't enough free space on this PC for more downloads")
            lost > 0 -> say("Couldn't download ${songCount(lost)}. Open Downloaded to try again.")
            finished > 0 -> say("Downloaded ${songCount(finished)}")
        }
        finished = 0
        lost = 0
        full = false
        failedInRow = 0
    }

    private suspend fun keepCover(url: String) = withContext(Dispatchers.IO) {
        val file = File(coversFolder, ArtLoader.fileName(url))
        // A song without its picture is still a song.
        if (file.length() == 0L) runCatching { coversFolder.mkdirs(); saveCover(url, file) }
        Unit
    }

    /** Deletes pictures that nothing here needs any more. */
    private fun sweepCovers() {
        val now = index
        scope.launch(Dispatchers.IO) {
            val needed = (now.songs.map { it.track.thumb } + now.lists.map { it.item.thumb } + now.waiting.map { it.thumb }).filterNotNull().mapTo(HashSet(), ArtLoader::fileName)
            if (known) coversFolder.listFiles()?.forEach { if (it.name !in needed) it.delete() }
        }
    }

    private fun change(edit: (DownloadIndex) -> DownloadIndex) {
        val next = edit(index)
        val here = (next.songs.map { it.track.id } + next.waiting.map { it.id }).toHashSet()
        // An album nothing is left of has no place on the page.
        index = next.copy(lists = next.lists.filter { l -> l.tracks.any { it.id in here } })
        scope.launch(Dispatchers.IO) { write() }
    }

    /** Writes what isn't written yet; called when the window closes. */
    fun flush() = write()

    /** Always writes the newest list, whichever change asked for it, and nothing when it is there already. */
    private fun write() = synchronized(disk) {
        val now = index
        if (now !== written) runCatching {
            folder.mkdirs()
            val temp = File(folder, indexFile.name + ".tmp")
            temp.writeText(json.encodeToString(DownloadIndex.serializer(), now))
            Files.move(temp.toPath(), indexFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
            written = now
        }.onFailure { System.err.println("Could not save the list of downloads: ${it.javaClass.simpleName}") }
    }

    private fun read(): DownloadIndex {
        if (!indexFile.exists()) return DownloadIndex()
        return runCatching { json.decodeFromString(DownloadIndex.serializer(), indexFile.readText()) }.getOrElse {
            known = false
            runCatching { Files.move(indexFile.toPath(), File(folder, "downloads.unreadable-${System.currentTimeMillis()}.json").toPath()) }
            DownloadIndex()
        }
    }

    private companion object {
        const val AtOnce = 2
        const val GiveUpAfter = 5

        /** Song IDs are letters, digits, - and _. Windows doesn't tell a from A in file names, so capitals are marked. */
        fun safeName(id: String) = buildString {
            id.forEach { c -> if (c in 'A'..'Z') append(c.lowercaseChar()).append('!') else if (c in 'a'..'z' || c in '0'..'9' || c == '-' || c == '_') append(c) else append('%').append(c.code) }
        }
    }
}
