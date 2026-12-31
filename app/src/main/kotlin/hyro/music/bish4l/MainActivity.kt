

package hyro.music.bish4l
import hyro.music.bish4l.recognition.findRecognizedSong
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.filterNotNull
import hyro.music.bish4l.recognition.RecognitionForegroundService
import hyro.music.bish4l.ui.component.pageInk
import hyro.music.bish4l.ui.component.frosted
import hyro.music.bish4l.ui.component.clickableWithBounds
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarDuration
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import hyro.music.bish4l.R
import hyro.music.bish4l.BuildConfig
import hyro.music.bish4l.ui.component.AppFloatingNavBar
import hyro.music.bish4l.ui.component.floatingtabbar.rememberFloatingTabBarScrollConnection
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll

import android.Manifest
import android.annotation.SuppressLint
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.first
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.Button

import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.layout.layout
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import hyro.music.bish4l.ui.component.backdrop.backdrops.rememberLayerBackdrop
import hyro.music.bish4l.ui.component.backdrop.backdrops.layerBackdrop
import hyro.music.bish4l.ui.component.BottomBarFade
import hyro.music.bish4l.ui.component.LocalAppBackdrop
import hyro.music.bish4l.ui.component.liquidGlass
import hyro.music.bish4l.ui.component.GlassEffectConfig
import hyro.music.bish4l.ui.component.LocalHazeState
import hyro.music.bish4l.ui.component.LocalInsideHazeSource
import hyro.music.bish4l.ui.component.LocalGlassEffectConfig
import hyro.music.bish4l.ui.utils.LocalPerformanceProfile
import hyro.music.bish4l.ui.utils.rememberPerformanceProfile
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalView
import android.view.HapticFeedbackConstants
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.util.fastAny
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.coroutineScope
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.toBitmap
import com.music.innertube.YouTube
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint
import hyro.music.bish4l.constants.AppBarHeight
import hyro.music.bish4l.constants.AiRecommendationsKey
import hyro.music.bish4l.constants.AppLanguageKey
import hyro.music.bish4l.constants.DarkModeKey
import hyro.music.bish4l.constants.DefaultOpenTabKey
import hyro.music.bish4l.constants.DisableScreenshotKey
import hyro.music.bish4l.constants.DynamicThemeKey
import hyro.music.bish4l.constants.EnableHighRefreshRateKey
import hyro.music.bish4l.ui.utils.FASTEST_REFRESH_RATE
import hyro.music.bish4l.ui.utils.modesAtThisResolution
import hyro.music.bish4l.ui.utils.wantedRefreshRate
import hyro.music.bish4l.constants.MiniPlayerHeight
import hyro.music.bish4l.constants.NavigationBarAnimationSpec
import hyro.music.bish4l.constants.NavigationBarHeight
import hyro.music.bish4l.app.updater.checkForUpdate
import hyro.music.bish4l.app.updater.getAutoUpdateCheckSetting
import hyro.music.bish4l.app.updater.isNewerVersion
import hyro.music.bish4l.app.updater.saveUpdateAvailableState
import hyro.music.bish4l.app.updater.getUpdateNotificationsSetting
import android.util.Log
import androidx.compose.ui.platform.LocalContext
import hyro.music.bish4l.constants.PauseListenHistoryKey
import hyro.music.bish4l.constants.PauseSearchHistoryKey
import hyro.music.bish4l.constants.PureBlackKey
import hyro.music.bish4l.constants.SYSTEM_DEFAULT
import hyro.music.bish4l.constants.SelectedThemeColorKey
import hyro.music.bish4l.constants.StopMusicOnTaskClearKey
import hyro.music.bish4l.constants.UseNewMiniPlayerDesignKey
import hyro.music.bish4l.constants.*
import hyro.music.bish4l.ui.component.shimmer.getShimmerTheme
import hyro.music.bish4l.db.MusicDatabase
import hyro.music.bish4l.db.entities.SearchHistory
import hyro.music.bish4l.extensions.toEnum
import hyro.music.bish4l.models.toMediaMetadata
import hyro.music.bish4l.playback.DownloadUtil
import hyro.music.bish4l.playback.MusicService
import hyro.music.bish4l.playback.MusicService.MusicBinder
import hyro.music.bish4l.playback.PlayerConnection
import hyro.music.bish4l.playback.queues.YouTubeQueue
import hyro.music.bish4l.ui.component.*
import hyro.music.bish4l.ui.menu.YouTubeSongMenu
import hyro.music.bish4l.ui.player.BottomSheetPlayer
import hyro.music.bish4l.ui.screens.Screens
import hyro.music.bish4l.ui.screens.SettingDialoge

import hyro.music.bish4l.ui.screens.navigationBuilder
import hyro.music.bish4l.ui.screens.settings.DarkMode
import hyro.music.bish4l.ui.screens.settings.NavigationTab
import hyro.music.bish4l.ui.theme.ColorSaver
import hyro.music.bish4l.ui.theme.DefaultThemeColor
import hyro.music.bish4l.ui.theme.HyroTheme
import hyro.music.bish4l.ui.theme.extractThemeColor
import hyro.music.bish4l.ui.utils.appBarScrollBehavior
import hyro.music.bish4l.ui.utils.resetHeightOffset
import hyro.music.bish4l.utils.SyncUtils
import hyro.music.bish4l.utils.dataStore
import hyro.music.bish4l.utils.get
import hyro.music.bish4l.utils.rememberEnumPreference
import hyro.music.bish4l.utils.rememberPreference
import hyro.music.bish4l.utils.reportException
import hyro.music.bish4l.utils.setAppLocale
import hyro.music.bish4l.viewmodels.HomeViewModel
import com.valentinilk.shimmer.LocalShimmerTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import javax.inject.Inject

/** Tabs with their name and the account button at the top. Home and Search have a top of their own. */
private val TitledTabs = listOf(Screens.Explore, Screens.Radio, Screens.Library)

@Suppress("DEPRECATION", "ASSIGNED_BUT_NEVER_ACCESSED_VARIABLE")
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    companion object {
        const val ACTION_SEARCH = "hyro.music.bish4l.action.SEARCH"
        const val ACTION_LIBRARY = "hyro.music.bish4l.action.LIBRARY"
        const val ACTION_RECOGNITION = "hyro.music.bish4l.action.RECOGNITION"
        const val ACTION_UPDATE = "hyro.music.bish4l.action.UPDATE"
        const val EXTRA_AUTO_START_RECOGNITION = "auto_start_recognition"
    }

    @Inject
    lateinit var database: MusicDatabase

    @Inject
    lateinit var downloadUtil: DownloadUtil

    @Inject
    lateinit var syncUtils: SyncUtils

    @Inject
    lateinit var listenTogetherManager: hyro.music.bish4l.listentogether.ListenTogetherManager

    private lateinit var navController: NavHostController
    private var pendingIntent: Intent? = null
    private var pendingInviteRoomCode by mutableStateOf<String?>(null)

    /** The player opens by itself as soon as this song is in it. */
    private var openPlayerFor by mutableStateOf<String?>(null)

    private var playerConnection by mutableStateOf<PlayerConnection?>(null)

    // One PlayerConnection per activity instance. It registers itself as a listener on the
    // service's player, which outlives activities, and holds this activity as its context, so
    // it must be disposed before the activity goes away: otherwise every recreation (rotation)
    // leaves the old activity reachable from the player. The service is bound in onStart and
    // unbound in onStop; rebinding to the same service reuses the existing connection.
    // Google Play in-app updates; inactive unless Google Play installed the app.
    private val playUpdates = hyro.music.bish4l.app.updater.PlayInAppUpdates(this)

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service !is MusicBinder) return
            if (playerConnection?.service === service.service) return
            releasePlayerConnection()
            try {
                playerConnection = PlayerConnection(this@MainActivity, service, database, lifecycleScope)
                listenTogetherManager.setPlayerConnection(playerConnection)
                Timber.tag("MainActivity").d("PlayerConnection created successfully")
            } catch (e: Exception) {
                Timber.tag("MainActivity").e(e, "Failed to create PlayerConnection")

                lifecycleScope.launch {
                    delay(500)
                    if (playerConnection != null) return@launch
                    try {
                        playerConnection = PlayerConnection(this@MainActivity, service, database, lifecycleScope)
                        listenTogetherManager.setPlayerConnection(playerConnection)
                    } catch (e2: Exception) {
                        Timber.tag("MainActivity").e(e2, "Failed to create PlayerConnection on retry")
                    }
                }
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            releasePlayerConnection()
        }
    }

    private fun releasePlayerConnection() {
        listenTogetherManager.setPlayerConnection(null)
        playerConnection?.dispose()
        playerConnection = null
    }

    /**
     * Linked devices, while this screen is visible: once a minute, keeps "Last active" fresh,
     * signs out if another device logged this phone out, fetches the library from YouTube Music
     * when another device changed it, and looks for a song to continue. Library changes made here
     * tell the other devices, a few seconds after they settle.
     */
    @OptIn(kotlinx.coroutines.FlowPreview::class)
    private fun watchLinkedDevices() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    runCatching {
                        withContext(Dispatchers.IO) { hyro.music.bish4l.utils.DesktopLink.onAppVisible(applicationContext) }
                        val player = playerConnection?.player
                        val current = player?.currentMediaItem?.mediaId
                        val playing = player?.isPlaying == true
                        val changed = withContext(Dispatchers.IO) { hyro.music.bish4l.utils.DesktopLink.lookAround(applicationContext, current, playing) }
                        if (changed) {
                            hyro.music.bish4l.utils.DesktopLink.pullingUntil = System.currentTimeMillis() + 90_000
                            syncUtils.syncLikedSongs()
                            syncUtils.syncSavedPlaylists()
                        }
                    }
                    delay(60_000)
                }
            }
        }
        lifecycleScope.launch(Dispatchers.IO) {
            kotlinx.coroutines.flow.combine(
                database.likedSongsByRowIdAsc().map { songs -> songs.map { it.id } },
                database.playlistsByCreateDateAsc().map { lists -> lists.map { "${it.playlist.id}/${it.playlist.name}/${it.songCount}" } },
            ) { liked, playlists -> liked to playlists }
                .distinctUntilChanged().drop(1).debounce(5_000)
                .collect { runCatching { hyro.music.bish4l.utils.DesktopLink.markLibrary(applicationContext) } }
        }
    }

    override fun onStart() {
        super.onStart()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                // Onboarding has its own step for this. Only people who finished it before that step existed are asked here.
                lifecycle.coroutineScope.launch {
                    val prefs = dataStore.data.first()
                    if (prefs[OnboardingCompletedKey] == true && prefs[OnboardingAskedNotificationsKey] != true) {
                        ActivityCompat.requestPermissions(this@MainActivity, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1000)
                    }
                }
            }
        }




        bindService(
            Intent(this, MusicService::class.java),
            serviceConnection,
            BIND_AUTO_CREATE
        )
    }

    override fun onStop() {
        unbindService(serviceConnection)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        playUpdates.onResume()
    }

    override fun onDestroy() {
        playUpdates.dispose()
        super.onDestroy()
        if (dataStore.get(StopMusicOnTaskClearKey, true) &&
            playerConnection?.isPlaying?.value == true &&
            isFinishing
        ) {
            try {
                stopService(Intent(this, MusicService::class.java))
            } catch (e: Exception) {
                Timber.e(e, "Failed to stop MusicService in onDestroy")
            }
        }
        // Covers rotation and any other recreation, not only finishing.
        releasePlayerConnection()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (::navController.isInitialized) {
            handleDeepLinkIntent(intent, navController)
            handleRecognitionIntent(intent, navController)
            handleAssistantSearchIntent(intent, navController)
            handleUpdateIntent(intent, navController)
        } else {
            pendingIntent = intent
        }
    }

    private var isPlaying = false

    override fun startForegroundService(service: Intent): android.content.ComponentName? {
        return try {
            super.startForegroundService(service)
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is android.app.ForegroundServiceStartNotAllowedException) {
                Timber.e(e, "Suppressed ForegroundServiceStartNotAllowedException in MainActivity")
                null
            } else {
                throw e
            }
        }
    }

    /**
     * In a Listen Together room, Back on the first screen acts like Home. Opened from an invite link,
     * the system would finish the activity instead: the music stops and the room loses its player.
     * Added first and without a lifecycle owner, so every other Back handler goes before it.
     */
    private fun stayInRoomOnBack() {
        val goHome = object : androidx.activity.OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                moveTaskToBack(true)
            }
        }
        onBackPressedDispatcher.addCallback(goHome)
        lifecycleScope.launch {
            listenTogetherManager.roomState.collect { goHome.isEnabled = it.phase == hyro.music.link.together.RoomPhase.IN_ROOM }
        }
    }

    private var isAppReady = false

    @SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        val splashScreen = installSplashScreen()
        splashScreen.setKeepOnScreenCondition { !isAppReady }
        super.onCreate(savedInstanceState)
        // After super.onCreate: the database and sync helpers are injected there.
        watchLinkedDevices()
        stayInRoomOnBack()
        // Compile the glass shaders off the main thread while the splash is up, so the first
        // composition already knows whether lens refraction and the highlight can be used.
        lifecycleScope.launch(Dispatchers.Default) { hyro.music.bish4l.ui.utils.GlassDiagnostics.probe() }
        if (savedInstanceState == null) playUpdates.checkForUpdate()
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_LTR
        WindowCompat.setDecorFitsSystemWindows(window, false)

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            val locale = dataStore[AppLanguageKey]
                ?.takeUnless { it == SYSTEM_DEFAULT }
                ?.let { Locale.forLanguageTag(it) }
                ?: Locale.getDefault()
            setAppLocale(this, locale)
        }

        if (java.io.File(filesDir, "clear_export_state").exists()) {
            lifecycleScope.launch {
                dataStore.edit { preferences ->
                    preferences.remove(hyro.music.bish4l.constants.ExportingSongIdsKey)
                    preferences.remove(hyro.music.bish4l.constants.ExportedSongIdsKey)
                    preferences.remove(hyro.music.bish4l.constants.ExportProgressKey)
                }
                java.io.File(filesDir, "clear_export_state").delete()
            }
        }

        lifecycleScope.launch {
            dataStore.data
                .map { (try { it[DisableScreenshotKey] } catch(e: Exception) { null }) ?: false }
                .distinctUntilChanged()
                .collectLatest {
                    if (it) {
                        window.setFlags(
                            WindowManager.LayoutParams.FLAG_SECURE,
                            WindowManager.LayoutParams.FLAG_SECURE,
                        )
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }
        }

        lifecycleScope.launch {
            dataStore.data
                .map { (try { it[AiRecommendationsKey] } catch(e: Exception) { null }) ?: false }
                .distinctUntilChanged()
                .collectLatest { enabled ->
                    val workManager = androidx.work.WorkManager.getInstance(this@MainActivity)
                    if (enabled) {
                        val request = androidx.work.PeriodicWorkRequestBuilder<hyro.music.bish4l.ai.AiRecommendationWorker>(1, java.util.concurrent.TimeUnit.DAYS)
                            .setConstraints(androidx.work.Constraints.Builder().setRequiredNetworkType(androidx.work.NetworkType.CONNECTED).build())
                            .build()
                        workManager.enqueueUniquePeriodicWork(
                            "AiRecommendationWorker",
                            androidx.work.ExistingPeriodicWorkPolicy.KEEP,
                            request
                        )
                    } else {
                        workManager.cancelUniqueWork("AiRecommendationWorker")
                    }
                }
        }

        val isFreshAppSession = savedInstanceState == null
        if (isFreshAppSession) {
            hyro.music.bish4l.app.updater.UpdateManager.resetSessionDismissal()
        }

        setContent {
            HyroApp(
                playerConnection = playerConnection,
                database = database,
                downloadUtil = downloadUtil,
                syncUtils = syncUtils,
                isFreshAppSession = isFreshAppSession,
            )
        }
    }

    @SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
    @OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    private fun HyroApp(
        playerConnection: PlayerConnection?,
        database: MusicDatabase,
        downloadUtil: DownloadUtil,
        syncUtils: SyncUtils,
        isFreshAppSession: Boolean = true,
    ) {
        val enableDynamicTheme by rememberPreference(DynamicThemeKey, defaultValue = true)
        val enableHighRefreshRate by rememberPreference(EnableHighRefreshRateKey, defaultValue = true)
        val performanceProfile = rememberPerformanceProfile(highRefreshRateEnabled = enableHighRefreshRate)
        val context = LocalContext.current
        val updateState by hyro.music.bish4l.app.updater.UpdateManager.updateState.collectAsState()
        val dismissedVersionInSession by hyro.music.bish4l.app.updater.UpdateManager.dismissedVersionCodeInSession.collectAsState()
        val lifecycleOwner = LocalLifecycleOwner.current
        val latestUpdateState by rememberUpdatedState(updateState)

        var lookedForUpdate by remember { mutableStateOf(false) }

        LaunchedEffect(Unit) {
            isAppReady = true
            if (isFreshAppSession) hyro.music.bish4l.utils.RemoteFlags.refresh(context)
            hyro.music.bish4l.app.updater.UpdateManager.checkOnLaunch(context, forceRefresh = isFreshAppSession)
            lookedForUpdate = true
            hyro.music.bish4l.app.updater.UpdateManager.scheduleBackgroundChecks(context)
        }

        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    hyro.music.bish4l.app.updater.ApkUpdater.onResume(context)
                    val available = latestUpdateState as? hyro.music.bish4l.app.updater.UpdateState.UpdateAvailable
                    if (available != null) {
                        hyro.music.bish4l.app.updater.UpdateManager.showNotificationIfAllowed(
                            context = context,
                            versionCode = available.versionCode,
                            versionName = available.versionName,
                            changelog = available.changelog,
                        )
                    }
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }

        val refreshRate by rememberPreference(RefreshRateKey, defaultValue = FASTEST_REFRESH_RATE)
        LaunchedEffect(enableHighRefreshRate, refreshRate) {
            val window = this@MainActivity.window
            @Suppress("DEPRECATION")
            val activeDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                this@MainActivity.display ?: window.windowManager.defaultDisplay
            } else {
                window.windowManager.defaultDisplay
            }
            val modes = activeDisplay?.modesAtThisResolution().orEmpty()
            val wanted = wantedRefreshRate(modes.map { it.refreshRate }, enableHighRefreshRate, refreshRate)
            val layoutParams = window.attributes
            layoutParams.preferredDisplayModeId = modes.firstOrNull { it.refreshRate == wanted }?.modeId ?: 0
            layoutParams.preferredRefreshRate = wanted ?: if (enableHighRefreshRate) 0f else 60f
            window.attributes = layoutParams
        }

        val darkTheme by rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.ON)
        val isSystemInDarkTheme = isSystemInDarkTheme()
        val useDarkTheme = remember(darkTheme, isSystemInDarkTheme) {
            if (darkTheme == DarkMode.AUTO) isSystemInDarkTheme else darkTheme == DarkMode.ON
        }

        LaunchedEffect(useDarkTheme) {
            setSystemBarAppearance(useDarkTheme)
        }

        val pureBlackEnabled by rememberPreference(PureBlackKey, defaultValue = true)
        val pureBlack = remember(pureBlackEnabled, useDarkTheme) {
            pureBlackEnabled && useDarkTheme
        }

        val (selectedThemeColorInt) = rememberPreference(SelectedThemeColorKey, defaultValue = DefaultThemeColor.toArgb())
        val selectedThemeColor = Color(selectedThemeColorInt)

        var themeColor by rememberSaveable(stateSaver = ColorSaver) {
            mutableStateOf(selectedThemeColor)
        }

        LaunchedEffect(selectedThemeColor) {
            if (!enableDynamicTheme) {
                themeColor = selectedThemeColor
            }
        }

        val themeColorCache = remember { android.util.LruCache<String, Color>(48) }

        LaunchedEffect(playerConnection, enableDynamicTheme, selectedThemeColor) {
            val playerConnection = playerConnection
            if (!enableDynamicTheme || playerConnection == null) {
                themeColor = selectedThemeColor
                return@LaunchedEffect
            }

            playerConnection.service.currentMediaMetadata.collectLatest { song ->
                if (song?.thumbnailUrl != null) {
                    val cachedColor = themeColorCache.get(song.id)
                    if (cachedColor != null) {
                        withContext(Dispatchers.Main) { themeColor = cachedColor }
                        return@collectLatest
                    }
                    withContext(Dispatchers.IO) {
                        try {
                            val result = imageLoader.execute(
                                ImageRequest.Builder(this@MainActivity)
                                    .data(song.thumbnailUrl)
                                    .size(128, 128)
                                    .allowHardware(false)
                                    .memoryCachePolicy(CachePolicy.ENABLED)
                                    .diskCachePolicy(CachePolicy.ENABLED)
                                    .networkCachePolicy(CachePolicy.ENABLED)
                                    .crossfade(false)
                                    .build()
                            )
                            val extracted = result.image?.toBitmap()?.extractThemeColor() ?: selectedThemeColor
                            themeColorCache.put(song.id, extracted)
                            withContext(Dispatchers.Main) { themeColor = extracted }
                        } catch (e: Exception) {
                            withContext(Dispatchers.Main) { themeColor = selectedThemeColor }
                        }
                    }
                } else {
                    withContext(Dispatchers.Main) { themeColor = selectedThemeColor }
                }
            }
        }

        val (enableHaptics) = rememberPreference(hyro.music.bish4l.constants.EnableHapticsKey, defaultValue = false)
        val view = LocalView.current
        var lastScrollHapticTime by remember { mutableStateOf(0L) }

        val isFixedNeutralDark = darkTheme == DarkMode.ON && !pureBlack

        HyroTheme(
            darkTheme = useDarkTheme,
            pureBlack = pureBlack,
            isFixedNeutralDark = isFixedNeutralDark,
            themeColor = themeColor,
        ) {



            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (pureBlack) Color.Black else MaterialTheme.colorScheme.surface)
                    .pointerInput(enableHaptics) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                if (!enableHaptics && event.type != PointerEventType.Press) continue
                                val downChange = event.changes.firstOrNull { it.changedToDown() }
                                if (downChange != null) {
                                    MenuState.lastTapPosition = downChange.position
                                    if (enableHaptics) {
                                        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                                    }
                                } else if (enableHaptics && event.changes.any { it.positionChange() != Offset.Zero && it.pressed }) {
                                    val currentTime = System.currentTimeMillis()
                                    if (currentTime - lastScrollHapticTime > 100) {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        lastScrollHapticTime = currentTime
                                    }
                                }
                            }
                        }
                    }
            ) {
                val focusManager = LocalFocusManager.current
                val density = LocalDensity.current
                val configuration = LocalWindowInfo.current
                val cutoutInsets = WindowInsets.displayCutout
                val windowsInsets = WindowInsets.systemBars
                val bottomInset = with(density) { windowsInsets.getBottom(density).toDp() }
                val bottomInsetDp = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding()

                val navController = rememberNavController().also {
                    this@MainActivity.navController = it
                }
                val homeViewModel: HomeViewModel = hiltViewModel()
                val accountImageUrl by homeViewModel.accountImageUrl.collectAsState()
                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val (previousTab, setPreviousTab) = rememberSaveable { mutableStateOf("home") }

                val navigationItems = remember { Screens.MainScreens }
                val (useNewMiniPlayerDesign) = rememberPreference(UseNewMiniPlayerDesignKey, defaultValue = true)
                val defaultOpenTab = remember {
                    dataStore[DefaultOpenTabKey].toEnum(defaultValue = NavigationTab.HOME)
                }
                val (onboardingCompleted) = rememberPreference(OnboardingCompletedKey, defaultValue = false)
                val tabOpenedFromShortcut = remember {
                    when (intent?.action) {
                        ACTION_SEARCH -> NavigationTab.LIBRARY
                        ACTION_LIBRARY -> NavigationTab.SEARCH
                        else -> null
                    }
                }
                val startDest = remember(onboardingCompleted, tabOpenedFromShortcut, defaultOpenTab) {
                    if (!onboardingCompleted) {
                        "onboarding_welcome"
                    } else {
                        when (tabOpenedFromShortcut ?: defaultOpenTab) {
                            NavigationTab.HOME -> Screens.Home
                            NavigationTab.EXPLORE -> Screens.Explore
                            NavigationTab.RADIO -> Screens.Radio
                            NavigationTab.LIBRARY -> Screens.Library
                            else -> Screens.Home
                        }.route
                    }
                }



                val (query, onQueryChange) = rememberSaveable(stateSaver = TextFieldValue.Saver) {
                    mutableStateOf(TextFieldValue())
                }

                val onSearch: (String) -> Unit = remember {
                    { searchQuery ->
                        if (searchQuery.isNotEmpty()) {
                            navController.navigate("search/${URLEncoder.encode(searchQuery, "UTF-8")}")

                            if (dataStore[PauseSearchHistoryKey] != true) {
                                lifecycleScope.launch(Dispatchers.IO) {
                                    database.query {
                                        insert(SearchHistory(query = searchQuery))
                                    }
                                }
                            }
                        }
                    }
                }


                val currentRoute by remember {
                    derivedStateOf { navBackStackEntry?.destination?.route }
                }

                val inSearchScreen by remember {
                    derivedStateOf { currentRoute?.startsWith("search/") == true }
                }
                val navigationItemRoutes = remember(navigationItems) {
                    navigationItems.map { it.route }.toSet()
                }

                val shouldShowNavigationBar = remember(currentRoute, navigationItemRoutes, startDest) {
                    val routeToEvaluate = currentRoute ?: startDest
                    navigationItemRoutes.contains(routeToEvaluate) ||
                        routeToEvaluate.startsWith("search/") ||
                        routeToEvaluate.startsWith("album/") ||
                        routeToEvaluate.startsWith("online_playlist/") ||
                        routeToEvaluate.startsWith("local_playlist/") ||
                        routeToEvaluate.startsWith("artist/")
                }

                val isLandscape = configuration.containerDpSize.width > configuration.containerDpSize.height

                // Wide windows (phone landscape, tablets) use the same floating bottom pill as phones
                // in portrait, capped to FloatingBarMaxWidth, instead of the side navigation rail.
                val showRail = false

                val navigationBarHeight by animateDpAsState(
                    targetValue = if (shouldShowNavigationBar && !showRail) NavigationBarHeight else 0.dp,
                    animationSpec = NavigationBarAnimationSpec,
                    label = "navBarHeight",
                )

                val floatingNavBarScrollConnection = rememberFloatingTabBarScrollConnection()

                val playerBottomSheetState = rememberBottomSheetState(
                    dismissedBound = 0.dp,
                    collapsedBound = if (!showRail && shouldShowNavigationBar) {
                        0.dp
                    } else {
                        bottomInset + MiniPlayerHeight
                    },
                    expandedBound = maxHeight,
                )

                // Crashlytics context: current screen (route template, no arguments) and breadcrumbs
                // for key actions. Search breadcrumbs never include the query text.
                LaunchedEffect(currentRoute) {
                    hyro.music.bish4l.utils.ErrorReporter.setScreen(currentRoute)
                    if (currentRoute?.startsWith("search/") == true) {
                        hyro.music.bish4l.utils.ErrorReporter.breadcrumb("search submitted")
                    }
                }
                LaunchedEffect(openPlayerFor, playerConnection) {
                    val songId = openPlayerFor ?: return@LaunchedEffect
                    val connection = playerConnection ?: return@LaunchedEffect
                    // Not before: a new song first brings a closed player back as the mini player.
                    val isThere = withTimeoutOrNull(10_000L) {
                        connection.mediaMetadata.first { it?.id == songId || it?.original?.id == songId }
                    } != null
                    if (isThere) {
                        withFrameNanos { }
                        playerBottomSheetState.expandSoft()
                    }
                    openPlayerFor = null
                }

                LaunchedEffect(playerBottomSheetState) {
                    snapshotFlow { playerBottomSheetState.isExpanded }
                        .distinctUntilChanged()
                        .collect { expanded ->
                            if (expanded) hyro.music.bish4l.utils.ErrorReporter.breadcrumb("player opened")
                        }
                }

                val playerMediaMetadata = playerConnection?.player?.currentMediaItem?.mediaMetadata
                val hasDockedPlayerAccessory =
                    playerMediaMetadata != null && !showRail && shouldShowNavigationBar

                val playerAwareWindowInsets = remember(
                    bottomInset,
                    shouldShowNavigationBar,
                    playerBottomSheetState.isDismissed,
                    showRail,
                ) {
                    var bottom = bottomInset
                    if (shouldShowNavigationBar && !showRail) {
                        bottom += NavigationBarHeight
                    }
                    if (!playerBottomSheetState.isDismissed) bottom += MiniPlayerHeight
                    windowsInsets
                        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
                        .add(WindowInsets(top = AppBarHeight, bottom = bottom))
                }
                val topAppBarState = rememberTopAppBarState()
                val defaultScrollBehavior = appBarScrollBehavior(
                    state = topAppBarState,
                    canScroll = {
                        !inSearchScreen &&
                            (playerBottomSheetState.isCollapsed || playerBottomSheetState.isDismissed)
                    }
                )

                val isHomeRoute = currentRoute == Screens.Home.route || currentRoute == "home" || currentRoute == null
                val topAppBarScrollBehavior = defaultScrollBehavior


                LaunchedEffect(navBackStackEntry) {
                    if (inSearchScreen) {
                        val searchQuery = withContext(Dispatchers.IO) {
                            val rawQuery = navBackStackEntry?.arguments?.getString("query") ?: return@withContext ""
                            try {
                                URLDecoder.decode(rawQuery, "UTF-8")
                            } catch (e: IllegalArgumentException) {
                                rawQuery
                            }
                        }
                        onQueryChange(
                            TextFieldValue(
                                searchQuery,
                                TextRange(searchQuery.length)
                            )
                        )
                    } else if (navigationItems.fastAny { it.route == navBackStackEntry?.destination?.route }) {
                        onQueryChange(TextFieldValue())
                    }


                    if (navigationItems.fastAny { it.route == navBackStackEntry?.destination?.route }) {
                        if (navigationItems.fastAny { it.route == previousTab }) {
                            topAppBarScrollBehavior.state.resetHeightOffset()
                        }
                    }

                    topAppBarScrollBehavior.state.resetHeightOffset()


                    navController.currentBackStackEntry?.destination?.route?.let {
                        setPreviousTab(it)
                    }
                }

                LaunchedEffect(playerConnection) {
                    val player = playerConnection?.player ?: return@LaunchedEffect
                    if (player.currentMediaItem == null) {
                        if (!playerBottomSheetState.isDismissed) {
                            playerBottomSheetState.dismiss()
                        }
                    } else {
                        if (playerBottomSheetState.isDismissed) {
                            playerBottomSheetState.collapseSoft()
                        }
                    }
                }

                DisposableEffect(playerConnection, playerBottomSheetState) {
                    val player = playerConnection?.player ?: return@DisposableEffect onDispose { }
                    val listener = object : Player.Listener {
                        override fun onMediaItemTransition(
                            mediaItem: MediaItem?,
                            reason: Int,
                        ) {
                            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED &&
                                mediaItem != null &&
                                playerBottomSheetState.isDismissed
                            ) {
                                playerBottomSheetState.collapseSoft()
                            }
                        }
                    }
                    player.addListener(listener)
                    onDispose {
                        player.removeListener(listener)
                    }
                }

                val titledTab = TitledTabs.firstOrNull { it.route == currentRoute }
                val shouldShowTopBar = titledTab != null
                // Keeps its title while the bar fades out.
                var topBarTab by remember { mutableStateOf<Screens>(Screens.Library) }
                if (titledTab != null) topBarTab = titledTab

                val coroutineScope = rememberCoroutineScope()
                var sharedSong: SongItem? by remember {
                    mutableStateOf(null)
                }
                val snackbarHostState = remember { SnackbarHostState() }
                // "Continue from your computer": another device's song, offered with a Continue button.
                val continueOffer by hyro.music.bish4l.utils.DesktopLink.offer.collectAsState()
                LaunchedEffect(continueOffer) {
                    val offer = continueOffer ?: return@LaunchedEffect
                    val result = snackbarHostState.showSnackbar(
                        message = getString(R.string.continue_from, offer.playing.title, offer.from),
                        actionLabel = getString(R.string.continue_action),
                        withDismissAction = true,
                        duration = SnackbarDuration.Indefinite,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        val accepted = withContext(Dispatchers.IO) { runCatching { hyro.music.bish4l.utils.DesktopLink.accept(this@MainActivity) }.getOrNull() }
                        val items = accepted?.second.orEmpty()
                        if (accepted == null || items.isEmpty()) {
                            snackbarHostState.showSnackbar(getString(R.string.continue_failed))
                        } else {
                            val playing = accepted.first.playing
                            val start = items.indexOfFirst { it.mediaId == playing.trackId }.coerceAtLeast(0)
                            playerConnection?.playQueue(
                                hyro.music.bish4l.playback.queues.ListQueue(items = items, startIndex = start, position = accepted.first.state.positionNow()),
                            )
                        }
                    } else {
                        hyro.music.bish4l.utils.DesktopLink.dismiss(this@MainActivity)
                    }
                }
                var showSettingDialoge by remember { mutableStateOf(false) }
                var accountIcon by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }



                LaunchedEffect(Unit) {
                    pendingIntent?.let { intent ->
                        handleDeepLinkIntent(intent, navController)
                        handleRecognitionIntent(intent, navController)
                        handleAssistantSearchIntent(intent, navController)
                        handleUpdateIntent(intent, navController)
                        pendingIntent = null
                    } ?: run {
                        if (intent != null && (intent.action == Intent.ACTION_VIEW || intent.action == Intent.ACTION_SEND)) {
                            handleDeepLinkIntent(intent, navController)
                        } else if (intent != null && intent.action == ACTION_RECOGNITION) {
                            handleRecognitionIntent(intent, navController)
                        } else if (intent != null && intent.action == android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH) {
                            handleAssistantSearchIntent(intent, navController)
                        } else if (intent != null && (intent.action == ACTION_UPDATE || intent.getBooleanExtra("open_update", false))) {
                            handleUpdateIntent(intent, navController)
                        }
                    }
                }

                DisposableEffect(Unit) {
                    val listener = Consumer<Intent> { intent ->
                        if (intent.action == Intent.ACTION_VIEW || intent.action == Intent.ACTION_SEND) {
                            handleDeepLinkIntent(intent, navController)
                        } else if (intent.action == ACTION_RECOGNITION) {
                            handleRecognitionIntent(intent, navController)
                        } else if (intent.action == android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH) {
                            handleAssistantSearchIntent(intent, navController)
                        } else if (intent.action == ACTION_UPDATE || intent.getBooleanExtra("open_update", false)) {
                            handleUpdateIntent(intent, navController)
                        }
                    }

                    addOnNewIntentListener(listener)
                    onDispose { removeOnNewIntentListener(listener) }
                }




                val swipeToSongEnabled by rememberPreference(SwipeToSongKey, defaultValue = DEFAULT_SWIPE_TO_SONG)
                val cropAlbumArt by rememberPreference(CropAlbumArtKey, false)
                val baseBg = if (pureBlack) Color.Black else MaterialTheme.colorScheme.surfaceContainer
                                val appBackdrop = rememberLayerBackdrop { drawRect(baseBg); drawContent() }
                                val hazeState = remember { HazeState() }
                                // Glass config for LocalGlassEffectConfig consumers (the floating mini-player).
                                // Its provider was removed with the old glass settings screen, which left
                                // globalEnabled=false. Only the one switch shown in Appearance is read, for both
                                // the navigation bar and the mini player; everything else keeps the
                                // defaults the nav bar already renders with. LiquidGlassGlobalEnabledKey is
                                // not read: it has had no UI since that screen was removed.
                                val (liquidGlassNavBarEnabled) = rememberPreference(
                                    hyro.music.bish4l.constants.LiquidGlassNavBarEnabledKey,
                                    defaultValue = hyro.music.bish4l.constants.DEFAULT_LIQUID_GLASS,
                                )
                                val glassEffectConfig = remember(liquidGlassNavBarEnabled) {
                                    GlassEffectConfig(
                                        globalEnabled = true,
                                        // The full player's glass is disconnected in Player.kt; keep it off here too.
                                        playerEnabled = false,
                                        navBarEnabled = liquidGlassNavBarEnabled,
                                    )
                                }

                CompositionLocalProvider(
                    LocalDatabase provides database,
                    LocalContentColor provides if (pureBlack) Color.White else contentColorFor(MaterialTheme.colorScheme.surface),
                    LocalPlayerConnection provides playerConnection,
                    LocalIsPlayerExpanded provides remember(playerBottomSheetState) { { playerBottomSheetState.isExpanded } },
                    LocalPlayerAwareWindowInsets provides playerAwareWindowInsets,
                    LocalDownloadUtil provides downloadUtil,
                    LocalShimmerTheme provides getShimmerTheme(),
                    LocalSyncUtils provides syncUtils,
                    LocalListenTogetherManager provides listenTogetherManager,
                                                            LocalAppBackdrop provides appBackdrop,
                    LocalGlassEffectConfig provides glassEffectConfig,
                                                            LocalHazeState provides hazeState,
                                                            LocalPerformanceProfile provides performanceProfile,
                    LocalSwipeToSongEnabled provides swipeToSongEnabled,
                    LocalCropAlbumArt provides cropAlbumArt,
                ) {
                    val menuState = LocalMenuState.current
                    val bottomSheetPageState = LocalBottomSheetPageState.current
                    // Read-only Liquid Glass diagnostics (logcat tag "GlassDiagnostics" and
                    // Settings > Appearance > Liquid Glass diagnostics). Draws nothing.
                    hyro.music.bish4l.ui.utils.GlassDiagnosticsEffect(
                        appBackdrop = appBackdrop,
                        showRail = showRail,
                        playerExpanded = { playerBottomSheetState.isExpanded },
                    )
                    // Saved, because turning the phone builds this screen again.
                    var videoFullScreen by rememberSaveable { mutableStateOf(false) }
                    var lastBackStackEntryId by remember { mutableStateOf<String?>(null) }
                    LaunchedEffect(navBackStackEntry?.id) {
                        val currentId = navBackStackEntry?.id
                        if (lastBackStackEntryId != null && currentId != null && currentId != lastBackStackEntryId) {
                            showSettingDialoge = false
                            menuState.dismiss()
                            bottomSheetPageState.dismiss()
                            sharedSong = null
                            videoFullScreen = false
                        }
                        lastBackStackEntryId = currentId
                    }
                    var wasPlayerExpanded by remember { mutableStateOf(false) }
                    LaunchedEffect(playerBottomSheetState) {
                        snapshotFlow {
                            Triple(
                                playerBottomSheetState.isCollapsed || playerBottomSheetState.isDismissed,
                                playerBottomSheetState.progress,
                                playerBottomSheetState.isExpanded
                            )
                        }.collect { (isClosed, progress, isExpanded) ->
                            if (isExpanded || progress >= 0.85f) {
                                wasPlayerExpanded = true
                            }
                            if (wasPlayerExpanded && (isClosed || progress < 0.75f)) {
                                menuState.dismiss()
                                bottomSheetPageState.dismiss()
                                wasPlayerExpanded = false
                            }
                        }
                    }

                    Scaffold(
                        containerColor = if (currentRoute?.contains("playlist") == true) Color.Transparent else MaterialTheme.colorScheme.background,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        topBar = {
                            AnimatedVisibility(
                                visible = shouldShowTopBar,
                                enter = fadeIn(animationSpec = tween(durationMillis = 300)),
                                exit = fadeOut(animationSpec = tween(durationMillis = 200))
                            ) {
                                val homeBgColor = if (pureBlack) Color.Black else MaterialTheme.colorScheme.background
                                val statusBarHeight = WindowInsets.systemBars.only(WindowInsetsSides.Top).asPaddingValues().calculateTopPadding()
                                val scrim = remember(homeBgColor) {
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            homeBgColor.copy(alpha = 0.85f),
                                            homeBgColor.copy(alpha = 0.65f),
                                            homeBgColor.copy(alpha = 0.35f),
                                            homeBgColor.copy(alpha = 0.12f),
                                            Color.Transparent
                                        )
                                    )
                                }

                                Box(
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            // Read while measuring: scrolling changes it in every frame,
                                            // and up there that would build the whole bar anew.
                                            .layout { measurable, constraints ->
                                                val barHeight = (AppBarHeight + topAppBarScrollBehavior.state.heightOffset.toDp())
                                                    .coerceAtLeast(0.dp)
                                                val height = (statusBarHeight + barHeight + 28.dp).roundToPx()
                                                val placeable = measurable.measure(
                                                    constraints.copy(minHeight = height, maxHeight = height)
                                                )
                                                layout(placeable.width, height) { placeable.place(0, 0) }
                                            }
                                            .background(scrim)
                                    )

                                    TopAppBar(
                                        modifier = Modifier.windowInsetsPadding(
                                            if (showRail) {
                                                WindowInsets(left = NavigationBarHeight)
                                                    .add(cutoutInsets.only(WindowInsetsSides.Start))
                                            } else {
                                                cutoutInsets.only(WindowInsetsSides.Start + WindowInsetsSides.End)
                                            }
                                        ),
                                        title = {
                                            Text(
                                                text = stringResource(topBarTab.titleId),
                                                style = MaterialTheme.typography.titleLarge.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 34.sp,
                                                    letterSpacing = (-0.8).sp
                                                )
                                            )
                                        },
                                        actions = {
                                            Row(
                                                modifier = Modifier
                                                    .padding(end = 12.dp)
                                                    .frosted(CircleShape)
                                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                IconButton(
                                                    onClick = { navController.navigate("history") },
                                                    modifier = Modifier.size(44.dp)
                                                ) {
                                                    Icon(
                                                        painter = painterResource(R.drawable.history),
                                                        contentDescription = stringResource(R.string.history),
                                                        tint = pageInk,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                }

                                                Box(
                                                    modifier = Modifier
                                                        .size(44.dp)
                                                        .clip(CircleShape)
                                                        .clickableWithBounds(onClickLabel = stringResource(R.string.account)) { icon ->
                                                            accountIcon = icon
                                                            showSettingDialoge = true
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(40.dp)
                                                            .clip(CircleShape)
                                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        val formattedPhotoUrl = remember(accountImageUrl) {
                                                            if (accountImageUrl.isNullOrBlank()) null
                                                            else if (accountImageUrl!!.contains("googleusercontent.com") || accountImageUrl!!.contains("ggpht.com")) {
                                                                if (accountImageUrl!!.contains("=")) {
                                                                    accountImageUrl!!.replace(Regex("=s\\d+.*$|=w\\d+.*$"), "=s96-c")
                                                                } else {
                                                                    "${accountImageUrl}=s96-c"
                                                                }
                                                            } else {
                                                                accountImageUrl
                                                            }
                                                        }

                                                        if (formattedPhotoUrl != null) {
                                                            val context = LocalContext.current
                                                            val imageRequest = remember(formattedPhotoUrl) {
                                                                ImageRequest.Builder(context)
                                                                    .data(formattedPhotoUrl)
                                                                    .crossfade(true)
                                                                    .diskCachePolicy(CachePolicy.ENABLED)
                                                                    .memoryCachePolicy(CachePolicy.ENABLED)
                                                                    .size(96, 96)
                                                                    .build()
                                                            }
                                                            AsyncImage(
                                                                model = imageRequest,
                                                                contentDescription = stringResource(R.string.account),
                                                                error = painterResource(R.drawable.account),
                                                                contentScale = ContentScale.Crop,
                                                                modifier = Modifier
                                                                    .fillMaxSize()
                                                                    .clip(CircleShape),
                                                            )
                                                        } else {
                                                            Icon(
                                                                painter = painterResource(R.drawable.account),
                                                                contentDescription = stringResource(R.string.account),
                                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                                modifier = Modifier.size(22.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        },
                                        scrollBehavior = topAppBarScrollBehavior,
                                        colors = TopAppBarDefaults.topAppBarColors(
                                            containerColor = Color.Transparent,
                                            scrolledContainerColor = Color.Transparent,
                                            titleContentColor = MaterialTheme.colorScheme.onSurface,
                                            actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            navigationIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        ),
                                        windowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Top)
                                    )
                                }
                            }
                        },
                        bottomBar = {
                            val onNavItemClick: (Screens, Boolean) -> Unit = remember(navController, coroutineScope, topAppBarScrollBehavior, playerBottomSheetState) {
                                { screen: Screens, isSelected: Boolean ->
                                    if (playerBottomSheetState.isExpanded) {
                                        playerBottomSheetState.collapseSoft()
                                    }

                                    if (isSelected) {
                                        navController.currentBackStackEntry?.savedStateHandle?.set("scrollToTop", true)
                                        coroutineScope.launch {
                                            topAppBarScrollBehavior.state.resetHeightOffset()
                                        }
                                    } else {
                                        navController.navigate(screen.route) {
                                            popUpTo(navController.graph.startDestinationId) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                }
                            }

                            if (!showRail && currentRoute != "update" && currentRoute != "ambient_mode" && !videoFullScreen && currentRoute != "uptime" && currentRoute?.startsWith("settings") != true) {
                                Box {
                                    val hasMiniPlayer = hasDockedPlayerAccessory || !playerBottomSheetState.isDismissed
                                    // Behind the player, so the open player covers it.
                                    BottomBarFade(
                                        barRows = (if (shouldShowNavigationBar) 1 else 0) + (if (hasMiniPlayer) 1 else 0),
                                        bottomInset = bottomInset,
                                        modifier = Modifier.align(Alignment.BottomCenter),
                                    )

                                    BottomSheetPlayer(
                                        state = playerBottomSheetState,
                                        navController = navController,
                                        pureBlack = pureBlack,
                                        onVideoFullScreen = { videoFullScreen = true },
                                    )

                                    AppFloatingNavBar(
                                        navigationItems = navigationItems,
                                        currentRoute = currentRoute,
                                        onItemClick = onNavItemClick,
                                        scrollConnection = floatingNavBarScrollConnection,
                                        showPlayerAccessory = hasDockedPlayerAccessory,
                                        onAccessoryClick = { playerBottomSheetState.expandSoft() },
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .widthIn(max = hyro.music.bish4l.ui.component.FloatingBarMaxWidth)
                                            .padding(horizontal = 16.dp)
                                            .padding(bottom = bottomInset + 8.dp)
                                            .graphicsLayer {
                                                val hiddenOffset =
                                                    size.height + (bottomInset + 8.dp).toPx()
                                                val navBarHeightPx = navigationBarHeight.toPx()
                                                translationY = if (navBarHeightPx == 0f) {
                                                    hiddenOffset
                                                } else {
                                                    val progress = playerBottomSheetState.progress.coerceIn(0f, 1f)
                                                    val slideOffset = hiddenOffset * progress
                                                    val hideOffset = hiddenOffset * (1 - navBarHeightPx / NavigationBarHeight.toPx())
                                                    slideOffset + hideOffset
                                                }
                                            }
                                    )
                                }
                            } else {
                                if (currentRoute != "update" && currentRoute != "ambient_mode" && !videoFullScreen && currentRoute?.startsWith("settings") != true) {
                                    BottomSheetPlayer(
                                        state = playerBottomSheetState,
                                        navController = navController,
                                        pureBlack = pureBlack,
                                        onVideoFullScreen = { videoFullScreen = true },
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.BottomCenter)
                                        .height(bottomInsetDp)

                                        .graphicsLayer {
                                            val progress = playerBottomSheetState.progress
                                            alpha = if (progress > 0f || (useNewMiniPlayerDesign && !shouldShowNavigationBar)) 0f else 1f
                                        }
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (!isHomeRoute) Modifier.nestedScroll(topAppBarScrollBehavior.nestedScrollConnection) else Modifier)
                            .nestedScroll(floatingNavBarScrollConnection)
                    ) {
                        Row(Modifier.fillMaxSize()) {
                            val onRailItemClick: (Screens, Boolean) -> Unit = remember(navController, coroutineScope, topAppBarScrollBehavior, playerBottomSheetState) {
                                { screen: Screens, isSelected: Boolean ->
                                    if (playerBottomSheetState.isExpanded) {
                                        playerBottomSheetState.collapseSoft()
                                    }

                                    if (isSelected) {
                                        navController.currentBackStackEntry?.savedStateHandle?.set("scrollToTop", true)
                                        coroutineScope.launch {
                                            topAppBarScrollBehavior.state.resetHeightOffset()
                                        }
                                    } else {
                                        navController.navigate(screen.route) {
                                            popUpTo(navController.graph.startDestinationId) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                }
                            }

                            val onRailSearchLongClick: () -> Unit = remember(navController) {
                                {
                                    navController.navigate("recognition") {
                                        launchSingleTop = true
                                    }
                                }
                            }

                            if (showRail && currentRoute != "update") {
                                AppNavigationRail(
                                    navigationItems = navigationItems,
                                    currentRoute = currentRoute,
                                    onItemClick = onRailItemClick,
                                    pureBlack = pureBlack,
                                    onSearchLongClick = onRailSearchLongClick,
                                    // The rail sits beside the content, so there is nothing behind it to
                                    // blur: it uses the translucent glass material, with Liquid Glass on or off.
                                    glassMaterial =
                                        performanceProfile.glassTier != hyro.music.bish4l.ui.utils.GlassTier.OPAQUE,
                                )
                            }
                            val glassConfigNow = LocalGlassEffectConfig.current
                            val isPlayerFullyExpanded = playerBottomSheetState.isExpanded
                            val availableUpdateNow = updateState as? hyro.music.bish4l.app.updater.UpdateState.UpdateAvailable
                            val isHazeNeededNow = performanceProfile.allowBackdropGlass && !isPlayerFullyExpanded && (
                                glassConfigNow.glassStyle == "frost_blur" ||
                                    menuState.isVisible ||
                                    bottomSheetPageState.isVisible ||
                                    showSettingDialoge ||
                                    // Pop-ups opened from a menu outlive it.
                                    hyro.music.bish4l.ui.component.FrostedGlass.visibleSurfaces > 0 ||
                                    sharedSong != null ||
                                    availableUpdateNow != null
                                )
                            var keepHazeAttached by remember { mutableStateOf(isHazeNeededNow) }
                            LaunchedEffect(isHazeNeededNow) {
                                if (isHazeNeededNow) {
                                    keepHazeAttached = true
                                } else {
                                    delay(250)
                                    keepHazeAttached = false
                                }
                            }
                            Box(
                                Modifier
                                    .weight(1f)
                                    .then(
                                        if ((performanceProfile.glassTier == hyro.music.bish4l.ui.utils.GlassTier.FULL ||
                                                performanceProfile.allowBackdropGlass ||
                                                performanceProfile.allowBarHaze) && !isPlayerFullyExpanded
                                        ) {
                                            Modifier.layerBackdrop(appBackdrop)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .then(
                                        if (keepHazeAttached && !isPlayerFullyExpanded) {
                                            Modifier.haze(state = hazeState)
                                        } else {
                                            Modifier
                                        }
                                    )
                            ) {
                                CompositionLocalProvider(LocalInsideHazeSource provides true) {

                                // The patch in the bar shows the move. Two whole pages sliding over each
                                // other only make a tab feel slow to open.
                                fun AnimatedContentTransitionScope<NavBackStackEntry>.isTabSwitch() =
                                    listOf(initialState, targetState).all { entry ->
                                        navigationItems.any { it.route == entry.destination.route }
                                    }

                                NavHost(
                                    navController = navController,
                                    startDestination = startDest,

                                    enterTransition = enterTransition@{
                                        if (isTabSwitch()) return@enterTransition androidx.compose.animation.EnterTransition.None
                                        val currentRouteIndex = navigationItems.indexOfFirst {
                                            it.route == targetState.destination.route
                                        }
                                        val previousRouteIndex = navigationItems.indexOfFirst {
                                            it.route == initialState.destination.route
                                        }

                                        if (currentRouteIndex == -1 || currentRouteIndex > previousRouteIndex)
                                            slideInHorizontally { it / 8 } + fadeIn(tween(200))
                                        else
                                            slideInHorizontally { -it / 8 } + fadeIn(tween(200))
                                    },

                                    exitTransition = exitTransition@{
                                        if (isTabSwitch()) return@exitTransition androidx.compose.animation.ExitTransition.None
                                        val currentRouteIndex = navigationItems.indexOfFirst {
                                            it.route == initialState.destination.route
                                        }
                                        val targetRouteIndex = navigationItems.indexOfFirst {
                                            it.route == targetState.destination.route
                                        }

                                        if (targetRouteIndex == -1 || targetRouteIndex > currentRouteIndex)
                                            slideOutHorizontally { -it / 8 } + fadeOut(tween(200))
                                        else
                                            slideOutHorizontally { it / 8 } + fadeOut(tween(200))
                                    },

                                    popEnterTransition = popEnterTransition@{
                                        if (isTabSwitch()) return@popEnterTransition androidx.compose.animation.EnterTransition.None
                                        val currentRouteIndex = navigationItems.indexOfFirst {
                                            it.route == targetState.destination.route
                                        }
                                        val previousRouteIndex = navigationItems.indexOfFirst {
                                            it.route == initialState.destination.route
                                        }

                                        if (previousRouteIndex != -1 && previousRouteIndex < currentRouteIndex)
                                            slideInHorizontally { it / 8 } + fadeIn(tween(200))
                                        else
                                            slideInHorizontally { -it / 8 } + fadeIn(tween(200))
                                    },

                                    popExitTransition = popExitTransition@{
                                        if (isTabSwitch()) return@popExitTransition androidx.compose.animation.ExitTransition.None
                                        val currentRouteIndex = navigationItems.indexOfFirst {
                                            it.route == initialState.destination.route
                                        }
                                        val targetRouteIndex = navigationItems.indexOfFirst {
                                            it.route == targetState.destination.route
                                        }

                                        if (currentRouteIndex != -1 && currentRouteIndex < targetRouteIndex)
                                            slideOutHorizontally { -it / 8 } + fadeOut(tween(200))
                                        else
                                            slideOutHorizontally { it / 8 } + fadeOut(tween(200))
                                    },
                                    modifier = Modifier
                                ) {
                                    navigationBuilder(
                                        navController = navController,
                                        scrollBehavior = topAppBarScrollBehavior,
                                        activity = this@MainActivity,
                                        snackbarHostState = snackbarHostState,
                                        onAccountClick = { icon ->
                                            accountIcon = icon
                                            showSettingDialoge = true
                                        },
                                    )
                                }
                                }
                            }
                        }
                    }

                    // Above the pages and the player, so neither shows while the phone turns.
                    AnimatedVisibility(
                        visible = videoFullScreen,
                        enter = androidx.compose.animation.EnterTransition.None,
                        exit = fadeOut(tween(200)),
                    ) {
                        hyro.music.bish4l.ui.player.MusicVideoScreen(onClose = { videoFullScreen = false })
                    }

                    BottomSheetMenu(
                        state = LocalMenuState.current,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )

                    BottomSheetPage(
                        state = LocalBottomSheetPageState.current,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )



                    sharedSong?.let { song ->
                        playerConnection?.let {
                            FrostedCardDialog(
                                onDismiss = { sharedSong = null },
                                cardWidthFraction = 0.65f,
                            ) {
                                YouTubeSongMenu(
                                    song = song,
                                    navController = navController,
                                    onDismiss = { sharedSong = null },
                                )
                            }
                        }
                    }

                    if (showSettingDialoge) {
                        SettingDialoge(
                            onDismissRequest = { showSettingDialoge = false },
                            onNavigate = { route ->
                                showSettingDialoge = false
                                navController.navigate(route)
                            },
                            homeViewModel = homeViewModel,
                            anchor = accountIcon,
                        )
                    }

                    val availableUpdate = updateState as? hyro.music.bish4l.app.updater.UpdateState.UpdateAvailable
                    val updateDownload by hyro.music.bish4l.app.updater.ApkUpdater.state.collectAsState()
                    // "Update" was tapped on "Please update Hyro Music": the pop-up takes over.
                    var updatingFromPrompt by rememberSaveable { mutableStateOf(false) }
                    val routeNow = navBackStackEntry?.destination?.route
                    val canShowGlobalUpdateCard = routeNow != null &&
                        !routeNow.startsWith("onboarding_") &&
                        routeNow != "ambient_mode" &&
                        !videoFullScreen &&
                        !playerBottomSheetState.isExpanded &&
                        !showSettingDialoge &&
                        sharedSong == null &&
                        !menuState.isVisible &&
                        !bottomSheetPageState.isVisible

                    val updateIsUp = availableUpdate != null &&
                        (updatingFromPrompt || dismissedVersionInSession != availableUpdate.versionCode)
                    if (availableUpdate != null && updateIsUp && (updatingFromPrompt || canShowGlobalUpdateCard)) {
                        val hideUpdate = {
                            updatingFromPrompt = false
                            hyro.music.bish4l.app.updater.UpdateManager.dismissForSession(availableUpdate.versionCode)
                        }
                        val openWebsite = {
                            hideUpdate()
                            hyro.music.bish4l.app.updater.UpdateManager.openDownloadPage(context, availableUpdate.downloadUrl)
                        }
                        hyro.music.bish4l.app.updater.UpdateDialog(
                            update = availableUpdate,
                            download = updateDownload,
                            onDownload = {
                                if (availableUpdate.apkUrl.isBlank()) {
                                    openWebsite()
                                } else {
                                    hyro.music.bish4l.app.updater.ApkUpdater.start(context, availableUpdate)
                                }
                            },
                            onCancel = { hyro.music.bish4l.app.updater.ApkUpdater.cancel() },
                            onInstall = { hyro.music.bish4l.app.updater.ApkUpdater.install(context) },
                            onOpenWebsite = openWebsite,
                            onLater = hideUpdate,
                        )
                    }

                    // "Please update Hyro Music": below Remote Config's min_supported_version (put off
                    // with "Later" until next start, unless force_update), or a room needing a newer app.
                    val remoteFlags by hyro.music.bish4l.utils.RemoteFlags.flags.collectAsState()
                    val roomUpdate by hyro.music.bish4l.app.updater.UpdatePrompt.requested.collectAsState()
                    var updateLater by rememberSaveable { mutableStateOf(false) }
                    val outdated = hyro.music.bish4l.app.updater.UpdatePrompt.isBelow(
                        remoteFlags.minSupportedVersion, BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME,
                    )
                    val forced = outdated && remoteFlags.forceUpdate
                    val updateReason = when {
                        outdated && (forced || !updateLater) -> hyro.music.bish4l.app.updater.UpdatePrompt.Reason.OUTDATED
                        else -> roomUpdate
                    }
                    if (updateReason != null && !(updatingFromPrompt && availableUpdate != null)) {
                        hyro.music.bish4l.app.updater.UpdateRequiredScreen(
                            reason = updateReason,
                            onUpdate = {
                                if (availableUpdate != null && availableUpdate.apkUrl.isNotBlank()) {
                                    updatingFromPrompt = true
                                } else {
                                    hyro.music.bish4l.app.updater.UpdateManager.openDownloadPage(
                                        context, availableUpdate?.downloadUrl ?: hyro.music.bish4l.app.updater.DOWNLOAD_PAGE_URL,
                                    )
                                }
                            },
                            onLater = if (forced) null else ({
                                if (updateReason == hyro.music.bish4l.app.updater.UpdatePrompt.Reason.OUTDATED) updateLater = true
                                hyro.music.bish4l.app.updater.UpdatePrompt.dismiss()
                            }),
                        )
                    }

                    // News from Remote Config, one time, and never on top of an update pop-up.
                    val canShowNews = lookedForUpdate && canShowGlobalUpdateCard && !updateIsUp && updateReason == null
                    LaunchedEffect(canShowNews, remoteFlags.announcement) {
                        if (canShowNews && !hyro.music.bish4l.app.announcement.StarRequest.askedThisStart) {
                            hyro.music.bish4l.app.announcement.Announcements.offer(context, remoteFlags.announcement)
                        }
                    }
                    hyro.music.bish4l.app.announcement.AnnouncementPopup()

                    // A while after news had its turn, and only in a start without any.
                    LaunchedEffect(canShowNews) {
                        if (!canShowNews) return@LaunchedEffect
                        delay(6_000)
                        hyro.music.bish4l.app.announcement.StarRequest.offer(context) { database.playedSongs() }
                    }
                    hyro.music.bish4l.app.announcement.StarPopup()

                    // Google Play flexible update downloaded: offer a restart to install it.
                    val playUpdateReady by playUpdates.updateReady.collectAsState()
                    if (playUpdateReady) {
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { playUpdates.postpone() },
                            title = { Text(stringResource(R.string.play_update_ready_title)) },
                            text = { Text(stringResource(R.string.play_update_ready_message)) },
                            confirmButton = {
                                TextButton(onClick = { playUpdates.completeUpdate() }) {
                                    Text(stringResource(R.string.play_update_restart))
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { playUpdates.postpone() }) {
                                    Text(stringResource(R.string.play_update_later))
                                }
                            },
                        )
                    }

                    val listenTogetherOffered = hyro.music.bish4l.ui.component.listenTogetherOffered()
                    if (pendingInviteRoomCode != null && !listenTogetherOffered) {
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { pendingInviteRoomCode = null },
                            title = { hyro.music.bish4l.ui.component.BetaTitle(stringResource(R.string.listen_together)) },
                            text = { Text(stringResource(R.string.listen_together_unavailable)) },
                            confirmButton = {
                                TextButton(onClick = { pendingInviteRoomCode = null }) { Text(stringResource(android.R.string.ok)) }
                            },
                        )
                    }
                    pendingInviteRoomCode?.takeIf { listenTogetherOffered }?.let { inviteCode ->
                        val roomStateNow by listenTogetherManager.roomState.collectAsState()
                        val alreadyInRoom = roomStateNow.phase == hyro.music.link.together.RoomPhase.IN_ROOM ||
                            roomStateNow.phase == hyro.music.link.together.RoomPhase.WAITING
                        var joinName by rememberSaveable(inviteCode) {
                            mutableStateOf(listenTogetherManager.resolveDefaultDisplayName())
                        }
                        val trimmedName = joinName.trim()
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { pendingInviteRoomCode = null },
                            title = {
                                Text(
                                    if (alreadyInRoom) {
                                        stringResource(R.string.listen_together_leave_and_join_title, inviteCode)
                                    } else {
                                        stringResource(R.string.listen_together_join_confirm_title, inviteCode)
                                    },
                                )
                            },
                            text = {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(
                                        if (alreadyInRoom) {
                                            stringResource(
                                                R.string.listen_together_leave_and_join_desc,
                                                roomStateNow.code.orEmpty(),
                                                inviteCode,
                                                trimmedName.ifEmpty { "..." },
                                            )
                                        } else {
                                            stringResource(
                                                R.string.listen_together_join_confirm_desc,
                                                inviteCode,
                                                trimmedName.ifEmpty { "..." },
                                            )
                                        },
                                    )
                                    androidx.compose.material3.OutlinedTextField(
                                        value = joinName,
                                        onValueChange = { joinName = it },
                                        label = { Text(stringResource(R.string.listen_together_username)) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            },
                            confirmButton = {
                                Button(
                                    onClick = {
                                        val finalName = trimmedName
                                        if (finalName.isNotEmpty()) {
                                            pendingInviteRoomCode = null
                                            if (playerBottomSheetState.isExpanded) {
                                                playerBottomSheetState.collapseSoft()
                                            }
                                            listenTogetherManager.joinRoom(inviteCode, finalName)
                                            navController.navigate("listen_together?tab=1") {
                                                launchSingleTop = true
                                            }
                                        }
                                    },
                                    enabled = trimmedName.isNotEmpty(),
                                ) {
                                    Text(stringResource(R.string.join))
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { pendingInviteRoomCode = null }) {
                                    Text(stringResource(android.R.string.cancel))
                                }
                            },
                        )
                    }

                    val pendingSuggest by listenTogetherManager.pendingSuggestDialog.collectAsState()
                    pendingSuggest?.let { pending ->
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { listenTogetherManager.dismissSuggestDialog() },
                            title = { Text(stringResource(R.string.listen_together_suggest_dialog_title)) },
                            text = {
                                Text(
                                    stringResource(
                                        R.string.listen_together_suggest_dialog_desc,
                                        pending.track.title.ifBlank { pending.track.videoId },
                                    ),
                                )
                            },
                            confirmButton = {
                                Button(onClick = { listenTogetherManager.confirmSuggestDialog() }) {
                                    Text(stringResource(R.string.suggest_to_host))
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { listenTogetherManager.dismissSuggestDialog() }) {
                                    Text(stringResource(android.R.string.cancel))
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    private fun parseRoomInviteCode(uri: android.net.Uri): Pair<Boolean, String?> {
        val isInviteUri = (uri.scheme.equals("hyromusic", ignoreCase = true) && uri.host.equals("room", ignoreCase = true)) ||
            ((uri.scheme.equals("http", ignoreCase = true) || uri.scheme.equals("https", ignoreCase = true)) &&
                uri.pathSegments.size >= 2 &&
                uri.pathSegments[0].equals("join", ignoreCase = true))
        if (!isInviteUri) return false to null

        val raw = when {
            uri.scheme.equals("hyromusic", ignoreCase = true) ->
                uri.pathSegments.firstOrNull() ?: uri.getQueryParameter("code")
            else -> uri.pathSegments.getOrNull(1)
        } ?: return true to null

        val normalized = hyro.music.bish4l.listentogether.ListenTogetherManager.normalizeRoomCode(raw)
        return true to normalized.takeIf { it.length == 6 }
    }

    private fun handleDeepLinkIntent(intent: Intent, navController: NavHostController) {
        var uri = intent.data
        if (uri == null) {
            val extraText = intent.extras?.getString(Intent.EXTRA_TEXT)
            if (extraText != null) {
                val urlRegex = "((?:https?://|hyromusic://)[^\\s]+)".toRegex()
                val match = urlRegex.find(extraText)
                if (match != null) {
                    uri = match.value.toUri()
                }
            }
        }
        if (uri == null) return

        intent.data = null
        intent.removeExtra(Intent.EXTRA_TEXT)

        val (isRoomInvite, inviteCode) = parseRoomInviteCode(uri)
        if (isRoomInvite) {
            if (inviteCode == null) {
                android.widget.Toast.makeText(this, getString(R.string.invalid_room_code), android.widget.Toast.LENGTH_SHORT).show()
            } else {
                val current = listenTogetherManager.roomState.value
                val inSameRoom = (current.phase == hyro.music.link.together.RoomPhase.IN_ROOM ||
                    current.phase == hyro.music.link.together.RoomPhase.WAITING) && current.code == inviteCode
                if (inSameRoom) {
                    navController.navigate("listen_together?tab=0") {
                        launchSingleTop = true
                    }
                } else {
                    pendingInviteRoomCode = inviteCode
                }
            }
            return
        }

        val coroutineScope = lifecycle.coroutineScope

        when (val path = uri.pathSegments.firstOrNull()) {
            "playlist" -> uri.getQueryParameter("list")?.let { playlistId ->
                if (playlistId.startsWith("OLAK5uy_")) {
                    coroutineScope.launch(Dispatchers.IO) {
                        YouTube.albumSongs(playlistId).onSuccess { songs ->
                            songs.firstOrNull()?.album?.id?.let { browseId ->
                                withContext(Dispatchers.Main) {
                                    navController.navigate("album/$browseId")
                                }
                            }
                        }.onFailure { reportException(it) }
                    }
                } else {
                    navController.navigate("online_playlist/$playlistId")
                }
            }

            "browse" -> uri.lastPathSegment?.let { browseId ->
                navController.navigate("album/$browseId")
            }

            "channel", "c" -> uri.lastPathSegment?.let { artistId ->
                navController.navigate("artist/$artistId")
            }

            "search" -> {
                uri.getQueryParameter("q")?.let {
                    navController.navigate("search/${URLEncoder.encode(it, "UTF-8")}")
                }
            }

            else -> {
                val videoId = when {
                    path == "watch" -> uri.getQueryParameter("v")
                    uri.host == "youtu.be" -> uri.pathSegments.firstOrNull()
                    else -> null
                }

                val playlistId = uri.getQueryParameter("list")

                if (videoId != null) {
                    coroutineScope.launch(Dispatchers.IO) {
                        YouTube.queue(listOf(videoId), playlistId).onSuccess { queue ->
                            withContext(Dispatchers.Main) {
                                var attempts = 0
                                while (playerConnection == null && attempts < 20) {
                                    delay(100)
                                    attempts++
                                }
                                playerConnection?.playQueue(
                                    YouTubeQueue(
                                        WatchEndpoint(videoId = queue.firstOrNull()?.id, playlistId = playlistId),
                                        queue.firstOrNull()?.toMediaMetadata()
                                    )
                                )
                            }
                        }.onFailure {
                            reportException(it)
                        }
                    }
                } else if (playlistId != null) {
                    coroutineScope.launch(Dispatchers.IO) {
                        YouTube.queue(null, playlistId).onSuccess { queue ->
                            val firstItem = queue.firstOrNull()
                            withContext(Dispatchers.Main) {
                                var attempts = 0
                                while (playerConnection == null && attempts < 20) {
                                    delay(100)
                                    attempts++
                                }
                                playerConnection?.playQueue(
                                    YouTubeQueue(
                                        WatchEndpoint(videoId = firstItem?.id, playlistId = playlistId),
                                        firstItem?.toMediaMetadata()
                                    )
                                )
                            }
                        }.onFailure {
                            reportException(it)
                        }
                    }
                }
            }
        }
    }

    @SuppressLint("ObsoleteSdkInt")
    private fun setSystemBarAppearance(isDark: Boolean) {
        WindowCompat.getInsetsController(window, window.decorView.rootView).apply {
            isAppearanceLightStatusBars = !isDark
            isAppearanceLightNavigationBars = !isDark
        }
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
    }

    /** Plays the song a recognition notification was tapped for and opens the player on it. */
    private fun playRecognized(title: String, artist: String, navController: NavHostController) {
        val query = "$title $artist".trim()
        lifecycle.coroutineScope.launch {
            val song = findRecognizedSong(title, artist)
            val connection = withTimeoutOrNull(5_000L) { snapshotFlow { playerConnection }.filterNotNull().first() }
            if (song == null || connection == null) {
                navController.navigate("search/${URLEncoder.encode(query, "UTF-8")}")
                return@launch
            }
            openPlayerFor = song.id
            connection.playQueue(YouTubeQueue.radio(song.toMediaMetadata()))
        }
    }

    private fun handleRecognitionIntent(
        intent: Intent,
        navController: NavHostController,
    ) {
        if (intent.action != ACTION_RECOGNITION) return
        val title = intent.getStringExtra(RecognitionForegroundService.EXTRA_RECOGNITION_TITLE)
        if (title != null) {
            // Handled once: this intent comes by twice, and again when the screen is rebuilt.
            intent.action = null
            NotificationManagerCompat.from(this).cancel(RecognitionForegroundService.RESULT_NOTIFICATION_ID)
            if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) {
                playRecognized(title, intent.getStringExtra(RecognitionForegroundService.EXTRA_RECOGNITION_ARTIST).orEmpty(), navController)
            }
            return
        }
        val autoStart = intent.getBooleanExtra(EXTRA_AUTO_START_RECOGNITION, false)

        intent.removeExtra(EXTRA_AUTO_START_RECOGNITION)
        navController.navigate(if (autoStart) "recognition?autoStart=true" else "recognition") {
            launchSingleTop = true
        }
    }

    private fun handleAssistantSearchIntent(
        intent: Intent,
        navController: NavHostController,
    ) {
        if (intent.action == android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH) {
            val query = intent.getStringExtra(android.app.SearchManager.QUERY) ?: return
            navController.navigate("search/${URLEncoder.encode(query, "UTF-8")}")
        }
    }

    private fun handleUpdateIntent(
        intent: Intent?,
        navController: NavHostController,
    ) {
        if (intent == null) return
        if (intent.action == ACTION_UPDATE || intent.getBooleanExtra("open_update", false)) {
            if (intent.action == ACTION_UPDATE) {
                intent.action = null
            }
            intent.removeExtra("open_update")
            navController.navigate("settings/about?showDialog=true") {
                launchSingleTop = true
            }
        }
    }
}

val LocalDatabase = staticCompositionLocalOf<MusicDatabase> { error("No database provided") }

val LocalPlayerConnection = staticCompositionLocalOf<PlayerConnection?> { error("No PlayerConnection provided") }

val LocalPlayerAwareWindowInsets = compositionLocalOf<WindowInsets> { error("No WindowInsets provided") }
val LocalDownloadUtil = staticCompositionLocalOf<DownloadUtil> { error("No DownloadUtil provided") }
val LocalSyncUtils = staticCompositionLocalOf<SyncUtils> { error("No SyncUtils provided") }
val LocalListenTogetherManager = staticCompositionLocalOf<hyro.music.bish4l.listentogether.ListenTogetherManager?> { null }
/** Whether the full player covers the page. Asked for and not handed down, so that opening the player builds no page again. */
val LocalIsPlayerExpanded = staticCompositionLocalOf<() -> Boolean> { { false } }






