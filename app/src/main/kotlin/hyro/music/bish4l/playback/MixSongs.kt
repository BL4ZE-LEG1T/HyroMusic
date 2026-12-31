package hyro.music.bish4l.playback

import android.content.Context
import android.os.BatteryManager
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import hyro.music.bish4l.db.MusicDatabase
import hyro.music.bish4l.db.entities.PlaylistSongMixEntity
import hyro.music.bish4l.db.entities.SongMixInfoEntity
import hyro.music.bish4l.db.entities.SongWaveEntity
import hyro.music.bish4l.playback.mix.BeatGrid
import hyro.music.bish4l.playback.mix.BeatFinder
import hyro.music.bish4l.playback.mix.MixEdit
import hyro.music.bish4l.playback.mix.MixPreset
import hyro.music.bish4l.playback.mix.MixText
import hyro.music.bish4l.playback.mix.Phrases
import hyro.music.bish4l.playback.mix.SongPiece
import hyro.music.bish4l.playback.mix.SongReader
import hyro.music.bish4l.playback.mix.SongSound
import hyro.music.bish4l.playback.mix.SongShape
import hyro.music.bish4l.playback.mix.SongWave
import hyro.music.bish4l.utils.isLocalMediaId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.concurrent.Executors

/** Raise it when [BeatFinder] measures better, and songs are read again. */
const val MIX_INFO_VERSION = 2

/** With its [wave], the starts of the song's phrases are known too, and the beat in the middle of it. */
fun SongMixInfoEntity.toShape(wave: SongWave? = null): SongShape? = if (durationMs <= 0) null else SongShape(
    durationMs = durationMs,
    bpm = bpm,
    head = grid(headFirstBeatMs, headBeatMs),
    tail = grid(tailFirstBeatMs, tailBeatMs),
    soundStartMs = soundStartMs,
    soundEndMs = soundEndMs,
    bodyStartMs = bodyStartMs,
    bodyEndMs = bodyEndMs,
    keyPitchClass = keyPitchClass,
    keyIsMinor = keyIsMinor,
    phraseMs = grid(tailFirstBeatMs, tailBeatMs)?.let { tail -> wave?.let { Phrases.lastStart(it, tail, soundEndMs) } },
).let { if (wave != null) it.followed(wave) else it }

private fun grid(first: Double?, beat: Double?) =
    if (first != null && beat != null) BeatGrid(first, beat, BeatFinder.MIN_STRENGTH) else null

fun SongShape?.toEntity(songId: String) = SongMixInfoEntity(
    songId = songId,
    version = MIX_INFO_VERSION,
    durationMs = this?.durationMs ?: 0.0,
    bpm = this?.bpm,
    headFirstBeatMs = this?.head?.anchorMs,
    headBeatMs = this?.head?.beatMs,
    tailFirstBeatMs = this?.tail?.anchorMs,
    tailBeatMs = this?.tail?.beatMs,
    soundStartMs = this?.soundStartMs ?: 0.0,
    soundEndMs = this?.soundEndMs ?: 0.0,
    bodyStartMs = this?.bodyStartMs ?: 0.0,
    bodyEndMs = this?.bodyEndMs ?: 0.0,
    keyPitchClass = this?.keyPitchClass,
    keyIsMinor = this?.keyIsMinor,
)

/** Null when the saved text can't be read; then the songs get an automatic mix. */
fun PlaylistSongMixEntity.toEdit(): MixEdit? = MixText.read(lines)?.let { lines ->
    MixEdit(outStartMs, inStartMs, bars, MixPreset.entries.firstOrNull { it.name == preset }, lines)
}

fun MixEdit.toEntity(playlistId: String, first: String, second: String) =
    PlaylistSongMixEntity(playlistId, first, second, outStartMs, inStartMs, bars, preset?.name, MixText.write(lines))

/**
 * Reads songs for mixing, one at a time, and keeps what it finds. The songs about to be mixed go
 * first, then the few after them. The rest of a playlist follows only on free Wi-Fi. All but the
 * first come with pauses, and not on a low battery.
 */
@OptIn(UnstableApi::class)
class MixSongs(
    private val context: Context,
    private val scope: CoroutineScope,
    private val database: MusicDatabase,
    private val source: () -> DataSource.Factory,
    private val onWifi: () -> Boolean,
    private val savesData: () -> Boolean,
    private val onRead: (String) -> Unit,
) {
    // Its own thread at low priority, so playing and scrolling don't feel it.
    private val thread = Executors.newSingleThreadExecutor {
        Thread({
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
            it.run()
        }, "mix-songs")
    }.asCoroutineDispatcher()

    private val lock = Any()
    private val songs = SongsToRead()
    private var job: Job? = null

    private val _reading = MutableStateFlow(false)

    /** Whether songs of a playlist are being read right now. */
    val reading = _reading.asStateFlow()

    suspend fun shapes(first: String, second: String): Pair<SongMixInfoEntity?, SongMixInfoEntity?> =
        withContext(kotlinx.coroutines.Dispatchers.IO) {
            database.songMixInfo(first, MIX_INFO_VERSION) to database.songMixInfo(second, MIX_INFO_VERSION)
        }

    /** All that is known of a song for a mix. */
    suspend fun shape(info: SongMixInfoEntity): SongShape? = withContext(kotlinx.coroutines.Dispatchers.IO) {
        info.toShape(database.songWave(info.songId, MIX_INFO_VERSION)?.let { SongWave(it.wave) })
    }

    /** The songs of the next mix. */
    fun readSoon(ids: List<String>) = change { songs.soon(ids) }

    /** The few songs [who] needs after that, on any connection; an empty list stops it. */
    fun readAhead(who: String, ids: List<String>) = change { songs.ahead(who, ids) }

    /** All songs of a playlist with Mix on, asked for by [who]; an empty list stops it. */
    fun readLater(who: String, ids: List<String>) = change { songs.later(who, ids) }

    fun stop() {
        synchronized(lock) { songs.clear() }
        job?.cancel()
        thread.close()
    }

    private fun change(what: () -> Unit) {
        synchronized(lock) {
            what()
            if (job?.isActive == true || songs.isEmpty) return
            job = scope.launch(thread) { work() }
        }
    }

    private suspend fun work() {
        try {
            while (true) {
                val (id, kind) = next() ?: break
                _reading.value = kind == SongsToRead.Kind.LATER
                var known = false
                val ok = try {
                    known = database.songMixInfo(id, MIX_INFO_VERSION) != null
                    known || read(id, parts = if (kind == SongsToRead.Kind.LATER) 2 else 4)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    // Also when memory runs out: a song that can't be read must never stop the music.
                    Timber.tag("Mix").w("could not read %s: %s", id, e.javaClass.simpleName)
                    false
                }
                if (!ok) {
                    synchronized(lock) { songs.failed(id) }
                    continue
                }
                synchronized(lock) { songs.read(id) }
                // Asking for many songs at once makes YouTube refuse the phone for a while.
                if (!known) {
                    onRead(id)
                    if (kind != SongsToRead.Kind.SOON) pause()
                }
            }
        } finally {
            _reading.value = false
        }
    }

    /** Waits between two songs, but not when a song of the next mix comes in meanwhile. */
    private suspend fun pause() {
        repeat(16) {
            if (synchronized(lock) { songs.isUrgent() }) return
            delay(250)
        }
    }

    private fun next(): Pair<String, SongsToRead.Kind>? = synchronized(lock) {
        val next = songs.next(
            mayReadAhead = { !lowBattery() && (!savesData() || onWifi()) },
            mayReadAll = { !lowBattery() && onWifi() },
        )
        // Set here, inside the lock: a song asked for a moment later starts a new round.
        if (next == null) job = null
        next
    }

    private suspend fun read(id: String, parts: Int): Boolean {
        val started = System.nanoTime()
        val context = kotlin.coroutines.coroutineContext
        val cancelled = { !context.isActive || System.nanoTime() - started > LONGEST_READ_NS }
        val read = if (id.isLocalMediaId()) SongReader.fromPhone(this.context, android.net.Uri.parse(id), parts, waiting = false, cancelled)
        else SongReader.fromStream(source(), id, this.context.cacheDir, parts, cancelled)
        if (read == null) {
            Timber.tag("Mix").w("gave up on %s after %d ms", id, (System.nanoTime() - started) / 1_000_000)
            return false
        }
        keep(id, read)
        Timber.tag("Mix").d(
            "read %s in %d ms: %s bpm, head %.2f, tail %.2f", id, (System.nanoTime() - started) / 1_000_000,
            read.shape?.bpm, read.shape?.head?.strength ?: 0f, read.shape?.tail?.strength ?: 0f,
        )
        return true
    }

    private fun keep(id: String, read: SongReader.Read) {
        read.wave?.let { database.upsert(SongWaveEntity(id, MIX_INFO_VERSION, it.bytes)) }
        database.upsert(read.shape.toEntity(id))
    }

    // --- For the editor ---

    /** A song in the editor. */
    class Ready(val info: SongMixInfoEntity, val wave: SongWave?)

    /** One song is not fetched twice at once; two songs are. */
    private val editorLocks = Array(8) { Any() }
    private val editorDir get() = java.io.File(context.cacheDir, "mix_editor")

    /** The song's copy on this phone while the editor is open. Null when it can't be fetched. */
    private fun editorFile(id: String, cancelled: () -> Boolean): java.io.File? = synchronized(editorLocks[id.hashCode() and 7]) {
        val file = java.io.File(editorDir.apply { mkdirs() }, "${id.hashCode()}")
        // Someone waited here while it was fetched.
        if (file.length() > 0) return file
        val part = java.io.File(editorDir, "${id.hashCode()}.part")
        if (SongReader.fetch(source(), id, part, cancelled) != SongReader.Fetched.ALL || !part.renameTo(file)) {
            part.delete()
            return null
        }
        return file
    }

    /** What the editor shows of a song, read now if need be. Null: try again later. */
    suspend fun forEditor(id: String): Ready? = withContext(kotlinx.coroutines.Dispatchers.IO) {
        fun known(): Ready? {
            val info = database.songMixInfo(id, MIX_INFO_VERSION) ?: return null
            if (info.durationMs <= 0) return Ready(info, null)
            return Ready(info, SongWave((database.songWave(id, MIX_INFO_VERSION) ?: return null).wave))
        }
        known()?.let { return@withContext it }
        val job = coroutineContext
        val cancelled = { !job.isActive }
        val began = android.os.SystemClock.elapsedRealtime()
        val read = try {
            if (id.isLocalMediaId()) SongReader.fromPhone(context, android.net.Uri.parse(id), parts = 4, waiting = true, cancelled)
            else editorFile(id, cancelled)?.let { SongReader.fromFile(it, parts = 4, waiting = true, cancelled) }
        } catch (e: OutOfMemoryError) { null } ?: return@withContext null
        keep(id, read)
        timber.log.Timber.tag("Mix").d("read for the editor in %d ms", android.os.SystemClock.elapsedRealtime() - began)
        synchronized(lock) { songs.read(id) }
        onRead(id)
        known()
    }

    private val sounds = HashMap<String, SongSound>()
    private var editorJob = kotlinx.coroutines.SupervisorJob()

    private fun soundOf(id: String): Pair<SongSound, kotlinx.coroutines.CompletableJob> = synchronized(sounds) {
        val job = editorJob
        sounds.getOrPut(id) {
            // Three parts of a song at once; both songs have their own turn, so that neither waits for the other.
            val readers = kotlinx.coroutines.Dispatchers.IO.limitedParallelism(3)
            SongSound(
                read = { fromMs, toMs, into ->
                    val cancelled = { !job.isActive }
                    val before = android.os.Process.getThreadPriority(android.os.Process.myTid())
                    // Someone is waiting for it, and the screen takes much of the processor.
                    android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_DISPLAY)
                    try {
                        if (id.isLocalMediaId()) SongReader.sound(fromMs, toMs, into, cancelled) { SongReader.open(context, android.net.Uri.parse(id)) }
                        else editorFile(id, cancelled)?.let { file -> SongReader.sound(fromMs, toMs, into, cancelled) { SongReader.open(file) } }
                    } finally { android.os.Process.setThreadPriority(before) }
                },
                run = { work -> scope.launch(readers + job) { work() } },
            )
        } to job
    }

    /**
     * A part of a song to listen to. Comes back as soon as its beginning is read; the rest follows while it plays.
     * What was asked for before is still there. Null when it can't be read.
     */
    suspend fun piece(id: String, fromMs: Double, toMs: Double): SongPiece? = withContext(kotlinx.coroutines.Dispatchers.Default) {
        try {
            val (sound, job) = soundOf(id)
            val filling = sound.fill(fromMs, toMs)
            val piece = filling.piece
            scope.launch(kotlinx.coroutines.Dispatchers.Default + job) { while (!filling.go()) delay(5) }
            while (piece.ready < minOf(piece.data.size / 2, SongPiece.RATE / 2)) {
                if (filling.failed || !job.isActive) return@withContext null
                delay(5)
            }
            if (filling.failed) null else piece
        } catch (e: OutOfMemoryError) { null }
    }

    /** The editor is closed: its copies are not needed any more. */
    fun editorClosed() {
        synchronized(sounds) {
            editorJob.cancel()
            editorJob = kotlinx.coroutines.SupervisorJob()
            sounds.clear()
        }
        scope.launch(kotlinx.coroutines.Dispatchers.IO) { editorDir.deleteRecursively() }
    }

    private fun lowBattery(): Boolean {
        val battery = context.getSystemService(BatteryManager::class.java) ?: return false
        return !battery.isCharging && battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) in 1..15
    }

    companion object {
        private const val LONGEST_READ_NS = 240_000_000_000
        const val QUEUE = "queue"
        const val PAGE = "page"
        const val EDITOR = "editor"
    }
}
