

@file:Suppress("DEPRECATION")

package hyro.music.bish4l.playback

import hyro.music.bish4l.listentogether.LocalPause
import hyro.music.bish4l.listentogether.ListenTogetherManager
import hyro.music.bish4l.utils.HandoffPublisher
import hyro.music.bish4l.constants.PlaybackErrorCategory
import hyro.music.bish4l.playback.PlaybackErrorClassifier
import android.net.NetworkRequest
import android.net.NetworkCapabilities
import com.google.firebase.analytics.FirebaseAnalytics
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import hyro.music.bish4l.playback.ChunkingDataSourceFactory
import hyro.music.bish4l.playback.StreamUrlCache


import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.SQLException
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.audiofx.AudioEffect
import android.media.audiofx.LoudnessEnhancer
import android.net.ConnectivityManager
import android.os.Binder
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import androidx.datastore.preferences.core.edit
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Player.EVENT_POSITION_DISCONTINUITY
import androidx.media3.common.Player.EVENT_TIMELINE_CHANGED
import androidx.media3.common.Player.REPEAT_MODE_ALL
import androidx.media3.common.Player.REPEAT_MODE_OFF
import androidx.media3.common.Player.REPEAT_MODE_ONE
import androidx.media3.common.Player.STATE_IDLE
import androidx.media3.common.Timeline
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.analytics.PlaybackStats
import androidx.media3.exoplayer.analytics.PlaybackStatsListener
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.mp4.FragmentedMp4Extractor
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaController
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import com.music.innertube.YouTube
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint
import hyro.music.bish4l.MainActivity
import hyro.music.bish4l.R
import hyro.music.bish4l.constants.AudioNormalizationKey
import hyro.music.bish4l.constants.AudioOffload
import hyro.music.bish4l.constants.AudioQualityKey
import hyro.music.bish4l.constants.AutoDownloadOnLikeKey
import hyro.music.bish4l.constants.AutoLoadMoreKey
import hyro.music.bish4l.constants.AutoSkipNextOnErrorKey
import hyro.music.bish4l.constants.AutomixCrossfadeKey
import hyro.music.bish4l.constants.CrossfadeDurationKey
import hyro.music.bish4l.constants.CrossfadeEnabledKey
import hyro.music.bish4l.constants.CrossfadeGaplessKey
import hyro.music.bish4l.constants.DisableLoadMoreWhenRepeatAllKey
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import hyro.music.bish4l.constants.DiscordActivityNameKey
import hyro.music.bish4l.constants.DiscordActivityTypeKey
import hyro.music.bish4l.constants.DiscordTokenKey
import hyro.music.bish4l.constants.EnableDiscordRPCKey
import hyro.music.bish4l.constants.EnableLastFMScrobblingKey
import hyro.music.bish4l.constants.HideExplicitKey
import hyro.music.bish4l.constants.HideVideoSongsKey
import hyro.music.bish4l.constants.HistoryDuration
import hyro.music.bish4l.constants.LastFMSessionKey
import hyro.music.bish4l.constants.LastFMUseNowPlaying
import hyro.music.bish4l.constants.LastFMUseSendLikes
import hyro.music.bish4l.constants.MediaSessionConstants.CommandToggleLike
import hyro.music.bish4l.constants.MediaSessionConstants.CommandToggleRepeatMode
import hyro.music.bish4l.constants.MediaSessionConstants.CommandToggleShuffle
import hyro.music.bish4l.constants.MediaSessionConstants.CommandToggleStartRadio
import hyro.music.bish4l.constants.PauseListenHistoryKey
import hyro.music.bish4l.constants.PauseOnMute
import hyro.music.bish4l.constants.PersistentQueueKey
import hyro.music.bish4l.constants.PersistentShuffleAcrossQueuesKey
import hyro.music.bish4l.constants.PlayerVolumeKey

import hyro.music.bish4l.constants.RememberShuffleAndRepeatKey
import hyro.music.bish4l.constants.RepeatModeKey
import hyro.music.bish4l.constants.ResumeOnBluetoothConnectKey
import hyro.music.bish4l.constants.StopMusicOnTaskClearKey
import hyro.music.bish4l.constants.ScrobbleDelayPercentKey
import hyro.music.bish4l.constants.ScrobbleDelaySecondsKey
import hyro.music.bish4l.constants.ScrobbleMinSongDurationKey
import hyro.music.bish4l.constants.ShowLyricsKey
import hyro.music.bish4l.constants.ShuffleModeKey
import hyro.music.bish4l.constants.ShufflePlaylistFirstKey
import hyro.music.bish4l.constants.PreloadLyricsEnabledKey
import hyro.music.bish4l.constants.PreloadNextSongEnabledKey
import hyro.music.bish4l.constants.PreloadNextSongLimitKey
import hyro.music.bish4l.constants.PreventDuplicateTracksInQueueKey
import hyro.music.bish4l.constants.SimilarContent
import hyro.music.bish4l.constants.SkipSilenceInstantKey
import hyro.music.bish4l.constants.SkipSilenceKey
import hyro.music.bish4l.constants.IpVersionKey
import com.music.innertube.models.IpVersion
import okhttp3.Dns
import java.net.InetAddress
import java.net.Inet4Address
import java.net.Inet6Address
import hyro.music.bish4l.db.MusicDatabase
import hyro.music.bish4l.db.entities.Event
import hyro.music.bish4l.db.entities.FormatEntity
import hyro.music.bish4l.db.entities.LyricsEntity
import hyro.music.bish4l.db.entities.RelatedSongMap
import hyro.music.bish4l.db.entities.Song
import hyro.music.bish4l.di.DownloadCache
import hyro.music.bish4l.di.PlayerCache
import hyro.music.bish4l.eq.EqualizerService
import hyro.music.bish4l.eq.audio.CustomEqualizerAudioProcessor
import hyro.music.bish4l.eq.data.EQProfileRepository
import hyro.music.bish4l.extensions.SilentHandler
import hyro.music.bish4l.extensions.collect
import hyro.music.bish4l.extensions.collectLatest
import hyro.music.bish4l.extensions.currentMetadata
import hyro.music.bish4l.extensions.findNextMediaItemById
import hyro.music.bish4l.extensions.mediaItems
import hyro.music.bish4l.extensions.metadata
import hyro.music.bish4l.extensions.setOffloadEnabled
import hyro.music.bish4l.extensions.toEnum
import hyro.music.bish4l.extensions.toMediaItem
import hyro.music.bish4l.playback.toPersistQueue
import hyro.music.bish4l.playback.toQueue
import hyro.music.bish4l.app.updater.downloadmanager.EchoNotificationProvider
import hyro.music.bish4l.lyrics.LyricsHelper
import hyro.music.bish4l.models.PersistPlayerState
import hyro.music.bish4l.models.PersistQueue
import hyro.music.bish4l.models.toMediaMetadata
import hyro.music.bish4l.playback.mix.MixAudioChain
import hyro.music.bish4l.playback.mix.MixAudioProcessor
import hyro.music.bish4l.playback.mix.MixAudioSink
import hyro.music.bish4l.playback.mix.MixLines
import hyro.music.bish4l.playback.mix.MixPair
import hyro.music.bish4l.playback.mix.MixPlan
import hyro.music.bish4l.playback.mix.MixPlanner
import hyro.music.bish4l.playback.mix.SongShape
import hyro.music.bish4l.playback.audio.SilenceDetectorAudioProcessor
import hyro.music.bish4l.playback.queues.EmptyQueue
import hyro.music.bish4l.playback.queues.Queue
import hyro.music.bish4l.playback.queues.YouTubeQueue
import hyro.music.bish4l.playback.queues.filterExplicit
import hyro.music.bish4l.playback.queues.filterVideoSongs
import hyro.music.bish4l.playback.video.withVideoKindFrom
import hyro.music.bish4l.utils.CoilBitmapLoader
import hyro.music.bish4l.ui.screens.settings.DiscordPresenceManager
import hyro.music.bish4l.utils.NetworkConnectivityObserver
import hyro.music.bish4l.utils.ScrobbleManager

import hyro.music.bish4l.utils.YTPlayerUtils
import hyro.music.bish4l.utils.dataStore
import hyro.music.bish4l.utils.get
import hyro.music.bish4l.utils.reportException
import hyro.music.bish4l.widget.HyroWidgetManager
import hyro.music.bish4l.widget.MusicWidgetReceiver
import dagger.hilt.android.AndroidEntryPoint
import hyro.music.bish4l.utils.isLocalMediaId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import timber.log.Timber
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.time.LocalDateTime
import javax.inject.Inject
import kotlin.coroutines.coroutineContext
import kotlin.time.Duration.Companion.seconds

private const val INSTANT_SILENCE_SKIP_STEP_MS = 15_000L
private const val INSTANT_SILENCE_SKIP_SETTLE_MS = 350L

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@androidx.annotation.OptIn(UnstableApi::class)
@AndroidEntryPoint
class MusicService :
    MediaLibraryService(),
    Player.Listener,
    PlaybackStatsListener.Callback {
    @Inject
    lateinit var database: MusicDatabase

    @Inject
    lateinit var lyricsHelper: hyro.music.bish4l.lyrics.LyricsHelper

    @Inject
    lateinit var syncUtils: hyro.music.bish4l.utils.SyncUtils

    @Inject
    lateinit var mediaLibrarySessionCallback: MediaLibrarySessionCallback

    @Inject
    lateinit var equalizerService: EqualizerService

    @Inject
    lateinit var eqProfileRepository: EQProfileRepository

    @Inject
    lateinit var widgetManager: hyro.music.bish4l.widget.HyroWidgetManager

    private lateinit var audioManager: AudioManager
    // Wi-Fi Lock: Prevents modern Wi-Fi 6/7 routers from putting the Wi-Fi chip into
    // low-power sleep mode while music is actively streaming in the background.
    // Without this, the router's power-saving protocol (Target Wake Time) causes
    // packet delays, leading to audio buffering or playback stopping after the screen turns off.
    private var wifiLock: android.net.wifi.WifiManager.WifiLock? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var lastAudioFocusState = AudioManager.AUDIOFOCUS_NONE
    private var wasPlayingBeforeAudioFocusLoss = false
    private var hasAudioFocus = false
    private var reentrantFocusGain = false
    private var wasPlayingBeforeVolumeMute = false
    private var isPausedByVolumeMute = false
    var preferredDeviceId: Int? = null 
        private set

    private var crossfadeEnabled = false
    private var crossfadeDuration = 5000f
    private var crossfadeGapless = true
    private var crossfadeTriggerJob: Job? = null

    /** The songs [crossfadeTriggerJob] prepares a mix for. */
    private var mixPair: Pair<String, String>? = null

    /** Whether songs were added, taken out or moved since the last look at the player's events. */
    private var queueChanged = false

    private var automixEnabled = false
    /** The mix that is heard now, or null during a plain crossfade. */
    private var activeMix: MixPlan? = null

    /** When the first beat of the mix that is heard was meant to come; only for the log. */
    private var mixHeardUs = 0L

    /** Someone seeked or skipped during a mix: end it at once. */
    private var mixCutShort = false

    /** How a plain crossfade or a soft fade starts. */
    private data class FadeStart(val incomingStartMs: Long, val lengthMs: Long, val isMix: Boolean)

    /** A secondary player buffered ahead of the trigger so the blend doesn't cold-start. */
    private data class PrebufferedTransition(
        val player: ExoPlayer,
        val targetMediaId: String,
    )
    private var prebuffered: PrebufferedTransition? = null
    private val mixSongs by lazy {
        val source by lazy { createDataSourceFactory() }
        MixSongs(this, scope, database, { source }, ::isFreeWifi, { cachedDataSaver }) { id ->
            // What was found may make a mix possible for the song that plays.
            scope.launch {
                val pair = currentSongPair()
                if (!isCrossfading.value && (id == pair?.first || id == pair?.second)) scheduleCrossfade()
            }
        }
    }

    /** The songs as the mix editor needs them. */
    val songsForMixing: MixSongs get() = mixSongs

    /** Mixes somebody made for the playlist that plays, by its two songs. */
    private var savedMixes = emptyMap<Pair<String, String>, hyro.music.bish4l.db.entities.PlaylistSongMixEntity>()

    /** What is known of the songs of that playlist. */
    private var mixShapes = emptyMap<String, SongShape>()

    /** Whether songs of a playlist are being read for mixing. */
    val isReadingForMix get() = mixSongs.reading

    /** The own playlist the queue came from; null when from somewhere else, empty before the first queue. */
    private val queuePlaylistId = MutableStateFlow<String?>("")

    /** Whether the queue comes from a playlist with Mix on. */
    private val playlistMixOn = MutableStateFlow(false)

    /** Live state of the automix engine, surfaced in the player debug overlay. */
    data class AutomixDebugInfo(
        val status: String,
        val outBpm: Float? = null,
        val outConfidence: Float? = null,
        val outMixOutMs: Long? = null,
        val inBpm: Float? = null,
        val inConfidence: Float? = null,
        val inMixInMs: Long? = null,
        val triggerTimeMs: Long? = null,
        val incomingStartMs: Long? = null,
        val tempoRatio: Float? = null,
    )

    val automixDebugInfo = MutableStateFlow<AutomixDebugInfo?>(null)

    /** The mix that comes next, or why there is none. */
    val mixOutlook = MutableStateFlow(MixOutlook())

    private val secondaryPlayerListener = object : Player.Listener {
        override fun onPlayerError(error: PlaybackException) {
            // Whoever waits for this player sees its error and leaves it alone: the song that plays goes on.
            Timber.tag(TAG).e(error, "Secondary player error")
        }
    }

    private var scope = CoroutineScope(Dispatchers.Main) + Job()
    private var handoffPublisher: HandoffPublisher? = null

    /**
     * The Listen Together room that drives this player, or null outside rooms. In a room this
     * service must not pause, resume, skip or add songs on its own: it tells the room manager,
     * which pauses only this phone, and nobody else in the room notices.
     */
    private val room: ListenTogetherManager?
        get() = ListenTogetherManager.getInstance()?.takeIf { it.drivesPlayer }

    /** Whether the person has crossfade (or Automix, which needs it) switched on. */
    val usesCrossfade: Boolean get() = crossfadeEnabled

    /** A room started or stopped driving this player: crossfade is off in rooms and back afterwards. */
    fun onListenTogetherChanged() = scheduleCrossfade()

    /** Asks to play sound now. False during a call, for example. */
    fun requestRoomAudioFocus(): Boolean = requestAudioFocus()

    private val binder = MusicBinder()

    inner class MusicBinder : Binder() {
        val service: MusicService
            get() = this@MusicService
    }

    private lateinit var connectivityManager: ConnectivityManager
    lateinit var connectivityObserver: NetworkConnectivityObserver
    val waitingForNetworkConnection = MutableStateFlow(false)
    val isAutoRecovering = MutableStateFlow(false)
    private var networkResumeCallback: ConnectivityManager.NetworkCallback? = null
    private var networkChangedSinceStreamStarted = false
    private var lastActiveNetworkTransport: Int? = null
    private val rebufferTimestamps = java.util.Collections.synchronizedList(mutableListOf<Long>())
    val isPreparing = MutableStateFlow(false)
    lateinit var bandwidthMeter: DefaultBandwidthMeter

    private lateinit var audioQuality: hyro.music.bish4l.constants.AudioQuality
    private lateinit var ipVersion: IpVersion

    private var currentQueue: Queue = EmptyQueue
    var queueTitle: String? = null

    val currentMediaMetadata = MutableStateFlow<hyro.music.bish4l.models.MediaMetadata?>(null)
    private val currentSong =
        currentMediaMetadata
            .flatMapLatest { mediaMetadata ->
                database.song(mediaMetadata?.original?.id)
            }.stateIn(scope, SharingStarted.Lazily, null)
    private val currentFormat =
        currentMediaMetadata.flatMapLatest { mediaMetadata ->
            database.format(mediaMetadata?.id)
        }

    lateinit var playerVolume: MutableStateFlow<Float>
    val isMuted = MutableStateFlow(false)

    private fun restorePlayerVolume(volume: Float): Float =
        if (volume.isNaN() || volume <= 0f) 1f else volume.coerceAtMost(1f)

    fun toggleMute() {
        val newMutedState = !isMuted.value
        isMuted.value = newMutedState
        
        player.volume = if (newMutedState) 0f else playerVolume.value
    }

    fun setMuted(muted: Boolean) {
        isMuted.value = muted
        
        
        player.volume = if (muted) 0f else playerVolume.value
    }

    fun setPreferredAudioDevice(deviceId: Int?) { 
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            val deviceInfo = devices.find { it.id == deviceId }
            player.setPreferredAudioDevice(deviceInfo)
            preferredDeviceId = deviceId
        }
    }


    lateinit var sleepTimer: SleepTimer

    @Inject
    @PlayerCache
    lateinit var playerCache: SimpleCache

    @Inject
    @DownloadCache
    lateinit var downloadCache: SimpleCache

    lateinit var player: ExoPlayer
        private set
    private var secondaryPlayer: ExoPlayer? = null
    private var fadingPlayer: ExoPlayer? = null
    val isCrossfading = MutableStateFlow(false)
    val isAutomixing = MutableStateFlow(false)
    private var crossfadeJob: Job? = null

    private lateinit var mediaSession: MediaLibrarySession

    
    private val playerInitialized = MutableStateFlow(false)
    val isPlayerReady: kotlinx.coroutines.flow.StateFlow<Boolean> = playerInitialized.asStateFlow()

    
    private val _playerFlow = MutableStateFlow<ExoPlayer?>(null)
    val playerFlow = _playerFlow.asStateFlow()

    private val playerSilenceProcessors = HashMap<Player, SilenceDetectorAudioProcessor>()
    private val mixSounds = HashMap<Player, MixAudioProcessor>()


    private val instantSilenceSkipEnabled = MutableStateFlow(false)

    private var isAudioEffectSessionOpened = false
    private var loudnessEnhancer: LoudnessEnhancer? = null
    // Holds the outgoing track's enhancer alive through the crossfade so its normalization
    // isn't stripped mid-fade (which would make a heavily-cut track jump louder as it fades).
    private var fadingLoudnessEnhancer: LoudnessEnhancer? = null
    private var lastPresenceToken: String? = null


    private var lastPlaybackSpeed = 1.0f
    private var discordUpdateJob: kotlinx.coroutines.Job? = null

    private var scrobbleManager: ScrobbleManager? = null

    private var listenBrainzEnabled = false
    private var listenBrainzToken = ""
    private var listenBrainzCurrentStartTs: Long = 0L
    private var listenBrainzCurrentMediaId: String? = null

    // Cached playback preferences kept in sync with DataStore.
    private var cachedRepeatMode: Int = REPEAT_MODE_OFF
    private var cachedShuffleEnabled: Boolean = false
    private var cachedPreloadEnabled: Boolean = true
    private var cachedDataSaver: Boolean = false
    private var cachedPreloadLimit: Int = 1
    private var cachedPreloadLyrics: Boolean = true
    private var stopMusicOnTaskClear: Boolean = true

    val automixItems = MutableStateFlow<List<MediaItem>>(emptyList())

    
    private var originalQueueSize: Int = 0

    private var consecutivePlaybackErr = 0
    private var retryJob: Job? = null
    private var retryCount = 0
    private var silenceSkipJob: Job? = null

    
    // Songs that play, that are prepared and that are read for a mix use it at the same time.
    private val songUrlCache = java.util.concurrent.ConcurrentHashMap<String, Pair<String, Long>>()

    /** Forgets where a song is streamed from, so that the next try asks YouTube for a new link. */
    private fun forgetLink(mediaId: String) {
        songUrlCache.keys.removeAll { it.startsWith("${mediaId}_") }
        StreamUrlCache.remove(mediaId)
    }

    
    private val bypassCacheForQualityChange = mutableSetOf<String>()

    
    private var currentMediaIdRetryCount = mutableMapOf<String, Int>()
    private val MAX_RETRY_PER_SONG = 3
    private val RETRY_DELAY_MS = 1000L

    
    private val recentlyFailedSongs = mutableSetOf<String>()
    private var failedSongsClearJob: Job? = null

    
    var castConnectionHandler: CastConnectionHandler? = null
        private set

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    if (!player.isPlaying) {
                        scope.launch(Dispatchers.IO) {
                            DiscordPresenceManager.stop()
                        }
                    }
                }
                Intent.ACTION_SCREEN_ON -> {
                    if (player.isPlaying) {
                        scope.launch {
                            currentSong.value?.let { song ->
                                ensurePresenceManager()
                            }
                        }
                    }
                }
            }
        }
    }

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            super.onAudioDevicesAdded(addedDevices)
            val hasBluetooth = addedDevices?.any {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
            } == true

            if (hasBluetooth) {
                if (dataStore.get(ResumeOnBluetoothConnectKey, false)) {
                    val room = room
                    if (room != null) {
                        room.resumeHere(LocalPause.HEADPHONES)
                    } else if (player.playbackState == Player.STATE_READY && !player.isPlaying) {
                        player.play()
                    }
                }
            }
        }
    }

    override fun startForegroundService(service: Intent): android.content.ComponentName? {
        return try {
            super.startForegroundService(service)
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is android.app.ForegroundServiceStartNotAllowedException) {
                Timber.e(e, "Suppressed ForegroundServiceStartNotAllowedException in MusicService")
                null
            } else {
                throw e
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true

        
        // Workaround for ForegroundServiceStartNotAllowedException
        setListener(object : Listener {
            override fun onForegroundServiceStartNotAllowedException() {
                Timber.tag(TAG).e("ForegroundServiceStartNotAllowedException caught by MediaSessionService listener")
                reportException(Exception("ForegroundServiceStartNotAllowedException caught by MediaSessionService listener"))
            }
        })
        
        playerInitialized.value = false

        scrobbleManager = ScrobbleManager(scope)

        scope.launch {
            dataStore.data.map { (try { it[EnableLastFMScrobblingKey] } catch(e: Exception) { null }) ?: false }.distinctUntilChanged().collect {
                scrobbleManager?.enableScrobbling = it
            }
        }
        scope.launch {
            dataStore.data.map { (try { it[LastFMUseNowPlaying] } catch(e: Exception) { null }) ?: false }.distinctUntilChanged().collect {
                scrobbleManager?.useNowPlaying = it
            }
        }
        scope.launch {
            dataStore.data.map { (try { it[LastFMUseSendLikes] } catch(e: Exception) { null }) ?: false }.distinctUntilChanged().collect {
                scrobbleManager?.useSendLikes = it
            }
        }
        scope.launch {
            dataStore.data.map { (try { it[LastFMSessionKey] } catch(e: Exception) { null }) }.distinctUntilChanged().collect { sessionKey ->
                hyro.music.bish4l.utils.lastfm.LastFM.sessionKey = sessionKey
            }
        }        
        

        try {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.music_player),
                    NotificationManager.IMPORTANCE_LOW
                )
            )
            val pending = PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE
            )
            val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle(getString(R.string.music_player))
                .setContentText("")
                .setSmallIcon(R.drawable.ic_stat_hyro)
                .setContentIntent(pending)
                .setOngoing(true)
                .build()
            startForeground(NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to create foreground notification")
            reportException(e)
        }

        setMediaNotificationProvider(
            EchoNotificationProvider(
                this,
                { NOTIFICATION_ID },
                CHANNEL_ID,
                R.string.music_player
            )
                .apply {
                    setSmallIcon(R.drawable.ic_stat_hyro)
                },
        )
        player = createExoPlayer()
        // Only the player that is heard goes here. The one crossfade prepares ahead must not: the
        // player screen would follow it, and stay empty when that crossfade doesn't happen.
        _playerFlow.value = player
        player.addListener(this@MusicService)
        sleepTimer = SleepTimer(scope, player) { room?.pauseHere(LocalPause.SLEEP_TIMER) ?: it.pause() }
        player.addListener(sleepTimer)
        // Linked devices: tells them what plays here ("Continue on desktop"). Only reads the player.
        handoffPublisher = HandoffPublisher(this, player).also(player::addListener)
        playerInitialized.value = true
        Timber.tag(TAG).d("Player successfully initialized")

        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        abandonAudioFocus()
        setupAudioFocusRequest()

        mediaLibrarySessionCallback.apply {
            toggleLike = ::toggleLike
            toggleStartRadio = ::toggleStartRadio
            toggleLibrary = ::toggleLibrary
        }
        mediaSession =
            MediaLibrarySession
                .Builder(this, player, mediaLibrarySessionCallback)
                .setSessionActivity(
                    PendingIntent.getActivity(
                        this,
                        0,
                        Intent(this, MainActivity::class.java),
                        PendingIntent.FLAG_IMMUTABLE,
                    ),
                ).setBitmapLoader(CoilBitmapLoader(this, scope))
                .build()
        player.repeatMode = dataStore.get(RepeatModeKey, REPEAT_MODE_OFF)

        
        if (dataStore.get(RememberShuffleAndRepeatKey, true)) {
            player.shuffleModeEnabled = dataStore.get(ShuffleModeKey, false)
        }
        stopMusicOnTaskClear = dataStore.get(StopMusicOnTaskClearKey, true)

        
        val sessionToken = SessionToken(this, ComponentName(this, MusicService::class.java))
        val controllerFuture = MediaController.Builder(this, sessionToken).buildAsync()
        controllerFuture.addListener({ controllerFuture.get() }, MoreExecutors.directExecutor())

        connectivityManager = getSystemService()!!
        connectivityObserver = NetworkConnectivityObserver(this)

        val screenStateFilter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        registerReceiver(screenStateReceiver, screenStateFilter)

        audioManager.registerAudioDeviceCallback(audioDeviceCallback, null)

        audioQuality = dataStore.get(AudioQualityKey).toEnum(hyro.music.bish4l.constants.AudioQuality.OPUS)
        ipVersion = dataStore.get(IpVersionKey).toEnum(IpVersion.AUTO)
        playerVolume = MutableStateFlow(restorePlayerVolume(dataStore.get(PlayerVolumeKey, 1f)))

        
        initializeCast()

        
        scope.launch {
            eqProfileRepository.activeProfile.collect { profile ->
                if (profile != null) {
                    val result = equalizerService.applyProfile(profile)
                    if (result.isSuccess && player.playbackState == Player.STATE_READY && player.isPlaying) {
                        
                        
                        
                        player.seekTo(player.currentPosition)
                    }
                } else {
                    equalizerService.disable()
                    if (player.playbackState == Player.STATE_READY && player.isPlaying) {
                        player.seekTo(player.currentPosition)
                    }
                }
            }
        }

        scope.launch {
            connectivityObserver.networkStatus.collect { isConnected ->
                checkNetworkTypeChange()
                dropOldConnections()
                if (isConnected && waitingForNetworkConnection.value) {
                    resumeAfterNetworkRestored()
                }
                
                if (isConnected && player.isPlaying) {
                    val mediaId = player.currentMetadata?.id
                    if (mediaId != null) {
                        database.song(mediaId).first()?.let { song ->
                            ensurePresenceManager()
                        }
                    }
                }
            }
        }

        
        scope.launch {
            dataStore.data
                .map { 
                    val listenBrainz = it[hyro.music.bish4l.constants.ListenBrainzEnabledKey] ?: false
                    val dataSaver = it[hyro.music.bish4l.constants.DataSaverEnabledKey] ?: false
                    if (dataSaver) false else listenBrainz
                }
                .distinctUntilChanged()
                .collect { listenBrainzEnabled = it }
        }

        scope.launch {
            dataStore.data
                .map { it[hyro.music.bish4l.constants.ListenBrainzTokenKey] ?: "" }
                .distinctUntilChanged()
                .collect { listenBrainzToken = it }
        }

        var isFirstQualityEmit = true
        scope.launch {
            dataStore.data
                .map { 
                    val qualityStr = (try { it[AudioQualityKey] } catch(e: Exception) { null })
                    val quality = qualityStr?.let { value ->
                        hyro.music.bish4l.constants.AudioQuality.entries.find { enumVal -> enumVal.name == value }
                    } ?: hyro.music.bish4l.constants.AudioQuality.OPUS
                    val dataSaver = it[hyro.music.bish4l.constants.DataSaverEnabledKey] ?: false
                    if (dataSaver) hyro.music.bish4l.constants.AudioQuality.OPUS else quality
                }
                .distinctUntilChanged()
                .collect { newQuality ->
                    val oldQuality = audioQuality
                    audioQuality = newQuality

                    
                    if (isFirstQualityEmit) {
                        isFirstQualityEmit = false
                        Timber.tag("MusicService").i("QUALITY INIT: $newQuality")
                        return@collect
                    }

                    Timber.tag("MusicService").i("QUALITY CHANGED: $oldQuality -> $newQuality")

                    Timber.tag("MusicService").i("QUALITY CHANGED: $oldQuality -> $newQuality. Will take effect starting from the next song.")

                    // Clear cache for upcoming songs so they fetch the new quality, keeping the currently playing track's URL cache entry intact.
                    val currentMediaId = player.currentMediaItem?.mediaId
                    val currentCachedEntry = currentMediaId?.let { mediaId ->
                        songUrlCache.filter { it.key.startsWith("${mediaId}_") }
                    }
                    songUrlCache.clear()
                    if (currentCachedEntry != null) {
                        songUrlCache.putAll(currentCachedEntry)
                    }

                    // Re-trigger prefetch to fetch the next songs in the new quality
                    preloadUpcomingItems()
                }
        }

        
        scope.launch {
            dataStore.data
                .map { (try { it[IpVersionKey] } catch(e: Exception) { null })?.toEnum(IpVersion.AUTO) ?: IpVersion.AUTO }
                .distinctUntilChanged()
                .collect { newIpVersion ->
                    val oldIpVersion = ipVersion
                    ipVersion = newIpVersion

                    if (isFirstQualityEmit) return@collect

                    Timber.tag("MusicService").i("IP VERSION CHANGED: $oldIpVersion -> $newIpVersion")

                    
                    val mediaId = player.currentMediaItem?.mediaId ?: return@collect
                    val currentPosition = player.currentPosition
                    val currentIndex = player.currentMediaItemIndex
                    val wasPlaying = player.isPlaying

                    
                    songUrlCache.remove("${mediaId}_${audioQuality.name}")

                    
                    player.stop()
                    player.seekTo(currentIndex, currentPosition)
                    player.prepare()
                    if (wasPlaying) {
                        player.play()
                    }
                }
        }

        combine(playerVolume, isMuted) { volume, muted ->
            if (muted) 0f else volume
        }.collectLatest(scope) {
            player.volume = it
        }



        currentSong.debounce(1000).collect(scope) { song ->
            updateNotification()
            updateWidgetUI(player.isPlaying)
        }

        combine(
            currentMediaMetadata.distinctUntilChangedBy { it?.id },
            dataStore.data.map { 
                val showLyrics = (try { it[ShowLyricsKey] } catch(e: Exception) { null }) ?: false
                val dataSaver = it[hyro.music.bish4l.constants.DataSaverEnabledKey] ?: false
                if (dataSaver) false else showLyrics
            }.distinctUntilChanged(),
        ) { mediaMetadata, showLyrics ->
            mediaMetadata?.original to showLyrics
        }.collectLatest(scope) { (mediaMetadata, showLyrics) ->
            if (showLyrics && mediaMetadata != null && database.lyrics(mediaMetadata.id)
                    .first() == null
            ) {
                val lyricsWithProvider = lyricsHelper.getLyrics(mediaMetadata)
                database.query {
                    upsert(
                        LyricsEntity(
                            id = mediaMetadata.id,
                            lyrics = lyricsWithProvider.lyrics ?: "",
                            provider = lyricsWithProvider.providerName,
                        ),
                    )
                }
            }
        }

        combine(dataStore.data, playlistMixOn) { it, mixOn ->
            skipsSilence(
                wanted = (try { it[SkipSilenceKey] } catch(e: Exception) { null }) ?: false,
                playlistMix = mixOn,
                crossfade = (try { it[CrossfadeEnabledKey] } catch(e: Exception) { null }) ?: false,
                automix = (try { it[AutomixCrossfadeKey] } catch(e: Exception) { null }) ?: false,
            ) to ((try { it[SkipSilenceInstantKey] } catch(e: Exception) { null }) ?: false)
        }
            .distinctUntilChanged()
            .collectLatest(scope) { (skipSilence, instantSkip) ->
                val changed = player.skipSilenceEnabled != skipSilence
                player.skipSilenceEnabled = skipSilence
                secondaryPlayer?.skipSilenceEnabled = skipSilence
                // A mix planned a moment ago still counted on the old setting.
                if (changed && !isCrossfading.value) scheduleCrossfade()

                val enableInstant = skipSilence && instantSkip
                instantSilenceSkipEnabled.value = enableInstant

                playerSilenceProcessors.values.forEach { processor ->
                    processor.instantModeEnabled = enableInstant
                    if (!enableInstant) {
                        processor.resetTracking()
                    }
                }

                if (!enableInstant) {
                    silenceSkipJob?.cancel()
                }
            }

        combine(
            currentFormat,
            dataStore.data
                .map { (try { it[AudioNormalizationKey] } catch(e: Exception) { null }) ?: true }
                .distinctUntilChanged(),
        ) { format, normalizeAudio ->
            format to normalizeAudio
        }.collectLatest(scope) { (format, normalizeAudio) -> setupLoudnessEnhancer()}

        combine(
            dataStore.data.map { (try { it[AudioOffload] } catch(e: Exception) { null }) ?: false },
            dataStore.data.map { (try { it[CrossfadeEnabledKey] } catch(e: Exception) { null }) ?: false },
            playlistMixOn,
        ) { offloadPref, crossfadeEnabled, mixOn ->
             
             if (crossfadeEnabled || mixOn) false else offloadPref
        }.distinctUntilChanged()
        .collectLatest(scope) { useOffload ->
             player.setOffloadEnabled(useOffload)
             secondaryPlayer?.setOffloadEnabled(useOffload)
        }



        dataStore.data.map { prefs ->
            Triple(
                prefs[CrossfadeEnabledKey] ?: false,
                prefs[CrossfadeDurationKey] ?: 5f,
                prefs[CrossfadeGaplessKey] ?: true
            )
        }
            .distinctUntilChanged()
            .collect(scope) { (enabled, duration, gapless) ->
                crossfadeEnabled = enabled
                crossfadeDuration = duration * 1000f
                crossfadeGapless = gapless
                automixDebugInfo.value = null
                scheduleCrossfade()
            }

        queuePlaylistId.drop(1).collect(scope) { id ->
            dataStore.edit { it[hyro.music.bish4l.constants.QueuePlaylistIdKey] = id.orEmpty() }
        }

        queuePlaylistId
            .flatMapLatest { id -> if (id.isNullOrEmpty()) flowOf(false) else database.isPlaylistMixOn(id) }
            .distinctUntilChanged()
            .collect(scope) {
                playlistMixOn.value = it
                if (!it) {
                    automixDebugInfo.value = null
                    mixSongs.readLater(MixSongs.QUEUE, emptyList())
                }
                scheduleCrossfade()
            }

        queuePlaylistId
            .flatMapLatest { id -> if (id.isNullOrEmpty()) flowOf(emptyList()) else database.playlistSongMixes(id) }
            .map { list -> list.associateBy { it.firstSongId to it.secondSongId } }
            .distinctUntilChanged()
            .collect(scope) {
                savedMixes = it
                if (playlistMixOn.value && !isCrossfading.value) scheduleCrossfade()
            }

        queuePlaylistId
            .flatMapLatest { id -> if (id.isNullOrEmpty()) flowOf(emptyList()) else database.playlistMixInfo(id, MIX_INFO_VERSION) }
            .distinctUntilChanged()
            .collect(scope) { mixShapes = shapesOf(it) }

        dataStore.data
            .map { (try { it[AutomixCrossfadeKey] } catch(e: Exception) { null }) ?: false }
            .distinctUntilChanged()
            .collect(scope) {
                automixEnabled = it
                if (!it) automixDebugInfo.value = null
                scheduleCrossfade()
            }

        // Keep cached preferences in sync so Player.Listener callbacks can read
        // them without blocking the main thread.
        dataStore.data
            .map { (try { it[RepeatModeKey] } catch(e: Exception) { null }) ?: REPEAT_MODE_OFF }
            .distinctUntilChanged()
            .collect(scope) {
                val changed = cachedRepeatMode != it
                cachedRepeatMode = it
                // Another song may come next now.
                if (changed && !isCrossfading.value) scheduleCrossfade()
            }

        dataStore.data
            .map { (try { it[ShuffleModeKey] } catch(e: Exception) { null }) ?: false }
            .distinctUntilChanged()
            .collect(scope) { cachedShuffleEnabled = it }

        dataStore.data
            .map { 
                val preload = (try { it[PreloadNextSongEnabledKey] } catch(e: Exception) { null }) ?: true
                val dataSaver = it[hyro.music.bish4l.constants.DataSaverEnabledKey] ?: false
                if (dataSaver) false else preload
            }
            .distinctUntilChanged()
            .collect(scope) { cachedPreloadEnabled = it }

        dataStore.data
            .map { it[hyro.music.bish4l.constants.DataSaverEnabledKey] ?: false }
            .distinctUntilChanged()
            .collect(scope) { cachedDataSaver = it }

        dataStore.data
            .map { (try { it[PreloadNextSongLimitKey] } catch(e: Exception) { null }) ?: 1 }
            .distinctUntilChanged()
            .collect(scope) { cachedPreloadLimit = it }

        dataStore.data
            .map { (try { it[PreloadLyricsEnabledKey] } catch(e: Exception) { null }) ?: true }
            .distinctUntilChanged()
            .collect(scope) { cachedPreloadLyrics = it }

        dataStore.data
            .map { (try { it[StopMusicOnTaskClearKey] } catch(e: Exception) { null }) ?: true }
            .distinctUntilChanged()
            .collect(scope) { stopMusicOnTaskClear = it }


        if (dataStore.get(PersistentQueueKey, true)) {
            val queueFile = filesDir.resolve(PERSISTENT_QUEUE_FILE)
            if (queueFile.exists()) {
                runCatching {
                    queueFile.inputStream().use { fis ->
                        ObjectInputStream(fis).use { oos ->
                            oos.readObject() as PersistQueue
                        }
                    }
                }.onSuccess { queue ->
                    runCatching {
                        
                        val restoredQueue = queue.toQueue()
                        
                        scope.launch {
                            playerInitialized.first { it }
                            if (isActive) {
                                val playlistId = dataStore.data.first()[hyro.music.bish4l.constants.QueuePlaylistIdKey]
                                playQueue(
                                    queue = restoredQueue,
                                    playWhenReady = false,
                                )
                                setQueuePlaylist(playlistId)
                            }
                        }
                    }.onFailure { error ->
                        Timber.tag(TAG).w(error, "Failed to restore persisted queue, clearing data")
                        clearPersistedQueueFiles()
                    }
                }.onFailure { error ->
                    Timber.tag(TAG).w(error, "Failed to read persisted queue, clearing data")
                    clearPersistedQueueFiles()
                }
            }

            val automixFile = filesDir.resolve(PERSISTENT_AUTOMIX_FILE)
            if (automixFile.exists()) {
                runCatching {
                    automixFile.inputStream().use { fis ->
                        ObjectInputStream(fis).use { oos ->
                            oos.readObject() as PersistQueue
                        }
                    }
                }.onSuccess { queue ->
                    runCatching {
                        automixItems.value = queue.items.distinctBy { it.id }.map { it.toMediaItem() }
                    }.onFailure { error ->
                        Timber.tag(TAG).w(error, "Failed to restore automix queue, clearing data")
                        clearPersistedQueueFiles()
                    }
                }.onFailure { error ->
                    Timber.tag(TAG).w(error, "Failed to read automix queue, clearing data")
                    clearPersistedQueueFiles()
                }
            }

            
            val playerStateFile = filesDir.resolve(PERSISTENT_PLAYER_STATE_FILE)
            if (playerStateFile.exists()) {
                runCatching {
                    playerStateFile.inputStream().use { fis ->
                        ObjectInputStream(fis).use { oos ->
                            oos.readObject() as PersistPlayerState
                        }
                    }
                }.onSuccess { playerState ->
                    
                    scope.launch {
                        delay(1000) 
                        
                        
                        
                        playerVolume.value = restorePlayerVolume(playerState.volume)
                        if (dataStore.get(RememberShuffleAndRepeatKey, true)) {
                            player.repeatMode = playerState.repeatMode
                            player.shuffleModeEnabled = playerState.shuffleModeEnabled
                        }

                        if (playerState.currentMediaItemIndex < player.mediaItemCount) {
                            player.seekTo(playerState.currentMediaItemIndex, playerState.currentPosition)
                        }
                    }
                }.onFailure { error ->
                    Timber.tag(TAG).w(error, "Failed to read player state, clearing data")
                    clearPersistedQueueFiles()
                }
            }
        }

        
        scope.launch {
            while (isActive) {
                delay(30.seconds)
                if (dataStore.get(PersistentQueueKey, true)) {
                    saveQueueToDisk()
                }
            }
        }

        
        scope.launch {
            while (isActive) {
                delay(10.seconds)
                if (dataStore.get(PersistentQueueKey, true) && player.isPlaying) {
                    saveQueueToDisk()
                }
            }
        }
    }

    private fun skipsSilenceNow() = skipsSilence(
        wanted = dataStore.get(SkipSilenceKey, false),
        playlistMix = playlistMixOn.value,
        crossfade = dataStore.get(CrossfadeEnabledKey, false),
        automix = dataStore.get(AutomixCrossfadeKey, false),
    )

    private fun createExoPlayer(): ExoPlayer {
        val eqProcessor = CustomEqualizerAudioProcessor()
        equalizerService.addAudioProcessor(eqProcessor)

        val mixSound = MixAudioProcessor()

        val silenceProcessor = SilenceDetectorAudioProcessor { handleLongSilenceDetected() }

        
        runBlocking {
            val skipSilence = skipsSilenceNow()
            val instantSkip = dataStore.get(SkipSilenceInstantKey, false)
            silenceProcessor.instantModeEnabled = skipSilence && instantSkip
        }

        bandwidthMeter = DefaultBandwidthMeter.Builder(this)
            .setResetOnNetworkTypeChange(true)
            .build()

        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(createMediaSourceFactory())
            .setRenderersFactory(createRenderersFactory(eqProcessor, silenceProcessor, mixSound))
            .setBandwidthMeter(bandwidthMeter)
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(30_000, 90_000, 2_000, 5_000)
                    .setPrioritizeTimeOverSizeThresholds(true)
                    .build()
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                false,
            )
            .setSeekBackIncrementMs(5000)
            .setSeekForwardIncrementMs(5000)
            .setDeviceVolumeControlEnabled(true)
            .build()

        playerSilenceProcessors[player] = silenceProcessor
        mixSounds[player] = mixSound

        player.apply {
                runBlocking {
                    val offload = dataStore.get(AudioOffload, false)
                    val crossfade = dataStore.get(CrossfadeEnabledKey, false)
                    setOffloadEnabled(if (crossfade || playlistMixOn.value) false else offload)
                    skipSilenceEnabled = skipsSilenceNow()
                }
                addAnalyticsListener(PlaybackStatsListener(false, this@MusicService))

                
            }
        return player
    }

    private fun setupAudioFocusRequest() {
        audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setOnAudioFocusChangeListener { focusChange ->
                handleAudioFocusChange(focusChange)
            }
            .setAcceptsDelayedFocusGain(true)
            .build()
    }

    private fun handleAudioFocusChange(focusChange: Int) {
        when (focusChange) {

            AudioManager.AUDIOFOCUS_GAIN,
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT -> {
                hasAudioFocus = true
                room?.onAudioFocusGained()

                // In a room the manager decides: playing from here would undo a pause made meanwhile.
                if (room == null && wasPlayingBeforeAudioFocusLoss && !player.isPlaying && !reentrantFocusGain) {
                    reentrantFocusGain = true
                    scope.launch {
                        delay(300)
                        if (room == null && hasAudioFocus && wasPlayingBeforeAudioFocusLoss && !player.isPlaying) {
                            
                            if (castConnectionHandler?.isCasting?.value != true) {
                                player.play()
                            }
                            wasPlayingBeforeAudioFocusLoss = false
                        }
                        reentrantFocusGain = false
                    }
                }

                player.volume = if (isMuted.value) 0f else playerVolume.value
                lastAudioFocusState = focusChange
            }

            AudioManager.AUDIOFOCUS_LOSS -> {
                hasAudioFocus = false
                val room = room
                wasPlayingBeforeAudioFocusLoss = room == null && player.isPlaying
                if (room != null) {
                    room.onAudioFocusLost(permanent = true)
                } else if (player.isPlaying) {
                    player.pause()
                }
                abandonAudioFocus()
                lastAudioFocusState = focusChange
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                hasAudioFocus = false
                val room = room
                wasPlayingBeforeAudioFocusLoss = room == null && player.isPlaying
                if (room != null) {
                    room.onAudioFocusLost(permanent = false)
                } else if (player.isPlaying) {
                    player.pause()
                }
                lastAudioFocusState = focusChange
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                hasAudioFocus = false
                wasPlayingBeforeAudioFocusLoss = room == null && player.isPlaying
                if (player.isPlaying) {
                    player.volume = if (isMuted.value) 0f else (playerVolume.value * 0.2f)
                }
                lastAudioFocusState = focusChange
            }

            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK -> {
                hasAudioFocus = true
                player.volume = if (isMuted.value) 0f else playerVolume.value
                lastAudioFocusState = focusChange
            }
        }
    }

    private fun requestAudioFocus(): Boolean {
        if (hasAudioFocus) return true

        audioFocusRequest?.let { request ->
            val result = audioManager.requestAudioFocus(request)
            hasAudioFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            return hasAudioFocus
        }
        return false
    }

    private fun abandonAudioFocus() {
        if (hasAudioFocus) {
            audioFocusRequest?.let { request ->
                audioManager.abandonAudioFocusRequest(request)
                hasAudioFocus = false
            }
        }
    }

    /**
     * Acquires a high-performance Wi-Fi lock when playback starts.
     *
     * WIFI_MODE_FULL_HIGH_PERF tells the system to keep the Wi-Fi chip fully
     * active with minimal latency — disabling power-saving sleep cycles.
     * This is called every time [player.isPlaying] becomes true.
     */
    private fun acquireWifiLock() {
        if (wifiLock == null) {
            val wifiManager = applicationContext.getSystemService(android.net.wifi.WifiManager::class.java)
            wifiLock = wifiManager?.createWifiLock(
                android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF,
                "echo_music:wifi_lock"
            )
        }
        if (wifiLock?.isHeld == false) {
            wifiLock?.acquire()
            Timber.tag(TAG).d("Wi-Fi lock acquired")
        }
    }

    /**
     * Releases the Wi-Fi lock when playback is paused, stopped, or the service is destroyed.
     *
     * Releasing the lock allows the device to return to normal Wi-Fi power-saving
     * behaviour, preserving battery when music is not playing.
     */
    private fun releaseWifiLock() {
        if (wifiLock?.isHeld == true) {
            wifiLock?.release()
            Timber.tag(TAG).d("Wi-Fi lock released")
        }
    }

    fun clearPersistedQueueFiles(): Boolean {
        val queueDeleted = runCatching {
            val file = filesDir.resolve(PERSISTENT_QUEUE_FILE)
            if (!file.exists()) true else file.delete()
        }.getOrDefault(false)

        runCatching {
            val file = filesDir.resolve(PERSISTENT_AUTOMIX_FILE)
            if (file.exists()) file.delete()
        }

        runCatching {
            val file = filesDir.resolve(PERSISTENT_PLAYER_STATE_FILE)
            if (file.exists()) file.delete()
        }

        if (!queueDeleted) {
            runCatching {
                filesDir.resolve(PERSISTENT_QUEUE_FILE).writeBytes(byteArrayOf())
            }
        }

        return queueDeleted
    }

    fun hasAudioFocusForPlayback(): Boolean {
        return hasAudioFocus
    }

    private fun waitOnNetworkError() {
        if (waitingForNetworkConnection.value) return

        
        if (retryCount >= MAX_RETRY_COUNT) {
            Timber.tag(TAG).w("Max retry count ($MAX_RETRY_COUNT) reached, stopping playback")
            stopOnError()
            retryCount = 0
            return
        }

        waitingForNetworkConnection.value = true

        
        retryJob?.cancel()
        retryJob = scope.launch {
            
            val delayMs = minOf(3000L * (1 shl retryCount), 30000L)
            Timber.tag(TAG).d("Waiting ${delayMs}ms before retry attempt ${retryCount + 1}/$MAX_RETRY_COUNT")
            delay(delayMs)

            if (isCurrentlyConnected() && waitingForNetworkConnection.value) {
                retryCount++
                triggerRetry()
            }
        }
    }

    private fun triggerRetry() {
        waitingForNetworkConnection.value = false
        retryJob?.cancel()

        if (player.currentMediaItem != null) {
            
            
            if (retryCount > 3) {
                Timber.tag(TAG).d("Retry count > 3, attempting to refresh stream URL")
                val currentPosition = player.currentPosition
                player.seekTo(player.currentMediaItemIndex, currentPosition)
            }
            player.prepare()
            
            
        }
    }

    private fun skipOnError() {
        room?.let { return it.onSongUnplayable() }
        
        consecutivePlaybackErr += 2
        val nextWindowIndex = player.nextMediaItemIndex

        if (consecutivePlaybackErr <= MAX_CONSECUTIVE_ERR && nextWindowIndex != C.INDEX_UNSET) {
            player.seekTo(nextWindowIndex, C.TIME_UNSET)
            player.prepare()
            
            if (castConnectionHandler?.isCasting?.value != true) {
                player.play()
            }
            return
        }

        player.pause()
        consecutivePlaybackErr = 0
    }

    private fun stopOnError() {
        room?.let { return it.onSongUnplayable() }
        player.pause()
    }

    private fun updateNotification() {
        mediaSession.setCustomLayout(
            listOf(
                CommandButton
                    .Builder()
                    .setDisplayName(
                        getString(
                            if (currentSong.value?.song?.liked ==
                                true
                            ) {
                                R.string.action_remove_like
                            } else {
                                R.string.action_like
                            },
                        ),
                    )
                    .setIconResId(if (currentSong.value?.song?.liked == true) R.drawable.ic_heart else R.drawable.ic_heart_outline)
                    .setSessionCommand(CommandToggleLike)
                    .setEnabled(currentSong.value != null)
                    .build(),
                CommandButton
                    .Builder()
                    .setDisplayName(
                        getString(
                            when (player.repeatMode) {
                                REPEAT_MODE_OFF -> R.string.repeat_mode_off
                                REPEAT_MODE_ONE -> R.string.repeat_mode_one
                                REPEAT_MODE_ALL -> R.string.repeat_mode_all
                                else -> throw IllegalStateException()
                            },
                        ),
                    ).setIconResId(
                        when (player.repeatMode) {
                            REPEAT_MODE_OFF -> R.drawable.repeat
                            REPEAT_MODE_ONE -> R.drawable.repeat_one_on
                            REPEAT_MODE_ALL -> R.drawable.repeat_on
                            else -> throw IllegalStateException()
                        },
                    ).setSessionCommand(CommandToggleRepeatMode)
                    .build(),
                CommandButton
                    .Builder()
                    .setDisplayName(getString(if (player.shuffleModeEnabled) R.string.action_shuffle_off else R.string.action_shuffle_on))
                    .setIconResId(if (player.shuffleModeEnabled) R.drawable.shuffle_on else R.drawable.shuffle)
                    .setSessionCommand(CommandToggleShuffle)
                    .build(),
                CommandButton.Builder()
                    .setDisplayName(getString(R.string.start_radio))
                    .setIconResId(R.drawable.radio)
                    .setSessionCommand(CommandToggleStartRadio)
                    .setEnabled(currentSong.value != null)
                    .build(),
            ),
        )
    }

    private suspend fun recoverSong(
        mediaId: String,
        playbackData: YTPlayerUtils.PlaybackData? = null,
        isOfflinePlayback: Boolean = false
    ) {
        val song = database.song(mediaId).first()
        val mediaMetadata = withContext(Dispatchers.Main) {
            player.findNextMediaItemById(mediaId)?.metadata
        } ?: return
        val duration = song?.song?.duration?.takeIf { it != -1 }
            ?: mediaMetadata.duration.takeIf { it != -1 }
            ?: if (isOfflinePlayback) -1 else (playbackData?.videoDetails ?: YTPlayerUtils.playerResponseForMetadata(mediaId, null)
                .getOrNull()?.videoDetails)?.lengthSeconds?.toInt()
            ?: -1
        database.query {
            if (song == null) insert(mediaMetadata.copy(duration = duration))
            else {
                var updatedSong = song.song
                if (song.song.duration == -1) {
                    updatedSong = updatedSong.copy(duration = duration)
                }
                
                // A list that leaves the kind out says nothing about it: keep what is known.
                if (mediaMetadata.musicVideoType != null && song.song.isVideo != mediaMetadata.isVideoSong) {
                    updatedSong = updatedSong.copy(isVideo = mediaMetadata.isVideoSong)
                }
                if (updatedSong != song.song) {
                    update(updatedSong)
                }
            }
        }
        if (!isOfflinePlayback && !database.hasRelatedSongs(mediaId)) {
            val relatedEndpoint =
                YouTube.next(WatchEndpoint(videoId = mediaId)).getOrNull()?.relatedEndpoint
                    ?: return
            val relatedPage = YouTube.related(relatedEndpoint).getOrNull() ?: return
            database.query {
                relatedPage.songs
                    .map(SongItem::toMediaMetadata)
                    .onEach(::insert)
                    .map {
                        RelatedSongMap(
                            songId = mediaId,
                            relatedSongId = it.id
                        )
                    }
                    .forEach(::insert)
            }
        }
    }

    /** Remembers which playlist the queue came from, also for the next start of the app. */
    private fun setQueuePlaylist(id: String?) {
        queuePlaylistId.value = id?.takeIf { it.isNotEmpty() }
    }

    private fun shapesOf(infos: List<hyro.music.bish4l.db.entities.SongMixInfoEntity>) =
        infos.mapNotNull { info -> info.toShape()?.let { info.songId to it } }.toMap()

    /** What a new queue needs before it is shuffled; the same follows a moment later by itself, too late for that. */
    private suspend fun knowMixes() {
        val id = queuePlaylistId.value
        if (id.isNullOrEmpty()) { playlistMixOn.value = false; return }
        val on = database.isPlaylistMixOn(id).first()
        if (on) {
            savedMixes = database.playlistSongMixes(id).first().associateBy { it.firstSongId to it.secondSongId }
            mixShapes = shapesOf(database.playlistMixInfo(id, MIX_INFO_VERSION).first())
        }
        playlistMixOn.value = on
    }

    /** Reads a playlist's songs ahead, while its page is open and Mix is on. */
    fun readForMix(songIds: List<String>) {
        mixSongs.readLater(MixSongs.PAGE, songIds)
        // The page is closed or Mix is off: nobody opens the editor for the next songs any more.
        if (songIds.isEmpty()) mixSongs.readAhead(MixSongs.EDITOR, emptyList())
    }

    fun playQueue(
        queue: Queue,
        playWhenReady: Boolean = true,
        startShuffled: Boolean? = null,
    ) {
        if (!scope.isActive) scope = CoroutineScope(Dispatchers.Main) + Job()

        
        if (!playerInitialized.value) {
            Timber.tag(TAG).w("playQueue called before player initialization, queuing request")
            scope.launch {
                playerInitialized.first { it }
                playQueue(queue, playWhenReady, startShuffled)
            }
            return
        }

        currentQueue = queue
        queueTitle = null
        setQueuePlaylist((queue as? hyro.music.bish4l.playback.queues.ListQueue)?.playlistId)
        isPreparing.value = true
        if (startShuffled != null) {
            player.shuffleModeEnabled = startShuffled
        }
        
        originalQueueSize = 0
        if (queue.preloadItem != null) {
            player.setMediaItem(queue.preloadItem!!.toMediaItem())
            player.prepare()
            player.playWhenReady = playWhenReady
        }
        scope.launch(SilentHandler) {
            val initialStatus =
                withContext(Dispatchers.IO) {
                    queue.getInitialStatus()
                        .filterExplicit(dataStore.get(HideExplicitKey, false))
                        .filterVideoSongs(dataStore.get(HideVideoSongsKey, false) || dataStore.get(hyro.music.bish4l.constants.DataSaverEnabledKey, false))
                }
            if (queue.preloadItem != null && player.playbackState == STATE_IDLE) return@launch
            if (initialStatus.title != null) {
                queueTitle = initialStatus.title
            }
            if (initialStatus.items.isEmpty()) return@launch
            
            if (player.shuffleModeEnabled) knowMixes()
            originalQueueSize = initialStatus.items.size
            val safeIndex = initialStatus.mediaItemIndex.coerceIn(0, (initialStatus.items.size - 1).coerceAtLeast(0))

            val isOffline = !isCurrentlyConnected()
            var targetIndex = safeIndex

            if (isOffline) {
                val hasAnyCached = initialStatus.items.any { isSongCachedOrDownloaded(it.mediaId) }
                if (!hasAnyCached) {
                    Timber.tag(TAG).d("Offline: no songs in queue are cached or downloaded")
                    waitingForNetworkConnection.value = true
                    registerNetworkResumeCallback()
                    Toast.makeText(this@MusicService, getString(R.string.playback_error_no_internet), Toast.LENGTH_LONG).show()
                    return@launch
                }

                if (!isSongCachedOrDownloaded(initialStatus.items[safeIndex].mediaId)) {
                    val nextPlayable = initialStatus.items.indices.drop(safeIndex)
                        .firstOrNull { isSongCachedOrDownloaded(initialStatus.items[it].mediaId) }
                        ?: initialStatus.items.indices.firstOrNull { isSongCachedOrDownloaded(initialStatus.items[it].mediaId) }
                    if (nextPlayable != null) {
                        targetIndex = nextPlayable
                        Toast.makeText(this@MusicService, getString(R.string.playback_offline_playing_downloaded), Toast.LENGTH_SHORT).show()
                    }
                }
            }

            val targetMediaId = initialStatus.items[targetIndex].mediaId
            if (player.isPlaying && !isOffline && !isSongCachedOrDownloaded(targetMediaId) && !StreamUrlCache.hasValid(targetMediaId)) {
                withContext(Dispatchers.IO) {
                    val effQuality = if (audioQuality == hyro.music.bish4l.constants.AudioQuality.AUTO) {
                        val bandwidth = try {
                            val net = connectivityManager.activeNetwork
                            connectivityManager.getNetworkCapabilities(net)?.linkDownstreamBandwidthKbps ?: 0
                        } catch (e: Exception) { 0 }
                        if (isWifiConnection() || (bandwidth >= 1500 && getRebuffersInLastMinute() < 2)) {
                            hyro.music.bish4l.constants.AudioQuality.HIGH
                        } else {
                            hyro.music.bish4l.constants.AudioQuality.LOW
                        }
                    } else audioQuality

                    runCatching {
                        val res = YTPlayerUtils.playerResponseForPlayback(
                            videoId = targetMediaId,
                            audioQuality = effQuality,
                            connectivityManager = connectivityManager
                        ).getOrNull()
                        if (res != null) {
                            StreamUrlCache.put(targetMediaId, effQuality.name, res.streamUrl, res.streamExpiresInSeconds.toLong())
                            songUrlCache["${targetMediaId}_${effQuality.name}"] = Pair(res.streamUrl, System.currentTimeMillis() + res.streamExpiresInSeconds * 1000L)
                        }
                    }
                }
            }

            if (queue.preloadItem != null) {
                player.addMediaItems(
                    0,
                    initialStatus.items.subList(0, safeIndex)
                )
                player.addMediaItems(
                    initialStatus.items.subList(
                        (safeIndex + 1).coerceAtMost(initialStatus.items.size),
                        initialStatus.items.size
                    )
                )
                // The same address, so the sound plays on; only the picture is new.
                player.currentMetadata?.withVideoKindFrom(initialStatus.items.mapNotNull { it.metadata })?.let {
                    player.replaceMediaItem(player.currentMediaItemIndex, it.toMediaItem())
                }
                resyncCastQueueIfCasting()
            } else {
                player.setMediaItems(
                    initialStatus.items,
                    targetIndex,
                    initialStatus.position,
                )
                player.prepare()
                player.playWhenReady = playWhenReady
            }

            
            if (player.shuffleModeEnabled) {
                val shufflePlaylistFirst = dataStore.get(ShufflePlaylistFirstKey, false)
                applyShuffleOrder(safeIndex, player.mediaItemCount, shufflePlaylistFirst)
            }
        }
    }

    /**
     * Re-load the Cast queue from the local player when casting.
     * Called after the full radio queue has been loaded into the player.
     */
    private fun resyncCastQueueIfCasting() {
        if (castConnectionHandler?.isCasting?.value == true) {
            castConnectionHandler?.loadCurrentMedia()
        }
    }

    fun startRadioSeamlessly() {
        room?.let { return it.startRadio() }

        if (!playerInitialized.value) {
            Timber.tag(TAG).w("startRadioSeamlessly called before player initialization")
            return
        }

        val currentMediaMetadata = player.currentMetadata ?: return

        val currentIndex = player.currentMediaItemIndex
        val currentMediaId = currentMediaMetadata.id

        scope.launch(SilentHandler) {
            
            val radioQueue = YouTubeQueue(
                endpoint = WatchEndpoint(
                    videoId = currentMediaId
                )
            )

            try {
                val initialStatus = withContext(Dispatchers.IO) {
                    radioQueue.getInitialStatus()
                        .filterExplicit(dataStore.get(HideExplicitKey, false))
                        .filterVideoSongs(dataStore.get(HideVideoSongsKey, false) || dataStore.get(hyro.music.bish4l.constants.DataSaverEnabledKey, false))
                }

                if (initialStatus.title != null) {
                    queueTitle = initialStatus.title
                }

                
                val radioItems = initialStatus.items.filter { item ->
                    item.mediaId != currentMediaId
                }

                if (radioItems.isNotEmpty()) {
                    val itemCount = player.mediaItemCount

                    if (itemCount > currentIndex + 1) {
                        player.removeMediaItems(currentIndex + 1, itemCount)
                    }

                    player.addMediaItems(currentIndex + 1, radioItems)
                    if (player.shuffleModeEnabled) {
                        val shufflePlaylistFirst = dataStore.get(ShufflePlaylistFirstKey, false)
                        applyShuffleOrder(player.currentMediaItemIndex, player.mediaItemCount, shufflePlaylistFirst)
                    }
                }

                currentQueue = radioQueue
            } catch (e: Exception) {
                
                try {
                    val nextResult = withContext(Dispatchers.IO) {
                        YouTube.next(WatchEndpoint(videoId = currentMediaId)).getOrNull()
                    }
                    nextResult?.relatedEndpoint?.let { relatedEndpoint ->
                        val relatedPage = withContext(Dispatchers.IO) {
                            YouTube.related(relatedEndpoint).getOrNull()
                        }
                        relatedPage?.songs?.let { songs ->
                            val radioItems = songs
                                .filter { it.id != currentMediaId }
                                .map { it.toMediaItem() }
                                .filterExplicit(dataStore.get(HideExplicitKey, false))
                                .filterVideoSongs(dataStore.get(HideVideoSongsKey, false) || dataStore.get(hyro.music.bish4l.constants.DataSaverEnabledKey, false))

                            if (radioItems.isNotEmpty()) {
                                val itemCount = player.mediaItemCount
                                if (itemCount > currentIndex + 1) {
                                    player.removeMediaItems(currentIndex + 1, itemCount)
                                }
                                player.addMediaItems(currentIndex + 1, radioItems)
                                if (player.shuffleModeEnabled) {
                                    val shufflePlaylistFirst = dataStore.get(ShufflePlaylistFirstKey, false)
                                    applyShuffleOrder(player.currentMediaItemIndex, player.mediaItemCount, shufflePlaylistFirst)
                                }
                            }
                        }
                    }
                } catch (_: Exception) {
                    
                }
            }
        }
    }

    fun getAutomixAlbum(albumId: String) {
        scope.launch(SilentHandler) {
            YouTube
                .album(albumId)
                .onSuccess {
                    getAutomix(it.album.playlistId)
                }
        }
    }

    fun getAutomix(playlistId: String) {
        if (dataStore.get(SimilarContent, true) &&
            !(dataStore.get(DisableLoadMoreWhenRepeatAllKey, false) && player.repeatMode == REPEAT_MODE_ALL)) {
            scope.launch(SilentHandler) {
                try {
                    
                    YouTube.next(WatchEndpoint(playlistId = playlistId))
                        .onSuccess { firstResult ->
                            YouTube.next(WatchEndpoint(playlistId = firstResult.endpoint.playlistId))
                                .onSuccess { secondResult ->
                                    // The queue shows these by id, and one id twice would close the app.
                                    automixItems.value = secondResult.items.distinctBy { it.id }.map { song ->
                                        song.toMediaItem()
                                    }
                                }
                                .onFailure {
                                    
                                    if (firstResult.items.isNotEmpty()) {
                                        automixItems.value = firstResult.items.distinctBy { it.id }.map { song ->
                                            song.toMediaItem()
                                        }
                                    }
                                }
                        }
                        .onFailure {
                            
                            val currentSong = player.currentMetadata
                            if (currentSong != null) {
                                
                                YouTube.next(WatchEndpoint(
                                    videoId = currentSong.id
                                )).onSuccess { radioResult ->
                                    val filteredItems = radioResult.items.distinctBy { it.id }
                                        .filter { it.id != currentSong.id }
                                        .map { it.toMediaItem() }
                                    if (filteredItems.isNotEmpty()) {
                                        automixItems.value = filteredItems
                                    }
                                }.onFailure {
                                    
                                    YouTube.next(WatchEndpoint(videoId = currentSong.id)).getOrNull()?.relatedEndpoint?.let { relatedEndpoint ->
                                        YouTube.related(relatedEndpoint).onSuccess { relatedPage ->
                                            val relatedItems = relatedPage.songs.distinctBy { it.id }
                                                .filter { it.id != currentSong.id }
                                                .map { it.toMediaItem() }
                                            if (relatedItems.isNotEmpty()) {
                                                automixItems.value = relatedItems

                                            }
                                        }
                                    }
                                }
                            }
                        }
                } catch (_: Exception) {
                    
                }
            }
        }
    }

    fun addToQueueAutomix(
        item: MediaItem,
        position: Int,
    ) {
        automixItems.value =
            automixItems.value.toMutableList().apply {
                if (position in indices) removeAt(position)
            }
        room?.let { return it.addSongs(listOf(item), playNext = false) }
        addToQueue(listOf(item))
    }

    fun playNextAutomix(
        item: MediaItem,
        position: Int,
    ) {
        automixItems.value =
            automixItems.value.toMutableList().apply {
                if (position in indices) removeAt(position)
            }
        room?.let { return it.addSongs(listOf(item), playNext = true) }
        playNext(listOf(item))
    }

    fun clearAutomix() {
        automixItems.value = emptyList()
    }

    fun playNext(items: List<MediaItem>) {
        val isCasting = castConnectionHandler?.isCasting?.value == true
        Timber.d("CastFlow.playNext: items=${items.size}, isCasting=$isCasting, playerItemCount=${player.mediaItemCount}")
        
        if ((player.mediaItemCount == 0 || player.playbackState == STATE_IDLE) && !isCasting) {
            Timber.d("CastFlow.playNext: empty queue, setting items directly")
            player.setMediaItems(items)
            player.prepare()
            player.play()
            return
        }

        
        if (dataStore.get(PreventDuplicateTracksInQueueKey, false)) {
            val itemIds = items.map { it.mediaId }.toSet()
            val indicesToRemove = mutableListOf<Int>()
            val currentIndex = player.currentMediaItemIndex

            for (i in 0 until player.mediaItemCount) {
                if (i != currentIndex && player.getMediaItemAt(i).mediaId in itemIds) {
                    indicesToRemove.add(i)
                }
            }

            
            indicesToRemove.sortedDescending().forEach { index ->
                player.removeMediaItem(index)
            }
        }

        val insertIndex = player.currentMediaItemIndex + 1
        val shuffleEnabled = player.shuffleModeEnabled

        player.addMediaItems(insertIndex, items)
        player.prepare()

        // Sync new items to Cast queue after current item
        if (isCasting) {
            Timber.d("CastFlow.playNext: dispatching insertItemsAfterCurrent to Cast")
            scope.launch {
                castConnectionHandler?.insertItemsAfterCurrent(items)
            }
        }

        if (shuffleEnabled) {
            
            val timeline = player.currentTimeline
            if (!timeline.isEmpty) {
                val size = timeline.windowCount
                val currentIndex = player.currentMediaItemIndex

                
                val newIndices = (insertIndex until (insertIndex + items.size)).toSet()

                
                val orderAfter = mutableListOf<Int>()
                var idx = currentIndex
                while (true) {
                    idx = timeline.getNextWindowIndex(idx, Player.REPEAT_MODE_OFF, true)
                    if (idx == C.INDEX_UNSET) break
                    if (idx != currentIndex) orderAfter.add(idx)
                }

                val prevList = mutableListOf<Int>()
                var pIdx = currentIndex
                while (true) {
                    pIdx = timeline.getPreviousWindowIndex(pIdx, Player.REPEAT_MODE_OFF, true)
                    if (pIdx == C.INDEX_UNSET) break
                    if (pIdx != currentIndex) prevList.add(pIdx)
                }
                prevList.reverse() 

                val existingOrder = (prevList + orderAfter).filter { it != currentIndex && it !in newIndices }

                
                val nextBlock = (insertIndex until (insertIndex + items.size)).toList()
                val finalOrder = IntArray(size)
                var pos = 0
                finalOrder[pos++] = currentIndex
                nextBlock.forEach { if (it in 0 until size) finalOrder[pos++] = it }
                existingOrder.forEach { if (pos < size) finalOrder[pos++] = it }

                
                if (pos < size) {
                    for (i in 0 until size) {
                        if (!finalOrder.contains(i)) {
                            finalOrder[pos++] = i
                            if (pos == size) break
                        }
                    }
                }

                player.setShuffleOrder(DefaultShuffleOrder(finalOrder, System.currentTimeMillis()))
            }
        }
    }

    fun addToQueue(items: List<MediaItem>) {
        val isCasting = castConnectionHandler?.isCasting?.value == true
        Timber.d("CastFlow.addToQueue: items=${items.size}, isCasting=$isCasting, playerItemCount=${player.mediaItemCount}")
        
        if (dataStore.get(PreventDuplicateTracksInQueueKey, false)) {
            val itemIds = items.map { it.mediaId }.toSet()
            val indicesToRemove = mutableListOf<Int>()
            val currentIndex = player.currentMediaItemIndex

            for (i in 0 until player.mediaItemCount) {
                if (i != currentIndex && player.getMediaItemAt(i).mediaId in itemIds) {
                    indicesToRemove.add(i)
                }
            }

            
            indicesToRemove.sortedDescending().forEach { index ->
                player.removeMediaItem(index)
            }
        }

        // Suppress onTimelineChanged Cast sync — we handle it directly below
        player.addMediaItems(items)

        // Sync new items to end of Cast queue
        if (isCasting) {
            Timber.d("CastFlow.addToQueue: dispatching appendItemsToCastQueue to Cast")
            scope.launch {
                castConnectionHandler?.appendItemsToCastQueue(items)
            }
        }

        if (player.shuffleModeEnabled) {
            val shufflePlaylistFirst = dataStore.get(ShufflePlaylistFirstKey, false)
            applyShuffleOrder(player.currentMediaItemIndex, player.mediaItemCount, shufflePlaylistFirst)
        }
        player.prepare()
    }

    fun toggleLibrary() {
        scope.launch {
            val songToToggle = currentSong.first()
            songToToggle?.let {
                val isInLibrary = it.song.inLibrary != null
                val token = if (isInLibrary) it.song.libraryRemoveToken else it.song.libraryAddToken

                
                token?.let { feedbackToken ->
                    YouTube.feedback(listOf(feedbackToken))
                }

                
                database.query {
                    update(it.song.toggleLibrary())
                }
                currentMediaMetadata.value = player.currentMetadata
            }
        }
    }

    fun toggleLike() {
        scope.launch {
            val songToToggle = currentSong.first()
            songToToggle?.let {
                val song = it.song.toggleLike()
                database.query {
                    update(song)
                    syncUtils.likeSong(song)

                    
                    if (dataStore.get(AutoDownloadOnLikeKey, false) && song.liked) {
                        
                        val downloadRequest =
                            androidx.media3.exoplayer.offline.DownloadRequest
                                .Builder(song.id, song.id.toUri())
                                .setCustomCacheKey(song.id)
                                .setData(song.title.toByteArray())
                                .build()
                        androidx.media3.exoplayer.offline.DownloadService.sendAddDownload(
                            this@MusicService,
                            ExoDownloadService::class.java,
                            downloadRequest,
                            false
                        )
                    }
                }
                currentMediaMetadata.value = player.currentMetadata
            }
        }
    }

    fun toggleStartRadio() {
        startRadioSeamlessly()
    }

    private fun setupLoudnessEnhancer() {
        val audioSessionId = player.audioSessionId

        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId <= 0) {
            Timber.tag(TAG).w("setupLoudnessEnhancer: invalid audioSessionId ($audioSessionId), cannot create effect yet")
            return
        }

        
        if (loudnessEnhancer == null) {
            try {
                loudnessEnhancer = LoudnessEnhancer(audioSessionId)
                Timber.tag(TAG).d("LoudnessEnhancer created for sessionId=$audioSessionId")
            } catch (e: Exception) {
                reportException(e)
                loudnessEnhancer = null
                return
            }
        }

        scope.launch {
            try {
                val currentMediaId = withContext(Dispatchers.Main) {
                    player.currentMediaItem?.mediaId
                }

                val normalizeAudio = withContext(Dispatchers.IO) {
                    dataStore.data.map { (try { it[AudioNormalizationKey] } catch(e: Exception) { null }) ?: true }.first()
                }

                if (normalizeAudio && currentMediaId != null) {
                    val format = withContext(Dispatchers.IO) {
                        database.format(currentMediaId).first()
                    }

                    Timber.tag(TAG).d("Audio normalization enabled: $normalizeAudio")
                    Timber.tag(TAG).d("Format loudnessDb: ${format?.loudnessDb}, perceptualLoudnessDb: ${format?.perceptualLoudnessDb}")

                    
                    val loudness = format?.loudnessDb ?: format?.perceptualLoudnessDb

                    withContext(Dispatchers.Main) {
                        if (loudness != null) {
                            val loudnessDb = loudness.toFloat()
                            val targetGain = (-loudnessDb * 100).toInt()
                            val clampedGain = targetGain.coerceIn(MIN_GAIN_MB, MAX_GAIN_MB)

                            Timber.tag(TAG).d("Calculated raw normalization gain: $targetGain mB (from loudness: $loudnessDb)")

                            try {
                                loudnessEnhancer?.setTargetGain(clampedGain)
                                loudnessEnhancer?.enabled = true
                                Timber.tag(TAG).i("LoudnessEnhancer gain applied: $clampedGain mB")
                            } catch (e: Exception) {
                                Timber.tag(TAG).e(e, "Failed to apply loudness enhancement")
                                reportException(e)
                                releaseLoudnessEnhancer()
                            }
                        } else {
                            loudnessEnhancer?.enabled = false
                            Timber.tag(TAG).w("Normalization enabled but no loudness data available - no normalization applied")
                        }
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        loudnessEnhancer?.enabled = false
                        Timber.tag(TAG).d("setupLoudnessEnhancer: normalization disabled or mediaId unavailable")
                    }
                }
            } catch (e: Exception) {
                reportException(e)
                releaseLoudnessEnhancer()
            }
        }
    }

    private fun releaseLoudnessEnhancer() {
        try {
            loudnessEnhancer?.release()
            Timber.tag(TAG).d("LoudnessEnhancer released")
        } catch (e: Exception) {
            reportException(e)
            Timber.tag(TAG).e(e, "Error releasing LoudnessEnhancer: ${e.message}")
        } finally {
            loudnessEnhancer = null
        }
    }

    private fun openAudioEffectSession() {
        if (isAudioEffectSessionOpened) return
        isAudioEffectSessionOpened = true
        setupLoudnessEnhancer()
        sendBroadcast(
            Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION).apply {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, player.audioSessionId)
                putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
                putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
            },
        )
    }

    private fun closeAudioEffectSession() {
        if (!isAudioEffectSessionOpened) return
        isAudioEffectSessionOpened = false
        releaseLoudnessEnhancer()
        sendBroadcast(
            Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION).apply {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, player.audioSessionId)
                putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
            },
        )
    }

    private var previousMediaItemIndex = C.INDEX_UNSET

    override fun onMediaItemTransition(
        mediaItem: MediaItem?,
        reason: Int,
    ) {
        hyro.music.bish4l.utils.ErrorReporter.setSong(mediaItem?.mediaId)
        hyro.music.bish4l.utils.ErrorReporter.breadcrumb("play: ${mediaItem?.mediaId ?: "none"} (reason=$reason)")
        // Stale plan belongs to the previous track; planner re-arms when the new one is READY.
        if (!isCrossfading.value) automixDebugInfo.value = null

        val isOfflineNow = !isCurrentlyConnected()
        val currentMediaId = mediaItem?.mediaId
        if (room == null && isOfflineNow && currentMediaId != null && !isSongCachedOrDownloaded(currentMediaId)) {
            val timeline = player.currentTimeline
            var nextCachedIndex: Int? = null
            for (i in (player.currentMediaItemIndex + 1) until timeline.windowCount) {
                val window = timeline.getWindow(i, Timeline.Window())
                val id = window.mediaItem.mediaId
                if (isSongCachedOrDownloaded(id)) {
                    nextCachedIndex = i
                    break
                }
            }
            if (nextCachedIndex != null) {
                Toast.makeText(this@MusicService, getString(R.string.playback_offline_playing_downloaded), Toast.LENGTH_SHORT).show()
                player.seekTo(nextCachedIndex, 0)
                return
            } else {
                waitingForNetworkConnection.value = true
                registerNetworkResumeCallback()
                player.pause()
                return
            }
        }

        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
            if (cachedRepeatMode == REPEAT_MODE_ONE &&
                previousMediaItemIndex != C.INDEX_UNSET &&
                previousMediaItemIndex != player.currentMediaItemIndex) {

                player.seekTo(previousMediaItemIndex, 0)
            }
        }
        previousMediaItemIndex = player.currentMediaItemIndex

        lastPlaybackSpeed = -1.0f 

        preloadUpcomingItems()
        setupLoudnessEnhancer()

        discordUpdateJob?.cancel()

        scrobbleManager?.onSongStop()
        checkAndSubmitListenBrainzFinished()

        if (player.playWhenReady && player.playbackState == Player.STATE_READY) {
            scrobbleManager?.onSongStart(player.currentMetadata, duration = player.duration)
            player.currentMediaItem?.mediaId?.let { mediaId ->
                if (listenBrainzCurrentMediaId != mediaId) {
                    listenBrainzCurrentMediaId = mediaId
                    listenBrainzCurrentStartTs = System.currentTimeMillis()
                }
                checkAndSubmitListenBrainzPlayingNow(mediaId)
            }
        }

        
        
        if (castConnectionHandler?.isCasting?.value == true &&
            castConnectionHandler?.isSyncingFromCast != true &&
            mediaItem != null) {
            val metadata = mediaItem.metadata
            if (metadata != null) {
                Timber.d("CastFlow.onMediaItemTransition: mediaId=${metadata.id}, reason=$reason")
                val navigated = castConnectionHandler?.navigateToMediaIfInQueue(metadata.id) ?: false
                Timber.d("CastFlow.onMediaItemTransition: navigated=$navigated")
                if (!navigated) {
                    Timber.d("CastFlow.onMediaItemTransition: item not in Cast queue, calling loadMedia")
                    castConnectionHandler?.loadMedia(metadata)
                }
            }
        }

        
        // A room's queue belongs to the room: nothing from the queue before it is added.
        if (room == null &&
            dataStore.get(AutoLoadMoreKey, true) &&
            reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT &&
            player.mediaItemCount - player.currentMediaItemIndex <= 5 &&
            currentQueue.hasNextPage() &&
            !(dataStore.get(DisableLoadMoreWhenRepeatAllKey, false) && player.repeatMode == REPEAT_MODE_ALL)
        ) {
            scope.launch(SilentHandler) {
                val mediaItems = withContext(Dispatchers.IO) {
                    currentQueue.nextPage()
                        .filterExplicit(dataStore.get(HideExplicitKey, false))
                        .filterVideoSongs(dataStore.get(HideVideoSongsKey, false) || dataStore.get(hyro.music.bish4l.constants.DataSaverEnabledKey, false))
                }
                // Asked again: a room may have started while the songs were loading.
                if (room == null && player.playbackState != STATE_IDLE && mediaItems.isNotEmpty()) {
                    player.addMediaItems(mediaItems)
                    if (player.shuffleModeEnabled) {
                        val shufflePlaylistFirst = dataStore.get(ShufflePlaylistFirstKey, false)
                        applyShuffleOrder(player.currentMediaItemIndex, player.mediaItemCount, shufflePlaylistFirst)
                    }
                }
            }
        }

        
        if (dataStore.get(PersistentQueueKey, true)) {
            saveQueueToDisk()
        }
    }

    override fun onPlaybackStateChanged(
        @Player.State playbackState: Int,
    ) {
        
        if (playbackState == Player.STATE_READY || playbackState == Player.STATE_ENDED) {
            isPreparing.value = false
        }

        if (playbackState == Player.STATE_ENDED) {
            if (room == null && cachedRepeatMode == REPEAT_MODE_ALL && player.mediaItemCount > 0) {
                player.seekTo(0, 0)
                player.prepare()
                player.play()
            }
        }

        
        if (dataStore.get(PersistentQueueKey, true) && !isSilenceSkipping) {
            saveQueueToDisk()
        }

        if (playbackState == Player.STATE_BUFFERING) {
            if (player.playWhenReady) {
                recordRebufferEvent()
            }
        }

        if (playbackState == Player.STATE_READY) {
            consecutivePlaybackErr = 0
            retryCount = 0
            waitingForNetworkConnection.value = false
            isAutoRecovering.value = false
            retryJob?.cancel()

            
            player.currentMediaItem?.mediaId?.let { mediaId ->
                resetRetryCount(mediaId)
                Timber.tag(TAG).d("Playback successful for $mediaId, reset retry count")
            }
            scheduleCrossfade()
        }

        if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) {
            scrobbleManager?.onSongStop()
            checkAndSubmitListenBrainzFinished()
        }
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        
        if (playWhenReady && castConnectionHandler?.isCasting?.value == true) {
            player.pause()
            return
        }

        if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) {
            if (playWhenReady) {
                isPausedByVolumeMute = false
            }

            if (!playWhenReady && !isPausedByVolumeMute) {
                wasPlayingBeforeVolumeMute = false
            }
        }

        if (playWhenReady) {
            setupLoudnessEnhancer()
        }
    }

    override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
        if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) queueChanged = true
    }

    /**
     * When the next song is being loaded, half a minute before this one ends, the player reports a changed timeline,
     * with the same songs in it. Starting over then would leave too little time for a mix that is about to begin.
     */
    private fun isMixStillGood(events: Player.Events): Boolean = !queueChanged &&
        !events.containsAny(
            Player.EVENT_PLAYBACK_STATE_CHANGED, Player.EVENT_PLAY_WHEN_READY_CHANGED,
            Player.EVENT_MEDIA_ITEM_TRANSITION, EVENT_POSITION_DISCONTINUITY,
        ) && crossfadeTriggerJob?.isActive == true && mixPair != null && mixPair == currentSongPair()

    override fun onEvents(
        player: Player,
        events: Player.Events,
    ) {
        if (events.containsAny(
                Player.EVENT_PLAYBACK_STATE_CHANGED,
                Player.EVENT_PLAY_WHEN_READY_CHANGED,
                Player.EVENT_MEDIA_ITEM_TRANSITION,
                EVENT_TIMELINE_CHANGED,
                EVENT_POSITION_DISCONTINUITY
            )
        ) {
            if (!isMixStillGood(events)) scheduleCrossfade()
            queueChanged = false
            val isBufferingOrReady =
                player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_READY
            if (isBufferingOrReady && player.playWhenReady) {
                val focusGranted = requestAudioFocus()
                if (focusGranted) {
                    openAudioEffectSession()
                }
            } else {
                closeAudioEffectSession()
            }
        }
        if (events.containsAny(EVENT_TIMELINE_CHANGED, EVENT_POSITION_DISCONTINUITY)) {
            currentMediaMetadata.value = player.currentMetadata
        }
        // A tapped song starts before the rest of its queue is there, so look again once it plays
        // and whenever the queue changes. Not before: the current song goes first.
        if (events.containsAny(
                Player.EVENT_PLAYBACK_STATE_CHANGED,
                Player.EVENT_PLAY_WHEN_READY_CHANGED,
                Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                EVENT_TIMELINE_CHANGED,
            ) && player.playbackState == Player.STATE_READY && player.playWhenReady
        ) {
            preloadUpcomingItems(onlyIfChanged = true)
        }

        
        if (events.containsAny(Player.EVENT_IS_PLAYING_CHANGED)) {
            updateWidgetUI(player.isPlaying)
            if (player.isPlaying) {
                startWidgetUpdates()
                acquireWifiLock()
            } else {
                stopWidgetUpdates()
                releaseWifiLock()
            }
            if (!player.isPlaying && !events.containsAny(Player.EVENT_POSITION_DISCONTINUITY, Player.EVENT_MEDIA_ITEM_TRANSITION)) {
                scope.launch {
                    DiscordPresenceManager.stop()
                }
            }
        }

        
        if (events.containsAny(Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_IS_PLAYING_CHANGED) && player.isPlaying) {
            val mediaId = player.currentMetadata?.id
            if (mediaId != null) {
                scope.launch {
                    
                    database.song(mediaId).first()?.let { song ->
                        ensurePresenceManager()
                    }
                }
            }
        }

        
        if (events.containsAny(Player.EVENT_IS_PLAYING_CHANGED)) {
            scrobbleManager?.onPlayerStateChanged(player.isPlaying, player.currentMetadata, duration = player.duration)
            
            if (player.isPlaying) {
                player.currentMediaItem?.mediaId?.let { mediaId ->
                    if (listenBrainzCurrentMediaId != mediaId) {
                        checkAndSubmitListenBrainzFinished()
                        listenBrainzCurrentMediaId = mediaId
                        listenBrainzCurrentStartTs = System.currentTimeMillis()
                        scrobbleManager?.onSongStart(player.currentMetadata, duration = player.duration)
                    }
                    checkAndSubmitListenBrainzPlayingNow(mediaId)
                }
            }
        }

    }

    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
        updateNotification()
        // The next song's player takes this over, maybe before the setting is saved.
        cachedShuffleEnabled = shuffleModeEnabled
        if (shuffleModeEnabled) {
            
            if (player.mediaItemCount == 0) return

            val shufflePlaylistFirst = dataStore.get(ShufflePlaylistFirstKey, false)
            val currentIndex = player.currentMediaItemIndex
            val totalCount = player.mediaItemCount

            applyShuffleOrder(currentIndex, totalCount, shufflePlaylistFirst)
        } else if (mixPair != currentSongPair()) {
            // A new order is a changed queue and gets here by itself; going back to the old one is not.
            scheduleCrossfade()
        }

        
        if (dataStore.get(RememberShuffleAndRepeatKey, true)) {
            scope.launch {
                dataStore.edit { settings ->
                    settings[ShuffleModeKey] = shuffleModeEnabled
                }
            }
        }

        
        if (dataStore.get(PersistentQueueKey, true)) {
            saveQueueToDisk()
        }
    }

    override fun onRepeatModeChanged(repeatMode: Int) {
        updateNotification()
        scope.launch {
            dataStore.edit { settings ->
                settings[RepeatModeKey] = repeatMode
            }
        }

        
        if (dataStore.get(PersistentQueueKey, true)) {
            saveQueueToDisk()
        }
    }

    
    private fun applyShuffleOrder(
        currentIndex: Int,
        totalCount: Int,
        shufflePlaylistFirst: Boolean
    ) {
        if (totalCount == 0) return

        if (playlistMixOn.value) {
            val songs = List(player.mediaItemCount) { player.getMediaItemAt(it).mediaId }
            val split = if (shufflePlaylistFirst && originalQueueSize in 1 until totalCount) originalQueueSize else totalCount
            fun part(places: IntRange, after: Int?) = hyro.music.bish4l.playback.mix.MixOrder.shuffled(
                songs, places.filter { it != currentIndex || after == null }, currentIndex.takeIf { after == null }, savedMixes.keys, mixShapes, after,
            )
            // The playlist's own songs first, then those added to the queue, as below.
            val order = when {
                split == totalCount -> part(0 until totalCount, null)
                currentIndex < split -> part(0 until split, null).let { it + part(split until totalCount, it.last()) }
                else -> listOf(currentIndex) + part(0 until split, currentIndex).let { it + part(split until totalCount, it.last()) }
            }
            player.setShuffleOrder(DefaultShuffleOrder(order.toIntArray(), System.currentTimeMillis()))
            return
        }

        if (shufflePlaylistFirst && originalQueueSize > 0 && originalQueueSize < totalCount) {
            
            val originalIndices = (0 until originalQueueSize).filter { it != currentIndex }.toMutableList()
            val addedIndices = (originalQueueSize until totalCount).filter { it != currentIndex }.toMutableList()

            originalIndices.shuffle()
            addedIndices.shuffle()

            val shuffledIndices = IntArray(totalCount)
            var pos = 0
            shuffledIndices[pos++] = currentIndex

            if (currentIndex < originalQueueSize) {
                originalIndices.forEach { shuffledIndices[pos++] = it }
                addedIndices.forEach { shuffledIndices[pos++] = it }
            } else {
                (0 until originalQueueSize).shuffled().forEach { shuffledIndices[pos++] = it }
                addedIndices.forEach { shuffledIndices[pos++] = it }
            }
            player.setShuffleOrder(DefaultShuffleOrder(shuffledIndices, System.currentTimeMillis()))
        } else {
            val shuffledIndices = IntArray(totalCount) { it }
            shuffledIndices.shuffle()
            
            val currentItemIndexInShuffled = shuffledIndices.indexOf(currentIndex)
            if (currentItemIndexInShuffled != -1) { 
                val temp = shuffledIndices[0]
                shuffledIndices[0] = shuffledIndices[currentItemIndexInShuffled]
                shuffledIndices[currentItemIndexInShuffled] = temp
            }
            player.setShuffleOrder(DefaultShuffleOrder(shuffledIndices, System.currentTimeMillis()))
        }
    }

    override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
        super.onPlaybackParametersChanged(playbackParameters)
        if (playbackParameters.speed != lastPlaybackSpeed) {
            lastPlaybackSpeed = playbackParameters.speed
            discordUpdateJob?.cancel()

            
            discordUpdateJob = scope.launch {
                delay(1000)
                if (player.playWhenReady && player.playbackState == Player.STATE_READY) {
                    currentSong.value?.let { song ->
                        ensurePresenceManager()
                    }
                }
            }
        }
    }

    
    private fun getHttpResponseCode(error: PlaybackException): Int? {
        var cause: Throwable? = error.cause
        while (cause != null) {
            if (cause is HttpDataSource.InvalidResponseCodeException) {
                return cause.responseCode
            }
            cause = cause.cause
        }
        return null
    }

    
    private fun isExpiredUrlError(error: PlaybackException): Boolean {
        val responseCode = getHttpResponseCode(error)
        return responseCode == 403
    }

    
    private fun isRangeNotSatisfiableError(error: PlaybackException): Boolean {
        val responseCode = getHttpResponseCode(error)
        return responseCode == 416
    }

    
    private fun isPageReloadError(error: PlaybackException): Boolean {
        val errorMessage = error.message?.lowercase() ?: ""
        val causeMessage = error.cause?.message?.lowercase() ?: ""
        val innerCauseMessage = error.cause?.cause?.message?.lowercase() ?: ""

        val reloadKeywords = listOf(
            "page needs to be reloaded",
            "pagina deve essere ricaricata",
            "la pagina deve essere ricaricata",
            "page must be reloaded",
            "reload",
            "ricaricata"
        )

        return reloadKeywords.any { keyword ->
            errorMessage.contains(keyword) ||
            causeMessage.contains(keyword) ||
            innerCauseMessage.contains(keyword)
        }
    }

    private fun isNetworkRelatedError(error: PlaybackException): Boolean {
        
        if (isExpiredUrlError(error) || isRangeNotSatisfiableError(error) || isPageReloadError(error)) {
            return false
        }
        return error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE ||
                error.cause is java.net.ConnectException ||
                error.cause is java.net.UnknownHostException ||
                (error.cause as? PlaybackException)?.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
    }

    
    private fun isAudioRendererError(error: PlaybackException): Boolean {
        return error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
                (error.cause as? PlaybackException)?.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED ||
                (error.cause as? PlaybackException)?.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_FAILED_RUNTIME_CHECK
    }

    private fun isCacheOrStreamCorruptionError(error: PlaybackException): Boolean {
        return error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED
    }

    override fun onPlayerError(error: PlaybackException) {
        super.onPlayerError(error)

        if (!playerInitialized.value) {
            Timber.tag(TAG).e(error, "Player error occurred but player not initialized")
            return
        }

        val mediaId = player.currentMediaItem?.mediaId
        val category = PlaybackErrorClassifier.classify(error, this)
        val httpStatus = PlaybackErrorClassifier.getHttpResponseCode(error) ?: -1
        val isConnected = isCurrentlyConnected()
        val networkType = if (!isConnected) {
            "offline"
        } else if (isWifiConnection()) {
            "wifi"
        } else {
            "cellular"
        }

        Timber.tag(TAG).w(error, "Player error: $mediaId, category=$category, code=${error.errorCode}, httpStatus=$httpStatus, net=$networkType")

        val isFallbackError = error.message?.contains("fallback", ignoreCase = true) == true
        hyro.music.bish4l.utils.ErrorReporter.setSong(mediaId)
        if (!isFallbackError && category != PlaybackErrorCategory.STALE_URL && category != PlaybackErrorCategory.NETWORK) {
            hyro.music.bish4l.utils.ErrorReporter.record(
                error,
                hyro.music.bish4l.utils.ErrorReporter.Category.PLAYBACK,
                detail = "category=${category.name} code=${error.errorCodeName} http=$httpStatus",
            )
        } else {
            // Expected and auto-recovered (stale URL, network): breadcrumb only.
            hyro.music.bish4l.utils.ErrorReporter.breadcrumb(
                "playback ${category.name.lowercase()} code=${error.errorCodeName} http=$httpStatus"
            )
        }

        when (category) {
            PlaybackErrorCategory.UNPLAYABLE -> {
                Timber.tag(TAG).e("UNPLAYABLE error on $mediaId: ${error.message}")
                logPlaybackErrorAnalytics(category, error.errorCode, httpStatus, networkType, recovered = false)
                isAutoRecovering.value = false
                if (dataStore.get(AutoSkipNextOnErrorKey, false)) {
                    skipOnError()
                } else {
                    stopOnError()
                }
                return
            }

            PlaybackErrorCategory.STALE_URL -> {
                handleStaleUrlRecovery(mediaId, category, error.errorCode, httpStatus, networkType)
                return
            }

            PlaybackErrorCategory.NETWORK -> {
                if (!isConnected) {
                    Timber.tag(TAG).d("NETWORK error while offline on $mediaId; entering waiting state")
                    logPlaybackErrorAnalytics(category, error.errorCode, httpStatus, "offline", recovered = false)
                    isAutoRecovering.value = false
                    waitOnNetworkError()
                    registerNetworkResumeCallback()
                    return
                } else {
                    handleSlowConnectionRecovery(mediaId, category, error.errorCode, httpStatus, networkType)
                    return
                }
            }

            PlaybackErrorCategory.OTHER -> {
                if (isAudioRendererError(error)) {
                    Timber.tag(TAG).d("AudioTrack error detected (${error.errorCode}), performing safe recovery")
                    handleAudioRendererError(mediaId)
                    return
                }
                if (isCacheOrStreamCorruptionError(error)) {
                    handleStaleUrlRecovery(mediaId, PlaybackErrorCategory.STALE_URL, error.errorCode, httpStatus, networkType)
                    return
                }
                logPlaybackErrorAnalytics(category, error.errorCode, httpStatus, networkType, recovered = false)
                if (dataStore.get(AutoSkipNextOnErrorKey, false)) {
                    skipOnError()
                } else {
                    stopOnError()
                }
            }
        }
    }

    

    fun recordRebufferEvent() {
        val now = System.currentTimeMillis()
        rebufferTimestamps.add(now)
        rebufferTimestamps.removeAll { now - it > 60_000L }
    }

    fun getRebuffersInLastMinute(): Int {
        val now = System.currentTimeMillis()
        rebufferTimestamps.removeAll { now - it > 60_000L }
        return rebufferTimestamps.size
    }

    /** Wi-Fi that doesn't run on someone's mobile data, as a phone's hotspot does. */
    private fun isFreeWifi() = isWifiConnection() && !connectivityManager.isActiveNetworkMetered

    fun isWifiConnection(): Boolean {
        return try {
            val net = connectivityManager.activeNetwork ?: return false
            val caps = connectivityManager.getNetworkCapabilities(net) ?: return false
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET)
        } catch (e: Exception) {
            false
        }
    }

    /** Asks the phone each time: a remembered answer once stayed wrong and refused every song. */
    fun isCurrentlyConnected(): Boolean {
        return PlaybackErrorClassifier.isNetworkConnected(this)
    }

    fun isSongCachedOrDownloaded(mediaId: String): Boolean {
        if (mediaId.isLocalMediaId()) return true
        return downloadCache.getCachedSpans(mediaId).isNotEmpty() || hasWholeSong(playerCache, mediaId)
    }

    /**
     * Off the main thread, where using the network crashes the app. Waits only briefly: a song must
     * never depend on this finishing.
     */
    private suspend fun dropOldConnections() {
        val dropping = scope.launch(Dispatchers.IO) { runCatching { YouTube.dropIdleConnections() } }
        withTimeoutOrNull(1_000L) { dropping.join() }
    }

    private fun checkNetworkTypeChange() {
        try {
            val net = connectivityManager.activeNetwork ?: return
            val caps = connectivityManager.getNetworkCapabilities(net) ?: return
            val transport = when {
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> android.net.NetworkCapabilities.TRANSPORT_WIFI
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> android.net.NetworkCapabilities.TRANSPORT_CELLULAR
                else -> -1
            }
            if (lastActiveNetworkTransport != null && lastActiveNetworkTransport != transport && transport != -1) {
                Timber.tag(TAG).d("Network transport changed ($lastActiveNetworkTransport -> $transport)")
                networkChangedSinceStreamStarted = true
            }
            lastActiveNetworkTransport = transport
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error checking network transport change")
        }
    }

    private fun registerNetworkResumeCallback() {
        if (networkResumeCallback != null) return
        try {
            val request = NetworkRequest.Builder()
                .addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) {
                    Timber.tag(TAG).d("Network became available via networkResumeCallback")
                    scope.launch {
                        if (waitingForNetworkConnection.value) {
                            dropOldConnections()
                            // The network observer may have resumed the song in the meantime.
                            if (waitingForNetworkConnection.value) resumeAfterNetworkRestored()
                        }
                    }
                }
            }
            connectivityManager.registerNetworkCallback(request, callback)
            networkResumeCallback = callback
            Timber.tag(TAG).d("Registered networkResumeCallback")
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to register networkResumeCallback")
        }
    }

    private fun unregisterNetworkResumeCallback() {
        networkResumeCallback?.let {
            try {
                connectivityManager.unregisterNetworkCallback(it)
                Timber.tag(TAG).d("Unregistered networkResumeCallback")
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "Failed to unregister networkResumeCallback")
            }
            networkResumeCallback = null
        }
    }

    private fun resumeAfterNetworkRestored() {
        waitingForNetworkConnection.value = false
        val mediaId = player.currentMediaItem?.mediaId
        Timber.tag(TAG).d("Resuming playback after network restored for $mediaId")
        if (mediaId != null) {
            songUrlCache.remove("${mediaId}_${audioQuality.name}")
            performAggressiveCacheClear(mediaId)
            resetRetryCount(mediaId)
        }
        val currentPosition = player.currentPosition
        val currentIndex = player.currentMediaItemIndex
        if (currentIndex != C.INDEX_UNSET) {
            player.seekTo(currentIndex, currentPosition)
            player.prepare()
            if (room == null) {
                player.playWhenReady = true
                player.play()
            }
            logPlaybackErrorAnalytics(PlaybackErrorCategory.NETWORK, 0, -1, "online", recovered = true)
        }
    }

    private fun isCachedUrlValid(url: String, storedExpiryTimeMs: Long): Boolean {
        val tenMinutesMs = 10 * 60 * 1000L
        val now = System.currentTimeMillis()
        if (storedExpiryTimeMs - now <= tenMinutesMs) {
            return false
        }
        val expireParam = runCatching {
            android.net.Uri.parse(url).getQueryParameter("expire")?.toLongOrNull()
        }.getOrNull()
        if (expireParam != null) {
            val expireMs = expireParam * 1000L
            if (expireMs - now <= tenMinutesMs) {
                return false
            }
        }
        return true
    }

    private fun getNetworkTypeString(): String {
        return try {
            val net = connectivityManager.activeNetwork ?: return "offline"
            val caps = connectivityManager.getNetworkCapabilities(net) ?: return "unknown"
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
                else -> "other"
            }
        } catch (e: Exception) {
            "unknown"
        }
    }

    private fun logPlaybackStartTiming(
        resolveMs: Long,
        decipherMs: Long,
        firstByteMs: Long,
        totalMs: Long,
        networkType: String,
        cacheHit: Boolean
    ) {
        try {
            val bundle = android.os.Bundle().apply {
                putLong("resolve_ms", resolveMs)
                putLong("decipher_ms", decipherMs)
                putLong("first_byte_ms", firstByteMs)
                putLong("total_ms", totalMs)
                putString("network_type", networkType)
                putBoolean("cache_hit", cacheHit)
            }
            FirebaseAnalytics.getInstance(this).logEvent("playback_start_timing", bundle)
            Timber.tag(TAG).i("playback_start_timing: resolve=${resolveMs}ms, decipher=${decipherMs}ms, first_byte=${firstByteMs}ms, total=${totalMs}ms, net=$networkType, cache_hit=$cacheHit")
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Could not log playback_start_timing event to Firebase")
        }
    }

    private fun logPlaybackErrorAnalytics(
        category: PlaybackErrorCategory,
        errorCode: Int,
        httpStatus: Int,
        networkType: String,
        recovered: Boolean
    ) {
        try {
            val bundle = android.os.Bundle().apply {
                putString("category", category.name.lowercase())
                putInt("error_code", errorCode)
                putInt("http_status", httpStatus)
                putString("network_type", networkType)
                putBoolean("recovered", recovered)
            }
            FirebaseAnalytics.getInstance(this).logEvent("playback_error", bundle)
            Timber.tag(TAG).d("Firebase playback_error logged: cat=${category.name}, code=$errorCode, http=$httpStatus, net=$networkType, rec=$recovered")
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Could not log playback_error event to Firebase")
        }
    }

    private fun handleStaleUrlRecovery(
        mediaId: String?,
        category: PlaybackErrorCategory,
        errorCode: Int,
        httpStatus: Int,
        networkType: String
    ) {
        if (mediaId == null) {
            handleFinalFailure()
            return
        }

        val attempts = currentMediaIdRetryCount[mediaId] ?: 0
        if (attempts >= 3) {
            Timber.tag(TAG).w("STALE_URL: exhausted 3 recovery attempts for $mediaId")
            logPlaybackErrorAnalytics(category, errorCode, httpStatus, networkType, recovered = false)
            isAutoRecovering.value = false
            skipToNextTrackWithToastOrError(mediaId)
            return
        }

        incrementRetryCount(mediaId)
        isAutoRecovering.value = true

        val backoffMs = when (attempts) {
            0 -> 1000L
            1 -> 2000L
            else -> 4000L
        }

        Timber.tag(TAG).d("STALE_URL: auto-recovering attempt ${attempts + 1}/3 for $mediaId in ${backoffMs}ms")

        retryJob?.cancel()
        retryJob = scope.launch {
            delay(backoffMs)
            songUrlCache.remove("${mediaId}_${audioQuality.name}")
            performAggressiveCacheClear(mediaId)

            val savedPos = player.currentPosition
            val currentIndex = player.currentMediaItemIndex
            if (currentIndex != C.INDEX_UNSET) {
                player.seekTo(currentIndex, savedPos)
                player.prepare()
                if (room == null) {
                    player.playWhenReady = true
                    player.play()
                }
            }
        }
    }

    private fun handleSlowConnectionRecovery(
        mediaId: String?,
        category: PlaybackErrorCategory,
        errorCode: Int,
        httpStatus: Int,
        networkType: String
    ) {
        if (mediaId == null) {
            handleFinalFailure()
            return
        }

        val attempts = currentMediaIdRetryCount[mediaId] ?: 0
        if (attempts >= 3) {
            Timber.tag(TAG).w("NETWORK: exhausted 3 slow connection retries for $mediaId")
            logPlaybackErrorAnalytics(category, errorCode, httpStatus, networkType, recovered = false)
            isAutoRecovering.value = false
            skipToNextTrackWithToastOrError(mediaId)
            return
        }

        incrementRetryCount(mediaId)
        isAutoRecovering.value = true

        val backoffMs = when (attempts) {
            0 -> 1000L
            1 -> 2000L
            else -> 4000L
        }

        Timber.tag(TAG).d("NETWORK: retrying slow connection attempt ${attempts + 1}/3 for $mediaId in ${backoffMs}ms")

        retryJob?.cancel()
        retryJob = scope.launch {
            delay(backoffMs)
            if (networkChangedSinceStreamStarted) {
                songUrlCache.remove("${mediaId}_${audioQuality.name}")
                performAggressiveCacheClear(mediaId)
                networkChangedSinceStreamStarted = false
            }

            val savedPos = player.currentPosition
            val currentIndex = player.currentMediaItemIndex
            if (currentIndex != C.INDEX_UNSET) {
                player.seekTo(currentIndex, savedPos)
                player.prepare()
                if (room == null) {
                    player.playWhenReady = true
                    player.play()
                }
            }
        }
    }

    private fun skipToNextTrackWithToastOrError(mediaId: String) {
        room?.let {
            resetRetryCount(mediaId)
            return it.onSongUnplayable()
        }
        val nextIndex = player.nextMediaItemIndex
        val songTitle = player.currentMediaItem?.mediaMetadata?.title?.toString() ?: "track"
        if (nextIndex != C.INDEX_UNSET) {
            Timber.tag(TAG).d("Skipping to next track ($nextIndex) after recovery exhaustion for $mediaId")
            Toast.makeText(
                this@MusicService,
                getString(R.string.playback_error_skipping_track, songTitle),
                Toast.LENGTH_SHORT
            ).show()
            resetRetryCount(mediaId)
            player.seekTo(nextIndex, 0)
            player.prepare()
            player.playWhenReady = true
            player.play()
        } else {
            Timber.tag(TAG).d("No next track available after recovery exhaustion, stopping")
            handleFinalFailure()
        }
    }

    fun retryFromError() {
        val mediaId = player.currentMediaItem?.mediaId
        Timber.tag(TAG).d("Manual retry triggered for $mediaId")
        if (mediaId != null) {
            songUrlCache.remove("${mediaId}_${audioQuality.name}")
            performAggressiveCacheClear(mediaId)
            resetRetryCount(mediaId)
        }
        isAutoRecovering.value = true
        val currentPosition = player.currentPosition
        val currentIndex = player.currentMediaItemIndex
        if (currentIndex != C.INDEX_UNSET) {
            player.seekTo(currentIndex, currentPosition)
        }
        player.prepare()
        player.playWhenReady = true
        player.play()
    }

    private fun performAggressiveCacheClear(mediaId: String) {
        Timber.tag(TAG).d("Performing aggressive cache clear for $mediaId")

        
        forgetLink(mediaId)

        
        try {
            playerCache.removeResource(mediaId)
            Timber.tag(TAG).d("Cleared player cache for $mediaId")
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to clear player cache for $mediaId")
        }

        
        try {
            YTPlayerUtils.forceRefreshForVideo(mediaId)
            Timber.tag(TAG).d("Cleared decryption caches for $mediaId")
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to clear decryption caches for $mediaId")
        }
    }

    
    private fun hasExceededRetryLimit(mediaId: String): Boolean {
        val currentRetries = currentMediaIdRetryCount[mediaId] ?: 0
        return currentRetries >= MAX_RETRY_PER_SONG
    }

    
    private fun incrementRetryCount(mediaId: String) {
        val currentRetries = currentMediaIdRetryCount[mediaId] ?: 0
        currentMediaIdRetryCount[mediaId] = currentRetries + 1
        Timber.tag(TAG).d("Retry count for $mediaId: ${currentRetries + 1}/$MAX_RETRY_PER_SONG")
    }

    
    private fun resetRetryCount(mediaId: String) {
        currentMediaIdRetryCount.remove(mediaId)
        recentlyFailedSongs.remove(mediaId)
    }

    
    private fun markSongAsFailed(mediaId: String) {
        recentlyFailedSongs.add(mediaId)
        currentMediaIdRetryCount.remove(mediaId)

        
        failedSongsClearJob?.cancel()
        failedSongsClearJob = scope.launch {
            delay(5 * 60 * 1000L) 
            recentlyFailedSongs.clear()
            Timber.tag(TAG).d("Cleared recently failed songs list")
        }
    }

    
    private fun handleAudioRendererError(mediaId: String?) {
        if (mediaId == null) {
            handleFinalFailure()
            return
        }

        incrementRetryCount(mediaId)

        retryJob?.cancel()
        retryJob = scope.launch {
            try {
                
                val wasPlaying = room == null && player.playWhenReady
                if (room == null) player.pause()
                Timber.tag(TAG).d("Paused playback due to AudioTrack error")

                
                
                delay(RETRY_DELAY_MS * 3) 

                
                if (!playerInitialized.value) {
                    Timber.tag(TAG).w("Player no longer initialized, aborting AudioTrack recovery")
                    return@launch
                }

                val currentIndex = player.currentMediaItemIndex
                if (currentIndex != C.INDEX_UNSET) {
                    
                    val currentPosition = player.currentPosition
                    player.seekTo(currentIndex, currentPosition)
                    player.prepare()

                    Timber.tag(TAG).d("Retrying playback for $mediaId after AudioTrack error")

                    
                    if (wasPlaying) {
                        delay(500) 
                        if (hasAudioFocus && playerInitialized.value) {
                            if (castConnectionHandler?.isCasting?.value != true) {
                                player.play()
                            }
                        }
                    }
                } else {
                    Timber.tag(TAG).w("Invalid media item index during AudioTrack recovery")
                    handleFinalFailure()
                }
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "Error during AudioTrack error recovery")
                handleFinalFailure()
            }
        }
    }

    
    private fun handleRangeNotSatisfiableError(mediaId: String?) {
        if (mediaId == null) {
            handleFinalFailure()
            return
        }

        incrementRetryCount(mediaId)

        retryJob?.cancel()
        retryJob = scope.launch {
            
            performAggressiveCacheClear(mediaId)


            
            val currentIndex = player.currentMediaItemIndex
            player.seekTo(currentIndex, 0)
            player.prepare()

            Timber.tag(TAG).d("Retrying playback for $mediaId after 416 error (from position 0)")
        }
    }

    
    private fun handlePageReloadError(mediaId: String?) {
        if (mediaId == null) {
            handleFinalFailure()
            return
        }

        incrementRetryCount(mediaId)

        retryJob?.cancel()
        retryJob = scope.launch {
            Timber.tag(TAG).d("Handling page reload error for $mediaId")

            
            performAggressiveCacheClear(mediaId)

            
            val currentPosition = player.currentPosition
            val currentIndex = player.currentMediaItemIndex
            player.seekTo(currentIndex, currentPosition)
            player.prepare()

            Timber.tag(TAG).d("Retrying playback for $mediaId after page reload error")
        }
    }

    
    private fun handleExpiredUrlError(mediaId: String?) {
        if (mediaId == null) {
            handleFinalFailure()
            return
        }

        incrementRetryCount(mediaId)

        
        songUrlCache.remove("${mediaId}_${audioQuality.name}")
        Timber.tag(TAG).d("Cleared cached URL for $mediaId")

        
        try {
            YTPlayerUtils.forceRefreshForVideo(mediaId)
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to clear decryption caches")
        }

        retryJob?.cancel()
        retryJob = scope.launch {

            
            val currentPosition = player.currentPosition
            val currentIndex = player.currentMediaItemIndex
            player.seekTo(currentIndex, currentPosition)
            player.prepare()

            Timber.tag(TAG).d("Retrying playback for $mediaId after 403 error")
        }
    }

    
    private fun handleGenericIOError(mediaId: String?) {
        if (mediaId == null) {
            handleFinalFailure()
            return
        }

        incrementRetryCount(mediaId)

        retryJob?.cancel()
        retryJob = scope.launch {
            performAggressiveCacheClear(mediaId)


            val currentPosition = player.currentPosition
            val currentIndex = player.currentMediaItemIndex
            player.seekTo(currentIndex, currentPosition)
            player.prepare()

            Timber.tag(TAG).d("Retrying playback for $mediaId after generic IO error")
        }
    }

    
    private fun handleFinalFailure() {
        if (dataStore.get(AutoSkipNextOnErrorKey, false)) {
            Timber.tag(TAG).d("All recovery attempts exhausted, auto-skipping to next track")
            skipOnError()
        } else {
            Timber.tag(TAG).d("All recovery attempts exhausted, stopping playback")
            stopOnError()
        }
    }

    override fun onDeviceVolumeChanged(volume: Int, muted: Boolean) {
        super.onDeviceVolumeChanged(volume, muted)
        val pauseOnMute = dataStore.get(PauseOnMute, false)

        val room = room
        if (room != null) {
            if (pauseOnMute && (volume == 0 || muted)) room.pauseHere(LocalPause.MUTED) else room.resumeHere(LocalPause.MUTED)
        } else if ((volume == 0 || muted) && pauseOnMute) {
            if (player.isPlaying) {
                wasPlayingBeforeVolumeMute = true
                isPausedByVolumeMute = true
                player.pause()
            }
        } else if (volume > 0 && !muted && pauseOnMute) {
            if (wasPlayingBeforeVolumeMute && !player.isPlaying && castConnectionHandler?.isCasting?.value != true) {
                wasPlayingBeforeVolumeMute = false
                isPausedByVolumeMute = false
                player.play()
            }
        }
    }

    private fun createStreamDataSource(): DataSource.Factory {
        val okHttpClient = OkHttpClient.Builder()
            .connectionPool(YouTube.sharedConnectionPool)
            .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(25, java.util.concurrent.TimeUnit.SECONDS)
            .dns(object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    val now = System.currentTimeMillis()
                    val cached = YouTube.sharedDnsCache[hostname]?.takeIf { it.second > now }?.first
                    val addresses = cached ?: run {
                        val resolved = Dns.SYSTEM.lookup(hostname)
                        YouTube.sharedDnsCache[hostname] = Pair(resolved, now + 5 * 60 * 1000L)
                        resolved
                    }
                    return when (this@MusicService.ipVersion) {
                        IpVersion.IPV4 -> addresses.filterIsInstance<Inet4Address>().ifEmpty { addresses }
                        IpVersion.IPV6 -> addresses.filterIsInstance<Inet6Address>().ifEmpty { addresses }
                        IpVersion.AUTO -> addresses
                    }
                }
            })
            .proxy(YouTube.proxy)
            .proxyAuthenticator { _, response ->
                YouTube.proxyAuth?.let { auth ->
                    response.request.newBuilder()
                        .header("Proxy-Authorization", auth)
                        .build()
                } ?: response.request
            }
            .build()

        val httpDataSourceFactory = OkHttpDataSource.Factory(okHttpClient)
            .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")

        return ChunkingDataSourceFactory(
            upstreamFactory = httpDataSourceFactory,
            firstChunkSize = 512 * 1024L,
            subsequentChunkSize = 1024 * 1024L
        )
    }

    private val savedSoundGuard by lazy { SavedSoundGuard(playerCache) }

    private fun createCacheDataSource(
        stream: DataSource.Factory = createStreamDataSource(),
    ): CacheDataSource.Factory =
        CacheDataSource.Factory()
            .setCache(downloadCache)
            .setUpstreamDataSourceFactory(savedSoundFactory(playerCache, stream))
            .setCacheWriteDataSinkFactory(null)
            .setFlags(FLAG_IGNORE_CACHE_ON_ERROR)

    
    private var isSilenceSkipping = false

    private fun handleLongSilenceDetected() {
        if (!instantSilenceSkipEnabled.value) return
        if (silenceSkipJob?.isActive == true) return

        silenceSkipJob = scope.launch {
            
            delay(200)
            performInstantSilenceSkip()
        }
    }

    private suspend fun performInstantSilenceSkip() {
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: return
        if (duration <= INSTANT_SILENCE_SKIP_STEP_MS) return

        isSilenceSkipping = true
        try {
            var hops = 0
            val silenceProcessor = playerSilenceProcessors[player] ?: return
            while (coroutineContext.isActive && instantSilenceSkipEnabled.value && silenceProcessor.isCurrentlySilent()) {
                val current = player.currentPosition
                val target = (current + INSTANT_SILENCE_SKIP_STEP_MS).coerceAtMost(duration - 500)

                if (target <= current) break

                
                silenceProcessor.resetTracking()
                player.seekTo(target)
                hops++

                if (hops >= 80 || target >= duration - 500) break

                delay(INSTANT_SILENCE_SKIP_SETTLE_MS)
            }
            if (hops > 0) {
                Timber.tag(TAG).d("Silence skip: jumped $hops times")
            }
        } finally {
            isSilenceSkipping = false
        }
    }

    private fun updateListenBrainz(title: String, artistNames: String, releaseName: String, durationMs: Long, isFinished: Boolean, startMs: Long = 0, endMs: Long = 0, positionMs: Long = 0) {
        val cleanToken = listenBrainzToken.trim()
        if (!listenBrainzEnabled || cleanToken.isBlank()) return
        scope.launch {
            if (isFinished) {
                hyro.music.bish4l.ui.screens.settings.ListenBrainzManager.submitFinished(
                    context = this@MusicService,
                    token = cleanToken,
                    title = title,
                    artistNames = artistNames,
                    releaseName = releaseName,
                    durationMs = durationMs,
                    startMs = startMs,
                    endMs = endMs
                )
            } else {
                hyro.music.bish4l.ui.screens.settings.ListenBrainzManager.submitPlayingNow(
                    context = this@MusicService,
                    token = cleanToken,
                    title = title,
                    artistNames = artistNames,
                    releaseName = releaseName,
                    durationMs = durationMs,
                    positionMs = positionMs
                )
            }
        }
    }

    private fun currentPresenceSong(): Song? {
        val mediaId = player.currentMediaItem?.mediaId ?: return null
        return runBlocking(Dispatchers.IO) { database.song(mediaId).firstOrNull() }
    }

    private fun ensurePresenceManager() {
        if (DiscordPresenceManager.lastRpcStartTime != null && lastPresenceToken != null) {
            if (dataStore.get(EnableDiscordRPCKey, true) && dataStore.get(DiscordTokenKey, "").isNotBlank()) {
                DiscordPresenceManager.restart()
            }
            return
        }

        scope.launch {
            if (!dataStore.get(EnableDiscordRPCKey, true)) {
                if (DiscordPresenceManager.lastRpcStartTime != null) {
                    try { DiscordPresenceManager.stop() } catch (_: Exception) {}
                    lastPresenceToken = null
                }
                return@launch
            }

            val key = dataStore.get(DiscordTokenKey, "")
            if (key.isBlank()) {
                if (DiscordPresenceManager.lastRpcStartTime != null) {
                    try { DiscordPresenceManager.stop() } catch (_: Exception) {}
                    lastPresenceToken = null
                }
                return@launch
            }

            if (DiscordPresenceManager.lastRpcStartTime != null && lastPresenceToken == key) {
                return@launch
            }

            try {
                DiscordPresenceManager.stop()
                DiscordPresenceManager.start(
                    context = this@MusicService,
                    token = key,
                    songProvider = { currentPresenceSong() },
                    positionProvider = { player.currentPosition },
                    isPausedProvider = { !player.isPlaying }
                )
                lastPresenceToken = key
            } catch (ex: Exception) {
                Timber.tag(TAG).e(ex, "Failed to start presence manager")
            }
        }
    }

    private fun createDataSourceFactory(): DataSource.Factory {
        val stream = createStreamDataSource()
        val saved = createCacheDataSource(stream)
        val songs = ResolvingDataSource.Factory(
            DefaultDataSource.Factory(this) {
                SavedSoundDataSource(savedSoundGuard, saved.createDataSource(), stream.createDataSource())
            }
        ) { dataSpec ->
            val mediaId = dataSpec.key ?: error("No media id")
            if (mediaId.isLocalMediaId()) {
                val localUri = android.net.Uri.parse(mediaId)
                try {
                    contentResolver.openFileDescriptor(localUri, "r")?.close()
                } catch (e: java.io.FileNotFoundException) {
                    throw androidx.media3.common.PlaybackException("Local file deleted", e, androidx.media3.common.PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND)
                }
                return@Factory dataSpec
            }


            
            var shouldBypassCache = bypassCacheForQualityChange.contains(mediaId)
            
            val dbFormat = runBlocking(Dispatchers.IO) { database.format(mediaId).firstOrNull() }
            
            val cachedLength = androidx.media3.datasource.cache.ContentMetadata.getContentLength(downloadCache.getContentMetadata(mediaId))
                .takeIf { it != androidx.media3.common.C.LENGTH_UNSET.toLong() } ?: dbFormat?.contentLength ?: -1L
            val isFullyDownloaded = cachedLength > 0 && downloadCache.isCached(mediaId, 0, cachedLength)

            val activeQualityInCache = songUrlCache.keys.find { it.startsWith("${mediaId}_") }?.substringAfter("_")?.let {
                runCatching { hyro.music.bish4l.constants.AudioQuality.valueOf(it) }.getOrNull()
            }
            val lockedQuality = activeQualityInCache ?: audioQuality


            val isDeviceOffline = !isCurrentlyConnected()
            val hasPlayerCached = playerCache.getCachedSpans(mediaId).isNotEmpty()
            val hasDownloadCached = downloadCache.getCachedSpans(mediaId).isNotEmpty()

            if (!shouldBypassCache) {
                if (isFullyDownloaded) {
                    scope.launch(Dispatchers.IO) { recoverSong(mediaId, isOfflinePlayback = true) }
                    return@Factory dataSpec
                }

                if (isDeviceOffline && (hasDownloadCached || hasPlayerCached)) {
                    Timber.tag(TAG).d("Device offline and song $mediaId is cached/downloaded; serving directly from cache")
                    scope.launch(Dispatchers.IO) { recoverSong(mediaId, isOfflinePlayback = true) }
                    return@Factory dataSpec.buildUpon().setKey(mediaId).build()
                }

                if (downloadCache.isCached(
                        mediaId,
                        dataSpec.position,
                        if (dataSpec.length >= 0) dataSpec.length else 1
                    )
                ) {
                    songUrlCache["${mediaId}_${lockedQuality.name}"]?.takeIf { isCachedUrlValid(it.first, it.second) }?.let {
                        scope.launch(Dispatchers.IO) { recoverSong(mediaId, isOfflinePlayback = true) }
                        return@Factory dataSpec.withUri(it.first.toUri())
                    }
                    if (isDeviceOffline) {
                        return@Factory dataSpec.buildUpon().setKey(mediaId).build()
                    }
                }

                if (playerCache.isCached(mediaId, dataSpec.position, 1)) {
                    songUrlCache["${mediaId}_${lockedQuality.name}"]?.takeIf { isCachedUrlValid(it.first, it.second) }?.let {
                        scope.launch(Dispatchers.IO) { recoverSong(mediaId, isOfflinePlayback = true) }
                        return@Factory dataSpec.withUri(it.first.toUri())
                    }
                    if (isDeviceOffline) {
                        return@Factory dataSpec.buildUpon().setKey(mediaId).build()
                    }
                }

                StreamUrlCache.get(mediaId, lockedQuality.name)?.let { cachedUrl ->
                    scope.launch(Dispatchers.IO) { recoverSong(mediaId, isOfflinePlayback = true) }
                    logPlaybackStartTiming(0L, 0L, 0L, 0L, getNetworkTypeString(), cacheHit = true)
                    return@Factory dataSpec.withUri(cachedUrl.toUri())
                }

                songUrlCache["${mediaId}_${lockedQuality.name}"]?.takeIf { isCachedUrlValid(it.first, it.second) }?.let {
                    scope.launch(Dispatchers.IO) { recoverSong(mediaId, isOfflinePlayback = true) }
                    logPlaybackStartTiming(0L, 0L, 0L, 0L, getNetworkTypeString(), cacheHit = true)
                    return@Factory dataSpec.withUri(it.first.toUri())
                }
            } else {
                Timber.tag("MusicService").i("BYPASSING CACHE for $mediaId due to quality change")
            }

            if (isDeviceOffline) {
                Timber.tag(TAG).w("Device offline and $mediaId not cached; throwing offline error")
                throw PlaybackException(
                    getString(R.string.playback_error_no_internet),
                    null,
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
                )
            }

            Timber.tag("MusicService").i("FETCHING STREAM: $mediaId | quality=$lockedQuality")
            val resolveStartTime = System.currentTimeMillis()
            val playbackData = runBlocking(Dispatchers.IO) {
                val dbSong = database.song(mediaId).firstOrNull()
                val knownArtist = dbSong?.artists?.joinToString { it.name }?.replace(" - Topic", "")
                val knownTitle = dbSong?.song?.title
                val knownDuration = dbSong?.song?.duration?.let { if (it > 0) it * 1000L else null }

                val effectiveQuality = if (lockedQuality == hyro.music.bish4l.constants.AudioQuality.AUTO) {
                    val measuredBitrateBps = if (::bandwidthMeter.isInitialized) bandwidthMeter.bitrateEstimate else 0L
                    val measuredKbps = if (measuredBitrateBps > 0) (measuredBitrateBps / 1000).toInt() else 0
                    val downlinkKbps = try {
                        val net = connectivityManager.activeNetwork
                        connectivityManager.getNetworkCapabilities(net)?.linkDownstreamBandwidthKbps ?: 0
                    } catch (e: Exception) {
                        0
                    }
                    val bandwidth = if (measuredKbps > 0) measuredKbps else downlinkKbps

                    if (getRebuffersInLastMinute() >= 2) {
                        hyro.music.bish4l.constants.AudioQuality.LOW
                    } else if (isWifiConnection() || (bandwidth >= 1500)) {
                        hyro.music.bish4l.constants.AudioQuality.HIGH
                    } else if (bandwidth in 1 until 400) {
                        hyro.music.bish4l.constants.AudioQuality.LOW
                    } else {
                        hyro.music.bish4l.constants.AudioQuality.NORMAL
                    }
                } else {
                    lockedQuality
                }

                YTPlayerUtils.playerResponseForPlayback(
                    videoId = mediaId,
                    audioQuality = effectiveQuality,
                    connectivityManager = connectivityManager,
                )
            }.getOrElse { throwable ->
                when (throwable) {
                    is PlaybackException -> throw throwable

                    is java.net.ConnectException, is java.net.UnknownHostException -> {
                        throw PlaybackException(
                            getString(R.string.error_no_internet),
                            throwable,
                            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
                        )
                    }

                    is java.net.SocketTimeoutException -> {
                        throw PlaybackException(
                            getString(R.string.error_timeout),
                            throwable,
                            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
                        )
                    }

                    else -> throw PlaybackException(
                        getString(R.string.error_unknown),
                        throwable,
                        PlaybackException.ERROR_CODE_REMOTE_ERROR
                    )
                }
            }

            val nonNullPlayback = requireNotNull(playbackData) {
                getString(R.string.error_unknown)
            }
            run {
                val format = nonNullPlayback.format
                
                var targetCacheKey = mediaId
                
                if (dbFormat != null && shouldBypassCache) {
                    Timber.tag(TAG).i("Bypassed cache. Using custom cache key to prevent intercept.")
                    targetCacheKey = "${mediaId}_diff"
                }

                val loudnessDb = nonNullPlayback.audioConfig?.loudnessDb
                val perceptualLoudnessDb = nonNullPlayback.audioConfig?.perceptualLoudnessDb

                Timber.tag(TAG).d("Storing format for $mediaId with loudnessDb: $loudnessDb, perceptualLoudnessDb: $perceptualLoudnessDb")
                if (loudnessDb == null && perceptualLoudnessDb == null) {
                    Timber.tag(TAG).w("No loudness data available from YouTube for video: $mediaId")
                }

                if (!isFullyDownloaded || targetCacheKey == mediaId) {
                    database.query {
                        upsert(
                            FormatEntity(
                                id = mediaId,
                                itag = format.itag,
                                mimeType = format.mimeType.split(";")[0],
                                codecs = format.mimeType.substringAfter("codecs=", "\"\"").substringBefore(";").removeSurrounding("\"").takeIf { it.isNotEmpty() } ?: "unknown",
                                bitrate = format.bitrate,
                                sampleRate = format.audioSampleRate,
                                contentLength = format.contentLength ?: 0L,
                                loudnessDb = loudnessDb,
                                perceptualLoudnessDb = perceptualLoudnessDb,
                                playbackUrl = nonNullPlayback.playbackTracking?.videostatsPlaybackUrl?.baseUrl
                            )
                        )
                    }
                }
                scope.launch(Dispatchers.IO) { recoverSong(mediaId, nonNullPlayback) }

                
                if (bypassCacheForQualityChange.remove(mediaId)) {
                    Timber.tag("MusicService").d("Cleared bypass cache flag for $mediaId after fresh fetch")
                }

                val streamUrl = nonNullPlayback.streamUrl
                val resolveDuration = System.currentTimeMillis() - resolveStartTime
                StreamUrlCache.put(
                    mediaId,
                    lockedQuality.name,
                    streamUrl,
                    nonNullPlayback.streamExpiresInSeconds.toLong()
                )
                logPlaybackStartTiming(
                    resolveMs = resolveDuration,
                    decipherMs = YTPlayerUtils.lastDecipherDurationMs,
                    firstByteMs = 0L,
                    totalMs = resolveDuration,
                    networkType = getNetworkTypeString(),
                    cacheHit = false
                )

                songUrlCache["${mediaId}_${lockedQuality.name}"] =
                    streamUrl to System.currentTimeMillis() + (nonNullPlayback.streamExpiresInSeconds * 1000L)
                
                return@Factory dataSpec.buildUpon().setKey(targetCacheKey).setUri(streamUrl.toUri()).build()
            }
        }
        return DataSource.Factory {
            FreshLinkDataSource(songs.createDataSource()) { mediaId, link ->
                StreamUrlCache.refused(mediaId, otherSource = RefusedSources.refused(link)).also { if (it) forgetLink(mediaId) }
            }
        }
    }

    private fun createMediaSourceFactory() =
        DefaultMediaSourceFactory(
            createDataSourceFactory(),
            androidx.media3.extractor.DefaultExtractorsFactory()
        ).setLoadErrorHandlingPolicy(
            DefaultLoadErrorHandlingPolicy(6)
        )

    private fun createRenderersFactory(
        eqProcessor: CustomEqualizerAudioProcessor,
        silenceProcessor: SilenceDetectorAudioProcessor,
        mixSound: MixAudioProcessor,
    ) =
        object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ) = MixAudioSink(
                DefaultAudioSink
                    .Builder(this@MusicService)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioTrackProvider(hyro.music.bish4l.playback.mix.MixTrackProvider(mixSound))
                    .setAudioProcessorChain(
                        MixAudioChain(
                            mixSound,
                            SilenceSkippingAudioProcessor(2_000_000, 20_000, 256),
                            SonicAudioProcessor(),
                            eqProcessor,
                            silenceProcessor,
                        ),
                    ).build(),
                mixSound,
            )
        }

    override fun onPlaybackStatsReady(
        eventTime: AnalyticsListener.EventTime,
        playbackStats: PlaybackStats,
    ) {
        val mediaItem = eventTime.timeline.getWindow(eventTime.windowIndex, Timeline.Window()).mediaItem
        // A converted song's plays count for the song, not for the video standing in.
        val songId = mediaItem.metadata?.original?.id ?: mediaItem.mediaId
        val historyDurationMs = dataStore[HistoryDuration]?.times(1000f) ?: 30000f

        if (playbackStats.totalPlayTimeMs >= historyDurationMs &&
            !dataStore.get(PauseListenHistoryKey, false)
        ) {
            database.query {
                incrementTotalPlayTime(songId, playbackStats.totalPlayTimeMs)
                try {
                    insert(
                        Event(
                            songId = songId,
                            timestamp = LocalDateTime.now(),
                            playTime = playbackStats.totalPlayTimeMs,
                        ),
                    )
                } catch (_: SQLException) {
                }
            }
        }

        if (playbackStats.totalPlayTimeMs >= historyDurationMs) {
            CoroutineScope(Dispatchers.IO).launch {
                val playbackUrl = database.format(mediaItem.mediaId).first()?.playbackUrl
                    ?: YTPlayerUtils.playerResponseForMetadata(mediaItem.mediaId, null)
                        .getOrNull()?.playbackTracking?.videostatsPlaybackUrl?.baseUrl
                playbackUrl?.let {
                    YouTube.registerPlayback(null, playbackUrl)
                        .onFailure {
                            reportException(it)
                        }
                }
            }
        }
    }

    private fun saveQueueToDisk(playWhenReady: Boolean = if (::player.isInitialized) player.playWhenReady else false) {
        if (!::player.isInitialized || player.mediaItemCount == 0) {
            Timber.tag(TAG).d("Skipping queue save - player queue is empty, preserving existing persisted queue")
            return
        }

        try {
            val items = player.mediaItems.mapNotNull { it.metadata }
            if (items.isEmpty()) {
                Timber.tag(TAG).d("Skipping queue save - no items with metadata, preserving existing persisted queue")
                return
            }

            val currentIndex = player.currentMediaItemIndex.coerceIn(0, items.size - 1)
            val currentPos = player.currentPosition.coerceAtLeast(0L)

            val persistQueue = currentQueue.toPersistQueue(
                title = queueTitle,
                items = items,
                mediaItemIndex = currentIndex,
                position = currentPos
            )

            val persistAutomix =
                PersistQueue(
                    title = "automix",
                    items = automixItems.value.mapNotNull { it.metadata },
                    mediaItemIndex = 0,
                    position = 0,
                )

            val persistPlayerState = PersistPlayerState(
                playWhenReady = playWhenReady,
                repeatMode = player.repeatMode,
                shuffleModeEnabled = player.shuffleModeEnabled,
                volume = restorePlayerVolume(playerVolume.value),
                currentPosition = currentPos,
                currentMediaItemIndex = currentIndex,
                playbackState = player.playbackState
            )

            runCatching {
                filesDir.resolve(PERSISTENT_QUEUE_FILE).outputStream().use { fos ->
                    ObjectOutputStream(fos).use { oos ->
                        oos.writeObject(persistQueue)
                    }
                }
                Timber.tag(TAG).d("Queue saved successfully")
            }.onFailure {
                Timber.tag(TAG).e(it, "Failed to save queue")
                reportException(it)
            }

            runCatching {
            filesDir.resolve(PERSISTENT_AUTOMIX_FILE).outputStream().use { fos ->
                ObjectOutputStream(fos).use { oos ->
                        oos.writeObject(persistAutomix)
                    }
                }
                Timber.tag(TAG).d("Automix saved successfully")
            }.onFailure {
                Timber.tag(TAG).e(it, "Failed to save automix")
                reportException(it)
            }

            runCatching {
                filesDir.resolve(PERSISTENT_PLAYER_STATE_FILE).outputStream().use { fos ->
                    ObjectOutputStream(fos).use { oos ->
                        oos.writeObject(persistPlayerState)
                    }
                }
                Timber.tag(TAG).d("Player state saved successfully")
            }.onFailure {
                Timber.tag(TAG).e(it, "Failed to save player state")
                reportException(it)
            }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error during queue save operation")
            reportException(e)
        }
    }

    override fun onDestroy() {
        isRunning = false
        handoffPublisher?.release()
        mixSongs.stop()
        releasePrebuffered()

        try {
            unregisterReceiver(screenStateReceiver)
        } catch (e: Exception) {
            
        }
        audioManager.unregisterAudioDeviceCallback(audioDeviceCallback)
        castConnectionHandler?.release()
        if (dataStore.get(PersistentQueueKey, true)) {
            saveQueueToDisk()
        }
        DiscordPresenceManager.stop()
        connectivityObserver.unregister()
        unregisterNetworkResumeCallback()
        releaseWifiLock()
        abandonAudioFocus()
        releaseLoudnessEnhancer()
        try {
            fadingLoudnessEnhancer?.release()
        } catch (e: Exception) {
            Timber.tag(TAG).d(e, "Failed releasing fading enhancer on destroy")
        } finally {
            fadingLoudnessEnhancer = null
        }
        mediaSession.release()
        player.removeListener(this)
        player.removeListener(sleepTimer)
        playerSilenceProcessors.remove(player)
        mixSounds.remove(player)
        
        
        
        player.release()
        discordUpdateJob?.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?) = super.onBind(intent) ?: binder

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)

        // Read the latest saved value synchronously at the moment onTaskRemoved runs,
        // falling back to the cached state variable which was initialized and kept in sync with DataStore (default true).
        val shouldStop = try {
            dataStore.get(StopMusicOnTaskClearKey, stopMusicOnTaskClear)
        } catch (e: Exception) {
            stopMusicOnTaskClear
        }

        // Save persistent queue FIRST, before pausing, stopping, or modifying player state.
        if (dataStore.get(PersistentQueueKey, true) && ::player.isInitialized && player.mediaItemCount > 0) {
            Timber.tag(TAG).d("Saving persistent queue before task removal shutdown")
            saveQueueToDisk(playWhenReady = false)
        }

        if (shouldStop) {
            Timber.tag(TAG).d("App task removed and StopMusicOnTaskClear is enabled; stopping playback, notification, and service")
            // Closing the app leaves the room; pausing first would pause everyone in it.
            ListenTogetherManager.getInstance()?.takeIf { it.isInRoom }?.leaveRoom()
            if (::player.isInitialized) {
                player.pause()
                player.stop()
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
            stopSelf()
            return
        }

        // Keep background playback alive when the user dismisses the UI while a song is
        // actually playing. If playback is paused/stopped, however, there is no reason to
        // retain the foreground service or its MediaSession notification.
        if (::player.isInitialized && !player.isPlaying) {
            Timber.tag(TAG).d("App task removed while playback is inactive; stopping service")
            ListenTogetherManager.getInstance()?.takeIf { it.isInRoom }?.leaveRoom()

            // Stop the playback engine first so Media3 cannot promote the service again and
            // recreate the notification after it has been dismissed.
            player.stop()

            // Remove both the foreground-service notification and any notification last
            // published by Media3's notification provider.
            stopForeground(STOP_FOREGROUND_REMOVE)
            getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)

            // onDestroy() releases the MediaLibrarySession, player, audio focus and other
            // resources. Releasing the session there also removes Android's media controls.
            stopSelf()
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = mediaSession

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            MusicWidgetReceiver.ACTION_PLAY_PAUSE -> {
                if (player.isPlaying) player.pause() else player.play()
                updateWidgetUI(player.isPlaying)
            }
            MusicWidgetReceiver.ACTION_LIKE -> {
                toggleLike()
            }
            MusicWidgetReceiver.ACTION_NEXT -> {
                player.seekToNext()
                updateWidgetUI(player.isPlaying)
            }
            MusicWidgetReceiver.ACTION_PREVIOUS -> {
                player.seekToPrevious()
                updateWidgetUI(player.isPlaying)
            }
            MusicWidgetReceiver.ACTION_UPDATE_WIDGET -> {
                updateWidgetUI(player.isPlaying)
            }
            "hyro.music.bish4l.ACTION_CLEAR_SONG_CACHE" -> {
                val songId = intent.getStringExtra("songId")
                if (songId != null) {
                    forgetLink(songId)
                }
            }
        }

        return super.onStartCommand(intent, flags, startId)
    }

    
    private fun updateWidgetUI(isPlaying: Boolean) {
        scope.launch {
            try {
                val songData = currentSong.value
                val song = songData?.song
                val songTitle = song?.title ?: getString(R.string.no_song_playing)
                val artistName = songData?.artists?.joinToString(", ") { it.name } ?: getString(R.string.tap_to_open)
                val isLiked = songData?.song?.liked == true

                widgetManager.updateWidgets(
                    title = songTitle,
                    artist = artistName,
                    artworkUri = song?.thumbnailUrl,
                    isPlaying = isPlaying,
                    isLiked = isLiked,
                    duration = if (player.duration != C.TIME_UNSET) player.duration else 0,
                    currentPosition = player.currentPosition
                )
            } catch (e: Exception) {
                
            }
        }
    }

    private var widgetUpdateJob: Job? = null

    private fun startWidgetUpdates() {
        widgetUpdateJob?.cancel()
        widgetUpdateJob = scope.launch {
            while (isActive) {
                if (player.isPlaying) {
                    updateWidgetUI(true)
                }
                delay(200)
            }
        }
    }

    private fun stopWidgetUpdates() {
        widgetUpdateJob?.cancel()
        widgetUpdateJob = null
    }

    
    suspend fun getStreamUrl(mediaId: String): String? {
        return withContext(Dispatchers.IO) {
            try {
                val playbackData = YTPlayerUtils.playerResponseForPlayback(
                    videoId = mediaId,
                    audioQuality = audioQuality,
                    connectivityManager = connectivityManager,
                ).getOrNull()
                playbackData?.streamUrl
            } catch (e: Exception) {
                timber.log.Timber.e(e, "Failed to get stream URL for Cast")
                null
            }
        }
    }

    
    private fun initializeCast() {
        if (dataStore.get(hyro.music.bish4l.constants.EnableGoogleCastKey, true)) {
            try {
                castConnectionHandler = CastConnectionHandler(this, scope, this)
                if (castConnectionHandler?.initialize() != true) {
                    castConnectionHandler?.release()
                    castConnectionHandler = null
                    timber.log.Timber.w("Google Cast not available on this device")
                } else {
                    timber.log.Timber.d("Google Cast initialized")
                }
            } catch (e: RuntimeException) {
                timber.log.Timber.e(e, "Google Play Services not available for Cast")
                castConnectionHandler?.release()
                castConnectionHandler = null
            } catch (e: Exception) {
                timber.log.Timber.e(e, "Failed to initialize Google Cast")
                castConnectionHandler?.release()
                castConnectionHandler = null
            }
        }
    }


    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int
    ) {
        // The new song is no longer where the mix put it.
        if (activeMix != null && (reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_REMOVE)) {
            mixCutShort = true
        }
        if (reason == Player.DISCONTINUITY_REASON_SEEK) scheduleCrossfade()
    }

    /** The song that plays and the one after it, or null when there is nothing to go over to. */
    private fun currentSongPair(): Pair<String, String>? {
        if (cachedRepeatMode == REPEAT_MODE_ONE) return null
        val currentId = player.currentMediaItem?.mediaId ?: return null
        val nextIndex = player.nextMediaItemIndex
        if (nextIndex == C.INDEX_UNSET) return null
        return currentId to player.getMediaItemAt(nextIndex).mediaId
    }

    private fun scheduleCrossfade() {
        crossfadeTriggerJob?.cancel()
        crossfadeTriggerJob = null
        mixPair = null
        releasePrebuffered()
        mixSounds[player]?.run { stay(); if (activeMix == null) precise = false }
        lookAhead()
        // Rooms change songs together, at one moment: nothing may start the next one early.
        if (room != null || castConnectionHandler?.isCasting?.value == true) return

        val pair = if (playlistMixOn.value || (crossfadeEnabled && automixEnabled)) currentSongPair() else null
        if (pair == null) {
            mixSongs.readAhead(MixSongs.QUEUE, emptyList())
            return schedulePlainCrossfade()
        }

        // Opening the app with a paused song must not download and decode songs nobody plays.
        // Pressing play gets here again through onEvents.
        if (player.playWhenReady) {
            mixSongs.readSoon(listOf(pair.first, pair.second))
            // So that somebody who skips finds the songs ready, too.
            mixSongs.readAhead(MixSongs.QUEUE, nextSongs(MIX_READ_AHEAD))
            if (playlistMixOn.value) mixSongs.readLater(MixSongs.QUEUE, player.mediaItems.map { it.mediaId })
        }
        if (!playlistMixOn.value && crossfadeGapless && isNextItemGapless()) return
        mixPair = pair
        crossfadeTriggerJob = scope.launch { mixInto(pair) }
    }

    /** What can be told of the next mix before both songs are looked at. */
    private fun lookAhead() {
        if (!playlistMixOn.value && !(crossfadeEnabled && automixEnabled)) {
            mixOutlook.value = MixOutlook()
            return
        }
        // The mix that is heard stays in view until it is over; then this is called again.
        if (isCrossfading.value) return
        val nextIndex = player.nextMediaItemIndex
        val next = if (cachedRepeatMode == REPEAT_MODE_ONE || nextIndex == C.INDEX_UNSET) null else player.getMediaItemAt(nextIndex).metadata
        val state = when {
            room != null || castConnectionHandler?.isCasting?.value == true -> MixOutlook.State.ELSEWHERE
            cachedRepeatMode == REPEAT_MODE_ONE -> MixOutlook.State.REPEATS_ONE
            nextIndex == C.INDEX_UNSET -> MixOutlook.State.NO_NEXT
            !playlistMixOn.value && crossfadeGapless && isNextItemGapless() -> MixOutlook.State.ALBUM
            else -> MixOutlook.State.LOOKING
        }
        val outlook = MixOutlook(state, player.currentMediaItem?.metadata, next)
        if (state != MixOutlook.State.LOOKING || !mixOutlook.value.covers(outlook)) mixOutlook.value = outlook
    }

    private fun nextSongs(count: Int): List<String> {
        val timeline = player.currentTimeline
        return upcomingIndices(player.currentMediaItemIndex, count) { timeline.getNextWindowIndex(it, cachedRepeatMode, player.shuffleModeEnabled) }
            .map { player.getMediaItemAt(it).mediaId }.distinct()
    }

    private fun schedulePlainCrossfade() {
        mixPair = null
        if (!crossfadeEnabled || player.duration == C.TIME_UNSET || player.duration <= crossfadeDuration) return
        if (crossfadeGapless && isNextItemGapless()) return
        if (!player.hasNextMediaItem() && player.repeatMode != REPEAT_MODE_ONE) return

        val triggerTime = player.duration - crossfadeDuration.toLong()
        crossfadeTriggerJob = scope.launch { fadeAt(triggerTime, FadeStart(0, crossfadeDuration.toLong(), isMix = false)) }
    }

    /** Waits for [triggerTime] in the song that plays, then lets the next one fade in. */
    private suspend fun fadeAt(triggerTime: Long, fade: FadeStart) {
        val targetMediaId = player.currentMediaItem?.mediaId
        if (triggerTime - player.currentPosition <= 0) return

        // Poll playback position instead of a wall-clock delay: position freezes on
        // pause, so the trigger can't misfire while paused and get lost.
        var prebufferStarted = false
        var triedAgain = false
        while (true) {
            if (player.currentMediaItem?.mediaId != targetMediaId) return
            val remaining = triggerTime - player.currentPosition
            if (remaining <= 0) break
            if (!prebufferStarted && remaining <= PREBUFFER_LEAD_MS && !sleepTimer.pauseWhenSongEnd) {
                prebufferStarted = true
                prebufferSecondaryPlayer(fade.incomingStartMs, keepSpeed = fade.isMix)
            } else if (!triedAgain && prebuffered?.player?.playerError != null) {
                triedAgain = true
                releasePrebuffered()
                prebufferSecondaryPlayer(fade.incomingStartMs, keepSpeed = fade.isMix)
            }
            delay(minOf(remaining, 250L))
        }
        if (player.isPlaying && player.currentMediaItem?.mediaId == targetMediaId && !sleepTimer.pauseWhenSongEnd) {
            startCrossfade(fade)
        }
    }

    /** Works out how the two songs go together and waits for the moment. */
    private suspend fun mixInto(pair: Pair<String, String>) {
        while (isCrossfading.value) delay(200)
        val (first, second) = mixSongs.shapes(pair.first, pair.second)
        if (currentSongPair() != pair) return
        if (first == null || second == null) {
            automixDebugInfo.value = AutomixDebugInfo("waiting: songs not read yet", outBpm = first?.bpm, inBpm = second?.bpm)
            mixOutlook.update { it.copy(state = MixOutlook.State.NOT_READ, songsRead = listOfNotNull(first, second).size, plan = null, lines = null) }
            // Mix changes songs as usual then; Automix keeps the crossfade the person switched on.
            if (!playlistMixOn.value) schedulePlainCrossfade()
            return
        }
        val duration = player.duration
        if (duration == C.TIME_UNSET) return
        val speed = player.playbackParameters.speed
        val now = player.currentPosition.toDouble()
        // Skipped silence moves the beats while they are being lined up.
        val beatsHold = !player.skipSilenceEnabled
        val old = mixSongs.shape(first)?.takeIf { beatsHold }
        val new = mixSongs.shape(second)?.takeIf { beatsHold }
        if (currentSongPair() != pair) return
        val earliest = now + (MIX_START_MS + 1_000) * speed
        // Somebody who jumps to just before their own mix, or into it, wants to hear that one and no other.
        val own = if (playlistMixOn.value && old != null && new != null) ownMix(pair, old, new, now + MIX_JOIN_MS * speed) else null
        val plan = own?.first ?: MixPlanner.plan(
            old, new, duration.toDouble(),
            earliestMs = earliest,
            softEarliestMs = now + PREBUFFER_LEAD_MS + 500,
        )
        val lines = plan?.let { own?.second ?: MixLines.auto(it) }
        mixOutlook.update { it.copy(state = if (plan == null) MixOutlook.State.TOO_LATE else MixOutlook.State.PLANNED, songsRead = 2, plan = plan, lines = lines) }
        if (plan == null || lines == null) return
        automixDebugInfo.value = AutomixDebugInfo(
            status = if (plan.onBeat) "plan ready: ${plan.bars} bars" + (if (plan.beatsMeet) "" else ", filter blend") else "plan ready: soft fade",
            outBpm = first.bpm, outMixOutMs = first.bodyEndMs.toLong(),
            inBpm = second.bpm, inMixInMs = second.bodyStartMs.toLong(),
            triggerTimeMs = plan.outStartMs.toLong(),
            incomingStartMs = plan.inStartMs.toLong(),
            tempoRatio = plan.inSpeed.toFloat(),
        )
        if (plan.onBeat) {
            Timber.tag("Mix").d("plan: %s%s, %d bars at %.1f s, speeds %.3f and %.3f, now %.1f s", if (own != null) "own" else "auto", if (plan.echo) " echo" else if (!plan.beatsMeet) " blend" else "", plan.bars, plan.outStartMs / 1000, plan.outSpeed, plan.inSpeed, now / 1000)
            mixOnBeat(pair, plan, lines, minOf(old!!.soundEndMs, duration.toDouble()) - plan.outLengthMs)
        } else {
            Timber.tag("Mix").d("plan: soft fade at %.1f s, now %.1f s", plan.outStartMs / 1000, now / 1000)
            fadeAt(plan.outStartMs.toLong(), FadeStart(plan.inStartMs.toLong(), plan.lengthMs.toLong(), isMix = true))
        }
    }

    /** The mix made by hand for these two songs, starting at [earliestMs] or later. */
    private fun ownMix(songs: Pair<String, String>, old: SongShape, new: SongShape, earliestMs: Double): Pair<MixPlan, MixLines>? {
        val saved = savedMixes[songs]?.toEdit() ?: return null
        val pair = MixPair(old, new)
        val edit = pair.from(pair.fitted(saved), earliestMs) ?: return null
        return pair.plan(edit) to edit.lines
    }

    /**
     * Lets the next song run silently for some seconds, so that the phone's clock is known for both,
     * and then starts it on the beat. A pause, a jump or a changed queue cancels this from outside
     * and [scheduleCrossfade] starts over.
     */
    private suspend fun mixOnBeat(pair: Pair<String, String>, plan: MixPlan, lines: MixLines, latestMs: Double) {
        var startMs = plan.outStartMs
        // Until the first of both songs starts to change
        fun left() = (startMs - plan.approachMs - player.currentPosition) / player.playbackParameters.speed
        while (left() > MIX_PREPARE_MS) delay(minOf(left() - MIX_PREPARE_MS, 500.0).toLong() + 1)
        if (sleepTimer.pauseWhenSongEnd || currentSongPair() != pair) return
        val next = prebufferSecondaryPlayer((plan.inStartMs - plan.enterEarlyMs).toLong(), keepSpeed = true, onBeat = true) ?: return
        val oldSound = mixSounds[player] ?: return releasePrebuffered()
        val newSound = mixSounds[next] ?: return releasePrebuffered()
        while (left() > MIX_START_MS && next.playerError == null) delay(100)
        while (!player.isPlaying) delay(100)
        next.volume = player.volume
        oldSound.precise = true
        newSound.precise = true
        next.playWhenReady = true

        while (true) {
            while (left() > MIX_DECIDE_MS && next.playerError == null) delay(50)
            if (sleepTimer.pauseWhenSongEnd || currentSongPair() != pair) return releasePrebuffered()
            if (next.playerError != null) {
                // The next song could not be loaded. A moment later it may work, and there may still be time for a mix.
                releasePrebuffered()
                delay(MIX_AGAIN_MS)
                while (!player.isPlaying) delay(200)
                return mixInto(pair)
            }
            val now = plan.copy(outStartMs = startMs)
            val heardUs = oldSound.mixHeardAt(now)
            val ownSpeed = player.playbackParameters.speed
            val spareUs = heardUs?.let { it - (plan.approachHeardMs * 1000 / ownSpeed).toLong() - System.nanoTime() / 1000 } ?: 0
            if (player.isPlaying && heardUs != null && spareUs > 500_000 && oldSound.leave(now, lines)) {
                if (newSound.begin(now, lines, heardUs)) {
                    while (true) {
                        val rest = (heardUs - System.nanoTime() / 1000) / 1000
                        if (rest <= 0) break
                        if (sleepTimer.pauseWhenSongEnd || next.playerError != null) {
                            oldSound.stay()
                            return releasePrebuffered()
                        }
                        next.volume = player.volume
                        delay(minOf(rest, 200))
                    }
                    activeMix = now
                    mixHeardUs = heardUs
                    mixCutShort = false
                    prebuffered = null
                    secondaryPlayer = next
                    performCrossfadeSwap(now.lengthMs.toLong())
                    return
                }
                oldSound.stay()
            }
            // Not ready in time: a bar later is still on the beat.
            Timber.tag("Mix").d("not ready: old %s, new %s, spare %d ms", oldSound.clockReady, newSound.clockReady, spareUs / 1000)
            startMs += plan.outBarMs
            if (startMs > latestMs + 1) {
                // Whatever still fits into the rest of the song is better than a hard change.
                releasePrebuffered()
                return mixInto(pair)
            }
            automixDebugInfo.value = automixDebugInfo.value?.copy(triggerTimeMs = startMs.toLong())
            mixOutlook.update { it.copy(plan = plan.copy(outStartMs = startMs)) }
        }
    }

    /** While the lines inside the sound do the mixing: waits for the end, or ends it early. */
    private suspend fun waitForMixEnd(mix: MixPlan) {
        var left = mix.lengthMs / player.playbackParameters.speed + 400
        var last = android.os.SystemClock.elapsedRealtime()
        var heard = 0L
        while (left > 0 && !mixCutShort) {
            delay(40)
            val now = android.os.SystemClock.elapsedRealtime()
            if (player.isPlaying) { left -= now - last; heard += now - last }
            last = now
            fadingPlayer?.volume = player.volume
            if (heard > 3_000) {
                heard = 0
                val t = System.nanoTime() / 1000
                val old = fadingPlayer?.let { mixSounds[it] }?.songAt(t)
                val new = mixSounds[player]?.songAt(t)
                if (old != null && new != null) {
                    // How late each song is against what was planned
                    val oldLate = (t - mixHeardUs) / 1000.0 - (old / 1000.0 - mix.outStartMs) / mix.outSpeed
                    val newLate = (t - mixHeardUs) / 1000.0 - (new / 1000.0 - mix.inStartMs) / mix.inSpeed
                    Timber.tag("Mix").d(
                        "beats are %.1f ms apart (old %.1f ms late, new %.1f; exact clock: %b), speeds %.3f and %.3f, %d bars",
                        oldLate - newLate, oldLate, newLate, fadingPlayer?.let { mixSounds[it] }?.clockExact == true && mixSounds[player]?.clockExact == true, mix.outSpeed, mix.inSpeed, mix.bars,
                    )
                }
            }
        }
        mixSounds[player]?.precise = false
        if (mixCutShort) {
            val from = fadingPlayer?.volume ?: 0f
            for (i in 9 downTo 0) { fadingPlayer?.volume = from * i / 10; delay(20) }
        }
    }

    private fun isNextItemGapless(): Boolean {
        val currentMediaItem = player.currentMediaItem ?: return false
        if (currentMediaItem.mediaId.isLocalMediaId()) {
            return false // Allow crossfade/automix for local media
        }
        val current = currentMediaItem.mediaMetadata
        val nextIndex = player.nextMediaItemIndex
        if (nextIndex == C.INDEX_UNSET) return false
        val next = player.getMediaItemAt(nextIndex).mediaMetadata
        return current.albumTitle != null && current.albumTitle == next.albumTitle
    }

    private fun releasePrebuffered() {
        val pb = prebuffered ?: return
        prebuffered = null
        mixSounds.remove(pb.player)
        playerSilenceProcessors.remove(pb.player)
        try {
            pb.player.removeListener(secondaryPlayerListener)
            pb.player.stop()
            pb.player.clearMediaItems()
            pb.player.release()
        } catch (e: Exception) {
            Timber.tag(TAG).d(e, "Failed to release prebuffered crossfade player")
        }
    }

    /**
     * Builds and prepares the secondary player ahead of the actual trigger, muted and not
     * yet playing, so the blend doesn't have to cold-start a fresh decode/buffer right when
     * it needs to be audible. Adopted by [startCrossfade] if it's still valid by then.
     *
     * @param onBeat the song stays silent when it plays, until it is told to begin
     */
    private fun prebufferSecondaryPlayer(startMs: Long, keepSpeed: Boolean, onBeat: Boolean = false): ExoPlayer? {
        if (isCrossfading.value || secondaryPlayer != null || prebuffered != null) return null

        val targetIndex = if (cachedRepeatMode == REPEAT_MODE_ONE) {
            player.currentMediaItemIndex
        } else {
            player.nextMediaItemIndex
        }
        if (targetIndex == C.INDEX_UNSET) return null
        val targetMediaId = player.getMediaItemAt(targetIndex).mediaId

        val secPlayer = createExoPlayer()
        secPlayer.addListener(secondaryPlayerListener)
        if (onBeat) mixSounds[secPlayer]?.waitForBegin()

        val itemCount = player.mediaItemCount
        val items = mutableListOf<MediaItem>()
        for (i in 0 until itemCount) items.add(player.getMediaItemAt(i))
        secPlayer.setMediaItems(items)

        secPlayer.seekTo(targetIndex, startMs)
        if (keepSpeed) {
            val base = try { player.playbackParameters } catch (e: Exception) { PlaybackParameters.DEFAULT }
            if (base != PlaybackParameters.DEFAULT) secPlayer.playbackParameters = base
        }
        secPlayer.volume = 0f
        secPlayer.repeatMode = cachedRepeatMode
        // The songs to come stay in the order in which their mixes are being prepared.
        if (keepsShuffleOrder(onBeat) && player.shuffleModeEnabled) {
            secPlayer.setShuffleOrder(androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder(shuffledIndices(), kotlin.random.Random.nextLong()))
        }
        secPlayer.shuffleModeEnabled = cachedShuffleEnabled
        secPlayer.prepare() // playWhenReady left false: buffers ahead without playing.

        prebuffered = PrebufferedTransition(secPlayer, targetMediaId)
        return secPlayer
    }

    private fun keepsShuffleOrder(onBeat: Boolean) = onBeat || playlistMixOn.value

    private fun shuffledIndices(): IntArray {
        val timeline = player.currentTimeline
        val order = ArrayList<Int>(timeline.windowCount)
        var index = timeline.getFirstWindowIndex(true)
        while (index != C.INDEX_UNSET) {
            order += index
            index = timeline.getNextWindowIndex(index, REPEAT_MODE_OFF, true)
        }
        return order.toIntArray()
    }

    private fun startCrossfade(fade: FadeStart) {
        if (isCrossfading.value) return

        val savedRepeatMode = runBlocking { dataStore.get(RepeatModeKey, REPEAT_MODE_OFF) }
        val savedShuffleEnabled = runBlocking { dataStore.get(ShuffleModeKey, false) }

        val targetIndex = if (savedRepeatMode == REPEAT_MODE_ONE) {
            player.currentMediaItemIndex
        } else {
            player.nextMediaItemIndex
        }
        if (targetIndex == C.INDEX_UNSET) return
        val targetMediaId = player.getMediaItemAt(targetIndex).mediaId

        activeMix = null
        if (prebuffered?.targetMediaId != targetMediaId) {
            releasePrebuffered() // stale — buffered for a track that's no longer next.
            prebufferSecondaryPlayer(fade.incomingStartMs, keepSpeed = fade.isMix)
        }
        val secPlayer = prebuffered?.player ?: return
        // Going over to a player that has already given up would stop the music. This one plays its song
        // to the end instead, and loads the next one itself, with all the tries that belong to it.
        if (secPlayer.playerError != null) return releasePrebuffered()
        prebuffered = null

        secondaryPlayer = secPlayer
        secPlayer.playWhenReady = true

        performCrossfadeSwap(fade.lengthMs)

        if (savedShuffleEnabled && !keepsShuffleOrder(false)) {
            val shufflePlaylistFirst = dataStore.get(ShufflePlaylistFirstKey, false)
            applyShuffleOrder(player.currentMediaItemIndex, player.mediaItemCount, shufflePlaylistFirst)
        }
    }

    private fun performCrossfadeSwap(lengthMs: Long) {
        isCrossfading.value = true
        isAutomixing.value = activeMix != null
        if (activeMix != null) {
            automixDebugInfo.value = automixDebugInfo.value?.copy(status = "automixing now")
        }
        mixOutlook.update { if (it.plan != null) it.copy(state = MixOutlook.State.RUNNING) else it }
        val nextPlayer = secondaryPlayer ?: return
        val currentPlayer = player

        fadingPlayer = currentPlayer
        player = nextPlayer
        _playerFlow.value = player
        secondaryPlayer = null

        // The outgoing player keeps its full playlist and keeps advancing in real time
        // while it fades out. If it reaches its own natural end before cleanupCrossfade
        // stops it (trigger-time math off, or the fade loop lagging behind due to a
        // scheduling hiccup), it would auto-advance on its own — playing the next track
        // a second time, or wrapping to track 1 on repeat-all. Truncate its playlist so
        // it has nowhere to advance to; worst case it just stops.
        try {
            val idx = currentPlayer.currentMediaItemIndex
            if (idx != C.INDEX_UNSET && idx + 1 < currentPlayer.mediaItemCount) {
                currentPlayer.removeMediaItems(idx + 1, currentPlayer.mediaItemCount)
            }
            currentPlayer.repeatMode = REPEAT_MODE_OFF
        } catch (e: Exception) {
            Timber.tag(TAG).d(e, "Failed to truncate fading player's playlist")
        }

        fadingPlayer?.removeListener(this)
        fadingPlayer?.removeListener(sleepTimer)

        
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isCrossfading.value && fadingPlayer != null) {
                    try {
                        if (isPlaying) {
                            fadingPlayer?.play()
                        } else {
                            fadingPlayer?.pause()
                        }
                    } catch (e: Exception) {
                        Timber.tag(TAG).e(e, "Error syncing fadingPlayer play state")
                    }
                } else {
                    player.removeListener(this)
                }
            }
        })

        nextPlayer.removeListener(secondaryPlayerListener)
        nextPlayer.addListener(this)
        nextPlayer.addListener(sleepTimer)

        sleepTimer.player = player

        try {
            (mediaSession as MediaSession).player = player
        } catch (e: Exception) {
            timber.log.Timber.e(e, "Failed to swap player in MediaSession")
        }

        // The crossfade swap moves playback to a brand-new ExoPlayer with its own
        // audio session id, but this player's listener was attached after the
        // seek/prepare already happened, so no EVENT_MEDIA_ITEM_TRANSITION fires for
        // it. Without this, the LoudnessEnhancer and system-EQ session stay bound to
        // the outgoing (soon-to-be-released) session, so the incoming track plays
        // without normalization/EQ.
        currentMediaMetadata.value = player.currentMetadata
        val oldSessionId = fadingPlayer?.audioSessionId
        // Keep the current enhancer (still bound to the outgoing session) alive and attached
        // through the fade instead of releasing it, so the outgoing track stays normalized
        // while it fades out. A fresh enhancer for the incoming session is created below.
        // cleanupCrossfade releases this once the fade is done.
        try {
            fadingLoudnessEnhancer?.release()
        } catch (e: Exception) {
            Timber.tag(TAG).d(e, "Failed releasing stale fading enhancer")
        }
        fadingLoudnessEnhancer = loudnessEnhancer
        loudnessEnhancer = null
        if (isAudioEffectSessionOpened) {
            if (oldSessionId != null && oldSessionId != C.AUDIO_SESSION_ID_UNSET && oldSessionId > 0) {
                sendBroadcast(
                    Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION).apply {
                        putExtra(AudioEffect.EXTRA_AUDIO_SESSION, oldSessionId)
                        putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
                    },
                )
            }
            isAudioEffectSessionOpened = false
            openAudioEffectSession()
        } else {
            setupLoudnessEnhancer()
        }

        crossfadeJob = scope.launch {
            activeMix?.let { mix ->
                try {
                    waitForMixEnd(mix)
                } finally {
                    cleanupCrossfade()
                    activeMix = null
                }
                return@launch
            }
            val duration = lengthMs
            // Fine-grained ramp: aim for ~15ms per volume step so each gain increment is
            // below the threshold of audibility. Coarse steps (the old 100ms) make the fade
            // a stepped "zipper"/click; at 15ms the ramp sounds continuous. Volume writes are
            // near-free, so the extra steps cost nothing meaningful.
            val steps = (duration / 15L).toInt().coerceIn(50, 800)
            val stepTime = duration / steps
            val startVolume = try { fadingPlayer?.volume ?: 1f } catch (e: Exception) { 1f }

            // Equal-power curve: sin/cos gains keep combined signal energy ~constant
            // through the blend, so linearly summing two tracks doesn't dip in
            // perceived loudness at the midpoint the way linear/smoothstep gain does.
            fun equalPowerIn(edge0: Float, edge1: Float, x: Float): Float {
                val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
                return kotlin.math.sin(t * (Math.PI / 2.0).toFloat())
            }
            fun equalPowerOut(edge0: Float, edge1: Float, x: Float): Float {
                val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
                return kotlin.math.cos(t * (Math.PI / 2.0).toFloat())
            }

            try {
                for (i in 0..steps) {
                    if (!isActive) break

                    while (!player.isPlaying && isActive) {
                        delay(100)
                    }

                    val progress = i / steps.toFloat()
                    // Fade-out then fade-in with a gentle dip: the outgoing track drops away
                    // over the first ~60% of the blend, the incoming rises over the last ~60%,
                    // so they overlap only through the middle where both sit well below full.
                    // Old track leaves, new one arrives — no sudden level match, no boost.
                    // Both curves are cosine/sine eased, so the ramp stays click-free.
                    val fadeOut = equalPowerOut(0f, 0.6f, progress)
                    val fadeIn = equalPowerIn(0.4f, 1f, progress)

                    try {
                        player.volume = startVolume * fadeIn
                        fadingPlayer?.volume = startVolume * fadeOut
                    } catch (e: Exception) { break }

                    delay(stepTime)
                }
            } finally {
                try {
                    fadingPlayer?.volume = 0f
                    player.volume = startVolume
                } catch (e: Exception) {
                    Timber.tag(TAG).d(e, "Crossfade volume reset skipped, player likely released")
                }
                cleanupCrossfade()
            }
        }
    }

    private fun cleanupCrossfade() {
        try {
            fadingLoudnessEnhancer?.release()
        } catch (e: Exception) {
            Timber.tag(TAG).d(e, "Failed releasing fading enhancer")
        } finally {
            fadingLoudnessEnhancer = null
        }
        fadingPlayer?.let { mixSounds.remove(it) }
        fadingPlayer?.stop()
        fadingPlayer?.clearMediaItems()
        fadingPlayer?.release()
        fadingPlayer = null
        isCrossfading.value = false
        isAutomixing.value = false
        sleepTimer.notifySongTransition()
        // The new song has been playing for a while, so no event of its own will plan its end.
        scheduleCrossfade()
    }

    companion object {
        const val ROOT = "root"
        const val SONG = "song"
        const val ARTIST = "artist"
        const val ALBUM = "album"
        const val PLAYLIST = "playlist"
        const val YOUTUBE_PLAYLIST = "youtube_playlist"
        const val SEARCH = "search"
        const val SHUFFLE_ACTION = "__shuffle__"

        const val CHANNEL_ID = "music_channel_01"
        const val NOTIFICATION_ID = 888
        const val ERROR_CODE_NO_STREAM = 1000001
        const val CHUNK_LENGTH = 512 * 1024L
        const val PERSISTENT_QUEUE_FILE = "persistent_queue.data"
        const val PERSISTENT_AUTOMIX_FILE = "persistent_automix.data"
        /** How far ahead of the crossfade trigger to start buffering the incoming track. */
        const val PREBUFFER_LEAD_MS = 3000L
        /** Before a mix on the beat: when the next song is loaded, when it starts to run silently,
         *  and when its first sample is set. The last must be longer than the sound the phone keeps ready. */
        private const val MIX_PREPARE_MS = 25_000.0
        /** How many songs after the one that plays are read for mixing on any connection. */
        private const val MIX_READ_AHEAD = 3
        private const val MIX_START_MS = 9_000.0
        private const val MIX_DECIDE_MS = 2_000.0

        /** How long to wait after the next song could not be loaded. */
        private const val MIX_AGAIN_MS = 2_000L
        /** How soon after a jump a mix made by hand can begin, when the next song is loaded right away. */
        private const val MIX_JOIN_MS = 6_000.0
        const val PERSISTENT_PLAYER_STATE_FILE = "persistent_player_state.data"
        const val MAX_CONSECUTIVE_ERR = 5
        const val MAX_RETRY_COUNT = 10
        
        private const val MAX_GAIN_MB = 300 
        private const val MIN_GAIN_MB = -1500 

        private const val TAG = "MusicService"

        @Volatile
        var isRunning = false
            private set
    }

    private var preloadJob: kotlinx.coroutines.Job? = null
    private var preloadedMediaIds = emptyList<String>()

    private fun preloadUpcomingItems(onlyIfChanged: Boolean = false) {
        val preloadEnabled = cachedPreloadEnabled
        if (!preloadEnabled) return

        val preloadLimit = cachedPreloadLimit
        val preloadLyrics = cachedPreloadLyrics

        val currentIndex = player.currentMediaItemIndex
        if (currentIndex == androidx.media3.common.C.INDEX_UNSET) return

        val upcomingMediaIds = upcomingIndices(player.currentTimeline, currentIndex, preloadLimit, player.shuffleModeEnabled)
            .map { player.getMediaItemAt(it).mediaId }
        if (upcomingMediaIds.isEmpty()) return
        if (onlyIfChanged && upcomingMediaIds == preloadedMediaIds) return
        preloadedMediaIds = upcomingMediaIds

        preloadJob?.cancel()
        preloadJob = scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            for (mediaId in upcomingMediaIds) {

                val isFullyDownloaded = downloadCache.getCachedSpans(mediaId).isNotEmpty()
                if (!mediaId.isLocalMediaId() && !songUrlCache.containsKey("${mediaId}_${audioQuality.name}") && !isFullyDownloaded) {
                    Timber.tag(TAG).d("Preloading stream for $mediaId")
                    kotlin.runCatching {
                        val dbSong = database.song(mediaId).firstOrNull()
                        val knownArtist = dbSong?.artists?.joinToString(separator = ", ") { artist -> artist.name }?.replace(" - Topic", "")
                        
                        val playbackData = hyro.music.bish4l.utils.YTPlayerUtils.playerResponseForPlayback(
                            videoId = mediaId,
                            audioQuality = audioQuality,
                            connectivityManager = connectivityManager
                        )

                        playbackData.getOrNull()?.let { data ->
                            val streamUrl = data.streamUrl
                            StreamUrlCache.put(mediaId, audioQuality.name, streamUrl, data.streamExpiresInSeconds.toLong())
                            songUrlCache["${mediaId}_${audioQuality.name}"] = Pair(streamUrl, System.currentTimeMillis() + data.streamExpiresInSeconds * 1000L)
                            Timber.tag(TAG).d("Preloaded stream for $mediaId")

                            // Pre-cache first ~15 seconds into SimpleCache (playerCache)
                            val isMetered = connectivityManager.isActiveNetworkMetered
                            val isNetworkOk = isCurrentlyConnected()
                            if (isNetworkOk && !isMetered) {
                                val prefetchLength = 300 * 1024L
                                val cacheDataSpec = androidx.media3.datasource.DataSpec.Builder()
                                    .setUri(streamUrl.toUri())
                                    .setKey(mediaId)
                                    .setPosition(0)
                                    .setLength(prefetchLength)
                                    .build()
                                val cacheWriter = androidx.media3.datasource.cache.CacheWriter(
                                    createCacheDataSource().createDataSource(),
                                    cacheDataSpec,
                                    null,
                                    null
                                )
                                runCatching {
                                    if (savedSoundGuard.start(mediaId, streamUrl)) {
                                        try {
                                            cacheWriter.cache()
                                        } finally {
                                            savedSoundGuard.stop(mediaId)
                                        }
                                        Timber.tag(TAG).d("Pre-cached first 15s ($prefetchLength bytes) for $mediaId into playerCache")
                                    }
                                }
                            }
                        }
                    }
                }

                if (preloadLyrics) {
                    val dbLyrics = database.lyrics(mediaId).firstOrNull()
                    if (dbLyrics == null) {
                        Timber.tag(TAG).d("Preloading lyrics for $mediaId")
                        val dbSong = database.song(mediaId).firstOrNull()
                        if (dbSong != null) {
                            kotlin.runCatching {
                                val metadata = hyro.music.bish4l.models.MediaMetadata(
                                    id = dbSong.song.id,
                                    title = dbSong.song.title,
                                    artists = dbSong.artists.map { artist -> hyro.music.bish4l.models.MediaMetadata.Artist(artist.id, artist.name) },
                                    duration = dbSong.song.duration,
                                    thumbnailUrl = dbSong.thumbnailUrl
                                )
                                val lyricsResult = lyricsHelper.getLyrics(metadata)
                                database.query {
                                    upsert(hyro.music.bish4l.db.entities.LyricsEntity(id = mediaId, lyrics = lyricsResult.lyrics ?: ""))
                                }
                                Timber.tag(TAG).d("Preloaded lyrics for $mediaId")
                            }
                        }
                    }
                }
            }
        }
    }

    private fun checkAndSubmitListenBrainzFinished() {
        listenBrainzCurrentMediaId?.let { mediaId ->
            val startTs = listenBrainzCurrentStartTs
            if (startTs > 0) {
                scope.launch {
                    val mediaMetadata = player.mediaItems.find { it.mediaId == mediaId }?.metadata
                    val dbSong = if (mediaMetadata == null) database.song(mediaId).firstOrNull() else null
                    
                    val title = mediaMetadata?.title ?: dbSong?.song?.title ?: return@launch
                    val artistNames = mediaMetadata?.artists?.joinToString(" & ") { it.name } 
                        ?: dbSong?.artists?.joinToString(" & ") { it.name } ?: ""
                    val releaseName = mediaMetadata?.album?.title ?: dbSong?.album?.title ?: ""
                    val durationMs = mediaMetadata?.duration?.takeIf { it != -1 }?.times(1000L) 
                        ?: dbSong?.song?.duration?.takeIf { it != -1 }?.times(1000L) ?: 0L

                    updateListenBrainz(title, artistNames, releaseName, durationMs, isFinished = true, startMs = startTs, endMs = System.currentTimeMillis())
                }
            }
        }
        listenBrainzCurrentStartTs = 0L
        listenBrainzCurrentMediaId = null
    }

    private fun checkAndSubmitListenBrainzPlayingNow(mediaId: String) {
        scope.launch {
            val mediaMetadata = player.mediaItems.find { it.mediaId == mediaId }?.metadata
            val dbSong = if (mediaMetadata == null) database.song(mediaId).firstOrNull() else null
            
            val title = mediaMetadata?.title ?: dbSong?.song?.title ?: return@launch
            val artistNames = mediaMetadata?.artists?.joinToString(" & ") { it.name } 
                ?: dbSong?.artists?.joinToString(" & ") { it.name } ?: ""
            val releaseName = mediaMetadata?.album?.title ?: dbSong?.album?.title ?: ""
            val durationMs = mediaMetadata?.duration?.takeIf { it != -1 }?.times(1000L) 
                ?: dbSong?.song?.duration?.takeIf { it != -1 }?.times(1000L) ?: 0L

            updateListenBrainz(title, artistNames, releaseName, durationMs, isFinished = false)
        }
    }
}
