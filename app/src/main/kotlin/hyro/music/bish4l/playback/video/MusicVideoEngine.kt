package hyro.music.bish4l.playback.video

import android.content.Context
import android.os.SystemClock
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.music.innertube.video.Connection
import com.music.innertube.video.LoadTickets
import com.music.innertube.video.SyncInput
import com.music.innertube.video.SyncStep
import com.music.innertube.video.VideoConditions
import com.music.innertube.video.VideoDecision
import com.music.innertube.video.decideVideo
import com.music.innertube.video.isMusicVideoType
import com.music.innertube.video.seekLead
import com.music.innertube.video.syncStep
import hyro.music.bish4l.constants.DataSaverEnabledKey
import hyro.music.bish4l.constants.DefaultMusicVideoMode
import hyro.music.bish4l.constants.MusicVideoMode
import hyro.music.bish4l.constants.MusicVideoModeKey
import hyro.music.bish4l.constants.MusicVideoQuality
import hyro.music.bish4l.constants.MusicVideoQualityKey
import hyro.music.bish4l.extensions.currentMetadata
import hyro.music.bish4l.extensions.toEnum
import hyro.music.bish4l.playback.MusicService
import hyro.music.bish4l.utils.dataStore
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import timber.log.Timber

/** @property expected a picture is on its way or showing for [videoId]; other moving artwork should wait. */
data class VideoUiState(
    val videoId: String? = null,
    val expected: Boolean = false,
    val showing: Boolean = false,
    val aspect: Float = 16f / 9f,
    /** The quality on screen, such as 1080, and every one this video could play in. */
    val quality: Int? = null,
    val offered: List<Int> = emptyList(),
)

/**
 * A music video's picture: a second player, silent, that follows the sound's position. The sound
 * is only ever read, so nothing that goes wrong here can stop it. Main thread only.
 *
 * The method is adapted from BitChord's MusicVideoPlayer.kt
 * (https://github.com/kushagrasinghx/BitChord, GPL-3.0), by Kushagra Singh and BitChord
 * contributors.
 */
@OptIn(UnstableApi::class)
object MusicVideoEngine {
    private const val TAG = "MusicVideo"
    private const val SYNC_EVERY_MS = 250L
    private const val HIDDEN_FOR_MS = 4_000L
    private const val RETRY_AFTER_MS = 30_000L
    /** Long enough for the screen to be built again after turning. */
    private const val LET_GO_AFTER_MS = 3_000L
    private const val SAFE_HEIGHT = 720
    /** Kept after showing, so a small step back doesn't download it again. */
    private const val KEEP_BEHIND_MS = 10_000
    private val REFUSED = setOf(403, 404, 410)

    private data class Settings(val mode: MusicVideoMode, val quality: MusicVideoQuality, val dataSaver: Boolean)

    private val scope = MainScope()
    private val _state = MutableStateFlow(VideoUiState())
    val state: StateFlow<VideoUiState> = _state.asStateFlow()

    private var owner: Any? = null
    private var service: MusicService? = null
    private var watcher: ConnectionWatcher? = null
    private var attachJob: Job? = null
    private var letGoJob: Job? = null
    private var settings: Settings? = null
    private var onScreen = false

    private var sound: ExoPlayer? = null
    private var picture: ExoPlayer? = null
    private var view: TextureView? = null

    private var loadedId: String? = null
    private var loadedCap = 0
    private val tickets = LoadTickets()
    private var loadJob: Job? = null
    private var syncJob: Job? = null
    private var hideJob: Job? = null
    private var holdJob: Job? = null
    private var retryJob: Job? = null
    private var lastSeekAt = 0L
    private var seekStartedAt = 0L
    private var seekLeadMs = 250L

    /** Settled for this session: no picture for this song at this height. */
    private val noPicture = HashSet<String>()
    /** Couldn't be reached; not asked again before this time. */
    private val retryAt = HashMap<String, Long>()
    /** Got a new link after a refusal already. */
    private val refreshed = HashSet<String>()
    /** Didn't decode at a higher quality. */
    private val stepDown = HashSet<String>()

    private val lifecycleObserver = LifecycleEventObserver { source, _ ->
        // The process counts as stopped a moment after its last screen, so a rotation isn't an exit.
        onScreen = source.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        evaluate()
    }

    private val soundListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (events.containsAny(
                    Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_TIMELINE_CHANGED,
                )
            ) evaluate()
            if (events.contains(Player.EVENT_POSITION_DISCONTINUITY)) {
                lastSeekAt = 0L
                holdJob?.cancel()
            }
            if (events.containsAny(
                    Player.EVENT_POSITION_DISCONTINUITY, Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_PLAYBACK_PARAMETERS_CHANGED,
                )
            ) sync()
        }
    }

    private val pictureListener = object : Player.Listener {
        override fun onRenderedFirstFrame() {
            if (loadedId != null && view != null) _state.value = _state.value.copy(showing = true)
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                _state.value = _state.value.copy(aspect = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY && seekStartedAt > 0L) {
                seekLeadMs = ((seekLeadMs + SystemClock.elapsedRealtime() - seekStartedAt) / 2).coerceIn(0L, 1_500L)
                seekStartedAt = 0L
            }
        }

        override fun onPlayerError(error: PlaybackException) = onPictureError(error)
    }

    fun attach(owner: Any, service: MusicService) {
        this.owner = owner
        letGoJob?.cancel()
        if (this.service === service) return
        stopFollowing()
        this.service = service
        val connection = ConnectionWatcher(service).also { watcher = it }.connection
        ProcessLifecycleOwner.get().lifecycle.addObserver(lifecycleObserver)
        attachJob = scope.launch {
            // Crossfade swaps in a new player, so the current one is always taken from the flow.
            launch { service.playerFlow.collect { follow(it) } }
            launch { connection.collect { evaluate() } }
            launch {
                service.dataStore.data.map {
                    Settings(
                        it[MusicVideoModeKey].toEnum(DefaultMusicVideoMode),
                        it[MusicVideoQualityKey].toEnum(MusicVideoQuality.AUTO),
                        it[DataSaverEnabledKey] ?: false,
                    )
                }.distinctUntilChanged().collect {
                    settings = it
                    evaluate()
                }
            }
        }
    }

    /**
     * Only the latest [owner] can let go, and not at once: turning the phone builds the screen
     * again, and the video would have to be downloaded again with it. Leaving the app unloads it
     * sooner, through [onScreen].
     */
    fun detach(owner: Any) {
        if (this.owner !== owner) return
        this.owner = null
        letGoJob = scope.launch {
            delay(LET_GO_AFTER_MS)
            stopFollowing()
        }
    }

    private fun stopFollowing() {
        attachJob?.cancel()
        attachJob = null
        retryJob?.cancel()
        ProcessLifecycleOwner.get().lifecycle.removeObserver(lifecycleObserver)
        watcher?.stop()
        watcher = null
        follow(null)
        service = null
        settings = null
        unload()
        _state.value = VideoUiState()
        picture?.release()
        picture = null
    }

    private fun follow(player: ExoPlayer?) {
        if (sound === player) return
        sound?.removeListener(soundListener)
        sound = player
        player?.addListener(soundListener)
        evaluate()
    }

    /** Whether the settings let any video show on this connection. */
    fun isAllowedNow(): Boolean {
        val chosen = settings ?: return false
        if (chosen.dataSaver) return false
        return when (watcher?.connection?.value) {
            Connection.UNMETERED -> chosen.mode != MusicVideoMode.OFF
            Connection.METERED -> chosen.mode == MusicVideoMode.ALWAYS
            else -> false
        }
    }

    /** Shows the picture on [target], which must be visible, until the returned function is called. */
    fun claim(target: TextureView): () -> Unit {
        view = target
        _state.value = _state.value.copy(showing = false)
        picture?.let {
            it.setVideoTextureView(target)
            // Straight back to the sound's moment. A paused player also draws nothing on a new view
            // until it is asked to.
            val from = sound
            if (loadedId != null && from != null) {
                seekPicture(it, from.currentPosition + if (from.isPlaying) leadFor(it, from.currentPosition) else 0L)
            }
        }
        evaluate()
        return {
            if (view === target) {
                view = null
                picture?.clearVideoTextureView(target)
                evaluate()
            }
        }
    }

    private fun isKnownPictureless(id: String, cap: Int) =
        "$id@$cap" in noPicture || (retryAt[id] ?: 0L) > SystemClock.elapsedRealtime()

    private fun decide(): Pair<String?, VideoDecision> {
        val song = sound?.currentMetadata
        val chosen = settings
        if (song == null || chosen == null) return null to VideoDecision.Stop
        val conditions = VideoConditions(
            isMusicVideo = isMusicVideoType(song.musicVideoType),
            appOnScreen = onScreen,
            pictureVisible = true,
            mode = chosen.mode,
            quality = chosen.quality,
            connection = watcher?.connection?.value ?: Connection.NONE,
            dataSaver = chosen.dataSaver,
            casting = service?.castConnectionHandler?.isCasting?.value == true,
        )
        val allowed = decideVideo(conditions) as? VideoDecision.Play ?: return song.id to VideoDecision.Stop
        val cap = if (song.id in stepDown) minOf(allowed.maxHeight, SAFE_HEIGHT) else allowed.maxHeight
        return song.id to when {
            isKnownPictureless(song.id, cap) -> VideoDecision.Stop
            view == null -> decideVideo(conditions.copy(pictureVisible = false))
            else -> VideoDecision.Play(cap)
        }
    }

    /** Brings the picture in line with everything that decides whether it may play. */
    private fun evaluate() {
        val (id, decision) = decide()
        if (id == null || decision is VideoDecision.Stop) {
            unload()
            _state.value = VideoUiState()
            return
        }
        if (_state.value.videoId != id || !_state.value.expected) _state.value = VideoUiState(videoId = id, expected = true)
        when (decision) {
            is VideoDecision.Play -> {
                hideJob?.cancel()
                hideJob = null
                if (loadedId == id && loadedCap == decision.maxHeight) {
                    if (loadJob?.isActive != true) startSync()
                } else if (sound?.isPlaying == true || loadedId == id) {
                    // The sound goes first; a quality change may also load while paused.
                    load(id, decision.maxHeight)
                } else if (loadedId != null) {
                    unload()
                }
            }

            else -> {
                if (loadedId != id) unload()
                syncJob?.cancel()
                syncJob = null
                holdJob?.cancel()
                picture?.playWhenReady = false
                if (loadedId != null && hideJob?.isActive != true) {
                    hideJob = scope.launch {
                        delay(HIDDEN_FOR_MS)
                        unload()
                    }
                }
            }
        }
    }

    private fun load(id: String, cap: Int) {
        unload()
        loadedId = id
        loadedCap = cap
        val ticket = tickets.next()
        loadJob = scope.launch {
            val video = try {
                MusicVideoResolver.resolve(id, cap, h264Only = id in stepDown)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (tickets.isCurrent(ticket)) giveUp(id, cap, forNow = true, why = e.javaClass.simpleName)
                return@launch
            }
            if (!tickets.isCurrent(ticket)) return@launch
            if (video == null) giveUp(id, cap, forNow = false, why = "none offered") else show(video)
        }
    }

    private fun show(video: ResolvedVideo) {
        val context = service ?: return
        val player = picture ?: createPicture(context).also { picture = it }
        Timber.tag(TAG).d("Picture for %s: %dx%d", video.videoId, video.width, video.height)
        _state.value = _state.value.copy(
            aspect = video.width.toFloat() / video.height, quality = video.quality, offered = video.offered,
        )
        view?.let(player::setVideoTextureView)
        val source = ProgressiveMediaSource.Factory(MusicVideoResolver.dataSourceFactory(video))
            .createMediaSource(MediaItem.fromUri(video.url))
        lastSeekAt = SystemClock.elapsedRealtime()
        seekStartedAt = lastSeekAt
        player.setMediaSource(source, (sound?.currentPosition ?: 0L).coerceAtLeast(0L) + seekLeadMs)
        player.playWhenReady = view != null && sound?.isPlaying == true
        player.prepare()
        if (view != null) startSync()
    }

    private fun createPicture(context: Context): ExoPlayer =
        ExoPlayer.Builder(context)
            // About 20 seconds ahead at most, so a skipped song wastes little data.
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(15_000, 20_000, 1_000, 1_500)
                    .setBackBuffer(KEEP_BEHIND_MS, true)
                    .build(),
            )
            .build()
            .apply {
                volume = 0f
                trackSelectionParameters = trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .build()
                addListener(pictureListener)
            }

    private fun onPictureError(error: PlaybackException) {
        val id = loadedId ?: return
        val cap = loadedCap
        val refused = generateSequence<Throwable>(error) { it.cause }
            .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
            .any { it.responseCode in REFUSED }
        val undecodable = error.errorCode in
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED..PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED
        MusicVideoResolver.forget(id)
        when {
            refused && refreshed.add(id) -> load(id, cap)
            undecodable && cap > SAFE_HEIGHT && stepDown.add(id) -> {
                unload()
                evaluate()
            }
            else -> giveUp(id, cap, forNow = !refused && !undecodable, why = error.errorCodeName)
        }
    }

    /** Leaves the artwork in place: until the next start of the app, or [forNow] for half a minute. */
    private fun giveUp(id: String, cap: Int, forNow: Boolean, why: String) {
        Timber.tag(TAG).d("No picture for %s at %d: %s", id, cap, why)
        if (forNow) {
            retryAt[id] = SystemClock.elapsedRealtime() + RETRY_AFTER_MS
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
        loadJob = null
        syncJob = null
        hideJob = null
        seekStartedAt = 0L
        if (loadedId == null) return
        loadedId = null
        _state.value = _state.value.copy(showing = false)
        picture?.let {
            it.stop()
            it.clearMediaItems()
        }
    }

    private fun startSync() {
        if (syncJob?.isActive == true) return
        syncJob = scope.launch {
            while (isActive) {
                // Casting has no event of its own here, so it is looked at on the way.
                if (service?.castConnectionHandler?.isCasting?.value == true) evaluate() else sync()
                delay(SYNC_EVERY_MS)
            }
        }
    }

    private fun sync() {
        val from = sound ?: return
        val to = picture ?: return
        if (syncJob == null || loadedId == null || to.playbackState == Player.STATE_IDLE) return
        val playing = from.isPlaying
        if (!playing) holdJob?.cancel() else if (holdJob?.isActive == true) return
        to.playWhenReady = playing
        val step = syncStep(
            SyncInput(
                soundMs = from.currentPosition,
                pictureMs = to.currentPosition,
                soundPlaying = playing,
                soundSpeed = from.playbackParameters.speed,
                pictureReady = to.playbackState == Player.STATE_READY,
                pictureEnded = to.playbackState == Player.STATE_ENDED,
                pictureDurationMs = to.duration,
                sinceSeekMs = SystemClock.elapsedRealtime() - lastSeekAt,
                seekLeadMs = leadFor(to, from.currentPosition),
            ),
        )
        when (step) {
            is SyncStep.Speed ->
                if (abs(to.playbackParameters.speed - step.value) > 0.005f) to.playbackParameters = PlaybackParameters(step.value)
            is SyncStep.Seek -> seekPicture(to, step.positionMs)
            is SyncStep.Hold -> {
                to.playWhenReady = false
                holdJob = scope.launch {
                    delay(step.forMs)
                    to.playWhenReady = sound?.isPlaying == true
                }
            }
            SyncStep.Wait -> Unit
        }
    }

    private fun hasDownloaded(player: ExoPlayer, positionMs: Long) =
        positionMs in player.currentPosition - KEEP_BEHIND_MS..player.bufferedPosition

    private fun leadFor(player: ExoPlayer, soundMs: Long): Long =
        seekLead(soundMs, if (hasDownloaded(player, soundMs)) player.bufferedPosition else 0L, seekLeadMs)

    private fun seekPicture(player: ExoPlayer, positionMs: Long) {
        holdJob?.cancel()
        lastSeekAt = SystemClock.elapsedRealtime()
        // Only a jump that has to download says how long downloading takes.
        seekStartedAt = if (hasDownloaded(player, positionMs)) 0L else lastSeekAt
        player.seekTo(positionMs.coerceAtLeast(0L))
    }
}
