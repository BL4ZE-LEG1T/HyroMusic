package hyro.music.desktop.player.video

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.music.innertube.video.Connection
import com.music.innertube.video.LoadTickets
import com.music.innertube.video.MusicVideoMode
import com.music.innertube.video.MusicVideoQuality
import com.music.innertube.video.SyncInput
import com.music.innertube.video.SyncStep
import com.music.innertube.video.VideoConditions
import com.music.innertube.video.VideoDecision
import com.music.innertube.video.decideVideo
import com.music.innertube.video.isMusicVideoType
import com.music.innertube.video.seekLead
import com.music.innertube.video.syncStep
import hyro.music.desktop.data.Track
import hyro.music.desktop.player.PlayerController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * @property expected a picture is on its way or showing for the song with [videoId].
 * @property quality the quality on screen, such as 1080, and [offered] every one this video could play in.
 */
data class VideoState(
    val videoId: String? = null,
    val expected: Boolean = false,
    val showing: Boolean = false,
    val aspect: Float = 16f / 9f,
    val quality: Int? = null,
    val offered: List<Int> = emptyList(),
    /** Who uploaded it. */
    val channel: String? = null,
)

/**
 * A music video's picture: a second player, silent, that follows the sound's position. The sound is
 * only ever read, so nothing that goes wrong here can stop it. Main thread only.
 */
class VideoController(
    private val player: PlayerController,
    private val scope: CoroutineScope,
    private val streams: suspend (id: String, maxHeight: Int) -> VideoStream?,
    private val forget: (id: String) -> Unit,
    /** What YouTube Music calls a song saved before Hyro kept that. */
    private val typeOf: suspend (id: String) -> String?,
    private val connectionNow: suspend () -> Connection,
    private val mode: () -> MusicVideoMode,
    private val quality: () -> MusicVideoQuality,
    private val makePicture: () -> PicturePlayer?,
    private val now: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    var state by mutableStateOf(VideoState())
        private set

    /** Places in the window that show the picture. */
    private var views by mutableIntStateOf(0)

    /** Whether the window itself can be seen: not minimised, and nothing else covers the picture. */
    var windowShows by mutableStateOf(true)

    private var connection by mutableStateOf<Connection?>(null)
    private var types by mutableStateOf(emptyMap<String, String>())
    private val typeAsked = HashSet<String>()

    private var picture: PicturePlayer? = null
    private var pictureTried = false
    val frames: Frames? get() = picture?.frames

    private var loadedId: String? = null
    private var loadedCap = 0
    private var opened = false
    private val tickets = LoadTickets()
    private var loadJob: Job? = null
    private var syncJob: Job? = null
    private var hideJob: Job? = null
    private var holdJob: Job? = null
    private var connectionJob: Job? = null
    private var retryJob: Job? = null

    private val sound = RunningClock(now)
    private val image = RunningClock(now)
    private var lastSeekAt = 0L
    private var seekStartedAt = 0L
    private var seekLeadMs = 250L
    private var speed = 1f

    /** Settled until the app closes: no picture for this song at this height. */
    private val noPicture = HashSet<String>()

    /** Couldn't be reached; not asked again before this time. */
    private val retryAt = HashMap<String, Long>()

    /** Got a new link after a refusal already. */
    private val refreshed = HashSet<String>()

    fun start() {
        scope.launch { player.engine.positionMs.collect { heard(it) } }
        scope.launch { player.engine.isPlaying.collect { evaluate(); sync() } }
        scope.launch {
            // Everything read in here starts it again when it changes.
            snapshotFlow { listOf(player.playing, player.isResolving, mode(), quality(), views, windowShows, connection, types) }.collect { evaluate() }
        }
    }

    /** A place that shows the picture appeared; call the returned function when it is gone. */
    fun show(): () -> Unit {
        views++
        var gone = false
        return {
            if (!gone) views--
            gone = true
        }
    }

    fun release() {
        unload()
        connectionJob?.cancel()
        picture?.release()
        picture = null
    }

    private fun heard(ms: Long) {
        val jumped = abs(ms - sound.at(player.engine.isPlaying.value, 1f)) > JUMPED_MS
        sound.heard(ms)
        if (jumped && opened) {
            // The person moved the song: follow at once.
            lastSeekAt = 0L
            holdJob?.cancel()
            sync()
        }
    }

    /** Whether [track] is a music video that may play here, even before anything shows it. */
    fun mayHaveVideo(track: Track): Boolean =
        isMusicVideoType(typeOf(track)) && mode() != MusicVideoMode.OFF && (connection != Connection.METERED || mode() == MusicVideoMode.ALWAYS) &&
            noPicture.none { it.startsWith("${track.id}@") }

    /** What YouTube Music calls [track], or null when that isn't known. */
    fun typeOf(track: Track): String? = track.videoType ?: types[track.id]

    /** Whether the settings let a video show on this connection. */
    suspend fun isAllowedNow(): Boolean = when (mode()) {
        MusicVideoMode.OFF -> false
        MusicVideoMode.ALWAYS -> true
        MusicVideoMode.WIFI_ONLY -> connectionNow() != Connection.METERED
    }

    private fun decide(track: Track): VideoDecision {
        val type = typeOf(track)
        val visible = views > 0 && windowShows
        if (mode() == MusicVideoMode.OFF) return VideoDecision.Stop
        if (type == null) {
            askType(track.id)
            return VideoDecision.Stop
        }
        if (!isMusicVideoType(type)) return VideoDecision.Stop
        // Asked for the first time a video could show, and then kept up to date while one does.
        if (visible) watchConnection()
        val conditions = VideoConditions(
            isMusicVideo = true, appOnScreen = true, pictureVisible = true, mode = mode(), quality = quality(),
            // Out of sight it is no longer asked, and what is loaded stays a moment longer.
            connection = connection ?: return if (!visible && loadedId == track.id) VideoDecision.Hide else VideoDecision.Stop, dataSaver = false, casting = false,
        )
        val allowed = decideVideo(conditions) as? VideoDecision.Play ?: return VideoDecision.Stop
        return when {
            isKnownPictureless(track.id, allowed.maxHeight) -> VideoDecision.Stop
            !visible -> VideoDecision.Hide
            else -> allowed
        }
    }

    private fun isKnownPictureless(id: String, cap: Int) = "$id@$cap" in noPicture || (retryAt[id] ?: 0L) > now()

    /** Brings the picture in line with everything that decides whether it may play. */
    internal fun evaluate() {
        val track = player.playing
        val decision = track?.let(::decide) ?: VideoDecision.Stop
        if (track == null || decision == VideoDecision.Stop) {
            unload()
            if (state != VideoState()) state = VideoState()
            return
        }
        val id = track.id
        if (state.videoId != id || !state.expected) state = VideoState(videoId = id, expected = true)
        when (decision) {
            is VideoDecision.Play -> {
                hideJob?.cancel()
                hideJob = null
                if (loadedId == id && loadedCap == decision.maxHeight) {
                    if (opened) startSync()
                } else if (player.isLoaded && (player.engine.isPlaying.value || loadedId == id)) {
                    // The sound goes first; a quality change may also load while paused.
                    load(id, decision.maxHeight)
                } else if (loadedId != id) {
                    unload()
                }
            }
            else -> {
                if (loadedId != id) unload()
                syncJob?.cancel()
                syncJob = null
                holdJob?.cancel()
                picture?.setPlaying(false)
                if (loadedId != null && hideJob?.isActive != true) hideJob = scope.launch {
                    delay(HIDDEN_FOR_MS)
                    unload()
                }
            }
        }
    }

    private fun load(id: String, cap: Int) {
        unload()
        val player = picture() ?: return giveUp(id, cap, forNow = false)
        loadedId = id
        loadedCap = cap
        val ticket = tickets.next()
        loadJob = scope.launch {
            val video = try {
                streams(id, cap)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (tickets.isCurrent(ticket)) giveUp(id, cap, forNow = true)
                return@launch
            }
            if (!tickets.isCurrent(ticket)) return@launch
            if (video == null) return@launch giveUp(id, cap, forNow = false)
            state = state.copy(aspect = video.width.toFloat() / video.height, quality = video.quality, offered = video.offered, channel = video.channel)
            player.listener = PictureNews(ticket, id, cap)
            speed = 1f
            lastSeekAt = now()
            seekStartedAt = lastSeekAt
            player.load(video.url, video.userAgent, soundNow() + seekLeadMs, isSoundPlaying())
            opened = true
            startSync()
        }
    }

    private fun picture(): PicturePlayer? {
        if (!pictureTried) {
            pictureTried = true
            picture = makePicture()
        }
        return picture
    }

    private inner class PictureNews(private val ticket: Int, private val id: String, private val cap: Int) : PicturePlayer.Listener {
        private fun ifCurrent(work: () -> Unit) {
            scope.launch { if (tickets.isCurrent(ticket)) work() }
        }

        override fun onFirstFrame() = ifCurrent { state = state.copy(showing = true) }

        override fun onFailed(failure: PicturePlayer.Failure) = ifCurrent {
            forget(id)
            when {
                failure == PicturePlayer.Failure.UNPLAYABLE -> giveUp(id, cap, forNow = false)
                refreshed.add(id) -> load(id, cap)
                else -> giveUp(id, cap, forNow = true)
            }
        }
    }

    /** Leaves the cover in place: until the app is opened again, or [forNow] for half a minute. */
    private fun giveUp(id: String, cap: Int, forNow: Boolean) {
        if (forNow) {
            retryAt[id] = now() + RETRY_AFTER_MS
            retryJob?.cancel()
            retryJob = scope.launch {
                delay(RETRY_AFTER_MS + 100)
                evaluate()
            }
        } else {
            noPicture += "$id@$cap"
        }
        evaluate()
    }

    private fun unload() {
        tickets.next()
        loadJob?.cancel()
        syncJob?.cancel()
        hideJob?.cancel()
        holdJob?.cancel()
        syncJob = null
        hideJob = null
        seekStartedAt = 0L
        if (loadedId == null) return
        loadedId = null
        if (state.showing) state = state.copy(showing = false)
        if (opened) picture?.stop()
        opened = false
    }

    private fun askType(id: String) {
        if (!typeAsked.add(id)) return
        scope.launch {
            val type = try {
                typeOf(id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Offline, perhaps: asked again the next time this song is looked at.
                typeAsked -= id
                return@launch
            }
            types = types + (id to type.orEmpty())
        }
    }

    /** Also while a metered connection holds the picture back, so it comes as soon as that ends. */
    private fun connectionMatters(): Boolean =
        views > 0 && windowShows && mode() != MusicVideoMode.OFF && player.playing?.let { isMusicVideoType(typeOf(it)) } == true

    private fun watchConnection() {
        if (connectionJob?.isActive == true) return
        connectionJob = scope.launch {
            do {
                connection = connectionNow()
                delay(CONNECTION_EVERY_MS)
            } while (connectionMatters())
            // By the next video it may have changed: ask then, rather than start from an old answer.
            connection = null
        }
    }

    private fun isSoundPlaying() = player.isLoaded && player.engine.isPlaying.value && !player.engine.isBuffering.value

    private fun soundNow() = sound.at(isSoundPlaying(), 1f)

    private fun startSync() {
        if (syncJob?.isActive == true) return
        syncJob = scope.launch {
            while (isActive) {
                sync()
                delay(SYNC_EVERY_MS)
            }
        }
    }

    internal fun sync() {
        val to = picture ?: return
        if (syncJob == null || !opened) return
        val playing = isSoundPlaying()
        if (!playing) holdJob?.cancel() else if (holdJob?.isActive == true) return
        to.setPlaying(playing)
        val progress = to.progress()
        image.heard(progress.positionMs)
        if (progress.ready && seekStartedAt > 0) {
            seekLeadMs = ((seekLeadMs + now() - seekStartedAt) / 2).coerceIn(0, 1_500)
            seekStartedAt = 0L
        }
        val soundMs = soundNow()
        val step = syncStep(
            SyncInput(
                soundMs = soundMs,
                pictureMs = image.at(playing && progress.ready, speed),
                soundPlaying = playing,
                soundSpeed = 1f,
                pictureReady = progress.ready,
                pictureEnded = progress.ended,
                pictureDurationMs = progress.durationMs,
                sinceSeekMs = now() - lastSeekAt,
                seekLeadMs = seekLead(soundMs, if (hasDownloaded(progress, soundMs)) progress.bufferedMs else 0L, seekLeadMs),
            ),
        )
        when (step) {
            is SyncStep.Speed -> if (abs(speed - step.value) > 0.005f) {
                speed = step.value
                to.setSpeed(speed)
            }
            is SyncStep.Seek -> {
                lastSeekAt = now()
                // Only a jump that has to download says how long downloading takes.
                seekStartedAt = if (hasDownloaded(progress, step.positionMs)) 0L else lastSeekAt
                to.seekTo(step.positionMs)
            }
            is SyncStep.Hold -> {
                to.setPlaying(false)
                holdJob = scope.launch {
                    delay(step.forMs)
                    to.setPlaying(isSoundPlaying())
                }
            }
            SyncStep.Wait -> Unit
        }
    }

    private fun hasDownloaded(progress: PicturePlayer.Progress, ms: Long) = ms in progress.positionMs - KEEP_BEHIND_MS..progress.bufferedMs

    private companion object {
        const val SYNC_EVERY_MS = 250L
        const val HIDDEN_FOR_MS = 4_000L
        const val RETRY_AFTER_MS = 30_000L
        const val CONNECTION_EVERY_MS = 10_000L
        const val KEEP_BEHIND_MS = 10_000L
        const val JUMPED_MS = 700L
    }
}

/** A position that is only heard of now and then, carried on in between. */
internal class RunningClock(private val now: () -> Long) {
    private var ms = 0L
    private var since = 0L

    fun heard(position: Long) {
        if (position == ms) return
        ms = position
        since = now()
    }

    /** At most a second is guessed: after that, something has stopped. */
    fun at(running: Boolean, speed: Float): Long = if (running) ms + ((now() - since).coerceIn(0, 1_000) * speed).toLong() else ms
}
