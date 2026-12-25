package hyro.music.bish4l.listentogether

import kotlinx.serialization.json.put
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonArray
import hyro.music.link.together.RoomPlayback
import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.getSystemService
import androidx.datastore.preferences.core.edit
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.music.innertube.YouTube
import com.music.innertube.models.WatchEndpoint
import dagger.hilt.android.qualifiers.ApplicationContext
import hyro.music.bish4l.R
import hyro.music.bish4l.app.updater.UpdatePrompt
import hyro.music.bish4l.constants.AccountNameKey
import hyro.music.bish4l.constants.ListenTogetherAutoApprovalKey
import hyro.music.bish4l.constants.ListenTogetherBlockedUsersKey
import hyro.music.bish4l.constants.ListenTogetherDeviceIdKey
import hyro.music.bish4l.constants.ListenTogetherSmartResyncKey
import hyro.music.bish4l.constants.ListenTogetherUsernameKey
import hyro.music.bish4l.extensions.currentMetadata
import hyro.music.bish4l.extensions.metadata
import hyro.music.bish4l.extensions.toMediaItem
import hyro.music.bish4l.models.MediaMetadata
import hyro.music.bish4l.models.MediaMetadata.Artist
import hyro.music.bish4l.playback.PlayerConnection
import hyro.music.bish4l.playback.queues.ListQueue
import hyro.music.bish4l.playback.queues.Queue
import hyro.music.bish4l.playback.queues.YouTubeQueue
import hyro.music.bish4l.utils.DesktopLink
import hyro.music.bish4l.utils.dataStore
import hyro.music.bish4l.utils.get
import hyro.music.bish4l.utils.isLocalMediaId
import hyro.music.link.together.RoomPhase
import hyro.music.link.together.RoomRequest
import hyro.music.link.together.RoomState
import hyro.music.link.together.RoomSuggestion
import hyro.music.link.together.RoomTrack
import hyro.music.link.together.TogetherClient
import hyro.music.link.together.TogetherException
import hyro.music.link.together.TogetherIdentity
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.websocket.WebSockets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

enum class ConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    RECONNECTING,
    ERROR,
}

enum class RoomRole {
    HOST,
    GUEST,
    NONE,
}

enum class LogLevel {
    INFO,
    WARNING,
    ERROR,
    DEBUG,
}

data class LogEntry(
    val timestamp: String,
    val level: LogLevel,
    val message: String,
    val details: String? = null,
    /** The same entry for a problem report: no names, room codes or song choices. */
    val report: String = message,
)

data class PendingSuggestTrack(
    val track: RoomTrack,
    val hostName: String?,
)

sealed class ListenTogetherEvent {
    data class RoomCreated(val roomCode: String) : ListenTogetherEvent()
    data class JoinApproved(val roomCode: String) : ListenTogetherEvent()
    data class JoinRejected(val reason: String) : ListenTogetherEvent()
    data class Kicked(val reason: String) : ListenTogetherEvent()
    data class RoomEnded(val reason: String, val message: String) : ListenTogetherEvent()
    data class JoinRequestReceived(val request: RoomRequest) : ListenTogetherEvent()
    data class SuggestionReceived(val suggestion: RoomSuggestion) : ListenTogetherEvent()
    data class SuggestionSent(val title: String) : ListenTogetherEvent()
    data class ServerError(val code: String, val message: String) : ListenTogetherEvent()
    data class ConnectionError(val error: String) : ListenTogetherEvent()
}

@Singleton
class ListenTogetherManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    companion object {
        private const val TAG = "ListenTogetherManager"
        private const val FOLLOW_POLL_MS = 250L
        private const val DRIFT_THRESHOLD_MS = 800L
        private const val SEEK_SETTLE_MS = 2_000L

        /** Closer than this is close enough: no seek before playing or while paused. */
        private const val CLOSE_ENOUGH_MS = 300L

        /** How long to wait for the room's answer to a button before following it again. */
        private const val ANSWER_WAIT_MS = 3_000L

        /** Near a song's end, catching up would only replay its last moment. */
        private const val SONG_END_MS = 1_500L
        private const val MAX_LOG_ENTRIES = 500

        private const val NOTIFICATION_CHANNEL_ID = "listen_together_channel"
        const val ACTION_APPROVE_JOIN = "hyro.music.bish4l.LISTEN_TOGETHER_APPROVE_JOIN"
        const val ACTION_REJECT_JOIN = "hyro.music.bish4l.LISTEN_TOGETHER_REJECT_JOIN"
        const val ACTION_APPROVE_SUGGESTION = "hyro.music.bish4l.LISTEN_TOGETHER_APPROVE_SUGGESTION"
        const val ACTION_REJECT_SUGGESTION = "hyro.music.bish4l.LISTEN_TOGETHER_REJECT_SUGGESTION"
        const val EXTRA_REQUEST_ID = "extra_request_id"
        const val EXTRA_SUGGESTION_ID = "extra_suggestion_id"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"

        @Volatile
        private var instance: ListenTogetherManager? = null

        fun getInstance(): ListenTogetherManager? = instance

        fun normalizeRoomCode(raw: String): String =
            raw.trim()
                .uppercase()
                .replace('I', '1')
                .replace('L', '1')
                .replace('O', '0')
                .filter { it.isLetterOrDigit() }

        fun isValidRoomCode(raw: String): Boolean = normalizeRoomCode(raw).length == 6
    }

    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val httpClient = HttpClient(OkHttp) {
        engine {
            config {
                readTimeout(0, TimeUnit.MILLISECONDS)
                pingInterval(20, TimeUnit.SECONDS)
            }
        }
        install(HttpTimeout) {
            connectTimeoutMillis = 10_000
            requestTimeoutMillis = 15_000
        }
        install(WebSockets)
    }

    private val idTokenProvider: suspend () -> String = {
        val relay = DesktopLink.relay(context)
            ?: throw TogetherException("unauthenticated", "Listen Together needs Firebase configuration.")
        relay.idToken()
    }

    private val prefs by lazy { context.getSharedPreferences("listen_together", Context.MODE_PRIVATE) }
    private val deviceId: String by lazy {
        val existing = prefs.getString("device_id", null)?.takeIf { it.isNotBlank() }
            ?: runCatching { context.dataStore.get(ListenTogetherDeviceIdKey, "") }.getOrDefault("").takeIf { it.isNotBlank() }
        val resolved = existing ?: UUID.randomUUID().toString()
        prefs.edit().putString("device_id", resolved).apply()
        scope.launch(Dispatchers.IO) {
            runCatching { context.dataStore.edit { it[ListenTogetherDeviceIdKey] = resolved } }
        }
        resolved
    }

    private val _roomState = MutableStateFlow(RoomState())
    val roomState: StateFlow<RoomState> = _roomState.asStateFlow()

    val connectionState: StateFlow<ConnectionState> = _roomState
        .map { state ->
            when (state.phase) {
                RoomPhase.IDLE, RoomPhase.ENDED -> ConnectionState.DISCONNECTED
                RoomPhase.CONNECTING, RoomPhase.WAITING -> ConnectionState.CONNECTING
                RoomPhase.IN_ROOM -> if (state.connected) ConnectionState.CONNECTED else ConnectionState.RECONNECTING
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, ConnectionState.DISCONNECTED)

    val role: StateFlow<RoomRole> = _roomState
        .map { state ->
            when (state.phase) {
                RoomPhase.IN_ROOM -> if (state.isHost) RoomRole.HOST else RoomRole.GUEST
                RoomPhase.WAITING -> RoomRole.GUEST
                else -> RoomRole.NONE
            }
        }
        .stateIn(scope, SharingStarted.Eagerly, RoomRole.NONE)

    val guestPlaybackRestricted: StateFlow<Boolean> = _roomState
        .map { it.phase == RoomPhase.IN_ROOM && !it.mayControl }
        .stateIn(scope, SharingStarted.Eagerly, false)

    private val _activeServerUrl = MutableStateFlow(ListenTogetherServers.resolveServerUrl(context))
    val activeServerUrl: StateFlow<String> = _activeServerUrl.asStateFlow()

    private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

    private val _blockedUsernames = MutableStateFlow<Set<String>>(emptySet())
    val blockedUsernames: StateFlow<Set<String>> = _blockedUsernames.asStateFlow()

    private val _events = MutableSharedFlow<ListenTogetherEvent>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val events: SharedFlow<ListenTogetherEvent> = _events.asSharedFlow()

    private val _pendingSuggestDialog = MutableStateFlow<PendingSuggestTrack?>(null)
    val pendingSuggestDialog: StateFlow<PendingSuggestTrack?> = _pendingSuggestDialog.asStateFlow()

    private val autoApprovalEnabled = MutableStateFlow(false)
    private val smartResyncEnabled = MutableStateFlow(true)

    val isInRoom: Boolean get() = _roomState.value.phase == RoomPhase.IN_ROOM

    /** In a room and connected to the player: the room decides what plays on this phone. */
    val drivesPlayer: Boolean get() = isInRoom && playerConnection != null
    val isHost: Boolean get() = _roomState.value.isHost
    val canControlMusic: Boolean get() = !isInRoom || _roomState.value.mayControl
    val isGuestPlaybackRestricted: Boolean get() = isInRoom && !_roomState.value.mayControl

    private var clientScope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var client: TogetherClient = TogetherClient(
        http = httpClient,
        idToken = idTokenProvider,
        scope = clientScope,
        server = _activeServerUrl.value,
    )
    private var clientCollectorJob: Job? = null
    private var enterJob: Job? = null
    private var followJob: Job? = null
    private var resolveJob: Job? = null

    private val _isPendingJoin = MutableStateFlow(false)
    val isPendingJoin: StateFlow<Boolean> = _isPendingJoin.asStateFlow()

    @Volatile
    private var isEnteringRoom = false
    @Volatile
    private var pendingEnterCode: String? = null

    private var playerConnection: PlayerConnection? = null
    private var listenedPlayer: Player? = null
    private var wakeLock: PowerManager.WakeLock? = null

    /** The manager itself is changing the player: its listener must not take that for the person. */
    @Volatile
    private var isSyncing = false

    private var lastAppliedSignature: List<String>? = null

    /** The room's playback state the player was last brought in line with. */
    private var appliedSeq: Int = -1
    private var lastSeekAppliedAtMs: Long = 0L

    /** A button was pressed here in this state of the room; its answer is still on the way. */
    private var askedInSeq: Int = -1
    private var askedAtMs: Long = 0L
    private val songEnds = SongEnds()

    /** The state of the room whose song couldn't be played on this phone. */
    private var failedInSeq: Int = -1

    private val _localPauses = MutableStateFlow<Set<LocalPause>>(emptySet())

    /** Why the music is paused on this phone only. Empty: this phone follows the room. */
    val localPauses: StateFlow<Set<LocalPause>> = _localPauses.asStateFlow()
    private var lastActivitySeenAtMs: Long = -1L
    private var lastErrorShown: String? = null

    private var seenRequestIds: Set<String> = emptySet()
    private var autoHandledRequestIds: Set<String> = emptySet()
    private var seenSuggestionIds: Set<String> = emptySet()
    private val joinRequestNotifications = ConcurrentHashMap<String, Int>()
    private val suggestionNotifications = ConcurrentHashMap<String, Int>()

    private val roomController = object : PlayerConnection.RoomController {
        override val isInRoom: Boolean
            get() = this@ListenTogetherManager.isInRoom

        override val mayControl: Boolean
            get() = this@ListenTogetherManager.canControlMusic

        override fun playQueue(queue: Queue, startShuffled: Boolean?) {
            val state = _roomState.value
            if (state.phase != RoomPhase.IN_ROOM) return
            if (!state.mayControl) {
                promptSuggestFromQueue(queue)
                return
            }
            playQueueInRoom(queue, startShuffled)
        }

        override fun addToQueue(items: List<MediaItem>, playNext: Boolean) = addSongs(items, playNext)

        override fun togglePlayPause() {
            if (!isInRoom) return
            if (_localPauses.value.isNotEmpty()) return resumeHere()
            if (retryHere()) return
            if (!mayControlOrSay()) return
            val state = client.state.value
            when {
                waitingTooLong(state) -> moveOn(client, state, byPerson = true)
                state.playback.isPlaying -> {
                    asked()
                    client.pause(client.playheadNow())
                }
                else -> playFromHere(state)
            }
        }

        override fun play() {
            if (!isInRoom) return
            if (_localPauses.value.isNotEmpty()) return resumeHere()
            if (retryHere()) return
            if (!mayControlOrSay()) return
            val state = client.state.value
            if (waitingTooLong(state)) moveOn(client, state, byPerson = true)
            else if (!state.playback.isPlaying) playFromHere(state)
        }

        override fun pause() {
            if (!isInRoom || _localPauses.value.isNotEmpty() || !mayControlOrSay()) return
            if (!client.state.value.playback.isPlaying) return
            asked()
            client.pause(client.playheadNow())
        }

        override fun seekTo(positionMs: Long) {
            if (!isInRoom || !mayControlOrSay()) return
            val position = positionMs.coerceAtLeast(0L)
            asked()
            playerConnection?.let { connection -> withInternalSync(connection) { seek(connection.player, position) } }
            client.seek(position)
        }

        override fun seekToNext() {
            if (!isInRoom || !mayControlOrSay()) return
            asked()
            client.next()
        }

        override fun seekToPrevious() {
            if (!isInRoom || !mayControlOrSay()) return
            asked()
            val state = client.state.value
            // Like the player on its own: restart the song first, go back on a second press.
            if (client.playheadNow() > 3_000L || state.playback.queueIndex <= 0) client.seek(0L) else client.previous()
        }

        override fun stopHere() = pauseHere(LocalPause.PERSON)

        override fun startRadioSeamlessly() {
            val state = _roomState.value
            if (state.phase != RoomPhase.IN_ROOM) return
            if (!state.mayControl) {
                toast(context.getString(R.string.listen_together_host_only_toast))
                return
            }
            val currentId = state.playback.track?.videoId ?: return
            resolveJob?.cancel()
            resolveJob = scope.launch {
                val radioItems = withContext(Dispatchers.IO) {
                    runCatching {
                        YouTubeQueue(WatchEndpoint(videoId = currentId))
                            .getInitialStatus()
                            .items
                            .filter { it.mediaId != currentId && !it.mediaId.isLocalMediaId() }
                            .take(25)
                            .mapNotNull { it.metadata?.toRoomTrack() }
                    }.getOrDefault(emptyList())
                }
                if (radioItems.isNotEmpty() && isInRoom && canControlMusic) {
                    // Radio has no end: whatever doesn't fit isn't worth a message.
                    sendToQueue(radioItems, playNext = true)
                }
            }
        }

        override fun jumpToQueueIndex(index: Int) {
            val state = _roomState.value
            if (state.phase != RoomPhase.IN_ROOM) return
            if (!state.mayControl) {
                val item = state.queue.items.getOrNull(index) ?: return
                _pendingSuggestDialog.value = PendingSuggestTrack(
                    track = item,
                    hostName = state.members.firstOrNull { it.isHost }?.displayName,
                )
                return
            }
            asked()
            client.jumpTo(index)
        }

        override fun removeQueueItem(index: Int, mediaId: String) {
            val state = _roomState.value
            if (state.phase != RoomPhase.IN_ROOM || !state.mayControl) return
            client.queueRemove(mediaId)
        }

        override fun clearQueueAfterCurrent() {
            val state = _roomState.value
            if (state.phase != RoomPhase.IN_ROOM || !state.mayControl) return
            client.queueClear()
        }

        override fun moveQueueItem(fromIndex: Int, toIndex: Int, mediaId: String) {
            val state = _roomState.value
            if (state.phase != RoomPhase.IN_ROOM || !state.mayControl) return
            client.queueMove(fromIndex, toIndex, mediaId)
        }
    }

    /**
     * What happens to the player without a button in the app: a song ending, the system pausing it,
     * and the notification, lock screen, headset or widget buttons.
     */
    private val playerListener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!isInRoom) return
            if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) return onSongEnded()
            if (isSyncing) return
            if (playWhenReady) return onPlayPressedOutside()
            when (reason) {
                Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> pauseHere(LocalPause.HEADPHONES)
                Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST -> onPausePressedOutside()
                // Audio focus and the like: the system's doing, so only here.
                else -> pauseHere(LocalPause.OTHER_SOUND)
            }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            if (!isInRoom) return
            if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) return onSongEnded()
            if (isSyncing || reason != Player.DISCONTINUITY_REASON_SEEK || _localPauses.value.isNotEmpty()) return
            val state = client.state.value
            if (!state.mayControl) return
            if (oldPosition.mediaItemIndex == newPosition.mediaItemIndex) {
                // Playback recovering from an error seeks to where it already was.
                if (abs(newPosition.positionMs - oldPosition.positionMs) < 1_000L) return
                asked()
                client.seek(newPosition.positionMs.coerceAtLeast(0L))
            } else {
                val id = newPosition.mediaItem?.mediaId ?: return
                val items = state.queue.items
                val index = newPosition.mediaItemIndex.takeIf { items.getOrNull(it)?.videoId == id } ?: items.indexOfFirst { it.videoId == id }
                if (index < 0) return
                asked()
                client.jumpTo(index)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED && (playerConnection?.player?.mediaItemCount ?: 0) > 0) onSongEnded()
        }
    }

    /** Pause on the notification, lock screen, headset or widget. */
    private fun onPausePressedOutside() {
        val state = client.state.value
        if (!state.mayControl) return pauseHere(LocalPause.PERSON)
        if (!state.playback.isPlaying) return
        asked()
        client.pause(client.playheadNow())
    }

    /** Play on the notification, lock screen, headset or widget. */
    private fun onPlayPressedOutside() {
        if (_localPauses.value.isNotEmpty()) return resumeHere()
        if (retryHere()) return
        val state = client.state.value
        val waiting = songEnds.waiting(state.playback.seq)
        if (state.playback.isPlaying && !waiting) return
        // The room starts everyone at one moment; until then this phone holds still.
        playerConnection?.let { connection -> withInternalSync(connection) { connection.player.playWhenReady = false } }
        if (!state.mayControl) return
        if (waitingTooLong(state)) moveOn(client, state, byPerson = true)
        else if (!waiting) playFromHere(state)
    }

    init {
        instance = this
        ensureNotificationChannel()
        loadBlockedUsernames()
        observePreferences()
        attachClientCollector(client)
    }

    fun initialize() {
        // Singleton already initialized in init; kept for ViewModel compatibility.
    }

    private fun observePreferences() {
        scope.launch {
            context.dataStore.data
                .map { runCatching { it[ListenTogetherAutoApprovalKey] }.getOrNull() ?: false }
                .distinctUntilChanged()
                .collect { enabled ->
                    autoApprovalEnabled.value = enabled
                    if (enabled && isInRoom && isHost) {
                        processPendingRequests(_roomState.value)
                    }
                }
        }
        scope.launch {
            context.dataStore.data
                .map { runCatching { it[ListenTogetherSmartResyncKey] }.getOrNull() ?: true }
                .distinctUntilChanged()
                .collect { enabled -> smartResyncEnabled.value = enabled }
        }
    }

    private fun loadBlockedUsernames() {
        scope.launch(Dispatchers.IO) {
            val loaded = runCatching {
                val raw = context.dataStore.get(ListenTogetherBlockedUsersKey, "")
                if (raw.isNotEmpty()) json.decodeFromString<List<String>>(raw).toSet() else emptySet()
            }.getOrDefault(emptySet())
            _blockedUsernames.value = loaded
        }
    }

    private fun persistBlockedUsernames(updated: Set<String>) {
        scope.launch(Dispatchers.IO) {
            runCatching {
                val encoded = json.encodeToString(updated.toList())
                context.dataStore.edit { it[ListenTogetherBlockedUsersKey] = encoded }
            }.onFailure { log(LogLevel.ERROR, "Failed to save blocked users", it.message) }
        }
    }

    fun resolveDefaultDisplayName(): String {
        val saved = runCatching { context.dataStore.get(ListenTogetherUsernameKey, "") }.getOrDefault("").trim()
        if (saved.isNotEmpty()) return saved.take(40)
        val account = runCatching { context.dataStore.get(AccountNameKey, "") }.getOrDefault("").trim()
        if (account.isNotEmpty() && !account.equals("Guest", ignoreCase = true)) return account.take(40)
        return Build.MODEL.orEmpty().trim().ifEmpty { "Listener" }.take(40)
    }

    fun inviteWebUrl(code: String): String =
        "${_activeServerUrl.value.trimEnd('/')}/join/${normalizeRoomCode(code)}"

    fun inviteAppUrl(code: String): String =
        "hyromusic://room/${normalizeRoomCode(code)}"

    fun serverNow(): Long = client.serverNow()

    fun playheadNow(): Long = client.playheadNow()

    fun setPlayerConnection(connection: PlayerConnection?) {
        val old = playerConnection
        if (old != null && old !== connection) {
            old.roomController = null
            // Without the room driving it, the player must carry on by itself.
            runCatching { old.player.pauseAtEndOfMediaItems = false }
        }
        playerConnection = connection
        if (connection == null) {
            listenTo(null)
            runCatching { old?.service?.onListenTogetherChanged() }
            return
        }
        connection.roomController = roomController
        runCatching { listenTo(connection.player) }
        if (isInRoom) {
            lastAppliedSignature = null
            runCatching { connection.service.onListenTogetherChanged() }
            follow(client)
        }
    }

    /** Listens to the player that is playing now; the service can swap in a new one. */
    private fun listenTo(player: Player?) {
        if (listenedPlayer === player) return
        runCatching { listenedPlayer?.removeListener(playerListener) }
        listenedPlayer = player
        player?.addListener(playerListener)
    }

    private fun ensureFreshClient(): TogetherClient {
        val desiredUrl = ListenTogetherServers.resolveServerUrl(context)
        val currentPhase = _roomState.value.phase
        if (desiredUrl != _activeServerUrl.value || currentPhase == RoomPhase.ENDED || currentPhase == RoomPhase.IDLE) {
            if (desiredUrl != _activeServerUrl.value) {
                clientCollectorJob?.cancel()
                clientScope.cancel()
                clientScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
                _activeServerUrl.value = desiredUrl
                client = TogetherClient(
                    http = httpClient,
                    idToken = idTokenProvider,
                    scope = clientScope,
                    server = desiredUrl,
                )
                attachClientCollector(client)
            }
        }
        return client
    }

    private fun attachClientCollector(targetClient: TogetherClient) {
        clientCollectorJob?.cancel()
        clientCollectorJob = scope.launch {
            targetClient.state.collect { next ->
                if (isEnteringRoom) {
                    if (next.phase == RoomPhase.IDLE) return@collect
                    isEnteringRoom = false
                    pendingEnterCode = null
                }
                val prev = _roomState.value
                _roomState.value = next
                handleStateTransition(prev, next, targetClient)
            }
        }
    }

    private fun handleStateTransition(prev: RoomState, next: RoomState, c: TogetherClient) {
        if (next.phase != prev.phase) {
            log(LogLevel.INFO, "Room phase: ${prev.phase.name} -> ${next.phase.name}", next.code)
        }

        next.activity?.let { act ->
            if (act.atMs != lastActivitySeenAtMs) {
                lastActivitySeenAtMs = act.atMs
                log(LogLevel.INFO, "${act.displayName} ${act.action}", report = "Someone: ${act.action}")
            }
        }

        val err = next.lastError
        if (err != null && err != lastErrorShown) {
            lastErrorShown = err
            log(LogLevel.WARNING, "Room message", err, report = "Room message: $err")
            scope.launch { _events.emit(ListenTogetherEvent.ServerError("error", err)) }
            c.clearError()
        } else if (err == null) {
            lastErrorShown = null
        }

        if (next.phase == RoomPhase.IN_ROOM && prev.phase != RoomPhase.IN_ROOM) {
            acquireWakeLock()
            next.code?.let { code ->
                if (next.isHost) {
                    scope.launch { _events.emit(ListenTogetherEvent.RoomCreated(code)) }
                    seedInitialHostPlaybackIfNeeded(next, c)
                } else {
                    scope.launch { _events.emit(ListenTogetherEvent.JoinApproved(code)) }
                }
            }
            playerConnection?.service?.let { service ->
                if (service.usesCrossfade) toast(context.getString(R.string.listen_together_crossfade_off))
                service.onListenTogetherChanged()
            }
            startFollowing(c)
            follow(c)
        } else if (next.phase != RoomPhase.IN_ROOM && prev.phase == RoomPhase.IN_ROOM) {
            stopFollowing()
            releaseWakeLock()
            clearRoomNotifications()
            _pendingSuggestDialog.value = null
            releasePlayer()
        }

        if (next.phase == RoomPhase.ENDED && prev.phase != RoomPhase.ENDED) {
            val ending = next.ending
            val msg = ending?.message ?: "The room ended."
            val reason = ending?.reason ?: "ended"
            log(LogLevel.INFO, "Room ended ($reason)", msg)
            scope.launch {
                _events.emit(ListenTogetherEvent.RoomEnded(reason, msg))
                when {
                    prev.phase == RoomPhase.WAITING || reason == "rejected" ->
                        _events.emit(ListenTogetherEvent.JoinRejected(msg))
                    reason == "kicked" ->
                        _events.emit(ListenTogetherEvent.Kicked(msg))
                }
            }
        }

        if (next.phase == RoomPhase.IN_ROOM && next.isHost) {
            processPendingRequests(next)
            processPendingSuggestions(next)
        }
    }

    private fun seedInitialHostPlaybackIfNeeded(room: RoomState, c: TogetherClient) {
        if (room.playback.track != null || room.queue.items.isNotEmpty()) return
        val conn = playerConnection ?: return
        val player = conn.player
        val currentMeta = player.currentMetadata ?: return
        if (currentMeta.id.isLocalMediaId()) {
            toast(context.getString(R.string.listen_together_local_track_unsupported))
            return
        }
        val windows = conn.queueWindows.value
        val mapped = windows.mapNotNull { w ->
            w.mediaItem.metadata?.takeUnless { it.id.isLocalMediaId() }?.toRoomTrack()
        }
        val rawTracks = mapped.ifEmpty { listOf(currentMeta.toRoomTrack()) }
        val currentIdx = rawTracks.indexOfFirst { it.videoId == currentMeta.id }.coerceAtLeast(0)
        // Straight at the current position, so the host's own song never starts over.
        sendNewQueue(c, rawTracks, currentIdx, player.currentPosition.coerceAtLeast(0L), player.playWhenReady)
    }

    private fun processPendingRequests(room: RoomState) {
        val currentIds = room.requests.map { it.requestId }.toSet()
        seenRequestIds = seenRequestIds.intersect(currentIds)
        autoHandledRequestIds = autoHandledRequestIds.intersect(currentIds)

        joinRequestNotifications.keys.toList().forEach { reqId ->
            if (reqId !in currentIds) {
                joinRequestNotifications.remove(reqId)?.let { NotificationManagerCompat.from(context).cancel(it) }
            }
        }

        for (req in room.requests) {
            if (req.requestId in autoHandledRequestIds) continue
            if (isUserBlocked(req.displayName)) {
                autoHandledRequestIds = autoHandledRequestIds + req.requestId
                log(LogLevel.INFO, "Auto-rejected blocked user: ${req.displayName}", report = "Auto-rejected a blocked user")
                client.rejectJoin(req.requestId)
                continue
            }
            if (autoApprovalEnabled.value) {
                autoHandledRequestIds = autoHandledRequestIds + req.requestId
                log(LogLevel.INFO, "Auto-approved join request: ${req.displayName}", report = "Auto-approved a join request")
                client.approveJoin(req.requestId)
                continue
            }
            if (req.requestId !in seenRequestIds) {
                seenRequestIds = seenRequestIds + req.requestId
                showJoinRequestNotification(req)
                scope.launch { _events.emit(ListenTogetherEvent.JoinRequestReceived(req)) }
            }
        }
    }

    private fun processPendingSuggestions(room: RoomState) {
        val currentIds = room.suggestions.map { it.suggestionId }.toSet()
        seenSuggestionIds = seenSuggestionIds.intersect(currentIds)

        suggestionNotifications.keys.toList().forEach { sugId ->
            if (sugId !in currentIds) {
                suggestionNotifications.remove(sugId)?.let { NotificationManagerCompat.from(context).cancel(it) }
            }
        }

        for (suggestion in room.suggestions) {
            if (suggestion.suggestionId !in seenSuggestionIds) {
                seenSuggestionIds = seenSuggestionIds + suggestion.suggestionId
                showSuggestionNotification(suggestion)
                scope.launch { _events.emit(ListenTogetherEvent.SuggestionReceived(suggestion)) }
            }
        }
    }

    private fun startFollowing(c: TogetherClient) {
        followJob?.cancel()
        followJob = scope.launch {
            while (isActive) {
                follow(c)
                delay(FOLLOW_POLL_MS)
            }
        }
    }

    private fun stopFollowing() {
        followJob?.cancel()
        followJob = null
    }

    /** The player is the person's own again: nothing of the room stays behind. */
    private fun releasePlayer() {
        lastAppliedSignature = null
        appliedSeq = -1
        askedInSeq = -1
        failedInSeq = -1
        songEnds.clear()
        _localPauses.value = emptySet()
        val connection = playerConnection ?: return
        runCatching {
            connection.player.pauseAtEndOfMediaItems = false
            connection.service.onListenTogetherChanged()
        }
    }

    private fun follow(c: TogetherClient) {
        val room = c.state.value
        if (room.phase != RoomPhase.IN_ROOM || !isInRoom) return
        runCatching { step(c, room) }.onFailure { e ->
            log(LogLevel.ERROR, "Following the room failed", e.message, report = "Following the room failed: ${e.javaClass.simpleName}")
        }
    }

    /**
     * One look at the room, as on the desktop: the right queue and song, playing or not at the
     * right moment, and not drifting. It leaves the player alone while a button's answer is on
     * the way, while the music is paused on this phone only, and between two songs.
     */
    private fun step(c: TogetherClient, room: RoomState) {
        val connection = playerConnection ?: return
        val player = connection.player
        listenTo(player)
        // Between two songs the player keeps nothing awake, and a locked phone would sleep through
        // the room's answer. The lock runs out by itself, so it is renewed while the room plays.
        if (room.playback.isPlaying) acquireWakeLock()
        // Nobody's player moves to the next song by itself, the host's included: the room does.
        if (!player.pauseAtEndOfMediaItems) player.pauseAtEndOfMediaItems = true

        val playback = room.playback
        val now = System.currentTimeMillis()
        if (playback.seq == askedInSeq && now - askedAtMs < ANSWER_WAIT_MS) return

        val track = playback.track
        if (track == null) {
            if (player.playWhenReady) withInternalSync(connection) { player.playWhenReady = false }
            return
        }
        val serverNow = c.serverNow()
        val target = playback.positionAt(serverNow).coerceAtLeast(0L)
        applyQueue(connection, room, track, target)
        appliedSeq = playback.seq

        if (_localPauses.value.isNotEmpty()) {
            if (player.playWhenReady) withInternalSync(connection) { player.playWhenReady = false }
            // A silent host still keeps the room going: its own player can't tell when a song ends.
            if (room.isHost && songIsOver(playback, serverNow)) moveOn(c, room)
            return
        }
        if (songEnds.waiting(playback.seq)) {
            if (player.playWhenReady) withInternalSync(connection) { player.playWhenReady = false }
            // Also when this phone became the host because the old one dropped out.
            if (room.isHost) moveOn(c, room)
            return
        }
        // A song that failed to load is the service's to recover; it prepares it again itself.
        if (player.playerError != null) return

        withInternalSync(connection) {
            val offBy = abs(player.currentPosition - target)
            when {
                // A start scheduled a moment ahead: wait at the starting point.
                playback.isPlaying && serverNow < playback.anchorMs -> {
                    player.playWhenReady = false
                    if (offBy > CLOSE_ENOUGH_MS) seek(player, target)
                }
                playback.isPlaying && !player.playWhenReady -> {
                    if (!connection.service.requestRoomAudioFocus()) {
                        // A phone call, for example. The system says when it is over.
                        addLocalPause(LocalPause.CALL)
                    } else {
                        if (offBy > CLOSE_ENOUGH_MS) seek(player, target)
                        player.playWhenReady = true
                    }
                }
                !playback.isPlaying && player.playWhenReady -> {
                    player.playWhenReady = false
                    if (offBy > CLOSE_ENOUGH_MS) seek(player, target)
                }
                smartResyncEnabled.value &&
                    player.playbackState == Player.STATE_READY &&
                    offBy > DRIFT_THRESHOLD_MS &&
                    now - lastSeekAppliedAtMs >= SEEK_SETTLE_MS &&
                    !(playback.isPlaying && nearEnd(track, target)) -> seek(player, target)
            }
            if (player.playbackState == Player.STATE_IDLE && player.mediaItemCount > 0) player.prepare()
        }
    }

    /** The room's queue in the player, on the room's song. */
    private fun applyQueue(connection: PlayerConnection, room: RoomState, track: RoomTrack, target: Long) {
        val player = connection.player
        val playback = room.playback
        val tracks = if (room.queue.items.any { it.videoId == track.videoId }) room.queue.items else listOf(track) + room.queue.items
        val index = playback.queueIndex.takeIf { tracks.getOrNull(it)?.videoId == track.videoId }
            ?: tracks.indexOfFirst { it.videoId == track.videoId }.coerceAtLeast(0)
        val signature = tracks.map { "${it.videoId}|${it.addedByName.orEmpty()}" }

        // The song counts of the two differ only when something else changed the player's list.
        if (signature != lastAppliedSignature || player.mediaItemCount != tracks.size) {
            withInternalSync(connection) {
                val items = tracks.map { it.toMediaMetadata().toMediaItem() }
                val at = player.currentMediaItemIndex
                val alreadyOnIt = at in 0 until player.mediaItemCount &&
                    player.getMediaItemAt(at).mediaId == track.videoId &&
                    player.playbackState != Player.STATE_IDLE
                if (alreadyOnIt) {
                    // Everything around the song changes; the song itself plays on.
                    if (at + 1 < player.mediaItemCount) player.removeMediaItems(at + 1, player.mediaItemCount)
                    if (at > 0) player.removeMediaItems(0, at)
                    if (index > 0) player.addMediaItems(0, items.subList(0, index))
                    if (index + 1 < items.size) player.addMediaItems(items.subList(index + 1, items.size))
                } else {
                    player.playWhenReady = false
                    player.setMediaItems(items, index, target)
                    player.prepare()
                    lastSeekAppliedAtMs = System.currentTimeMillis()
                }
                runCatching { connection.service.queueTitle = context.getString(R.string.listen_together_queue_title, room.code.orEmpty()) }
            }
            lastAppliedSignature = signature
        } else if (player.currentMediaItemIndex != index && !songEnds.waiting(playback.seq)) {
            // Another song, chosen by the room. It starts when the room says, at the room's position.
            withInternalSync(connection) {
                player.playWhenReady = false
                player.seekTo(index, target)
                if (player.playbackState == Player.STATE_IDLE) player.prepare()
                lastSeekAppliedAtMs = System.currentTimeMillis()
            }
        }
    }

    private fun seek(player: Player, positionMs: Long) {
        player.seekTo(positionMs)
        lastSeekAppliedAtMs = System.currentTimeMillis()
    }

    private fun nearEnd(track: RoomTrack, positionMs: Long): Boolean =
        track.durationMs?.let { it > 0 && positionMs >= it - SONG_END_MS } == true

    /** By the room's clock, without a player: the song should have ended a moment ago. */
    private fun songIsOver(playback: RoomPlayback, serverNow: Long): Boolean {
        val duration = playback.track?.durationMs?.takeIf { it > 0 } ?: return false
        return playback.isPlaying && playback.positionMs + (serverNow - playback.anchorMs) > duration + SONG_END_MS
    }

    private inline fun withInternalSync(connection: PlayerConnection, block: () -> Unit) {
        val wasSyncing = isSyncing
        val wasAllowed = connection.allowInternalSync
        isSyncing = true
        connection.allowInternalSync = true
        try {
            block()
        } finally {
            connection.allowInternalSync = wasAllowed
            isSyncing = wasSyncing
        }
    }

    // --- When a song ends ------------------------------------------------------------------------

    /** The player reached the end of its song and stopped there. */
    private fun onSongEnded() {
        val room = client.state.value
        val playback = room.playback
        // The room may already be on the next song, which the player just hasn't been told yet.
        if (room.phase != RoomPhase.IN_ROOM || playback.track == null || !playback.isPlaying || playback.seq != appliedSeq) return
        songEnds.ended(playback.seq, System.currentTimeMillis())
        // Someone's button is on its way: the room's answer decides, or the next look moves on.
        if (playback.seq == askedInSeq && System.currentTimeMillis() - askedAtMs < ANSWER_WAIT_MS) return
        if (room.isHost) moveOn(client, room)
    }

    /**
     * The next song, or a clean stop after the last one, as on the desktop. The host does this
     * once per song end; [byPerson]: someone pressed play because nobody did.
     */
    private fun moveOn(c: TogetherClient, room: RoomState, byPerson: Boolean = false) {
        if (!songEnds.moveOnFrom(room.playback.seq) && !byPerson) return
        if (byPerson) asked()
        if (hasNext(room)) c.next() else c.pause(room.playback.track?.durationMs ?: c.playheadNow())
    }

    private fun hasNext(room: RoomState): Boolean = RoomLimits.upcoming(room.playback, room.queue.items.size) > 0

    /** Between two songs for so long that the host must be gone or stuck. */
    private fun waitingTooLong(room: RoomState): Boolean =
        songEnds.waiting(room.playback.seq) && System.currentTimeMillis() - songEnds.endedAtMs > ANSWER_WAIT_MS

    /** Play, from a paused room. After the last song: on with what was added since, or that song again. */
    private fun playFromHere(room: RoomState) {
        val track = room.playback.track ?: return
        val position = client.playheadNow()
        asked()
        when {
            !nearEnd(track, position) -> client.play(position)
            hasNext(room) -> client.next()
            else -> client.play(0L)
        }
    }

    /** The song can't be played on this phone. The host moves the room on; others wait for the next song. */
    fun onSongUnplayable() {
        val room = client.state.value
        val track = room.playback.track ?: return
        if (room.phase != RoomPhase.IN_ROOM || room.playback.seq != appliedSeq) return
        log(LogLevel.WARNING, "Song can't be played here", track.videoId, report = "Song can't be played here (host: ${room.isHost})")
        songEnds.ended(room.playback.seq, System.currentTimeMillis())
        toast(context.getString(R.string.playback_error_skipping_track, track.title))
        if (room.isHost) moveOn(client, room) else failedInSeq = room.playback.seq
    }

    /** Play after the song failed on this phone only: try it again here, and leave the room alone. */
    private fun retryHere(): Boolean {
        val room = client.state.value
        if (room.isHost || failedInSeq != room.playback.seq || !songEnds.waiting(failedInSeq)) return false
        val connection = playerConnection ?: return false
        failedInSeq = -1
        songEnds.clear()
        withInternalSync(connection) { connection.player.prepare() }
        follow(client)
        return true
    }

    // --- Paused on this phone only ---------------------------------------------------------------

    private fun addLocalPause(reason: LocalPause) {
        if (reason in _localPauses.value) return
        _localPauses.value += reason
        log(LogLevel.INFO, "Paused on this phone only (${reason.name.lowercase()})")
    }

    /** Silence here, for [reason]; the room and everyone else play on. */
    fun pauseHere(reason: LocalPause) {
        val connection = playerConnection ?: return
        if (!isInRoom) return
        val isNew = reason !in _localPauses.value
        addLocalPause(reason)
        withInternalSync(connection) { connection.player.playWhenReady = false }
        // Calls end by themselves and muting is obvious; the others wait for the person.
        if (isNew && reason != LocalPause.CALL && reason != LocalPause.MUTED && _roomState.value.playback.isPlaying) {
            toast(context.getString(R.string.listen_together_paused_here))
        }
    }

    /** [reason] is over. Back to the room, unless something else keeps this phone quiet. */
    fun resumeHere(reason: LocalPause) {
        if (reason !in _localPauses.value) return
        _localPauses.value -= reason
        if (_localPauses.value.isEmpty()) resumeHere()
    }

    /** Back to where the room is now. */
    private fun resumeHere() {
        _localPauses.value = emptySet()
        lastSeekAppliedAtMs = 0L
        log(LogLevel.INFO, "Following the room again")
        follow(client)
    }

    /** Another app or a call took over the sound. [permanent]: it won't be given back. */
    fun onAudioFocusLost(permanent: Boolean) {
        if (!permanent) return pauseHere(LocalPause.CALL)
        val wasQuietForCall = LocalPause.CALL in _localPauses.value
        val isPlaying = playerConnection?.player?.playWhenReady == true || songEnds.waiting(_roomState.value.playback.seq)
        if (isPlaying || wasQuietForCall) pauseHere(LocalPause.OTHER_SOUND)
        _localPauses.value -= LocalPause.CALL
    }

    fun onAudioFocusGained() = resumeHere(LocalPause.CALL)

    // --- Sending songs to the room ---------------------------------------------------------------

    fun startRadio() = roomController.startRadioSeamlessly()

    /** Adds songs to the room's queue, or suggests one when only the host may. */
    fun addSongs(items: List<MediaItem>, playNext: Boolean) {
        val state = _roomState.value
        if (state.phase != RoomPhase.IN_ROOM || items.isEmpty()) return
        val tracks = items.mapNotNull { item -> item.metadata?.takeUnless { it.id.isLocalMediaId() }?.toRoomTrack() }
        if (tracks.isEmpty()) {
            toast(context.getString(R.string.listen_together_local_track_unsupported))
            return
        }
        if (!state.mayControl) {
            if (tracks.size == 1) {
                _pendingSuggestDialog.value = PendingSuggestTrack(
                    track = tracks.first(),
                    hostName = state.members.firstOrNull { it.isHost }?.displayName,
                )
            } else {
                suggestTrack(tracks.first())
            }
            return
        }
        val added = sendToQueue(tracks, playNext)
        when {
            added == 0 -> toast(context.getString(R.string.listen_together_queue_full, RoomLimits.UPCOMING))
            added < items.size -> toast(context.getString(R.string.listen_together_added_some, added, items.size, RoomLimits.UPCOMING))
        }
    }

    /** Adds as many of [tracks] as the room has space for, in messages the server accepts. How many that was. */
    private fun sendToQueue(tracks: List<RoomTrack>, playNext: Boolean): Int {
        val state = client.state.value
        val free = (RoomLimits.UPCOMING - RoomLimits.upcoming(state.playback, state.queue.items.size)).coerceAtLeast(0)
        val fitting = tracks.take(free)
        val chunks = RoomLimits.chunks(fitting)
        // Each "play next" message lands right after the current song, so the last one goes first.
        val inOrder = if (playNext && state.playback.queueIndex >= 0) chunks.asReversed() else chunks
        inOrder.forEach { client.queueAdd(it, playNext = playNext) }
        return fitting.size
    }

    /** Replaces the room's queue and plays song [start] of [tracks]. How many songs didn't fit. */
    private fun sendNewQueue(c: TogetherClient, tracks: List<RoomTrack>, start: Int, positionMs: Long = 0L, playing: Boolean = true): Int {
        if (tracks.isEmpty()) return 0
        val queue = RoomLimits.newQueue(tracks, start)
        asked()
        fun JsonObjectBuilder.track(name: String, track: RoomTrack) = put(name, json.parseToJsonElement(RoomLimits.encode(track)))
        c.control("setQueue") {
            put("queue", JsonArray(queue.first.map { json.parseToJsonElement(RoomLimits.encode(it)) }))
            put("queueIndex", queue.index)
        }
        c.control("setTrack") {
            track("track", queue.first[queue.index])
            put("positionMs", positionMs)
            put("isPlaying", playing)
            put("queueIndex", queue.index)
        }
        RoomLimits.chunks(queue.rest).forEach { c.queueAdd(it) }
        return queue.skipped
    }

    private fun playQueueInRoom(queue: Queue, startShuffled: Boolean?) {
        resolveJob?.cancel()
        resolveJob = scope.launch {
            val status = withContext(Dispatchers.IO) {
                runCatching { queue.getInitialStatus() }.getOrNull()
            } ?: return@launch
            val raw = status.items.mapNotNull { item ->
                item.metadata?.takeUnless { it.id.isLocalMediaId() }?.toRoomTrack()
            }
            if (raw.isEmpty()) {
                toast(context.getString(R.string.listen_together_local_track_unsupported))
                return@launch
            }
            val startTrackId = status.items.getOrNull(status.mediaItemIndex)?.mediaId
            val mappedStart = raw.indexOfFirst { it.videoId == startTrackId }.coerceAtLeast(0)
            val ordered = if (startShuffled == true && raw.size > 1) {
                val first = raw[mappedStart]
                val rest = raw.filterIndexed { i, _ -> i != mappedStart }.shuffled()
                listOf(first) + rest
            } else {
                raw
            }
            val start = if (startShuffled == true) 0 else mappedStart
            if (!isInRoom || !canControlMusic) return@launch
            // Choosing music means wanting to hear it here as well.
            _localPauses.value = emptySet()
            val skipped = sendNewQueue(client, ordered, start)
            if (skipped > 0 && queue is ListQueue) {
                toast(context.getString(R.string.listen_together_queue_shortened, RoomLimits.UPCOMING, skipped))
            }
        }
    }

    private fun promptSuggestFromQueue(queue: Queue) {
        val hostName = _roomState.value.members.firstOrNull { it.isHost }?.displayName
        val preloaded = queue.preloadItem
        if (preloaded != null) {
            if (preloaded.id.isLocalMediaId()) {
                toast(context.getString(R.string.listen_together_local_track_unsupported))
            } else {
                _pendingSuggestDialog.value = PendingSuggestTrack(preloaded.toRoomTrack(), hostName)
            }
            return
        }
        if (queue is ListQueue) {
            val meta = queue.items.getOrNull(queue.startIndex)?.metadata
            if (meta != null) {
                if (meta.id.isLocalMediaId()) {
                    toast(context.getString(R.string.listen_together_local_track_unsupported))
                } else {
                    _pendingSuggestDialog.value = PendingSuggestTrack(meta.toRoomTrack(), hostName)
                }
                return
            }
        }
        resolveJob?.cancel()
        resolveJob = scope.launch {
            val status = withContext(Dispatchers.IO) { runCatching { queue.getInitialStatus() }.getOrNull() }
            val meta = status?.items?.getOrNull(status.mediaItemIndex)?.metadata ?: return@launch
            if (meta.id.isLocalMediaId()) {
                toast(context.getString(R.string.listen_together_local_track_unsupported))
            } else {
                _pendingSuggestDialog.value = PendingSuggestTrack(meta.toRoomTrack(), hostName)
            }
        }
    }

    fun dismissSuggestDialog() {
        _pendingSuggestDialog.value = null
    }

    fun confirmSuggestDialog() {
        val pending = _pendingSuggestDialog.value ?: return
        _pendingSuggestDialog.value = null
        suggestTrack(pending.track)
    }

    /** A button was pressed: leave the player alone until the room answers. */
    private fun asked() {
        askedInSeq = client.state.value.playback.seq
        askedAtMs = System.currentTimeMillis()
    }

    private fun mayControlOrSay(): Boolean {
        if (_roomState.value.mayControl) return true
        toast(context.getString(R.string.listen_together_host_only_toast))
        return false
    }

    // --- Public Room Actions ---

    fun createRoom(username: String) {
        val name = username.trim().ifEmpty { resolveDefaultDisplayName() }
        saveUsername(name)
        _isPendingJoin.value = false
        enterRoom("Starting room", pendingCode = null) { c ->
            val requireApproval = !autoApprovalEnabled.value || _blockedUsernames.value.isNotEmpty()
            c.start(identityFor(name), joinApproval = requireApproval)
        }
    }

    fun joinRoom(roomCode: String, username: String) {
        val cleanCode = normalizeRoomCode(roomCode)
        if (cleanCode.length != 6) {
            toast(context.getString(R.string.invalid_room_code))
            return
        }
        val name = username.trim().ifEmpty { resolveDefaultDisplayName() }
        saveUsername(name)
        _isPendingJoin.value = true
        enterRoom("Joining $cleanCode", pendingCode = cleanCode) { c ->
            c.join(cleanCode, identityFor(name))
        }
    }

    private fun enterRoom(reason: String, pendingCode: String?, block: suspend (TogetherClient) -> Unit) {
        enterJob?.cancel()
        resolveJob?.cancel()
        val wasInRoom = isInRoom
        if (wasInRoom) {
            stopFollowing()
            releaseWakeLock()
            clearRoomNotifications()
            _pendingSuggestDialog.value = null
        }
        isEnteringRoom = true
        pendingEnterCode = pendingCode
        // Publish CONNECTING immediately so UI never leaves Create/Join enabled during auth + HTTP POST.
        _roomState.value = RoomState(phase = RoomPhase.CONNECTING, code = pendingCode)
        if (wasInRoom) releasePlayer()
        enterJob = scope.launch {
            try {
                if (client.state.value.phase != RoomPhase.IDLE) {
                    runCatching { client.leave() }
                }
                val c = ensureFreshClient()
                log(LogLevel.INFO, reason, _activeServerUrl.value, report = if (pendingCode == null) "Starting a room" else "Joining a room")
                block(c)
                isEnteringRoom = false
                pendingEnterCode = null
                val current = c.state.value
                if (current.phase != RoomPhase.IDLE && _roomState.value != current) {
                    val prev = _roomState.value
                    _roomState.value = current
                    handleStateTransition(prev, current, c)
                }
            } catch (e: TogetherException) {
                isEnteringRoom = false
                pendingEnterCode = null
                _isPendingJoin.value = false
                _roomState.value = client.state.value
                log(LogLevel.ERROR, "Room failed (${e.code})", e.message)
                if (e.updateRequired) {
                    UpdatePrompt.requestForListenTogether()
                }
                _events.emit(ListenTogetherEvent.ServerError(e.code, e.message ?: "Error"))
                _events.emit(ListenTogetherEvent.JoinRejected(e.message ?: "Unable to join"))
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                isEnteringRoom = false
                pendingEnterCode = null
                _isPendingJoin.value = false
                _roomState.value = client.state.value
                log(LogLevel.ERROR, "Connection error", t.message)
                _events.emit(ListenTogetherEvent.ConnectionError(t.message ?: "Connection failed"))
                _events.emit(ListenTogetherEvent.JoinRejected(t.message ?: "Connection failed"))
            }
        }
    }

    fun leaveRoom() {
        enterJob?.cancel()
        resolveJob?.cancel()
        isEnteringRoom = false
        pendingEnterCode = null
        _isPendingJoin.value = false
        stopFollowing()
        releaseWakeLock()
        clearRoomNotifications()
        _pendingSuggestDialog.value = null
        _roomState.value = RoomState()
        releasePlayer()
        scope.launch {
            runCatching { client.leave() }
        }
        log(LogLevel.INFO, "Left room")
    }

    fun dismissEnded() = leaveRoom()

    fun approveJoin(requestId: String) {
        joinRequestNotifications.remove(requestId)?.let { NotificationManagerCompat.from(context).cancel(it) }
        client.approveJoin(requestId)
    }

    fun rejectJoin(requestId: String) {
        joinRequestNotifications.remove(requestId)?.let { NotificationManagerCompat.from(context).cancel(it) }
        client.rejectJoin(requestId)
    }

    fun kickUser(memberId: String) {
        client.kick(memberId)
    }

    fun blockUser(username: String) {
        val clean = username.trim()
        if (clean.isEmpty()) return
        val updated = _blockedUsernames.value + clean
        _blockedUsernames.value = updated
        persistBlockedUsernames(updated)
        log(LogLevel.INFO, "Blocked user", clean)
    }

    fun unblockUser(username: String) {
        val updated = _blockedUsernames.value - username
        _blockedUsernames.value = updated
        persistBlockedUsernames(updated)
        log(LogLevel.INFO, "Unblocked user", username)
    }

    fun isUserBlocked(username: String): Boolean {
        val target = username.trim()
        if (target.isEmpty()) return false
        return _blockedUsernames.value.any { it.equals(target, ignoreCase = true) }
    }

    fun suggestTrack(track: RoomTrack) {
        val state = _roomState.value
        if (state.phase != RoomPhase.IN_ROOM) {
            toast(context.getString(R.string.not_in_room))
            return
        }
        if (track.videoId.isLocalMediaId()) {
            toast(context.getString(R.string.listen_together_local_track_unsupported))
            return
        }
        client.suggest(track)
        toast(context.getString(R.string.listen_together_suggestion_sent))
        scope.launch { _events.emit(ListenTogetherEvent.SuggestionSent(track.title)) }
    }

    fun approveSuggestion(suggestionId: String, playNext: Boolean = false) {
        if (!isHost) return
        suggestionNotifications.remove(suggestionId)?.let { NotificationManagerCompat.from(context).cancel(it) }
        client.approveSuggestion(suggestionId, playNext)
    }

    fun rejectSuggestion(suggestionId: String) {
        suggestionNotifications.remove(suggestionId)?.let { NotificationManagerCompat.from(context).cancel(it) }
        client.rejectSuggestion(suggestionId)
    }

    fun setHostOnlyControl(enabled: Boolean) {
        if (!isHost) return
        client.setHostOnlyControl(enabled)
    }

    fun setJoinApproval(enabled: Boolean) {
        if (!isHost) return
        client.setJoinApproval(enabled)
    }

    fun jumpToQueueIndex(index: Int) = roomController.jumpToQueueIndex(index)

    fun removeFromQueue(videoId: String) {
        if (!canControlMusic || !isInRoom) return
        client.queueRemove(videoId)
    }

    fun clearUpNext() {
        if (!canControlMusic || !isInRoom) return
        client.queueClear()
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int, videoId: String) {
        if (!canControlMusic || !isInRoom) return
        client.queueMove(fromIndex, toIndex, videoId)
    }

    fun requestSync() {
        val room = _roomState.value
        if (room.phase != RoomPhase.IN_ROOM) return
        lastAppliedSignature = null
        askedInSeq = -1
        resumeHere()
        log(LogLevel.INFO, "Manual resync applied")
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    private fun saveUsername(username: String) {
        scope.launch(Dispatchers.IO) {
            runCatching {
                context.dataStore.edit { it[ListenTogetherUsernameKey] = username }
            }
        }
    }

    private fun identityFor(displayName: String): TogetherIdentity = TogetherIdentity(
        deviceId = deviceId,
        displayName = displayName.trim().take(40).ifEmpty { "Listener" },
    )

    /** [report] is what a problem report may contain of this entry: never a name, a room code or a song. */
    private fun log(level: LogLevel, message: String, details: String? = null, report: String = message) {
        val ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss.SSS"))
        _logs.value = (_logs.value + LogEntry(ts, level, message, details, report)).takeLast(MAX_LOG_ENTRIES)
        when (level) {
            LogLevel.ERROR -> Timber.tag(TAG).e("$message ${details.orEmpty()}")
            LogLevel.WARNING -> Timber.tag(TAG).w("$message ${details.orEmpty()}")
            LogLevel.DEBUG -> Timber.tag(TAG).d("$message ${details.orEmpty()}")
            LogLevel.INFO -> Timber.tag(TAG).i("$message ${details.orEmpty()}")
        }
    }

    private fun toast(message: String) {
        scope.launch(Dispatchers.Main.immediate) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    @SuppressLint("WakelockTimeout")
    @Suppress("DEPRECATION")
    private fun acquireWakeLock() {
        runCatching {
            if (wakeLock == null) {
                wakeLock = context.getSystemService<PowerManager>()?.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "Hyro:ListenTogether",
                )
            }
            if (wakeLock?.isHeld == false) {
                wakeLock?.acquire(10 * 60 * 1000L)
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
    }

    private fun ensureNotificationChannel() {
        runCatching {
            val nm = context.getSystemService(NotificationManager::class.java)
            if (nm?.getNotificationChannel(NOTIFICATION_CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    NOTIFICATION_CHANNEL_ID,
                    context.getString(R.string.listen_together_notification_channel_name),
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = context.getString(R.string.listen_together_notification_channel_desc)
                }
                nm?.createNotificationChannel(ch)
            }
        }
    }

    private fun clearRoomNotifications() {
        val nm = NotificationManagerCompat.from(context)
        joinRequestNotifications.values.forEach { nm.cancel(it) }
        suggestionNotifications.values.forEach { nm.cancel(it) }
        joinRequestNotifications.clear()
        suggestionNotifications.clear()
        seenRequestIds = emptySet()
        autoHandledRequestIds = emptySet()
        seenSuggestionIds = emptySet()
    }

    private fun showJoinRequestNotification(req: RoomRequest) {
        if (ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val notifId = req.requestId.hashCode() and 0x7FFFFFFF
        joinRequestNotifications[req.requestId] = notifId

        val approveIntent = Intent(context, ListenTogetherActionReceiver::class.java).apply {
            action = ACTION_APPROVE_JOIN
            putExtra(EXTRA_REQUEST_ID, req.requestId)
            putExtra(EXTRA_NOTIFICATION_ID, notifId)
        }
        val rejectIntent = Intent(context, ListenTogetherActionReceiver::class.java).apply {
            action = ACTION_REJECT_JOIN
            putExtra(EXTRA_REQUEST_ID, req.requestId)
            putExtra(EXTRA_NOTIFICATION_ID, notifId)
        }
        val approvePi = PendingIntent.getBroadcast(context, notifId, approveIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val rejectPi = PendingIntent.getBroadcast(context, notifId.inv(), rejectIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val builder = NotificationCompat.Builder(context, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_hyro)
            .setContentTitle(context.getString(R.string.listen_together))
            .setContentText(context.getString(R.string.listen_together_join_request_notification, req.displayName))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .addAction(0, context.getString(R.string.approve), approvePi)
            .addAction(0, context.getString(R.string.reject), rejectPi)
        NotificationManagerCompat.from(context).notify(notifId, builder.build())
    }

    private fun showSuggestionNotification(suggestion: RoomSuggestion) {
        if (ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val notifId = suggestion.suggestionId.hashCode() and 0x7FFFFFFF
        suggestionNotifications[suggestion.suggestionId] = notifId

        val approveIntent = Intent(context, ListenTogetherActionReceiver::class.java).apply {
            action = ACTION_APPROVE_SUGGESTION
            putExtra(EXTRA_SUGGESTION_ID, suggestion.suggestionId)
            putExtra(EXTRA_NOTIFICATION_ID, notifId)
        }
        val rejectIntent = Intent(context, ListenTogetherActionReceiver::class.java).apply {
            action = ACTION_REJECT_SUGGESTION
            putExtra(EXTRA_SUGGESTION_ID, suggestion.suggestionId)
            putExtra(EXTRA_NOTIFICATION_ID, notifId)
        }
        val approvePi = PendingIntent.getBroadcast(context, notifId, approveIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val rejectPi = PendingIntent.getBroadcast(context, notifId.inv(), rejectIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val builder = NotificationCompat.Builder(context, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_hyro)
            .setContentTitle(context.getString(R.string.listen_together))
            .setContentText(context.getString(R.string.listen_together_suggestion_received, suggestion.byName, suggestion.track.title))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .addAction(0, context.getString(R.string.approve), approvePi)
            .addAction(0, context.getString(R.string.reject), rejectPi)
        NotificationManagerCompat.from(context).notify(notifId, builder.build())
    }

    private fun MediaMetadata.toRoomTrack(): RoomTrack = RoomTrack(
        videoId = id,
        title = title,
        artist = artists.joinToString(", ") { it.name },
        thumbnailUrl = thumbnailUrl,
        durationMs = if (duration > 0) duration.toLong() * 1000L else null,
    ).let(RoomLimits::tidy)

    private fun RoomTrack.toMediaMetadata(): MediaMetadata = MediaMetadata(
        id = videoId,
        title = title.ifBlank { videoId },
        artists = artist.split(",").map { it.trim() }.filter { it.isNotEmpty() }.map { Artist(id = null, name = it) },
        duration = ((durationMs ?: 0L) / 1000L).toInt(),
        thumbnailUrl = thumbnailUrl,
        suggestedBy = addedByName,
    )
}
