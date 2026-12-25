package hyro.music.desktop.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.music.innertube.video.SongVersion
import com.music.innertube.video.matchingPosition
import com.music.innertube.video.playingTime
import com.music.innertube.video.songTime
import hyro.music.desktop.data.LibraryStore
import hyro.music.desktop.data.RepeatMode
import hyro.music.desktop.data.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/** Connects the queue to the audio engine. Every screen plays through this. */
class PlayerController(
    val engine: PlayerEngine,
    private val store: LibraryStore,
    private val scope: CoroutineScope,
    private val audioAvailable: Boolean,
    private val resolve: suspend (String) -> Result<ResolvedStream>,
    private val radio: suspend (String) -> Result<List<Track>>,
) {
    val queue = PlayQueue().apply {
        shuffleTo(store.settings.shuffle)
        repeat = store.settings.repeat
    }

    /** True from picking a song until its audio stream is ready. */
    var isResolving by mutableStateOf(false)
        private set
    var error by mutableStateOf(if (audioAvailable) null else MissingEngine)
        private set
    var volume by mutableStateOf(store.settings.volume)
        private set
    private var volumeBeforeMute = volume.takeIf { it > 0 } ?: 80

    /** Whether the engine holds the current song, so play can resume instead of loading again. */
    private var loaded = false
    private var loadJob: Job? = null

    /** Where the current song goes on once it is played; set after an update brought the queue back. */
    var resumeAt by mutableStateOf<Long?>(null)
        private set
    private var radioJob: Job? = null

    /** Songs skipped in a row because they would not load. */
    private var skipped = 0

    val current: Track? get() = queue.current

    /** Queue entries that play another version of their song, such as its video. */
    private var versions by mutableStateOf(emptyMap<Long, SongVersion>())
    private val entry: Long? get() = queue.entries.getOrNull(queue.index)?.uid

    /** What plays in place of the current song's own recording. The queue, likes and lyrics stay the song's. */
    val version: SongVersion? get() = entry?.let(versions::get)

    /** The current song as it sounds: the song itself, or the version in its place. */
    val playing: Track?
        get() {
            val song = current ?: return null
            val version = version ?: return song
            return song.copy(id = version.id, videoType = version.type, durationSec = version.seconds.takeIf { it > 0 } ?: song.durationSec)
        }

    /** The moment in the song itself, which its lyrics are timed to, when the player is at [playingMs]; and the other way round. */
    fun toSongTime(playingMs: Long): Long = songTime(playingMs, version?.segments.orEmpty())
    fun toPlayingTime(songMs: Long): Long = playingTime(songMs, version?.segments.orEmpty())

    /** Whether the current song's stream is open (not still being found). */
    val isLoaded: Boolean get() = loaded

    /**
     * In a Listen Together room: the person's actions go to the room instead, and the room drives
     * this player through the follow functions below.
     */
    interface Room {
        fun play(tracks: List<Track>, start: Int)
        fun addToQueue(tracks: List<Track>, next: Boolean)
        fun jumpTo(index: Int)
        fun toggle()
        fun next()
        fun previous()
        fun seekTo(ms: Long)
        fun remove(index: Int)
        fun clearUpNext()

        /** The song ran out on this device. */
        fun ended()
    }

    var room: Room? by mutableStateOf(null)

    init {
        engine.setVolume(volume)
        scope.launch { engine.trackEnded.collect { onEnded() } }
        scope.launch {
            engine.error.collect {
                if (it != null && loaded) {
                    loaded = false
                    error = "Playback stopped. Press play to try again."
                }
            }
        }
    }

    fun play(tracks: List<Track>, start: Int = 0) {
        if (tracks.isEmpty()) return
        room?.let { return it.play(tracks, start) }
        radioJob?.cancel()
        versions = emptyMap()
        queue.set(tracks, start)
        load()
    }

    fun playShuffled(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        room?.let { return it.play(tracks.shuffled(), 0) }
        if (!queue.shuffle) toggleShuffle()
        play(tracks, tracks.indices.random())
    }

    fun playNext(tracks: List<Track>) {
        room?.let { return it.addToQueue(tracks, next = true) }
        if (current == null) play(tracks) else queue.insertNext(tracks)
    }

    fun addToQueue(tracks: List<Track>) {
        room?.let { return it.addToQueue(tracks, next = false) }
        if (current == null) play(tracks) else queue.append(tracks)
    }

    fun jumpTo(uid: Long) {
        room?.let { return it.jumpTo(queue.entries.indexOfFirst { e -> e.uid == uid }) }
        if (queue.jumpTo(uid)) load()
    }

    fun toggle() {
        room?.let { return it.toggle() }
        if (current == null || isResolving) return
        when {
            !loaded -> load(from = resumeAt)
            engine.isPlaying.value -> engine.pause()
            else -> engine.resume()
        }
    }

    fun next() {
        room?.let { return it.next() }
        if (queue.advance(auto = false)) load()
    }

    /** Restarts the song first, like most players; a second press goes back. */
    fun previous() {
        room?.let { return it.previous() }
        if (engine.positionMs.value > 3000 || !queue.back()) seekTo(0) else load()
    }

    fun seekTo(ms: Long) {
        room?.let { return it.seekTo(ms) }
        if (loaded) engine.seekTo(ms.coerceIn(0, engine.durationMs.value.coerceAtLeast(0)))
        else if (resumeAt != null) resumeAt = ms.coerceAtLeast(0)
    }

    fun seekBy(deltaMs: Long) = seekTo((resumeAt ?: engine.positionMs.value) + deltaMs)

    fun changeVolume(value: Int) {
        volume = value.coerceIn(0, 100)
        if (volume > 0) volumeBeforeMute = volume
        engine.setVolume(volume)
        store.updateSettings { it.copy(volume = volume) }
    }

    fun toggleMute() = changeVolume(if (volume > 0) 0 else volumeBeforeMute)

    /** Removes a waiting song; in a room, from everyone's queue. */
    fun removeFromQueue(uid: Long) {
        room?.let { return it.remove(queue.entries.indexOfFirst { e -> e.uid == uid }) }
        queue.remove(uid)
    }

    fun clearUpNext() {
        room?.let { return it.clearUpNext() }
        queue.clearUpNext()
    }

    /**
     * Plays [version] in place of the current song's own recording, or that recording again for
     * null, from the same moment. The music goes on until the other sound is found.
     *
     * @return false, with nothing changed, when the song changed meanwhile or belongs to a room.
     * Throws when the sound couldn't be found.
     */
    suspend fun playVersion(version: SongVersion?): Boolean {
        val song = current ?: return false
        val uid = entry ?: return false
        if (room != null) return false
        val stream = if (!loaded) null else
            (withTimeoutOrNull(30_000) { resolve(version?.id ?: song.id) } ?: throw IOException("The song took too long to load")).getOrThrow()
        if (entry != uid || room != null) return false
        val before = this.version
        fun moved(ms: Long) = if (version == null) matchingPosition(ms, before?.segments.orEmpty().map { it.reversed() }, (song.durationSec ?: 0) * 1000L)
        else matchingPosition(songTime(ms, before?.segments.orEmpty()), version.segments, version.seconds * 1000L)
        // A song still being opened says it isn't playing yet.
        val wasPlaying = engine.isPlaying.value || engine.isBuffering.value
        val at = moved(engine.positionMs.value)
        versions = if (version == null) versions - uid else versions + (uid to version)
        when {
            stream != null && loaded -> engine.play(stream.url, stream.headers, at, paused = !wasPlaying)
            isResolving -> load(from = resumeAt?.let(::moved))
            else -> resumeAt = resumeAt?.let(::moved)
        }
        return true
    }

    /** Puts back a queue from before a restart, paused at the same place. Nothing loads until play is pressed. */
    fun restore(tracks: List<Track>, index: Int, positionMs: Long) {
        if (tracks.isEmpty() || current != null || room != null) return
        versions = emptyMap()
        queue.replace(tracks, index)
        resumeAt = positionMs.takeIf { it > 0 }
    }

    // --- Followed from a Listen Together room ---------------------------------------------------

    /** The room's queue and song. Loads the song when it isn't the one already here. */
    fun followQueue(tracks: List<Track>, index: Int) {
        val before = playing?.id
        // Everyone in a room hears the same recording.
        versions = emptyMap()
        queue.replace(tracks, index)
        if (current?.id != before || !loaded && !isResolving) load()
    }

    /** Stops the music without leaving a room's song. */
    fun followPause() {
        if (engine.isPlaying.value) engine.pause()
    }

    fun followResume() {
        if (loaded && !engine.isPlaying.value) engine.resume()
    }

    fun followSeek(ms: Long) {
        if (loaded) engine.seekTo(ms.coerceIn(0, engine.durationMs.value.coerceAtLeast(0)))
    }

    fun toggleShuffle() {
        queue.shuffleTo(!queue.shuffle)
        store.updateSettings { it.copy(shuffle = queue.shuffle) }
    }

    fun cycleRepeat() {
        queue.repeat = RepeatMode.entries[(queue.repeat.ordinal + 1) % RepeatMode.entries.size]
        store.updateSettings { it.copy(repeat = queue.repeat) }
    }

    private fun onEnded() {
        room?.let { return it.ended() }
        loaded = false
        if (queue.advance(auto = true)) load(auto = true)
    }

    /** [auto] is true when the queue moved on by itself, where a song that won't load is skipped. */
    private fun load(auto: Boolean = false, from: Long? = null) {
        val track = current ?: return
        loadJob?.cancel()
        loaded = false
        // Any other pick starts at the beginning.
        if (from == null) resumeAt = null
        if (!audioAvailable) {
            error = MissingEngine
            return
        }
        error = null
        isResolving = true
        // Silence the previous song now; finding the next stream can take a second.
        engine.stop()
        store.addRecent(track)
        loadJob = scope.launch {
            val result = withTimeoutOrNull(30_000) { resolve(playing?.id ?: track.id) }
                ?: Result.failure(IOException("The song took too long to load"))
            // A newer pick cancels this job, so an old stream can never start late.
            ensureActive()
            isResolving = false
            result.onSuccess {
                loaded = true
                skipped = 0
                engine.play(it.url, it.headers)
                if (from != null) {
                    // The engine can only seek once the song is open.
                    withTimeoutOrNull(15_000) { combine(engine.isPlaying, engine.durationMs) { on, length -> on && length > 0 }.first { ready -> ready } }
                        ?.let { engine.seekTo(from) }
                    resumeAt = null
                }
            }.onFailure {
                // Three in a row means the connection is the problem, not the songs.
                if (auto && skipped < 3 && queue.repeat != RepeatMode.ONE && queue.advance(auto = false)) {
                    skipped++
                    load(auto = true)
                } else {
                    skipped = 0
                    error = "Couldn't play this song. Press play to try again."
                }
            }
        }
        extendWithRadio(track)
    }

    /** On the last song, queue similar ones so the music keeps going. */
    private fun extendWithRadio(track: Track) {
        radioJob?.cancel()
        // A room's queue belongs to the room.
        if (room != null) return
        if (!store.settings.autoplay || !queue.isLast || queue.repeat != RepeatMode.OFF) return
        radioJob = scope.launch {
            val similar = radio(track.id).getOrNull().orEmpty()
            ensureActive()
            val queued = queue.entries.mapTo(HashSet()) { it.track.id }
            queue.append(similar.filter { queued.add(it.id) })
        }
    }

    private companion object {
        const val MissingEngine = "Audio engine missing. Run the setupMpv task, then restart."
    }
}
