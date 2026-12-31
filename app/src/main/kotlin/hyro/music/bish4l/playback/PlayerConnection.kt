

package hyro.music.bish4l.playback

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import hyro.music.bish4l.utils.PlaybackLogManager
import hyro.music.bish4l.utils.PlaybackLogLevel
import androidx.media3.common.Player
import androidx.media3.common.Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM
import androidx.media3.common.Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM
import androidx.media3.common.Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM
import androidx.media3.common.Player.REPEAT_MODE_OFF
import androidx.media3.common.Player.STATE_ENDED
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.ExoPlayer
import hyro.music.bish4l.db.MusicDatabase
import hyro.music.bish4l.extensions.currentMetadata
import hyro.music.bish4l.extensions.getCurrentQueueIndex
import hyro.music.bish4l.extensions.getQueueWindows
import hyro.music.bish4l.extensions.metadata
import hyro.music.bish4l.extensions.togglePlayPause
import hyro.music.bish4l.playback.MusicService.MusicBinder
import hyro.music.bish4l.playback.queues.Queue
import hyro.music.bish4l.playback.video.MusicVideoEngine
import hyro.music.bish4l.playback.video.playingTime
import hyro.music.bish4l.playback.video.songTime
import hyro.music.bish4l.utils.reportException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import timber.log.Timber
import hyro.music.bish4l.constants.SponsorBlockEnabledKey
import hyro.music.bish4l.utils.dataStore
import hyro.music.bish4l.data.SponsorBlockRepository
import hyro.music.bish4l.models.SponsorBlockSegment
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerConnection(
    val context: Context,
    binder: MusicBinder,
    val database: MusicDatabase,
    parentScope: CoroutineScope,
) : Player.Listener {
    private companion object {
        private const val TAG = "PlayerConnection"
        private const val PLAYER_INIT_TIMEOUT_MS = 5000L 
    }

    /**
     * This connection's own scope, a child of [parentScope]. [dispose] cancels it, so the
     * player-flow collector cannot re-attach this listener (and with it [context]) to the
     * service's long-lived player after the connection has been released.
     */
    val scope: CoroutineScope =
        CoroutineScope(parentScope.coroutineContext + SupervisorJob(parentScope.coroutineContext[Job]))

    @Volatile
    private var disposed = false

    val service = binder.service
    private val playerReadinessFlow = service.isPlayerReady
    
    
    private fun getPlayerSafe(): ExoPlayer {
        return try {
            if (!playerReadinessFlow.value) {
                Timber.tag(TAG).w("Player accessed before service initialization complete; returning best-effort reference")
            }
            service.player
        } catch (e: UninitializedPropertyAccessException) {
            Timber.tag(TAG).e(e, "Fatal: player property accessed but not initialized")
            throw IllegalStateException("MusicService.player not initialized; possible race condition in service startup", e)
        }
    }

    
    val player: ExoPlayer
        get() = getPlayerSafe()

    
    private val isPlayerInitialized = MutableStateFlow(service.isPlayerReady.value)

    val playbackState: MutableStateFlow<Int>
    private val playWhenReady: MutableStateFlow<Boolean>
    val isPlaying: kotlinx.coroutines.flow.StateFlow<Boolean>
    
    init {
        Timber.tag(TAG).d("PlayerConnection init: playerReady=${playerReadinessFlow.value}")
        
        
        val initialState = try {
            val initialPlayer = getPlayerSafe()
            Triple(initialPlayer.playbackState, initialPlayer.playWhenReady, 
                   initialPlayer.playWhenReady && initialPlayer.playbackState != STATE_ENDED)
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error during PlayerConnection initialization, using defaults")
            Triple(Player.STATE_IDLE, false, false)
        }
        
        playbackState = MutableStateFlow(initialState.first)
        playWhenReady = MutableStateFlow(initialState.second)
        isPlaying = combine(playbackState, playWhenReady) { state, ready ->
            ready && state != STATE_ENDED
        }.stateIn(
            scope,
            SharingStarted.Lazily,
            initialState.third
        )
        
        
        scope.launch {
            playerReadinessFlow.collect { ready ->
                isPlayerInitialized.value = ready
                if (ready) {
                    Timber.tag(TAG).d("Service player initialization detected by PlayerConnection")
                }
            }
        }
        
        Timber.tag(TAG).d("PlayerConnection state flows initialized successfully")
    }
    
    
    val isEffectivelyPlaying = combine(
        isPlaying,
        service.castConnectionHandler?.isCasting ?: MutableStateFlow(false),
        service.castConnectionHandler?.castIsPlaying ?: MutableStateFlow(false)
    ) { localPlaying, isCasting, castPlaying ->
        if (isCasting) castPlaying else localPlaying
    }.stateIn(
        scope,
        SharingStarted.Lazily,
        player.playbackState != STATE_ENDED && player.playWhenReady
    )
    
    val mediaMetadata = MutableStateFlow(player.currentMetadata)
    val currentSong =
        mediaMetadata.flatMapLatest {
            database.song(it?.original?.id)
        }.stateIn(
            scope,
            SharingStarted.Eagerly,
            null
        )
    val currentLyrics = mediaMetadata.flatMapLatest { mediaMetadata ->
        database.lyrics(mediaMetadata?.original?.id)
    }.stateIn(
        scope,
        SharingStarted.Eagerly,
        null
    )
    val currentFormat =
        mediaMetadata.flatMapLatest { mediaMetadata ->
            database.format(mediaMetadata?.id)
        }

    val queueTitle = MutableStateFlow<String?>(null)
    val queueWindows = MutableStateFlow<List<Timeline.Window>>(emptyList())
    val currentMediaItemIndex = MutableStateFlow(-1)
    val currentWindowIndex = MutableStateFlow(-1)

    val shuffleModeEnabled = MutableStateFlow(false)
    val repeatMode = MutableStateFlow(REPEAT_MODE_OFF)

    val canSkipPrevious = MutableStateFlow(true)
    val canSkipNext = MutableStateFlow(true)

    val error = MutableStateFlow<PlaybackException?>(null)
    val isMuted = service.isMuted

    val waitingForNetworkConnection = service.waitingForNetworkConnection
    val isPreparing: kotlinx.coroutines.flow.StateFlow<Boolean> = service.isPreparing
    val isCrossfading: kotlinx.coroutines.flow.StateFlow<Boolean> = service.isCrossfading
    val isAutomixing: kotlinx.coroutines.flow.StateFlow<Boolean> = service.isAutomixing
    val automixDebugInfo: kotlinx.coroutines.flow.StateFlow<MusicService.AutomixDebugInfo?> = service.automixDebugInfo
    val mixOutlook: kotlinx.coroutines.flow.StateFlow<MixOutlook> = service.mixOutlook

    
    interface RoomController {
        val isInRoom: Boolean
        val mayControl: Boolean
        fun playQueue(queue: Queue, startShuffled: Boolean? = null)
        fun addToQueue(items: List<MediaItem>, playNext: Boolean)
        fun togglePlayPause()
        fun play()
        fun pause()
        fun seekTo(positionMs: Long)
        fun seekToNext()
        fun seekToPrevious()
        fun startRadioSeamlessly()
        fun jumpToQueueIndex(index: Int)
        fun removeQueueItem(index: Int, mediaId: String)
        fun clearQueueAfterCurrent()
        fun moveQueueItem(fromIndex: Int, toIndex: Int, mediaId: String)

        /** Silence on this phone only; the room plays on. */
        fun stopHere()
    }

    var roomController: RoomController? = null

    @Volatile
    var allowInternalSync: Boolean = false

    private var attachedPlayer: Player? = null
    
    private val sponsorBlockRepository = SponsorBlockRepository()
    private var sponsorBlockJob: Job? = null
    private val sponsorBlockSegments = MutableStateFlow<List<SponsorBlockSegment>>(emptyList())

    init {
        try {
            
            scope.launch {
                service.playerFlow.collect { newPlayer ->
                    if (newPlayer != null && newPlayer != attachedPlayer) {
                        updateAttachedPlayer(newPlayer)
                    }
                }
            }
            
            
            if (attachedPlayer == null && service.isPlayerReady.value) {
                 updateAttachedPlayer(player)
            }

            MusicVideoEngine.attach(owner = this, service = service)

            Timber.tag(TAG).d("PlayerConnection flow observer registered")
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to initialize PlayerConnection listener or state")
            
            throw e
        }
    }

    private fun updateAttachedPlayer(newPlayer: Player) {
        if (disposed) return
        attachedPlayer?.removeListener(this)
        attachedPlayer = newPlayer
        newPlayer.addListener(this)
        
        
        playbackState.value = newPlayer.playbackState
        playWhenReady.value = newPlayer.playWhenReady
        mediaMetadata.value = newPlayer.currentMetadata
        queueTitle.value = service.queueTitle
        queueWindows.value = newPlayer.getQueueWindows()
        currentWindowIndex.value = newPlayer.getCurrentQueueIndex()
        currentMediaItemIndex.value = newPlayer.currentMediaItemIndex
        shuffleModeEnabled.value = newPlayer.shuffleModeEnabled
        repeatMode.value = newPlayer.repeatMode
        
        Timber.tag(TAG).d("Attached to new player instance: $newPlayer")
        
        startSponsorBlockPolling()
    }

    fun playQueue(queue: Queue, startShuffled: Boolean? = null) {
        val room = roomController
        if (!allowInternalSync && room?.isInRoom == true) {
            room.playQueue(queue, startShuffled)
            return
        }
        if (!playerReadinessFlow.value) {
            Timber.tag(TAG).w("playQueue called before player ready; delegating to service")
        }
        try {
            service.playQueue(queue, startShuffled = startShuffled)
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error in playQueue")
            throw e
        }
    }

    fun startRadioSeamlessly() {
        val room = roomController
        if (!allowInternalSync && room?.isInRoom == true) {
            room.startRadioSeamlessly()
            return
        }
        if (!playerReadinessFlow.value) {
            Timber.tag(TAG).w("startRadioSeamlessly called before player ready; delegating to service")
        }
        try {
            service.startRadioSeamlessly()
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error in startRadioSeamlessly")
            throw e
        }
    }

    fun playNext(item: MediaItem) = playNext(listOf(item))

    fun playNext(items: List<MediaItem>) {
        val room = roomController
        if (!allowInternalSync && room?.isInRoom == true) {
            room.addToQueue(items, playNext = true)
            return
        }
        try {
            service.playNext(items)
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error in playNext")
            throw e
        }
    }

    fun addToQueue(item: MediaItem) = addToQueue(listOf(item))

    fun addToQueue(items: List<MediaItem>) {
        val room = roomController
        if (!allowInternalSync && room?.isInRoom == true) {
            room.addToQueue(items, playNext = false)
            return
        }
        try {
            service.addToQueue(items)
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error in addToQueue")
            throw e
        }
    }

    fun toggleLike() {
        try {
            service.toggleLike()
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error in toggleLike")
        }
    }

    fun toggleMute() {
        service.toggleMute()
    }

    fun setMuted(muted: Boolean) {
        service.setMuted(muted)
    }

    fun toggleLibrary() {
        try {
            service.toggleLibrary()
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error in toggleLibrary")
        }
    }

    
    fun togglePlayPause() {
        val room = roomController
        if (!allowInternalSync && room?.isInRoom == true) {
            room.togglePlayPause()
            return
        }
        try {
            val castHandler = service.castConnectionHandler
            if (castHandler?.isCasting?.value == true) {
                if (castHandler.castIsPlaying.value) {
                    castHandler.pause()
                } else {
                    castHandler.play()
                }
            } else {
                player.togglePlayPause()
            }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error in togglePlayPause")
        }
    }
    
    
    fun play() {
        val room = roomController
        if (!allowInternalSync && room?.isInRoom == true) {
            room.play()
            return
        }
        try {
            val castHandler = service.castConnectionHandler
            if (castHandler?.isCasting?.value == true) {
                castHandler.play()
            } else {
                if (player.playbackState == Player.STATE_IDLE) {
                    player.prepare()
                }
                player.playWhenReady = true
            }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error in play")
        }
    }
    
    
    fun pause() {
        val room = roomController
        if (!allowInternalSync && room?.isInRoom == true) {
            room.pause()
            return
        }
        try {
            val castHandler = service.castConnectionHandler
            if (castHandler?.isCasting?.value == true) {
                castHandler.pause()
            } else {
                player.playWhenReady = false
            }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error in pause")
        }
    }

    
    /** The moment in the song that lyrics are timed to, also while its video plays. */
    fun songTime(playingMs: Long = player.currentPosition): Long = mediaMetadata.value?.songTime(playingMs) ?: playingMs

    fun seekToSongTime(songMs: Long) = seekTo(mediaMetadata.value?.playingTime(songMs) ?: songMs)

    fun seekTo(position: Long) {
        val room = roomController
        if (!allowInternalSync && room?.isInRoom == true) {
            room.seekTo(position)
            return
        }
        try {
            val castHandler = service.castConnectionHandler
            if (castHandler?.isCasting?.value == true) {
                castHandler.seekTo(position)
            } else {
                player.seekTo(position)
            }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error in seekTo")
        }
    }

    fun seekToNext() {
        val room = roomController
        if (!allowInternalSync && room?.isInRoom == true) {
            room.seekToNext()
            return
        }
        try {
            
            val castHandler = service.castConnectionHandler
            if (castHandler?.isCasting?.value == true) {
                castHandler.skipToNext()
                return
            }
            player.seekToNext()
            if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) {
                player.prepare()
            }
            player.playWhenReady = true
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error in seekToNext")
        }
    }

    fun seekToPrevious() {
        val room = roomController
        if (!allowInternalSync && room?.isInRoom == true) {
            room.seekToPrevious()
            return
        }
        try {
            
            val castHandler = service.castConnectionHandler
            if (castHandler?.isCasting?.value == true) {
                castHandler.skipToPrevious()
                return
            }

            
            
            if (player.currentPosition > 3000 || !player.hasPreviousMediaItem()) {
                player.seekTo(0)
                if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) {
                    player.prepare()
                }
                player.playWhenReady = true
            } else {
                
                player.seekToPreviousMediaItem()
                if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) {
                    player.prepare()
                }
                player.playWhenReady = true
            }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error in seekToPrevious")
        }
    }

    fun restartOrSeekPrevious() {
        seekToPrevious()
    }

    fun retry() {
        try {
            service.retryFromError()
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error in retry")
            player.prepare()
        }
    }

    override fun onPlaybackStateChanged(state: Int) {
        playbackState.value = state
        if (state == Player.STATE_READY || state == Player.STATE_BUFFERING) {
            error.value = null
        } else if (state == Player.STATE_IDLE) {
            if (!service.isAutoRecovering.value) {
                error.value = player.playerError
            }
        }
    }

    override fun onPlayWhenReadyChanged(
        newPlayWhenReady: Boolean,
        reason: Int,
    ) {
        playWhenReady.value = newPlayWhenReady
    }

    override fun onMediaItemTransition(
        mediaItem: MediaItem?,
        reason: Int,
    ) {
        mediaMetadata.value = mediaItem?.metadata
        currentMediaItemIndex.value = player.currentMediaItemIndex
        currentWindowIndex.value = player.getCurrentQueueIndex()
        updateCanSkipPreviousAndNext()
    }

    override fun onTimelineChanged(
        timeline: Timeline,
        reason: Int,
    ) {
        // The playing song can get details filled in, which is no change of song.
        mediaMetadata.value = player.currentMetadata
        queueWindows.value = player.getQueueWindows()
        queueTitle.value = service.queueTitle
        currentMediaItemIndex.value = player.currentMediaItemIndex
        currentWindowIndex.value = player.getCurrentQueueIndex()
        updateCanSkipPreviousAndNext()
    }

    override fun onShuffleModeEnabledChanged(enabled: Boolean) {
        shuffleModeEnabled.value = enabled
        queueWindows.value = player.getQueueWindows()
        currentWindowIndex.value = player.getCurrentQueueIndex()
        updateCanSkipPreviousAndNext()
    }

    override fun onRepeatModeChanged(mode: Int) {
        repeatMode.value = mode
        updateCanSkipPreviousAndNext()
    }

    override fun onPlayerErrorChanged(playbackError: PlaybackException?) {
        if (playbackError != null) {
            reportException(playbackError)
            PlaybackLogManager.log(PlaybackLogLevel.ERROR, "Player Error", playbackError.message)
        }
        if (playbackError == null || !service.isAutoRecovering.value) {
            error.value = playbackError
        }
    }

    private fun updateCanSkipPreviousAndNext() {
        if (!player.currentTimeline.isEmpty && player.currentMediaItemIndex != androidx.media3.common.C.INDEX_UNSET && player.currentMediaItemIndex >= 0 && player.currentMediaItemIndex < player.currentTimeline.windowCount) {
            val window =
                player.currentTimeline.getWindow(player.currentMediaItemIndex, Timeline.Window())
            canSkipPrevious.value = player.isCommandAvailable(COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM) ||
                    !window.isLive ||
                    player.isCommandAvailable(COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            canSkipNext.value = window.isLive &&
                    window.isDynamic ||
                    player.isCommandAvailable(COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
        } else {
            canSkipPrevious.value = false
            canSkipNext.value = false
        }
    }

    private fun startSponsorBlockPolling() {
        sponsorBlockJob?.cancel()
        sponsorBlockJob = scope.launch {
            val sponsorBlockEnabledFlow = context.dataStore.data.map { (try { it[SponsorBlockEnabledKey] } catch(e: Exception) { null }) ?: false }

            launch {
                combine(mediaMetadata, sponsorBlockEnabledFlow) { metadata, enabled ->
                    Pair(metadata, enabled)
                }.collect { (metadata, enabled) ->
                    if (enabled && metadata != null) {
                        val videoId = metadata.id
                        sponsorBlockSegments.value = sponsorBlockRepository.getSkipSegments(videoId)
                    } else {
                        sponsorBlockSegments.value = emptyList()
                    }
                }
            }

            launch {
                while (true) {
                    if (player.isPlaying) {
                        val currentSegments = sponsorBlockSegments.value
                        if (currentSegments.isNotEmpty()) {
                            val currentPosSec = player.currentPosition / 1000f
                            for (segment in currentSegments) {
                                if (currentPosSec >= segment.segment[0] && currentPosSec < segment.segment[1]) {
                                    Timber.d("SponsorBlock: skipping segment ${segment.category} from ${segment.segment[0]} to ${segment.segment[1]}")
                                    player.seekTo((segment.segment[1] * 1000).toLong())
                                    break
                                }
                            }
                        }
                    }
                    delay(500)
                }
            }
        }
    }

    /**
     * Releases this connection: stops its coroutines and removes it from the player's
     * listeners. The service's player outlives activities, so a connection that is not
     * disposed keeps its activity ([context]) reachable. Safe to call more than once.
     */
    fun dispose() {
        if (disposed) return
        disposed = true
        try {
            MusicVideoEngine.detach(owner = this)
            sponsorBlockJob?.cancel()
            scope.cancel()
            attachedPlayer?.removeListener(this)
            attachedPlayer = null
            Timber.tag(TAG).d("PlayerConnection disposed successfully")
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error during PlayerConnection disposal")
        }
    }
}