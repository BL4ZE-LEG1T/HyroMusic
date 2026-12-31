

package hyro.music.bish4l.ui.player

import androidx.compose.ui.semantics.clearAndSetSemantics
import hyro.music.bish4l.ui.utils.resize
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.view.WindowManager
import android.widget.Toast
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.produceState
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.lerp
import kotlin.math.roundToInt
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.toArgb
import coil3.size.Size as CoilSize
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Player.STATE_ENDED
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.navigation.NavController
import androidx.palette.graphics.Palette
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.toBitmap
import hyro.music.bish4l.LocalDatabase
import hyro.music.bish4l.LocalDownloadUtil
import hyro.music.bish4l.LocalListenTogetherManager
import hyro.music.bish4l.LocalPlayerConnection
import hyro.music.bish4l.R
import hyro.music.bish4l.playback.video.convertedVideoChannel
import hyro.music.bish4l.ui.component.HeartBurstIcon
import hyro.music.bish4l.ui.component.liquidGlass
import hyro.music.bish4l.constants.AudioQuality
import hyro.music.bish4l.constants.AudioQualityKey
import hyro.music.bish4l.constants.CropAlbumArtKey
import hyro.music.bish4l.constants.DarkModeKey
import hyro.music.bish4l.constants.HidePlayerThumbnailKey
import hyro.music.bish4l.constants.HideStatusBarOnFullscreenKey
import hyro.music.bish4l.constants.ShowLyricsOnPlayerKey
import hyro.music.bish4l.constants.EnableLyricsThumbnailPlayPauseKey
import hyro.music.bish4l.constants.KeepScreenOn
import hyro.music.bish4l.constants.PlayerBackgroundStyle
import hyro.music.bish4l.constants.PlayerBackgroundStyleKey
import hyro.music.bish4l.constants.PlayerButtonsStyle
import hyro.music.bish4l.constants.PlayerButtonsStyleKey
import hyro.music.bish4l.constants.PlayerHorizontalPadding
import hyro.music.bish4l.constants.QueuePeekHeight
import hyro.music.bish4l.constants.SliderStyle
import hyro.music.bish4l.constants.SliderStyleKey
import hyro.music.bish4l.constants.SquigglySliderKey
import hyro.music.bish4l.constants.SwipeLyricsKey
import hyro.music.bish4l.constants.ThumbnailCornerRadius
import hyro.music.bish4l.constants.UseNewPlayerDesignKey
import hyro.music.bish4l.constants.DEFAULT_USE_NEW_PLAYER_DESIGN
import hyro.music.bish4l.constants.DEFAULT_SHOW_CODEC_ON_PLAYER
import hyro.music.bish4l.db.entities.LyricsEntity
import hyro.music.bish4l.extensions.SwipeGesture
import hyro.music.bish4l.extensions.togglePlayPause
import hyro.music.bish4l.extensions.toggleRepeatMode
import hyro.music.bish4l.models.MediaMetadata
import hyro.music.bish4l.playback.ExoDownloadService
import hyro.music.bish4l.app.getConnectedBluetoothDeviceName
import hyro.music.bish4l.app.isBuds
import hyro.music.bish4l.app.isSpeaker
import hyro.music.bish4l.app.AudioDeviceBottomSheet
import hyro.music.bish4l.ui.component.BottomSheet
import hyro.music.bish4l.ui.component.BottomSheetState
import hyro.music.bish4l.ui.component.CastButton
import dev.chrisbanes.haze.HazeState
import hyro.music.bish4l.ui.component.LocalBottomSheetPageState
import hyro.music.bish4l.ui.component.LocalHazeState
import hyro.music.bish4l.ui.component.rememberReadySheetState
import hyro.music.bish4l.app.AudioDeviceBottomSheet
import hyro.music.bish4l.ui.component.LocalMenuState
import hyro.music.bish4l.ui.component.Lyrics
import hyro.music.bish4l.ui.component.PlayerSliderTrack
import hyro.music.bish4l.ui.component.ResizableIconButton
import hyro.music.bish4l.ui.component.SquigglySlider
import hyro.music.bish4l.ui.component.WavySlider
import hyro.music.bish4l.ui.component.rememberBottomSheetState
import hyro.music.bish4l.ui.menu.OldPlayerMenu
import hyro.music.bish4l.ui.menu.PlayerMenu
import hyro.music.bish4l.ui.component.VolumeSlider
import hyro.music.bish4l.ui.screens.settings.DarkMode
import hyro.music.bish4l.ui.theme.PlayerColorExtractor
import hyro.music.bish4l.ui.theme.PlayerSliderColors
import hyro.music.bish4l.ui.utils.LocalPerformanceProfile
import hyro.music.bish4l.ui.utils.ShowMediaInfo
import hyro.music.bish4l.ui.utils.ShowOffsetDialog
import hyro.music.bish4l.utils.makeTimeString
import hyro.music.bish4l.utils.isLocalMediaId
import hyro.music.bish4l.utils.rememberEnumPreference
import hyro.music.bish4l.utils.rememberPreference
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import hyro.music.bish4l.ui.component.Icon as MIcon
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.DefaultLoadControl
import android.view.TextureView
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import hyro.music.bish4l.applecanvas.AppleMusicCanvasProvider
import hyro.music.bish4l.canvas.CanvasArtwork
import hyro.music.bish4l.canvas.TidalCanvasProvider
import hyro.music.bish4l.constants.CanvasThumbnailAnimationKey
import hyro.music.bish4l.extensions.metadata
import hyro.music.bish4l.ui.player.CanvasArtworkPlaybackCache
import hyro.music.bish4l.ui.player.normalizeCanvasArtistName
import hyro.music.bish4l.ui.player.normalizeCanvasSongTitle
import hyro.music.bish4l.echomusiccanvas.echomusicCanvasProvider
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.geometry.Size

private data class WavyShape(
    val sides: Int,
    val indent: Float,
    val rotationDegrees: Float
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val path = Path()
        val maxRadiusX = size.width / 2f
        val maxRadiusY = size.height / 2f
        val cx = size.width / 2f
        val cy = size.height / 2f

        val steps = 120
        val rotationRad = rotationDegrees * Math.PI / 180.0
        for (i in 0..steps) {
            val angle = i * Math.PI * 2 / steps
            val bumpAngle = angle - rotationRad
            val r = 1f - indent + indent * cos(sides * bumpAngle)
            val x = cx + maxRadiusX * r * cos(angle)
            val y = cy + maxRadiusY * r * sin(angle)
            if (i == 0) path.moveTo(x.toFloat(), y.toFloat())
            else path.lineTo(x.toFloat(), y.toFloat())
        }
        path.close()
        return Outline.Generic(path)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BottomSheetPlayer(
    state: BottomSheetState,
    navController: NavController,
    modifier: Modifier = Modifier,
    pureBlack: Boolean,
    onVideoFullScreen: () -> Unit = {},
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val clipboardManager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val menuState = LocalMenuState.current
    val bottomSheetPageState = LocalBottomSheetPageState.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val perfProfile = LocalPerformanceProfile.current
    val playerHazeState = remember { HazeState() }
    val soundSheet = rememberReadySheetState()
    var showAutomix by remember { mutableStateOf(false) }

    val (useNewPlayerDesign, onUseNewPlayerDesignChange) = rememberPreference(
        UseNewPlayerDesignKey,
        defaultValue = DEFAULT_USE_NEW_PLAYER_DESIGN
    )
    val showCodecOnPlayer by rememberPreference(hyro.music.bish4l.constants.ShowCodecOnPlayerKey, DEFAULT_SHOW_CODEC_ON_PLAYER)
    val hidePlayerSlider by rememberPreference(hyro.music.bish4l.constants.HidePlayerSliderKey, true)
    val (hidePlayerThumbnail, onHidePlayerThumbnailChange) = rememberPreference(HidePlayerThumbnailKey, false)
    val cropAlbumArt by rememberPreference(CropAlbumArtKey, false)
    val showLyricsOnPlayer by rememberPreference(ShowLyricsOnPlayerKey, true)
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val isLocalMedia = mediaMetadata?.id?.isLocalMediaId() == true

    val playerBackgroundPref by rememberEnumPreference(
        key = PlayerBackgroundStyleKey,
        defaultValue = PlayerBackgroundStyle.GLOW_ANIMATED
    )
    val playerBackground = playerBackgroundPref
    val playerButtonsStyle by rememberEnumPreference(
        key = PlayerButtonsStyleKey,
        defaultValue = PlayerButtonsStyle.DEFAULT
    )

    val isSystemInDarkTheme = isSystemInDarkTheme()
    val darkTheme by rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.ON)
    val useDarkTheme = remember(darkTheme, isSystemInDarkTheme) {
        if (darkTheme == DarkMode.AUTO) isSystemInDarkTheme else darkTheme == DarkMode.ON
    }

    val dataSaverEnabled by rememberPreference(key = hyro.music.bish4l.constants.DataSaverEnabledKey, defaultValue = false)
    val enableCanvasPref by rememberPreference(CanvasThumbnailAnimationKey, true)
    val enableCanvas = if (dataSaverEnabled) false else enableCanvasPref

    val shouldUseDarkButtonColors = remember(playerBackground, useDarkTheme) {
        when (playerBackground) {
            PlayerBackgroundStyle.BLUR, PlayerBackgroundStyle.GRADIENT, PlayerBackgroundStyle.GLOW_ANIMATED, PlayerBackgroundStyle.APPLE_MUSIC, PlayerBackgroundStyle.LIVE_MESH -> true
            PlayerBackgroundStyle.DEFAULT -> useDarkTheme
        }
    }
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val isCrossfading by playerConnection.isCrossfading.collectAsState()
    val isAutomixing by playerConnection.isAutomixing.collectAsState()
    val automixDebug by playerConnection.automixDebugInfo.collectAsState()
    val automixDebugOverlayEnabled by rememberPreference(hyro.music.bish4l.constants.AutomixDebugOverlayKey, false)

    var currentAudioFormat by remember { mutableStateOf<androidx.media3.common.Format?>(null) }
    DisposableEffect(playerConnection, isCrossfading) {
        val playerToListen = playerConnection.player
        val listener = object : Player.Listener {
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                val audioTrack = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO }
                currentAudioFormat = audioTrack?.getTrackFormat(0)
            }
        }
        playerToListen.addListener(listener)
        currentAudioFormat = playerToListen.currentTracks.groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO }?.getTrackFormat(0)
        onDispose {
            playerToListen.removeListener(listener)
        }
    }
    val swipeLyrics by rememberPreference(SwipeLyricsKey, false)
    val enableLyricsThumbnailPlayPause by rememberPreference(EnableLyricsThumbnailPlayPauseKey, false)
    val isKeepScreenOn by rememberPreference(KeepScreenOn, false)
    val keepScreenOn = isPlaying && isKeepScreenOn

    DisposableEffect(playerBackground, state.isExpanded, useDarkTheme, keepScreenOn, mediaMetadata?.id) {
        val window = (context as? android.app.Activity)?.window
        if (window != null && state.isExpanded) {
            val insetsController = WindowCompat.getInsetsController(window, window.decorView)

            val isLocal = mediaMetadata?.id?.isLocalMediaId() == true
            if (isLocal || playerBackground in listOf(PlayerBackgroundStyle.BLUR, PlayerBackgroundStyle.GRADIENT, PlayerBackgroundStyle.GLOW_ANIMATED, PlayerBackgroundStyle.APPLE_MUSIC, PlayerBackgroundStyle.LIVE_MESH)) {
                insetsController.isAppearanceLightStatusBars = false
            } else {
                insetsController.isAppearanceLightStatusBars = !useDarkTheme
            }

            if (keepScreenOn && state.isExpanded)
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        onDispose {
            if (window != null) {
                val insetsController = WindowCompat.getInsetsController(window, window.decorView)
                insetsController.isAppearanceLightStatusBars = !useDarkTheme
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }
    val onBackgroundColor = when (playerBackground) {
        PlayerBackgroundStyle.DEFAULT -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val useBlackBackground =
        remember(isSystemInDarkTheme, darkTheme, pureBlack) {
            val useDarkTheme =
                if (darkTheme == DarkMode.AUTO) isSystemInDarkTheme else darkTheme == DarkMode.ON
            useDarkTheme && pureBlack
        }

    val playbackState by playerConnection.playbackState.collectAsState()
    val isPreparing by playerConnection.isPreparing.collectAsState()
    val currentFormatEntity by database.format(mediaMetadata?.id).collectAsState(initial = null)
    val currentSong by playerConnection.currentSong.collectAsState(initial = null)
    val automix by playerConnection.service.automixItems.collectAsState()
    val repeatMode by playerConnection.repeatMode.collectAsState()
    val canSkipPrevious by playerConnection.canSkipPrevious.collectAsState()
    val canSkipNext by playerConnection.canSkipNext.collectAsState()
    val isMuted by playerConnection.isMuted.collectAsState()
    val playerVolume by playerConnection.service.playerVolume.collectAsState()

    val (audioQuality) = rememberEnumPreference(
        AudioQualityKey,
        defaultValue = AudioQuality.OPUS
    )
    val sliderStyle by rememberEnumPreference(SliderStyleKey, SliderStyle.WAVY)
    val squigglySlider by rememberPreference(SquigglySliderKey, defaultValue = false)


    val listenTogetherManager = LocalListenTogetherManager.current
    val isListenTogetherGuest by listenTogetherManager?.guestPlaybackRestricted?.collectAsState(initial = false) ?: remember { mutableStateOf(false) }


    val castHandler = remember(playerConnection) {
        try {
            playerConnection.service.castConnectionHandler
        } catch (e: Exception) {
            null
        }
    }
    val isCasting by castHandler?.isCasting?.collectAsState() ?: remember { mutableStateOf(false) }
    val castDeviceName by castHandler?.castDeviceName?.collectAsState() ?: remember { mutableStateOf(null) }
    val castPosition by castHandler?.castPosition?.collectAsState() ?: remember { mutableLongStateOf(0L) }
    val castDuration by castHandler?.castDuration?.collectAsState() ?: remember { mutableLongStateOf(0L) }
    val castIsPlaying by castHandler?.castIsPlaying?.collectAsState() ?: remember { mutableStateOf(false) }
    val castVolume by castHandler?.castVolume?.collectAsState() ?: remember { mutableFloatStateOf(1f) }


    val effectiveIsPlaying = if (isCasting) castIsPlaying else isPlaying



    val positionState = remember { mutableLongStateOf(0L) }
    val durationState = remember { mutableLongStateOf(0L) }


    var position by positionState
    var duration by durationState

    val effectivePosition by remember {
        derivedStateOf {
            if (isCasting) {
                castPosition
            } else {
                position
            }
        }
    }

    var sliderPosition by remember {
        mutableStateOf<Long?>(null)
    }
    val currentSliderPositionState by rememberUpdatedState(sliderPosition)
    val sharedSliderPositionProvider = remember { { currentSliderPositionState } }
    val sharedPositionProvider = remember { { effectivePosition } }

    val automixDebugOverlay: @Composable () -> Unit = {
        if (automixDebugOverlayEnabled) {
            automixDebug?.let { dbg ->
                val mono = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.sp,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                )
                Column(
                    modifier = Modifier
                        .padding(horizontal = PlayerHorizontalPadding, vertical = 4.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(6.dp)
                ) {
                    Text("AUTOMIX  ${dbg.status}", style = mono, color = Color.White)
                    Text(
                        "out: ${dbg.outBpm?.let { "%.1f bpm".format(it) } ?: "—"}" +
                                (dbg.outConfidence?.let { "  conf %.2f".format(it) } ?: "") +
                                (dbg.outMixOutMs?.takeIf { it > 0 }?.let { "  mixOut ${makeTimeString(it)}" } ?: ""),
                        style = mono, color = Color.White.copy(alpha = 0.85f)
                    )
                    Text(
                        "in:  ${dbg.inBpm?.let { "%.1f bpm".format(it) } ?: "—"}" +
                                (dbg.inConfidence?.let { "  conf %.2f".format(it) } ?: "") +
                                (dbg.inMixInMs?.takeIf { it > 0 }?.let { "  mixIn ${makeTimeString(it)}" } ?: ""),
                        style = mono, color = Color.White.copy(alpha = 0.85f)
                    )
                    if (dbg.triggerTimeMs != null) {
                        val remainingS = ((dbg.triggerTimeMs - (sliderPosition ?: effectivePosition)) / 1000).coerceAtLeast(0)
                        Text(
                            "mix @ ${makeTimeString(dbg.triggerTimeMs)} (in ${remainingS}s)" +
                                    (dbg.incomingStartMs?.let { "  from ${makeTimeString(it)}" } ?: "") +
                                    (dbg.tempoRatio?.let { "  ×%.3f".format(it) } ?: ""),
                            style = mono, color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }
    }

    var lastManualSeekTime by remember { mutableLongStateOf(0L) }

    var gradientColors by remember {
        mutableStateOf<List<Color>>(emptyList())
    }
    val gradientColorsCache = remember { android.util.LruCache<String, List<Color>>(48) }

    LaunchedEffect(canSkipNext, automix.firstOrNull()?.mediaId) {
        // Not in a room: its queue holds only what the people in it chose.
        if (!canSkipNext && automix.isNotEmpty() && playerConnection.roomController?.isInRoom != true) {
            playerConnection.service.addToQueueAutomix(automix[0], 0)
        }
    }

    val bluetoothDeviceName by produceState<String?>(initialValue = getConnectedBluetoothDeviceName(context)) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                value = getConnectedBluetoothDeviceName(context)
            }
        }

        val callback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            object : android.media.AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out android.media.AudioDeviceInfo>?) {
                    value = getConnectedBluetoothDeviceName(context)
                }
                override fun onAudioDevicesRemoved(removedDevices: Array<out android.media.AudioDeviceInfo>?) {
                    value = getConnectedBluetoothDeviceName(context)
                }
            }
        } else null

        val filter = IntentFilter().apply {
            addAction(AudioManager.ACTION_HEADSET_PLUG)
            addAction("android.bluetooth.adapter.action.STATE_CHANGED")
            addAction("android.bluetooth.device.action.ACL_CONNECTED")
            addAction("android.bluetooth.device.action.ACL_DISCONNECTED")
            addAction("android.media.AUDIO_BECOMING_NOISY")
        }

        context.registerReceiver(receiver, filter)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && callback != null) {
            audioManager.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        }

        awaitDispose {
            context.unregisterReceiver(receiver)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && callback != null) {
                audioManager.unregisterAudioDeviceCallback(callback)
            }
        }
    }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxSystemVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat() }
    val systemVolume by produceState(initialValue = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxSystemVolume) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == "android.media.VOLUME_CHANGED_ACTION") {
                    value = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxSystemVolume
                }
            }
        }
        val filter = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
        context.registerReceiver(receiver, filter)
        awaitDispose {
            context.unregisterReceiver(receiver)
        }
    }

    val defaultGradientColors = listOf(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.surfaceVariant)
    val fallbackColor = MaterialTheme.colorScheme.surface.toArgb()

    LaunchedEffect(mediaMetadata?.id, playerBackground) {
        if (playerBackground == PlayerBackgroundStyle.GRADIENT || playerBackground == PlayerBackgroundStyle.GLOW_ANIMATED) {
            val currentMetadata = mediaMetadata
            if (currentMetadata != null && currentMetadata.thumbnailUrl != null) {
                val cachedColors = gradientColorsCache.get(currentMetadata.id)
                if (cachedColors != null) {
                    gradientColors = cachedColors
                    return@LaunchedEffect
                }
                withContext(Dispatchers.IO) {
                    val request = ImageRequest.Builder(context)
                        .data(currentMetadata.thumbnailUrl)
                        .size(100, 100)
                        .allowHardware(false)
                        .memoryCacheKey("gradient_${currentMetadata.id}")
                        .build()

                    val result = runCatching { context.imageLoader.execute(request) }.getOrNull()
                    if (result != null) {
                        val bitmap = result.image?.toBitmap()
                        if (bitmap != null) {
                            val palette = withContext(Dispatchers.Default) {
                                Palette.from(bitmap)
                                    .maximumColorCount(8)
                                    .resizeBitmapArea(100 * 100)
                                    .generate()
                            }
                            val extractedColors = if (playerBackground == PlayerBackgroundStyle.GLOW_ANIMATED) {
                                listOfNotNull(
                                    palette.getVibrantColor(fallbackColor).let { Color(it) },
                                    palette.getLightVibrantColor(fallbackColor).let { Color(it) },
                                    palette.getDarkVibrantColor(fallbackColor).let { Color(it) },
                                    palette.getMutedColor(fallbackColor).let { Color(it) },
                                    palette.getLightMutedColor(fallbackColor).let { Color(it) },
                                    palette.getDarkMutedColor(fallbackColor).let { Color(it) }
                                ).distinct()
                            } else {
                                PlayerColorExtractor.extractGradientColors(
                                    palette = palette,
                                    fallbackColor = fallbackColor
                                )
                            }
                            gradientColorsCache.put(currentMetadata.id, extractedColors)
                            withContext(Dispatchers.Main) { gradientColors = extractedColors }
                        }
                    }
                }
            }
        } else {
            gradientColors = emptyList()
        }
    }

    val TextBackgroundColor by animateColorAsState(
        targetValue = when {
            isLocalMedia -> Color.White
            playerBackground == PlayerBackgroundStyle.DEFAULT -> MaterialTheme.colorScheme.onBackground
            else -> Color.White
        },
        label = "TextBackgroundColor"
    )

    val icBackgroundColor by animateColorAsState(
        targetValue = when {
            isLocalMedia -> Color.Black
            playerBackground == PlayerBackgroundStyle.DEFAULT -> MaterialTheme.colorScheme.surface
            else -> Color.Black
        },
        label = "icBackgroundColor"
    )

    var canvasArtwork by remember(mediaMetadata?.id) { mutableStateOf<CanvasArtwork?>(null) }
    var canvasFetchInFlight by remember(mediaMetadata?.id) { mutableStateOf(false) }

    LaunchedEffect(mediaMetadata?.id, playerBackground, enableCanvas, perfProfile.allowLiveShaders) {
        if (playerBackground != PlayerBackgroundStyle.APPLE_MUSIC || !enableCanvas || !perfProfile.allowLiveShaders) {
            canvasArtwork = null
            return@LaunchedEffect
        }
        val item = mediaMetadata ?: return@LaunchedEffect


        CanvasArtworkPlaybackCache.get(item.id)?.let { cached ->
            canvasArtwork = cached
            return@LaunchedEffect
        }

        if (canvasFetchInFlight) return@LaunchedEffect
        canvasFetchInFlight = true

        withContext(Dispatchers.IO) {
            val storefront = Locale.getDefault().country.lowercase(Locale.ROOT).takeIf { it.length == 2 } ?: "us"
            val requestedTitle = item.title
            val requestedArtist = item.artists.joinToString { it.name }
            val requestedAlbum = item.album?.title ?: ""

            val s = normalizeCanvasSongTitle(requestedTitle)
            val a = normalizeCanvasArtistName(requestedArtist)

            val fetched = echomusicCanvasProvider.getBySongArtist(s, a)
                ?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }
                ?: TidalCanvasProvider.getBySongArtist(s, a, requestedAlbum)
                    ?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }
                ?: AppleMusicCanvasProvider.getBySongArtist(s, a, requestedAlbum, storefront)
                    ?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }

            val validated = fetched?.let { artwork ->
                val localArtists = splitAndNormalizeArtists(requestedArtist)
                val returnedArtists = splitAndNormalizeArtists(artwork.artist ?: "")
                val artistMatches = localArtists.isNotEmpty() && returnedArtists.isNotEmpty() &&
                        (localArtists.any { local -> returnedArtists.any { it.equals(local, ignoreCase = true) } })

                if (artistMatches) artwork else null
            }

            withContext(Dispatchers.Main) {
                canvasArtwork = validated
                if (validated != null) {
                    CanvasArtworkPlaybackCache.put(item.id, validated)
                }
                canvasFetchInFlight = false
            }
        }
    }

    val (textButtonColor, iconButtonColor) = when {
        isLocalMedia ||
                playerBackground == PlayerBackgroundStyle.BLUR ||
                playerBackground == PlayerBackgroundStyle.GRADIENT ||
                playerBackground == PlayerBackgroundStyle.GLOW_ANIMATED ||
                playerBackground == PlayerBackgroundStyle.APPLE_MUSIC ||
                playerBackground == PlayerBackgroundStyle.LIVE_MESH -> {
            when (playerButtonsStyle) {
                PlayerButtonsStyle.DEFAULT -> Pair(Color.White, Color.Black)
                PlayerButtonsStyle.PRIMARY -> Pair(
                    MaterialTheme.colorScheme.primary,
                    MaterialTheme.colorScheme.onPrimary
                )
                PlayerButtonsStyle.TERTIARY -> Pair(
                    MaterialTheme.colorScheme.tertiary,
                    MaterialTheme.colorScheme.onTertiary
                )
            }
        }
        else -> {
            when (playerButtonsStyle) {
                PlayerButtonsStyle.DEFAULT ->
                    if (useDarkTheme) Pair(Color.White, Color.Black)
                    else Pair(Color.Black, Color.White)
                PlayerButtonsStyle.PRIMARY -> Pair(
                    MaterialTheme.colorScheme.primary,
                    MaterialTheme.colorScheme.onPrimary
                )
                PlayerButtonsStyle.TERTIARY -> Pair(
                    MaterialTheme.colorScheme.tertiary,
                    MaterialTheme.colorScheme.onTertiary
                )
            }
        }
    }


    val (sideButtonContainerColor, sideButtonContentColor) = when (playerButtonsStyle) {
        PlayerButtonsStyle.DEFAULT -> Pair(
            Color.White.copy(alpha = 0.2f),
            Color.White
        )
        PlayerButtonsStyle.PRIMARY -> Pair(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
        PlayerButtonsStyle.TERTIARY -> Pair(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer
        )
    }

    val download by LocalDownloadUtil.current.getDownload(mediaMetadata?.original?.id ?: "")
        .collectAsState(initial = null)

    val sleepTimerEnabled =
        remember(
            playerConnection.service.sleepTimer.triggerTime,
            playerConnection.service.sleepTimer.pauseWhenSongEnd
        ) {
            playerConnection.service.sleepTimer.isActive
        }

    var sleepTimerTimeLeft by remember {
        mutableLongStateOf(0L)
    }

    LaunchedEffect(sleepTimerEnabled) {
        if (sleepTimerEnabled) {
            while (isActive) {
                sleepTimerTimeLeft =
                    if (playerConnection.service.sleepTimer.pauseWhenSongEnd) {
                        playerConnection.player.duration - playerConnection.player.currentPosition
                    } else {
                        playerConnection.service.sleepTimer.triggerTime - System.currentTimeMillis()
                    }
                delay(1000L)
            }
        }
    }

    var showSleepTimerDialog by remember {
        mutableStateOf(false)
    }

    var sleepTimerValue by remember {
        mutableFloatStateOf(30f)
    }
    if (showSleepTimerDialog) {
        AlertDialog(
            properties = DialogProperties(usePlatformDefaultWidth = false),
            onDismissRequest = { showSleepTimerDialog = false },
            icon = {
                Icon(
                    painter = painterResource(R.drawable.bedtime),
                    contentDescription = null
                )
            },
            title = { Text(stringResource(R.string.sleep_timer)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSleepTimerDialog = false
                        playerConnection.service.sleepTimer.start(sleepTimerValue.roundToInt())
                    },
                ) {
                    Text(stringResource(android.R.string.ok))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSleepTimerDialog = false },
                ) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = pluralStringResource(
                            R.plurals.minute,
                            sleepTimerValue.roundToInt(),
                            sleepTimerValue.roundToInt()
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                    )

                    Slider(
                        value = sleepTimerValue,
                        onValueChange = { sleepTimerValue = it },
                        valueRange = 5f..120f,
                        steps = (120 - 5) / 5 - 1,
                    )

                    OutlinedIconButton(
                        onClick = {
                            showSleepTimerDialog = false
                            playerConnection.service.sleepTimer.start(-1)
                        },
                    ) {
                        Text(stringResource(R.string.end_of_song))
                    }
                }
            },
        )
    }

    var showChoosePlaylistDialog by rememberSaveable {
        mutableStateOf(false)
    }

    var showInlineLyrics by rememberSaveable {
        mutableStateOf(false)
    }

    val lyricsMorphEasing = remember { CubicBezierEasing(0.26f, 0.0f, 0.16f, 1.0f) }

    val lyricsProgress by animateFloatAsState(
        targetValue = if (showInlineLyrics) 1f else 0f,
        animationSpec = tween(
            durationMillis = 500,
            easing = lyricsMorphEasing
        ),
        label = "lyricsProgress"
    )

    var showLyricsContent by rememberSaveable {
        mutableStateOf(showInlineLyrics)
    }

    LaunchedEffect(showInlineLyrics) {
        if (showInlineLyrics) {
            delay(230L)
            showLyricsContent = true
        } else {
            showLyricsContent = false
        }
    }

    val lyricsFadeProgress by animateFloatAsState(
        targetValue = if (showLyricsContent) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (showLyricsContent) 360 else 200,
            easing = lyricsMorphEasing
        ),
        label = "lyricsFadeProgress"
    )

    val lyricsPrepared = rememberLyricsPrepared(
        songId = mediaMetadata?.original?.id,
        lyricsOpen = showInlineLyrics,
        playerOpen = state.isExpanded,
    )

    var isFullScreen by rememberSaveable {
        mutableStateOf(false)
    }

    val fullscreenEasing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
    val targetFullScreen = isFullScreen && showInlineLyrics
    val fullscreenProgress by animateFloatAsState(
        targetValue = if (targetFullScreen) 1f else 0f,
        animationSpec = tween(
            durationMillis = 400,
            easing = fullscreenEasing
        ),
        label = "fullscreenProgress"
    )

    LaunchedEffect(showInlineLyrics) {
        if (!showInlineLyrics && isFullScreen) {
            isFullScreen = false
        }
    }

    val hideStatusBarOnFullscreen by rememberPreference(HideStatusBarOnFullscreenKey, defaultValue = false)

    DisposableEffect(targetFullScreen, hideStatusBarOnFullscreen) {
        val window = (context as? android.app.Activity)?.window
        if (window != null) {
            val insetsController = WindowCompat.getInsetsController(window, window.decorView)
            if (targetFullScreen && hideStatusBarOnFullscreen) {
                insetsController.hide(WindowInsetsCompat.Type.statusBars())
                insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                insetsController.show(WindowInsetsCompat.Type.statusBars())
            }
        }

        onDispose {
            if (window != null) {
                val insetsController = WindowCompat.getInsetsController(window, window.decorView)
                insetsController.show(WindowInsetsCompat.Type.statusBars())
            }
        }
    }




    LaunchedEffect(isPlaying, isCasting, state.isCollapsed, state.isDismissed) {
        // Nothing counts while only the mini player shows, so a paused song needs its place read when the player opens.
        if (!isCasting && sliderPosition == null) {
            position = playerConnection.player.currentPosition
            duration = playerConnection.player.duration
        }
        if (!isCasting && isPlaying && !state.isDismissed) {
            val pollIntervalMs = if (state.isCollapsed) 250L else 100L
            while (isActive) {
                delay(pollIntervalMs)
                if (sliderPosition == null) {
                    position = playerConnection.player.currentPosition
                    duration = playerConnection.player.duration
                }
            }
        }
    }


    LaunchedEffect(playbackState, mediaMetadata?.id) {
        if (!isCasting) {
            position = playerConnection.player.currentPosition
            duration = playerConnection.player.duration
        }
    }



    LaunchedEffect(isCasting, castPosition, castDuration) {
        if (isCasting && sliderPosition == null) {
            val timeSinceManualSeek = System.currentTimeMillis() - lastManualSeekTime
            if (timeSinceManualSeek > 1500) {

                position = castPosition
                if (castDuration > 0) duration = castDuration
            }
        }
    }

    val dismissedBound = QueuePeekHeight + WindowInsets.systemBars.asPaddingValues().calculateBottomPadding()

    val queueSheetState = rememberBottomSheetState(
        dismissedBound = dismissedBound,
        expandedBound = state.expandedBound,
        collapsedBound = dismissedBound + 1.dp,
        initialAnchor = 1
    )

    var wasQueueExpanded by remember { mutableStateOf(false) }
    LaunchedEffect(queueSheetState) {
        snapshotFlow {
            Triple(
                queueSheetState.isCollapsed || queueSheetState.isDismissed,
                queueSheetState.progress,
                queueSheetState.isExpanded
            )
        }.collect { (isClosed, progress, isExpanded) ->
            if (isExpanded || progress >= 0.85f) {
                wasQueueExpanded = true
            }
            if (wasQueueExpanded && (isClosed || progress < 0.75f)) {
                menuState.dismiss()
                bottomSheetPageState.dismiss()
                wasQueueExpanded = false
            }
        }
    }

    val bottomSheetBackgroundColor = when {
        isLocalMedia -> Color.Black
        playerBackground in listOf(PlayerBackgroundStyle.BLUR, PlayerBackgroundStyle.GRADIENT, PlayerBackgroundStyle.GLOW_ANIMATED, PlayerBackgroundStyle.APPLE_MUSIC) ->
            MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 1f)
        playerBackground == PlayerBackgroundStyle.LIVE_MESH -> Color.Black
        else ->
            if (useBlackBackground) Color.Black
            else MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 1f)
    }

    val isCanvasVisible by remember(state) {
        derivedStateOf { state.progress > 0.01f }
    }

    val isLandscapeLayout = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    var coverCardCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var appleMusicCardCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var thumbSlotCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var playerRootCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }

    var coverCardBoundsState by remember { mutableStateOf<Rect?>(null) }
    var appleMusicCardBoundsState by remember { mutableStateOf<Rect?>(null) }
    var thumbSlotBoundsState by remember { mutableStateOf<Rect?>(null) }

    fun updateCardBounds(root: LayoutCoordinates? = playerRootCoordinates, card: LayoutCoordinates? = coverCardCoordinates) {
        if (root != null && card != null && root.isAttached && card.isAttached) {
            coverCardBoundsState = root.localBoundingBoxOf(card, clipBounds = false)
        }
    }

    fun updateAppleCardBounds(root: LayoutCoordinates? = playerRootCoordinates, card: LayoutCoordinates? = appleMusicCardCoordinates) {
        if (root != null && card != null && root.isAttached && card.isAttached) {
            appleMusicCardBoundsState = root.localBoundingBoxOf(card, clipBounds = false)
        }
    }

    fun updateThumbBounds(root: LayoutCoordinates? = playerRootCoordinates, thumb: LayoutCoordinates? = thumbSlotCoordinates) {
        if (root != null && thumb != null && root.isAttached && thumb.isAttached) {
            thumbSlotBoundsState = root.localBoundingBoxOf(thumb, clipBounds = false)
        }
    }

    LaunchedEffect(playerBackground) {
        if (playerBackground != PlayerBackgroundStyle.APPLE_MUSIC) {
            appleMusicCardCoordinates = null
            appleMusicCardBoundsState = null
        } else {
            coverCardCoordinates = null
            coverCardBoundsState = null
        }
    }

    BottomSheet(
        state = state,
        modifier = modifier,
        hazeState = playerHazeState,
        background = {
            val backgroundThumbnailUrl = mediaMetadata?.thumbnailUrl ?: playerConnection.player.currentMediaItem?.mediaMetadata?.artworkUri?.toString()
            val liquidGlassPlayerEnabled = false // Temporarily disconnected from LiquidGlassPlayerEnabledKey
            val isGlass = liquidGlassPlayerEnabled && hyro.music.bish4l.ui.component.isGlassSupported()
            
            val solidBaseColor = if (pureBlack) Color.Black else MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 1f)
            val baseModifier = Modifier.fillMaxSize().background(solidBaseColor)
            val glassModifier = if (isGlass) {
                baseModifier.liquidGlass(
                    config = hyro.music.bish4l.ui.component.GlassEffectConfig(
                        globalEnabled = true,
                        surfaceOpacity = 0.4f,
                        blurRadius = 18f,
                        glassStyle = "liquid_glass"
                    ),
                    applyEdgeEffects = true,
                    drawHighlightAndShadow = true
                )
            } else {
                baseModifier.background(bottomSheetBackgroundColor)
            }

            Box(
                modifier = glassModifier
            ) {
                if (!isGlass) {
                    when (playerBackground) {
                        PlayerBackgroundStyle.BLUR -> {
                            AnimatedContent(
                                targetState = backgroundThumbnailUrl,
                                transitionSpec = {
                                    fadeIn(tween(800)).togetherWith(fadeOut(tween(800)))
                                },
                                label = "blurBackground"
                            ) { thumbnailUrl ->
                                if (thumbnailUrl != null) {
                                    val blurModel = remember(thumbnailUrl) {
                                        ImageRequest.Builder(context)
                                            .data(thumbnailUrl)
                                            .size(128, 128)
                                            .allowHardware(false)
                                            .crossfade(false)
                                            .build()
                                    }
                                    val blurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        Modifier.blur(((if (useDarkTheme) 150f else 100f) * perfProfile.blurRadiusScale).dp)
                                    } else {
                                        Modifier
                                    }
                                    Box(modifier = Modifier.graphicsLayer { alpha = state.progress.coerceIn(0f, 1f) }) {
                                        AsyncImage(
                                            model = blurModel,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .then(blurMod)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color.Black.copy(alpha = 0.3f))
                                        )
                                    }
                                }
                            }
                        }
                        PlayerBackgroundStyle.GRADIENT -> {
                            AnimatedContent(
                                targetState = gradientColors,
                                transitionSpec = {
                                    fadeIn(tween(800)).togetherWith(fadeOut(tween(800)))
                                },
                                label = "gradientBackground"
                            ) { colors ->
                                if (colors.isNotEmpty()) {
                                    val gradientColorStops = if (colors.size >= 3) {
                                        arrayOf(
                                            0.0f to colors[0],
                                            0.5f to colors[1],
                                            1.0f to colors[2]
                                        )
                                    } else {
                                        arrayOf(
                                            0.0f to colors[0],
                                            0.6f to colors[0].copy(alpha = 0.7f),
                                            1.0f to Color.Black
                                        )
                                    }
                                    Box(
                                        Modifier
                                            .fillMaxSize()
                                            .graphicsLayer { alpha = state.progress.coerceIn(0f, 1f) }
                                            .background(Brush.verticalGradient(colorStops = gradientColorStops))
                                            .background(Color.Black.copy(alpha = 0.2f))
                                    )
                                }
                            }
                        }
                        PlayerBackgroundStyle.GLOW_ANIMATED -> {
                            AnimatedContent(
                                targetState = gradientColors,
                                transitionSpec = {
                                    fadeIn(tween(1200)) togetherWith fadeOut(tween(1200))
                                },
                                label = "GlowAnimatedContent"
                            ) { colors ->
                                if (colors.isNotEmpty()) {
                                    hyro.music.bish4l.ui.component.GlowAnimatedGradient(
                                        colors = colors,
                                        isAnimated = !state.isCollapsed,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer { alpha = state.progress.coerceIn(0f, 1f) }
                                    )
                                }
                            }
                        }
                        PlayerBackgroundStyle.APPLE_MUSIC -> {
                            val canMorphAppleMusic = !isLandscapeLayout && appleMusicCardBoundsState != null && thumbSlotBoundsState != null
                            val landscapeClearArtworkAlpha by animateFloatAsState(
                                targetValue = if (showInlineLyrics) 0f else 1f,
                                animationSpec = tween(420, easing = lyricsMorphEasing),
                                label = "clearArtworkAlpha"
                            )
                            val clearArtworkAlpha = when {
                                isLandscapeLayout -> landscapeClearArtworkAlpha
                                canMorphAppleMusic -> if (lyricsProgress > 0f) 0f else 1f
                                else -> (1f - lyricsProgress).coerceIn(0f, 1f)
                            }
                            AnimatedContent(
                                targetState = backgroundThumbnailUrl,
                                transitionSpec = {
                                    fadeIn(tween(1200)).togetherWith(fadeOut(tween(1200)))
                                },
                                label = "appleMusicBackground"
                            ) { thumbnailUrl ->
                                if (thumbnailUrl != null) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer { alpha = state.progress.coerceIn(0f, 1f) }
                                    ) {

                                        val appleBlurModel = remember(thumbnailUrl) {
                                            ImageRequest.Builder(context)
                                                .data(thumbnailUrl)
                                                .size(128, 128)
                                                .allowHardware(false)
                                                .crossfade(false)
                                                .build()
                                        }
                                        val appleBlurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                            Modifier.blur((150f * perfProfile.blurRadiusScale).dp)
                                        } else {
                                            Modifier
                                        }
                                        AsyncImage(
                                            model = appleBlurModel,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .then(appleBlurMod)
                                        )

                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .fillMaxHeight(0.65f)
                                                .onGloballyPositioned { coords ->
                                                    appleMusicCardCoordinates = coords
                                                    updateAppleCardBounds(card = coords)
                                                }
                                                .graphicsLayer {
                                                    alpha = clearArtworkAlpha
                                                    compositingStrategy = CompositingStrategy.Offscreen
                                                }
                                                .drawWithContent {
                                                    drawContent()

                                                    drawRect(
                                                        brush = Brush.verticalGradient(
                                                            colorStops = arrayOf(
                                                                0.00f to Color.Black,
                                                                0.75f to Color.Black,
                                                                0.92f to Color.Black.copy(alpha = 0.4f),
                                                                1.00f to Color.Transparent,
                                                            )
                                                        ),
                                                        blendMode = BlendMode.DstIn
                                                    )
                                                }
                                        ) {
                                            val clearArtSizePx = if (perfProfile.isLowEnd) 512 else 768
                                            val clearArtModel = remember(thumbnailUrl, clearArtSizePx) {
                                                ImageRequest.Builder(context)
                                                    .data(thumbnailUrl)
                                                    .size(clearArtSizePx, clearArtSizePx)
                                                    .build()
                                            }
                                            AsyncImage(
                                                model = clearArtModel,
                                                contentDescription = null,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )

                                            if (enableCanvas && canvasArtwork != null && isCanvasVisible && perfProfile.allowLiveShaders && !state.isCollapsed) {
                                                BackgroundVideoView(
                                                    videoUrl = canvasArtwork?.animated ?: canvasArtwork?.videoUrl ?: "",
                                                    isPlaying = isPlaying,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                        }


                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(
                                                    Brush.verticalGradient(
                                                        listOf(
                                                            Color.Black.copy(alpha = 0.05f),
                                                            Color.Black.copy(alpha = 0.4f)
                                                        )
                                                    )
                                                )
                                        )
                                    }
                                } else {
                                    LaunchedEffect(Unit) {
                                        appleMusicCardCoordinates = null
                                        appleMusicCardBoundsState = null
                                    }
                                }
                            }
                        }
                        PlayerBackgroundStyle.LIVE_MESH -> {
                            val animateMesh = !state.isCollapsed && perfProfile.allowLiveShaders
                            val meshLayers = perfProfile.liveMeshLayerCount
                            val infiniteTransition = if (animateMesh) rememberInfiniteTransition(label = "liveMeshRotation") else null

                            val anchorRotationState: State<Float>? = infiniteTransition?.animateFloat(
                                initialValue = 0f,
                                targetValue = -360f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(80000, easing = LinearEasing),
                                    repeatMode = RepeatMode.Restart
                                ),
                                label = "anchorRotation"
                            )

                            val fastRotationState: State<Float>? = if (infiniteTransition != null && meshLayers >= 2) {
                                infiniteTransition.animateFloat(
                                    initialValue = 0f,
                                    targetValue = 360f,
                                    animationSpec = infiniteRepeatable(
                                        animation = tween(40000, easing = LinearEasing),
                                        repeatMode = RepeatMode.Restart
                                    ),
                                    label = "fastRotation"
                                )
                            } else {
                                null
                            }

                            val slowRotationState: State<Float>? = if (infiniteTransition != null && meshLayers >= 3) {
                                infiniteTransition.animateFloat(
                                    initialValue = 0f,
                                    targetValue = 360f,
                                    animationSpec = infiniteRepeatable(
                                        animation = tween(60000, easing = LinearEasing),
                                        repeatMode = RepeatMode.Restart
                                    ),
                                    label = "slowRotation"
                                )
                            } else {
                                null
                            }

                            AnimatedContent(
                                targetState = backgroundThumbnailUrl,
                                transitionSpec = {
                                    fadeIn(tween(1500)).togetherWith(fadeOut(tween(1500)))
                                },
                                label = "liveMeshBackground"
                            ) { thumbnailUrl ->
                                if (thumbnailUrl != null) {
                                    val meshRequest = remember(thumbnailUrl) {
                                        ImageRequest.Builder(context)
                                            .data(thumbnailUrl)
                                            .size(128, 128)
                                            .allowHardware(false)
                                            .crossfade(false)
                                            .build()
                                    }
                                    val baseBlurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        Modifier.blur((100f * perfProfile.blurRadiusScale).dp)
                                    } else {
                                        Modifier
                                    }
                                    val extraBlurMod = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        Modifier.blur((120f * perfProfile.blurRadiusScale).dp)
                                    } else {
                                        Modifier
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer {
                                                alpha = state.progress.coerceIn(0f, 1f)
                                                scaleX = 1.7f
                                                scaleY = 1.7f
                                            }
                                    ) {
                                        val matrix = remember {
                                            ColorMatrix().apply { setToSaturation(1.8f) }
                                        }
                                        val colorFilter = remember(matrix) { ColorFilter.colorMatrix(matrix) }

                                        AsyncImage(
                                            model = meshRequest,
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            colorFilter = colorFilter,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .then(baseBlurMod)
                                                .graphicsLayer { rotationZ = anchorRotationState?.value ?: 0f }
                                        )

                                        if (meshLayers >= 2) {
                                            AsyncImage(
                                                model = meshRequest,
                                                contentDescription = null,
                                                contentScale = ContentScale.Crop,
                                                colorFilter = colorFilter,
                                                alignment = Alignment.TopStart,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .then(extraBlurMod)
                                                    .graphicsLayer {
                                                        rotationZ = fastRotationState?.value ?: 0f
                                                        alpha = 0.6f
                                                    }
                                            )
                                        }

                                        if (meshLayers >= 3) {
                                            AsyncImage(
                                                model = meshRequest,
                                                contentDescription = null,
                                                contentScale = ContentScale.Crop,
                                                colorFilter = colorFilter,
                                                alignment = Alignment.BottomEnd,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .then(extraBlurMod)
                                                    .graphicsLayer {
                                                        rotationZ = slowRotationState?.value ?: 0f
                                                        alpha = 0.5f
                                                    }
                                            )
                                        }


                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color.Black.copy(alpha = 0.2f))
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(
                                                    Brush.verticalGradient(
                                                        listOf(
                                                            Color.Transparent,
                                                            Color.Black.copy(alpha = 0.25f)
                                                        )
                                                    )
                                                )
                                        )
                                    }
                                }
                            }
                        }
                        PlayerBackgroundStyle.DEFAULT -> {

                        }
                    }
                }
            }
        },
        onDismiss = dismiss@{
            val room = playerConnection.roomController
            if (room?.isInRoom == true) {
                room.stopHere()
                return@dismiss
            }
            playerConnection.service.clearAutomix()
            playerConnection.player.stop()
            playerConnection.player.clearMediaItems()
            playerConnection.service.clearPersistedQueueFiles()
        },
        collapsedContent = {
            MiniPlayer(
                isPlayerExpanded = state.isExpanded,
                onClick = { state.expandSoft() }
            )
        },
    ) {
        CompositionLocalProvider(LocalHazeState provides playerHazeState) {
        val controlsContent: @Composable ColumnScope.(MediaMetadata) -> Unit = { mediaMetadata ->

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PlayerHorizontalPadding),
            ) {
                val density = LocalDensity.current
                val totalShiftDp = 68.dp
                val totalShiftPx = with(density) { totalShiftDp.toPx() }

                Box(
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .align(Alignment.CenterStart)
                            .onGloballyPositioned { coords ->
                                thumbSlotCoordinates = coords
                                updateThumbBounds(thumb = coords)
                            }
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = lyricsProgress > 0.8f && targetFullScreen && enableLyricsThumbnailPlayPause) {
                                playerConnection.togglePlayPause()
                            }
                    ) {
                        if (lyricsProgress == 1f) {
                            val currentArtworkUri = mediaMetadata.thumbnailUrl ?: playerConnection.player.currentMediaItem?.mediaMetadata?.artworkUri?.toString()
                            if (hidePlayerThumbnail) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_stat_hyro),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = textButtonColor.copy(alpha = 0.7f)
                                    )
                                }
                            } else {
                                val smallThumbReq = remember(currentArtworkUri) {
                                    ImageRequest.Builder(context)
                                        .data(currentArtworkUri)
                                        .size(168, 168)
                                        .crossfade(false)
                                        .build()
                                }
                                AsyncImage(
                                    model = smallThumbReq,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    alignment = Alignment.Center,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            if (targetFullScreen && enableLyricsThumbnailPlayPause) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = if (isPlaying) 0f else 0.4f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!isPlaying) {
                                        Icon(
                                            painter = painterResource(
                                                if (playbackState == Player.STATE_ENDED) R.drawable.replay
                                                else R.drawable.play
                                            ),
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = totalShiftDp * lyricsProgress)
                            .graphicsLayer {
                                translationX = totalShiftPx * lyricsProgress
                            }
                            .SwipeGesture(
                                enabled = targetFullScreen && swipeLyrics,
                                onSwipeRight = { playerConnection.seekToPrevious() },
                                onSwipeLeft = { playerConnection.seekToNext() }
                            )
                    ) {
                    AnimatedContent(
                        targetState = mediaMetadata.title,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "",
                    ) { title ->
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = TextBackgroundColor,
                            modifier =
                                Modifier
                                    .basicMarquee(iterations = 1, initialDelayMillis = 3000, velocity = 30.dp)
                                    .combinedClickable(
                                        enabled = true,
                                        indication = null,
                                        interactionSource = remember { MutableInteractionSource() },
                                        onClick = {
                                            mediaMetadata.album?.let { album ->
                                                navController.navigate("album/${album.id}")
                                                state.collapseSoft()
                                            }
                                        },
                                        onLongClick = {
                                            val clip = ClipData.newPlainText(context.getString(R.string.copied_title), title)
                                            clipboardManager.setPrimaryClip(clip)
                                            Toast
                                                .makeText(context, context.getString(R.string.copied_title), Toast.LENGTH_SHORT)
                                                .show()
                                        }
                                    )
                            ,
                        )
                    }

                    Spacer(Modifier.height(4.dp))

                    if (isCasting && castDeviceName != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 2.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.cast_connected),
                                contentDescription = null,
                                tint = TextBackgroundColor.copy(alpha = 0.7f),
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Casting to $castDeviceName",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextBackgroundColor.copy(alpha = 0.7f)
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                    }

                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (mediaMetadata.explicit) MIcon.Explicit()

                        if (mediaMetadata.artists.any { it.name.isNotBlank() }) {
                            val annotatedString = remember(mediaMetadata.artists, TextBackgroundColor) {
                                buildAnnotatedString {
                                    mediaMetadata.artists.forEachIndexed { index, artist ->
                                        val tag = "artist_${artist.id.orEmpty()}"
                                        pushStringAnnotation(tag = tag, annotation = artist.id.orEmpty())
                                        withStyle(SpanStyle(color = TextBackgroundColor, fontSize = 16.sp)) {
                                            append(artist.name)
                                        }
                                        pop()
                                        if (index != mediaMetadata.artists.lastIndex) append(", ")
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .basicMarquee(iterations = 1, initialDelayMillis = 3000, velocity = 30.dp)
                                    .padding(end = 12.dp)
                            ) {
                                var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
                                var clickOffset by remember { mutableStateOf<Offset?>(null) }
                                Text(
                                    text = annotatedString,
                                    style = MaterialTheme.typography.titleMedium.copy(color = TextBackgroundColor),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    onTextLayout = { layoutResult = it },
                                    modifier = Modifier
                                        .pointerInput(Unit) {
                                            awaitPointerEventScope {
                                                while (true) {
                                                    val event = awaitPointerEvent()
                                                    val tapPosition = event.changes.firstOrNull()?.position
                                                    if (tapPosition != null) {
                                                        clickOffset = tapPosition
                                                    }
                                                }
                                            }
                                        }
                                        .combinedClickable(
                                            enabled = true,
                                            indication = null,
                                            interactionSource = remember { MutableInteractionSource() },
                                            onClick = {
                                                val tapPosition = clickOffset
                                                val layout = layoutResult
                                                if (tapPosition != null && layout != null) {
                                                    val offset = layout.getOffsetForPosition(tapPosition)
                                                    annotatedString
                                                        .getStringAnnotations(offset, offset)
                                                        .firstOrNull()
                                                        ?.let { ann ->
                                                            val artistId = ann.item
                                                            if (artistId.isNotBlank()) {
                                                                navController.navigate("artist/$artistId")
                                                                state.collapseSoft()
                                                            }
                                                        }
                                                }
                                            },
                                            onLongClick = {
                                                val clip =
                                                    ClipData.newPlainText(
                                                        context.getString(R.string.copied_artist),
                                                        annotatedString
                                                    )
                                                clipboardManager.setPrimaryClip(clip)
                                                Toast
                                                    .makeText(
                                                        context,
                                                        context.getString(R.string.copied_artist),
                                                        Toast.LENGTH_SHORT
                                                    )
                                                    .show()
                                            }
                                        )
                                )
                            }
                        }
                    }

                    convertedVideoChannel(mediaMetadata)?.let { channel ->
                        Text(
                            text = stringResource(R.string.convert_video_channel, channel),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextBackgroundColor.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp, end = 12.dp),
                        )
                    }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                if (useNewPlayerDesign) {
                    val shareShape = RoundedCornerShape(
                        topStart = 50.dp, bottomStart = 50.dp,
                        topEnd = 3.dp, bottomEnd = 3.dp
                    )

                    val favShape = RoundedCornerShape(
                        topStart = 3.dp, bottomStart = 3.dp,
                        topEnd = 50.dp, bottomEnd = 50.dp
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(42.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (lyricsProgress < 0.5f) {
                                FilledIconButton(
                                    onClick = {
                                        mediaMetadata.original.let { meta ->
                                            when (download?.state) {
                                                Download.STATE_COMPLETED, Download.STATE_QUEUED, Download.STATE_DOWNLOADING -> {
                                                    DownloadService.sendRemoveDownload(
                                                        context,
                                                        ExoDownloadService::class.java,
                                                        meta.id,
                                                        false,
                                                    )
                                                }
                                                else -> {
                                                    database.transaction {
                                                        insert(meta)
                                                    }
                                                    val downloadRequest =
                                                        DownloadRequest
                                                            .Builder(meta.id, meta.id.toUri())
                                                            .setCustomCacheKey(meta.id)
                                                            .setData(meta.title.toByteArray())
                                                            .build()
                                                    DownloadService.sendAddDownload(
                                                        context,
                                                        ExoDownloadService::class.java,
                                                        downloadRequest,
                                                        false,
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    shape = shareShape,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = textButtonColor,
                                        contentColor = iconButtonColor,
                                    ),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                when (download?.state) {
                                    Download.STATE_COMPLETED -> {
                                        Icon(
                                            painter = painterResource(R.drawable.offline),
                                            contentDescription = null,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                    Download.STATE_QUEUED, Download.STATE_DOWNLOADING -> {
                                        CircularWavyProgressIndicator(
                                            modifier = Modifier.size(24.dp),
                                        )
                                    }
                                    else -> {
                                        Icon(
                                            painter = painterResource(R.drawable.download),
                                            contentDescription = null,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                                }
                            } else {
                                FilledIconButton(
                                    onClick = { isFullScreen = !isFullScreen },
                                    shape = shareShape,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = textButtonColor,
                                        contentColor = iconButtonColor,
                                    ),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Icon(
                                        painter = painterResource(if (targetFullScreen) R.drawable.fullscreen_exit else R.drawable.fullscreen),
                                        contentDescription = stringResource(if (targetFullScreen) R.string.exit_fullscreen else R.string.enter_fullscreen),
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier.size(42.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (lyricsProgress < 0.5f) {
                                FilledIconButton(
                                    onClick = playerConnection::toggleLike,
                                    shape = favShape,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = textButtonColor,
                                        contentColor = iconButtonColor,
                                    ),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    HeartBurstIcon(
                                        isLiked = currentSong?.song?.liked == true,
                                        iconSize = 24.dp,
                                        unlikedColor = iconButtonColor
                                    )
                                }
                            } else {
                                val currentLyrics by playerConnection.currentLyrics.collectAsState()
                                FilledIconButton(
                                    onClick = {
                                        menuState.show(hazeState = playerHazeState) {
                                            hyro.music.bish4l.ui.menu.LyricsMenu(
                                                lyricsProvider = { currentLyrics },
                                                songProvider = { currentSong?.song },
                                                mediaMetadataProvider = { mediaMetadata.original },
                                                onDismiss = menuState::dismiss,
                                                onShowOffsetDialog = {
                                                    bottomSheetPageState.show {
                                                        ShowOffsetDialog(
                                                            songProvider = { currentSong?.song }
                                                        )
                                                    }
                                                },
                                                hazeState = playerHazeState,
                                            )
                                        }
                                    },
                                    shape = favShape,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = textButtonColor,
                                        contentColor = iconButtonColor,
                                    ),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.more_horiz),
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (lyricsProgress < 0.5f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(24.dp))
                                        .background(textButtonColor.copy(alpha = 0.2f))
                                        .graphicsLayer { alpha = (1f - lyricsProgress).coerceIn(0f, 1f) }
                                        .clickable {
                                            menuState.show(hazeState = playerHazeState) {
                                                OldPlayerMenu(
                                                    mediaMetadata = mediaMetadata,
                                                    navController = navController,
                                                    playerBottomSheetState = state,
                                                    onShowDetailsDialog = {
                                                        mediaMetadata.id.let {
                                                            bottomSheetPageState.show {
                                                                ShowMediaInfo(it)
                                                            }
                                                        }
                                                    },
                                                    onShowAutomix = { showAutomix = true },
                                                    onDismiss = menuState::dismiss,
                                                    hazeState = playerHazeState,
                                                )
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.more_vert),
                                        contentDescription = null,
                                        tint = textButtonColor,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(24.dp))
                                        .background(textButtonColor.copy(alpha = 0.2f))
                                        .graphicsLayer { alpha = lyricsProgress.coerceIn(0f, 1f) }
                                        .clickable { isFullScreen = !isFullScreen },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(if (targetFullScreen) R.drawable.fullscreen_exit else R.drawable.fullscreen),
                                        contentDescription = stringResource(if (targetFullScreen) R.string.exit_fullscreen else R.string.enter_fullscreen),
                                        tint = textButtonColor,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier.size(40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (lyricsProgress < 0.5f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(24.dp))
                                        .background(textButtonColor.copy(alpha = 0.2f))
                                        .graphicsLayer { alpha = (1f - lyricsProgress).coerceIn(0f, 1f) }
                                        .clickable(onClick = playerConnection::toggleLike),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(
                                            if (currentSong?.song?.liked == true)
                                                R.drawable.favorite
                                            else R.drawable.favorite_border
                                        ),
                                        contentDescription = null,
                                        tint = textButtonColor,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            } else {
                                val currentLyrics by playerConnection.currentLyrics.collectAsState()
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(24.dp))
                                        .background(textButtonColor.copy(alpha = 0.2f))
                                        .graphicsLayer { alpha = lyricsProgress.coerceIn(0f, 1f) }
                                        .clickable {
                                            menuState.show(hazeState = playerHazeState) {
                                                hyro.music.bish4l.ui.menu.LyricsMenu(
                                                    lyricsProvider = { currentLyrics },
                                                    songProvider = { currentSong?.song },
                                                    mediaMetadataProvider = { mediaMetadata.original },
                                                    onDismiss = menuState::dismiss,
                                                    onShowOffsetDialog = {
                                                        bottomSheetPageState.show {
                                                            ShowOffsetDialog(
                                                                songProvider = { currentSong?.song }
                                                            )
                                                        }
                                                    },
                                                    hazeState = playerHazeState,
                                                )
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.more_horiz),
                                        contentDescription = null,
                                        tint = textButtonColor,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(if (useNewPlayerDesign) 24.dp else 20.dp))

            PlayerProgressSection(
                sliderStyle = sliderStyle,
                squigglySlider = squigglySlider,
                positionProvider = sharedPositionProvider,
                sliderPositionProvider = sharedSliderPositionProvider,
                duration = duration,
                isListenTogetherGuest = isListenTogetherGuest,
                onSliderPositionChange = { sliderPosition = it },
                onSeekTo = { target ->
                    if (isCasting) {
                        castHandler?.seekTo(target)
                        lastManualSeekTime = System.currentTimeMillis()
                    } else {
                        playerConnection.seekTo(target)
                    }
                    position = target
                },
                useNewPlayerDesign = useNewPlayerDesign,
                textButtonColor = textButtonColor,
                textBackgroundColor = TextBackgroundColor,
                playerBackground = playerBackground,
                useDarkTheme = useDarkTheme,
                effectiveIsPlaying = effectiveIsPlaying,
                currentAudioFormat = currentAudioFormat,
                currentFormatEntity = currentFormatEntity,
                playbackState = playbackState,
                isPreparing = isPreparing,
                isCrossfading = isCrossfading,
                isAutomixing = isAutomixing,
                automixOutBpm = automixDebug?.outBpm,
                automixTriggerTimeMs = automixDebug?.triggerTimeMs,
                showCodecOnPlayer = showCodecOnPlayer,
                sleepTimerEnabled = sleepTimerEnabled,
                sleepTimerTimeLeft = sleepTimerTimeLeft,
                onShowSleepTimerDialog = { showSleepTimerDialog = true },
                automixDebugOverlay = automixDebugOverlay,
            )

            if (fullscreenProgress < 1f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            alpha = (1f - fullscreenProgress).coerceIn(0f, 1f)
                        }
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            val animatedHeight = (placeable.height * (1f - fullscreenProgress)).roundToInt()
                            val slideOffset = (placeable.height * fullscreenProgress).roundToInt()
                            layout(placeable.width, animatedHeight) {
                                placeable.placeRelative(0, slideOffset)
                            }
                        }
                ) {
                    Column {
                        Spacer(Modifier.height(if (useNewPlayerDesign) 24.dp else 12.dp))
                        if (useNewPlayerDesign) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = PlayerHorizontalPadding)
                        ) {
                            val backInteractionSource = remember { MutableInteractionSource() }
                            val nextInteractionSource = remember { MutableInteractionSource() }
                            val playPauseInteractionSource = remember { MutableInteractionSource() }

                            val isPlayPausePressed by playPauseInteractionSource.collectIsPressedAsState()
                            val isBackPressed by backInteractionSource.collectIsPressedAsState()
                            val isNextPressed by nextInteractionSource.collectIsPressedAsState()

                            val playPauseScale by animateFloatAsState(
                                targetValue = if (isPlayPausePressed) 0.9f else 1f,
                                animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
                                label = "playPauseScale"
                            )

                            val backButtonScale by animateFloatAsState(
                                targetValue = if (isBackPressed) 0.9f else 1f,
                                animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
                                label = "backButtonScale"
                            )

                            val nextButtonScale by animateFloatAsState(
                                targetValue = if (isNextPressed) 0.9f else 1f,
                                animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
                                label = "nextButtonScale"
                            )

                            FilledIconButton(
                                onClick = playerConnection::seekToPrevious,
                                enabled = canSkipPrevious && !isListenTogetherGuest,
                                shape = CircleShape,
                                interactionSource = backInteractionSource,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = sideButtonContainerColor,
                                    contentColor = sideButtonContentColor,
                                ),
                                modifier = Modifier
                                    .size(68.dp)
                                    .graphicsLayer { scaleX = backButtonScale; scaleY = backButtonScale }
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.skip_previous),
                                    contentDescription = null,
                                    modifier = Modifier.size(32.dp)
                                )
                            }

                            Spacer(modifier = Modifier.width(24.dp))

                            val allowSpin = perfProfile.allowLiveShaders && !perfProfile.isLowEnd
                            val cookieIndent by if (allowSpin) {
                                animateFloatAsState(
                                    targetValue = if (effectiveIsPlaying) 0.08f else 0f,
                                    animationSpec = tween(durationMillis = 300, easing = LinearEasing),
                                    label = "cookieIndent",
                                )
                            } else {
                                remember { mutableFloatStateOf(0f) }
                            }

                            val rotationState: State<Float>? = if (effectiveIsPlaying && !state.isCollapsed && allowSpin) {
                                val infiniteTransition = rememberInfiniteTransition(label = "rotation")
                                infiniteTransition.animateFloat(
                                    initialValue = 0f,
                                    targetValue = 360f,
                                    animationSpec = infiniteRepeatable(
                                        animation = tween(8000, easing = LinearEasing),
                                        repeatMode = RepeatMode.Restart
                                    ),
                                    label = "rotation"
                                )
                            } else {
                                null
                            }

                            val playPauseShape = remember(cookieIndent) {
                                if (cookieIndent > 0.001f) WavyShape(9, cookieIndent, 0f) else CircleShape
                            }

                            Box(
                                modifier = Modifier
                                    .size(84.dp)
                                    .graphicsLayer { scaleX = playPauseScale; scaleY = playPauseScale }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .graphicsLayer {
                                            rotationZ = rotationState?.value ?: 0f
                                            clip = true
                                            shape = playPauseShape
                                        }
                                        .background(textButtonColor)
                                )
                                FilledIconButton(
                                    onClick = {
                                        if (isListenTogetherGuest) {
                                            playerConnection.toggleMute()
                                            return@FilledIconButton
                                        }
                                        if (isCasting) {
                                            if (castIsPlaying) {
                                                castHandler?.pause()
                                            } else {
                                                castHandler?.play()
                                            }
                                        } else if (playbackState == STATE_ENDED) {
                                            playerConnection.seekTo(0)
                                            playerConnection.play()
                                        } else {
                                            playerConnection.togglePlayPause()
                                        }
                                    },
                                    shape = CircleShape,
                                    interactionSource = playPauseInteractionSource,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = Color.Transparent,
                                        contentColor = iconButtonColor,
                                    ),
                                    modifier = Modifier.matchParentSize()
                                ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    if (playbackState == androidx.media3.common.Player.STATE_BUFFERING || isPreparing) {
                                        androidx.compose.material3.CircularProgressIndicator(
                                            color = iconButtonColor,
                                            strokeWidth = 3.dp,
                                            modifier = Modifier.size(36.dp)
                                        )
                                    } else {
                                        Icon(
                                            painter = painterResource(
                                                if (isListenTogetherGuest) {
                                                    if (isMuted) R.drawable.volume_off else R.drawable.volume_up
                                                } else {
                                                    if (effectiveIsPlaying) R.drawable.pause else R.drawable.play
                                                }
                                            ),
                                            contentDescription = if (isListenTogetherGuest) {
                                                if (isMuted) stringResource(R.string.unmute) else stringResource(R.string.mute)
                                            } else {
                                                if (effectiveIsPlaying) stringResource(R.string.pause) else stringResource(R.string.play)
                                            },
                                            modifier = Modifier.size(36.dp)
                                        )
                                    }
                                }
                                }
                            }

                            Spacer(modifier = Modifier.width(24.dp))

                            FilledIconButton(
                                onClick = playerConnection::seekToNext,
                                enabled = canSkipNext && !isListenTogetherGuest,
                                shape = CircleShape,
                                interactionSource = nextInteractionSource,
                                colors = IconButtonDefaults.filledIconButtonColors(
                                    containerColor = sideButtonContainerColor,
                                    contentColor = sideButtonContentColor,
                                ),
                                modifier = Modifier
                                    .size(68.dp)
                                    .graphicsLayer { scaleX = nextButtonScale; scaleY = nextButtonScale }
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.skip_next),
                                    contentDescription = null,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                    } else {
                        val playPauseRoundness by animateDpAsState(
                            targetValue = if (isPlaying) 24.dp else 36.dp,
                            animationSpec = tween(durationMillis = 90, easing = LinearEasing),
                            label = "playPauseRoundness",
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = PlayerHorizontalPadding),
                        ) {




















                            Box(modifier = Modifier.weight(1f)) {
                                ResizableIconButton(
                                    icon = R.drawable.apple_skip_previous,
                                    enabled = canSkipPrevious && !isListenTogetherGuest,
                                    color = TextBackgroundColor,
                                    modifier =
                                        Modifier
                                            .size(48.dp)
                                            .align(Alignment.Center)
                                            .alpha(if (isListenTogetherGuest) 0.5f else 1f),
                                    onClick = playerConnection::seekToPrevious,
                                )
                            }

                            Spacer(Modifier.width(8.dp))

                            Box(
                                modifier =
                                    Modifier
                                        .size(100.dp)
                                        .clip(RoundedCornerShape(playPauseRoundness))
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) {
                                            if (isListenTogetherGuest) {
                                                playerConnection.toggleMute()
                                                return@clickable
                                            }
                                            if (isCasting) {
                                                if (castIsPlaying) {
                                                    castHandler?.pause()
                                                } else {
                                                    castHandler?.play()
                                                }
                                            } else if (playbackState == STATE_ENDED) {
                                                playerConnection.seekTo(0)
                                                playerConnection.play()
                                            } else {
                                                playerConnection.togglePlayPause()
                                            }
                                        },
                            ) {
                                if (playbackState == androidx.media3.common.Player.STATE_BUFFERING || isPreparing) {
                                    androidx.compose.material3.CircularProgressIndicator(
                                        color = TextBackgroundColor,
                                        strokeWidth = 3.5.dp,
                                        modifier =
                                            Modifier
                                                .align(Alignment.Center)
                                                .size(48.dp)
                                    )
                                } else {
                                    Image(
                                        painter =
                                            painterResource(
                                                if (isListenTogetherGuest) {
                                                    if (isMuted) R.drawable.volume_off else R.drawable.volume_up
                                                } else if (playbackState ==
                                                    STATE_ENDED
                                                ) {
                                                    R.drawable.replay
                                                } else if (effectiveIsPlaying) {
                                                    R.drawable.pause_applemusic
                                                } else {
                                                    R.drawable.play_applemusic
                                                },
                                            ),
                                        contentDescription = null,
                                        colorFilter = ColorFilter.tint(TextBackgroundColor),
                                        modifier =
                                            Modifier
                                                .align(Alignment.Center)
                                                .size(72.dp),
                                    )
                                }
                            }

                            Spacer(Modifier.width(8.dp))

                            Box(modifier = Modifier.weight(1f)) {
                                ResizableIconButton(
                                    icon = R.drawable.apple_skip_next,
                                    enabled = canSkipNext && !isListenTogetherGuest,
                                    color = TextBackgroundColor,
                                    modifier =
                                        Modifier
                                            .size(48.dp)
                                            .align(Alignment.Center)
                                            .alpha(if (isListenTogetherGuest) 0.5f else 1f),
                                    onClick = playerConnection::seekToNext,
                                )
                            }













                        }

                        if (!hidePlayerSlider) {
                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = PlayerHorizontalPadding)
                            ) {
                                val volumeInteractionSource = remember { MutableInteractionSource() }
                                val isVolumeDragged by volumeInteractionSource.collectIsDraggedAsState()
                                val isVolumePressed by volumeInteractionSource.collectIsPressedAsState()
                                val isVolumeActive = isVolumeDragged || isVolumePressed


                                var dragVolume by remember { mutableFloatStateOf(systemVolume) }


                                val scope = rememberCoroutineScope()

                                LaunchedEffect(systemVolume) {
                                    if (!isVolumeActive) dragVolume = systemVolume
                                }


                                val animatedSystemVolume by animateFloatAsState(
                                    targetValue = systemVolume,
                                    animationSpec = tween(150, easing = LinearOutSlowInEasing),
                                    label = "animatedSystemVolume"
                                )

                                val volume = if (isCasting) castVolume else {
                                    if (isVolumeActive) dragVolume else animatedSystemVolume
                                }

                                val volumeTrackHeight by animateDpAsState(
                                    targetValue = if (isVolumeActive) 16.dp else 10.dp,
                                    animationSpec = spring(
                                        dampingRatio = 0.7f,
                                        stiffness = 600f
                                    ),
                                    label = "volumeTrackHeight"
                                )

                                val volumeIconScale by animateFloatAsState(
                                    targetValue = if (isVolumeActive) 1.15f else 1f,
                                    animationSpec = spring(
                                        dampingRatio = 0.7f,
                                        stiffness = 600f
                                    ),
                                    label = "volumeIconScale"
                                )

                                Icon(
                                    painter = painterResource(R.drawable.volume_mute),
                                    contentDescription = null,
                                    tint = textButtonColor,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .graphicsLayer(scaleX = volumeIconScale, scaleY = volumeIconScale)
                                )

                                Spacer(Modifier.width(12.dp))

                                Slider(
                                    value = volume,
                                    onValueChange = { newVolume ->
                                        dragVolume = newVolume
                                        if (isCasting) {
                                            castHandler?.setVolume(newVolume)
                                        } else {
                                            scope.launch(Dispatchers.Default) {
                                                val newStep = (newVolume * maxSystemVolume).roundToInt()
                                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, newStep, 0)
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                    interactionSource = volumeInteractionSource,
                                    thumb = {},
                                    track = { sliderState ->
                                        PlayerSliderTrack(
                                            sliderState = sliderState,
                                            colors = SliderDefaults.colors(
                                                activeTrackColor = textButtonColor.copy(alpha = 0.7f),
                                                inactiveTrackColor = textButtonColor.copy(alpha = 0.15f)
                                            ),
                                            trackHeight = volumeTrackHeight
                                        )
                                    }
                                )

                                Spacer(Modifier.width(12.dp))

                                Icon(
                                    painter = painterResource(R.drawable.volume_up),
                                    contentDescription = null,
                                    tint = textButtonColor,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .graphicsLayer(scaleX = volumeIconScale, scaleY = volumeIconScale)
                                )
                            }
                        }

                        val displayBluetoothName = remember(bluetoothDeviceName) {
                            if (bluetoothDeviceName != null) bluetoothDeviceName else bluetoothDeviceName
                        }

                        var lastNonNullName by remember { mutableStateOf<String?>(null) }
                        LaunchedEffect(bluetoothDeviceName) {
                            if (bluetoothDeviceName != null) lastNonNullName = bluetoothDeviceName
                        }

                        AnimatedVisibility(
                            visible = !useNewPlayerDesign && bluetoothDeviceName != null,
                            enter = fadeIn(tween(400)) + expandVertically(tween(400)),
                            exit = fadeOut(tween(400)) + shrinkVertically(tween(400)),
                            label = "BluetoothInfoVisibility"
                        ) {
                            val nameToShow = bluetoothDeviceName ?: lastNonNullName
                            Column {
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        painter = painterResource(
                                            when {
                                                isSpeaker(nameToShow) -> R.drawable.speaker_applemusic
                                                isBuds(nameToShow) -> R.drawable.apple_airpods
                                                else -> R.drawable.apple_headset
                                            }
                                        ),
                                        contentDescription = null,
                                        tint = textButtonColor.copy(alpha = 0.7f),
                                        modifier = Modifier.size(
                                            when {
                                                isSpeaker(nameToShow) -> 18.dp
                                                isBuds(nameToShow) -> 20.dp
                                                else -> 16.dp
                                            }
                                        )
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = nameToShow ?: "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = textButtonColor.copy(alpha = 0.7f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        when (LocalConfiguration.current.orientation) {
            Configuration.ORIENTATION_LANDSCAPE -> {

                val density = LocalDensity.current
                val verticalPadding = max(
                    WindowInsets.systemBars.getTop(density),
                    WindowInsets.systemBars.getBottom(density)
                )
                val verticalPaddingDp = with(density) { verticalPadding.toDp() }
                val verticalWindowInsets = WindowInsets(left = 0.dp, top = verticalPaddingDp, right = 0.dp, bottom = verticalPaddingDp)

                Row(
                    modifier = Modifier
                        .windowInsetsPadding(
                            WindowInsets.systemBars.only(WindowInsetsSides.Horizontal).add(verticalWindowInsets)
                        )
                        .padding(bottom = 24.dp)
                        .fillMaxSize()
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .nestedScroll(state.preUpPostDownNestedScrollConnection)
                    ) {
                        val isExpandedProvider = remember(state) { { state.isExpanded } }
                        AnimatedContent(
                            targetState = showInlineLyrics,
                            label = "Lyrics",
                            transitionSpec = {
                                fadeIn(tween(durationMillis = 420, easing = lyricsMorphEasing)) togetherWith
                                    fadeOut(tween(durationMillis = 220, easing = lyricsMorphEasing))
                            }
                        ) { showLyrics ->
                            if (showLyrics) {
                                InlineLyricsView(
                                    mediaMetadata = mediaMetadata,
                                    showLyrics = showLyrics,
                                    positionProvider = sharedPositionProvider
                                )
                            } else {
                                Thumbnail(
                                    sliderPositionProvider = sharedSliderPositionProvider,
                                    modifier = Modifier.animateContentSize(),
                                    isPlayerExpanded = isExpandedProvider,
                                    isLandscape = true,
                                    isListenTogetherGuest = isListenTogetherGuest,
                                    onVideoFullScreen = onVideoFullScreen,
                                )
                            }
                        }
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(if (showInlineLyrics) 0.65f else 1f, false)
                            .animateContentSize()
                            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top))
                    ) {
                        Spacer(Modifier.weight(1f))

                        if (showLyricsOnPlayer && !showInlineLyrics) {
                            PlayerSyncedLyricsView(
                                mediaMetadata = mediaMetadata,
                                positionProvider = sharedPositionProvider,
                                onClick = { showInlineLyrics = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp)
                            )
                        }

                        mediaMetadata?.let {
                            controlsContent(it)
                        }

                        Spacer(Modifier.weight(1f))
                    }
                }
            }

            else -> {
                val bottomPadding = queueSheetState.collapsedBound * (1f - fullscreenProgress)
                val isAppleMusicPortrait = playerBackground == PlayerBackgroundStyle.APPLE_MUSIC
                val activeCardBounds = if (isAppleMusicPortrait) appleMusicCardBoundsState else coverCardBoundsState

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { rootCoords ->
                            playerRootCoordinates = rootCoords
                            updateCardBounds(root = rootCoords)
                            updateAppleCardBounds(root = rootCoords)
                            updateThumbBounds(root = rootCoords)
                        }
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal))
                            .padding(bottom = bottomPadding)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            val isExpandedProvider = remember(state) { { state.isExpanded } }

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        alpha = (1f - lyricsProgress / 0.4f).coerceIn(0f, 1f)
                                    }
                            ) {
                                Thumbnail(
                                    sliderPositionProvider = sharedSliderPositionProvider,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .nestedScroll(state.preUpPostDownNestedScrollConnection),
                                    isPlayerExpanded = isExpandedProvider,
                                    isListenTogetherGuest = isListenTogetherGuest,
                                    onCardPositioned = { coords ->
                                        coverCardCoordinates = coords
                                        updateCardBounds(card = coords)
                                    },
                                    isArtHidden = lyricsProgress > 0f && activeCardBounds != null && thumbSlotBoundsState != null,
                                    headerAlpha = (1f - lyricsProgress / 0.4f).coerceIn(0f, 1f),
                                    onVideoFullScreen = onVideoFullScreen,
                                )
                            }

                            if (showLyricsOnPlayer) {
                                val gapLyricAlpha = (1f - lyricsProgress / 0.3f).coerceIn(0f, 1f)
                                if (gapLyricAlpha > 0f) {
                                    PlayerSyncedLyricsView(
                                        mediaMetadata = mediaMetadata,
                                        positionProvider = sharedPositionProvider,
                                        onClick = { showInlineLyrics = true },
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .padding(bottom = 12.dp)
                                            .graphicsLayer {
                                                alpha = gapLyricAlpha
                                            }
                                    )
                                }
                            }

                            if (lyricsFadeProgress > 0f || lyricsPrepared) {
                                val slideOffsetPx = with(LocalDensity.current) { 16.dp.toPx() }
                                val outOfSight = lyricsFadeProgress <= 0f
                                InlineLyricsView(
                                    mediaMetadata = mediaMetadata,
                                    showLyrics = lyricsFadeProgress > 0.05f,
                                    positionProvider = sharedPositionProvider,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        // Far away, so that the prepared page never takes a touch.
                                        .offset { IntOffset(if (outOfSight) OUT_OF_SIGHT_PX else 0, 0) }
                                        .graphicsLayer {
                                            alpha = lyricsFadeProgress
                                            translationY = (1f - lyricsFadeProgress) * slideOffsetPx
                                        }
                                        .then(if (outOfSight) Modifier.clearAndSetSemantics { } else Modifier)
                                )
                            }
                        }

                        mediaMetadata?.let {
                            controlsContent(it)
                        }

                        Spacer(Modifier.height(if (useNewPlayerDesign) 30.dp else 8.dp))
                    }

                    val cardBounds = activeCardBounds
                    val thumbBounds = thumbSlotBoundsState
                    if (lyricsProgress > 0f && lyricsProgress < 1f && cardBounds != null && thumbBounds != null) {
                        val density = LocalDensity.current
                        val currentWidth = cardBounds.width + (thumbBounds.width - cardBounds.width) * lyricsProgress
                        val currentHeight = cardBounds.height + (thumbBounds.height - cardBounds.height) * lyricsProgress

                        val widthDp = with(density) { currentWidth.toDp() }
                        val heightDp = with(density) { currentHeight.toDp() }
                        val startCornerRadius = if (isAppleMusicPortrait) 0.dp else 20.dp
                        val cornerRadiusDp = lerp(startCornerRadius, 8.dp, lyricsProgress)
                        val shadowElevation = if (isAppleMusicPortrait) 0.dp else lerp(4.dp, 0.dp, lyricsProgress)
                        val bottomMaskSolidProgress = if (isAppleMusicPortrait) (lyricsProgress / 0.45f).coerceIn(0f, 1f) else 1f

                        val currentArtworkUri = mediaMetadata?.thumbnailUrl ?: playerConnection.player.currentMediaItem?.mediaMetadata?.artworkUri?.toString()

                        Box(
                            modifier = Modifier
                                .offset {
                                    val card = if (isAppleMusicPortrait) appleMusicCardBoundsState else coverCardBoundsState
                                    val thumb = thumbSlotBoundsState
                                    if (card != null && thumb != null) {
                                        val left = card.left + (thumb.left - card.left) * lyricsProgress
                                        val top = card.top + (thumb.top - card.top) * lyricsProgress
                                        IntOffset(left.roundToInt(), top.roundToInt())
                                    } else {
                                        IntOffset.Zero
                                    }
                                }
                                .size(widthDp, heightDp)
                                .then(
                                    if (shadowElevation > 0.dp) {
                                        Modifier.shadow(
                                            elevation = shadowElevation,
                                            shape = RoundedCornerShape(cornerRadiusDp),
                                            clip = false,
                                            ambientColor = Color.Black.copy(alpha = 0.75f),
                                            spotColor = Color.Black.copy(alpha = 0.75f)
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .clip(RoundedCornerShape(cornerRadiusDp))
                                .then(
                                    if (isAppleMusicPortrait && bottomMaskSolidProgress < 1f) {
                                        Modifier
                                            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                                            .drawWithContent {
                                                drawContent()
                                                drawRect(
                                                    brush = Brush.verticalGradient(
                                                        colorStops = arrayOf(
                                                            0.00f to Color.Black,
                                                            0.75f to Color.Black,
                                                            0.92f to Color.Black.copy(
                                                                alpha = 0.4f + (1f - 0.4f) * bottomMaskSolidProgress
                                                            ),
                                                            1.00f to Color.Black.copy(alpha = bottomMaskSolidProgress),
                                                        )
                                                    ),
                                                    blendMode = BlendMode.DstIn
                                                )
                                            }
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable(enabled = lyricsProgress > 0.8f && targetFullScreen && enableLyricsThumbnailPlayPause) {
                                    playerConnection.togglePlayPause()
                                }
                        ) {
                            if (hidePlayerThumbnail) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_stat_hyro),
                                        contentDescription = null,
                                        modifier = Modifier.size(32.dp * (1f - lyricsProgress * 0.5f)),
                                        tint = textButtonColor.copy(alpha = 0.7f)
                                    )
                                }
                            } else {
                                val morphSizePx = if (perfProfile.isLowEnd) 512 else 768
                                val artworkModel = remember(currentArtworkUri, isAppleMusicPortrait, morphSizePx, perfProfile.queuePreloadSizePx, context) {
                                    if (isAppleMusicPortrait) {
                                        ImageRequest.Builder(context)
                                            .data(currentArtworkUri)
                                            .size(morphSizePx, morphSizePx)
                                            .build()
                                    } else {
                                        val coverSizePx = perfProfile.queuePreloadSizePx
                                        coverRequest(context, currentArtworkUri?.resize(coverSizePx, coverSizePx), coverSizePx)
                                    }
                                }
                                AsyncImage(
                                    model = artworkModel,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    alignment = Alignment.Center,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (isAppleMusicPortrait) {
                                    val overlayFade = (1f - lyricsProgress / 0.5f).coerceIn(0f, 1f)
                                    if (overlayFade > 0f) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(
                                                    Brush.verticalGradient(
                                                        listOf(
                                                            Color.Black.copy(alpha = 0.05f * overlayFade),
                                                            Color.Black.copy(alpha = 0.28f * overlayFade)
                                                        )
                                                    )
                                                )
                                        )
                                    }
                                }
                            }

                            if (lyricsProgress > 0.8f && targetFullScreen && enableLyricsThumbnailPlayPause) {
                                val overlayAlpha = ((lyricsProgress - 0.8f) / 0.2f).coerceIn(0f, 1f)
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = if (isPlaying) 0f else 0.4f * overlayAlpha)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!isPlaying) {
                                        Icon(
                                            painter = painterResource(
                                                if (playbackState == Player.STATE_ENDED) R.drawable.replay
                                                else R.drawable.play
                                            ),
                                            contentDescription = null,
                                            tint = Color.White.copy(alpha = overlayAlpha),
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = !targetFullScreen,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = tween(durationMillis = 400, easing = fullscreenEasing)
            ) + fadeIn(
                animationSpec = tween(durationMillis = 400, easing = fullscreenEasing)
            ),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = tween(durationMillis = 400, easing = fullscreenEasing)
            ) + fadeOut(
                animationSpec = tween(durationMillis = 400, easing = fullscreenEasing)
            )
        ) {
            Queue(
                state = queueSheetState,
                playerBottomSheetState = state,
                navController = navController,
                background =
                    if (useBlackBackground) {
                        Color.Black
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                onBackgroundColor = onBackgroundColor,
                TextBackgroundColor = TextBackgroundColor,
                textButtonColor = textButtonColor,
                iconButtonColor = iconButtonColor,
                pureBlack = pureBlack,
                showInlineLyrics = showInlineLyrics,
                playerBackground = playerBackground,
                onToggleLyrics = {
                    showInlineLyrics = !showInlineLyrics
                },
                hazeState = playerHazeState,
                onShowSound = soundSheet::open,
                onShowAutomix = { showAutomix = true },
            )
        }
        }
    }

    // On top of the player and not in it: its glass blurs all that the player shows.
    CompositionLocalProvider(LocalHazeState provides playerHazeState) {
        AudioDeviceBottomSheet(soundSheet, prepare = state.isExpanded)
        if (showAutomix) AutomixOverview(onDismiss = { showAutomix = false })
    }
    LaunchedEffect(state.isExpanded) { if (!state.isExpanded) soundSheet.close() }
}

@Composable
private fun PlayerProgressSection(
    sliderStyle: SliderStyle,
    squigglySlider: Boolean,
    positionProvider: () -> Long,
    sliderPositionProvider: () -> Long?,
    duration: Long,
    isListenTogetherGuest: Boolean,
    onSliderPositionChange: (Long?) -> Unit,
    onSeekTo: (Long) -> Unit,
    useNewPlayerDesign: Boolean,
    textButtonColor: Color,
    textBackgroundColor: Color,
    playerBackground: PlayerBackgroundStyle,
    useDarkTheme: Boolean,
    effectiveIsPlaying: Boolean,
    currentAudioFormat: androidx.media3.common.Format?,
    currentFormatEntity: hyro.music.bish4l.db.entities.FormatEntity?,
    playbackState: Int,
    isPreparing: Boolean,
    isCrossfading: Boolean,
    isAutomixing: Boolean,
    automixOutBpm: Float?,
    automixTriggerTimeMs: Long?,
    showCodecOnPlayer: Boolean,
    sleepTimerEnabled: Boolean,
    sleepTimerTimeLeft: Long,
    onShowSleepTimerDialog: () -> Unit,
    automixDebugOverlay: @Composable () -> Unit,
) {
    val perfProfile = LocalPerformanceProfile.current
    var scrubbingPosition by remember { mutableStateOf<Long?>(null) }
    val sliderPosition = sliderPositionProvider()
    val effectivePosition = positionProvider()
    val currentPos = scrubbingPosition ?: sliderPosition ?: effectivePosition

    val handleValueChange: (Long) -> Unit = { targetMs ->
        if (!isListenTogetherGuest) {
            scrubbingPosition = targetMs
            onSliderPositionChange(targetMs)
        }
    }

    val handleValueChangeFinished: () -> Unit = {
        if (!isListenTogetherGuest) {
            val target = scrubbingPosition ?: sliderPositionProvider()
            target?.let(onSeekTo)
            scrubbingPosition = null
            onSliderPositionChange(null)
        }
    }

    when (sliderStyle) {
        SliderStyle.DEFAULT -> {
            Slider(
                value = currentPos.toFloat(),
                valueRange = 0f..(if (duration == C.TIME_UNSET) 0f else duration.toFloat()),
                onValueChange = { handleValueChange(it.toLong()) },
                onValueChangeFinished = handleValueChangeFinished,
                enabled = !isListenTogetherGuest,
                colors = PlayerSliderColors.getSliderColors(
                    activeColor = if (useNewPlayerDesign) textButtonColor else textButtonColor.copy(alpha = 0.7f),
                    playerBackground = playerBackground,
                    useDarkTheme = useDarkTheme
                ),
                modifier = Modifier.padding(horizontal = PlayerHorizontalPadding),
            )
        }

        SliderStyle.WAVY -> {
            if (squigglySlider) {
                SquigglySlider(
                    value = currentPos.toFloat(),
                    valueRange = 0f..(if (duration == C.TIME_UNSET) 0f else duration.toFloat()),
                    onValueChange = { handleValueChange(it.toLong()) },
                    onValueChangeFinished = handleValueChangeFinished,
                    enabled = !isListenTogetherGuest,
                    modifier = Modifier.padding(horizontal = PlayerHorizontalPadding),
                    colors = PlayerSliderColors.getSliderColors(
                        activeColor = if (useNewPlayerDesign) textButtonColor else textButtonColor.copy(alpha = 0.7f),
                        playerBackground = playerBackground,
                        useDarkTheme = useDarkTheme
                    ),
                    isPlaying = effectiveIsPlaying,
                )
            } else {
                WavySlider(
                    value = currentPos.toFloat(),
                    valueRange = 0f..(if (duration == C.TIME_UNSET) 0f else duration.toFloat()),
                    onValueChange = { handleValueChange(it.toLong()) },
                    onValueChangeFinished = handleValueChangeFinished,
                    enabled = !isListenTogetherGuest,
                    colors = PlayerSliderColors.getSliderColors(
                        activeColor = if (useNewPlayerDesign) textButtonColor else textButtonColor.copy(alpha = 0.7f),
                        playerBackground = playerBackground,
                        useDarkTheme = useDarkTheme
                    ),
                    modifier = Modifier.padding(horizontal = PlayerHorizontalPadding),
                    isPlaying = effectiveIsPlaying
                )
            }
        }

        SliderStyle.SLIM -> {
            val trackInteractionSource = remember { MutableInteractionSource() }
            val isTrackDragged by trackInteractionSource.collectIsDraggedAsState()
            val isTrackPressed by trackInteractionSource.collectIsPressedAsState()
            val isTrackActive = (isTrackDragged || isTrackPressed) && !useNewPlayerDesign

            val trackHeight by animateDpAsState(
                targetValue = if (isTrackActive) 16.dp else 10.dp,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "trackHeight"
            )

            Slider(
                value = currentPos.toFloat(),
                valueRange = 0f..(if (duration == C.TIME_UNSET) 0f else duration.toFloat()),
                onValueChange = { handleValueChange(it.toLong()) },
                onValueChangeFinished = handleValueChangeFinished,
                enabled = !isListenTogetherGuest,
                interactionSource = trackInteractionSource,
                thumb = { Spacer(modifier = Modifier.size(0.dp)) },
                track = { sliderState ->
                    PlayerSliderTrack(
                        sliderState = sliderState,
                        trackHeight = trackHeight,
                        colors = PlayerSliderColors.getSliderColors(
                            activeColor = if (useNewPlayerDesign) textButtonColor else textButtonColor.copy(alpha = 0.7f),
                            playerBackground = playerBackground,
                            useDarkTheme = useDarkTheme
                        )
                    )
                },
                modifier = Modifier.padding(horizontal = PlayerHorizontalPadding)
            )
        }
    }
    Spacer(Modifier.height(4.dp))

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = PlayerHorizontalPadding + 4.dp),
    ) {
        Text(
            text = makeTimeString(currentPos),
            style = MaterialTheme.typography.labelMedium,
            color = textBackgroundColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            val formatText = remember(currentAudioFormat, currentFormatEntity) {
                val localAudioFormat = currentAudioFormat
                val localFormatEntity = currentFormatEntity
                val codecStr = localAudioFormat?.sampleMimeType?.substringAfter("audio/")?.uppercase() ?: localFormatEntity?.codecs?.uppercase() ?: ""
                var bitrateStr = ""
                if (localFormatEntity?.bitrate != null && localFormatEntity.bitrate > 0) {
                    bitrateStr = "${localFormatEntity.bitrate / 1000} kbps"
                } else if (localAudioFormat?.bitrate != null && localAudioFormat.bitrate > 0) {
                    bitrateStr = "${localAudioFormat.bitrate / 1000} kbps"
                }
                listOf(codecStr, bitrateStr).filter { it.isNotEmpty() }.joinToString(" • ")
            }

            val isBuffering = playbackState == androidx.media3.common.Player.STATE_BUFFERING || isPreparing

            val mixBeatMs = automixOutBpm?.takeIf { it > 0f }?.let { 60_000f / it } ?: 500f
            val mixBeatsLeft = automixTriggerTimeMs?.let {
                kotlin.math.ceil((it - currentPos) / mixBeatMs).toInt()
            }
            val mixCountdownActive = !isCrossfading && mixBeatsLeft != null && mixBeatsLeft in 1..16

            val shouldShowCodecBox = showCodecOnPlayer && (formatText.isNotEmpty() || isBuffering) || isCrossfading || mixCountdownActive
            if (sleepTimerEnabled || shouldShowCodecBox) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(textBackgroundColor.copy(alpha = 0.08f))
                        .border(
                            width = 0.5.dp,
                            color = textBackgroundColor.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(4.dp)
                        )
                        .clickable(enabled = sleepTimerEnabled) {
                            onShowSleepTimerDialog()
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    val codecBoxState = when {
                        sleepTimerEnabled -> 0
                        isCrossfading -> 1
                        mixCountdownActive -> 4
                        isBuffering -> 2
                        else -> 3
                    }
                    AnimatedContent(
                        targetState = codecBoxState,
                        transitionSpec = {
                            fadeIn(animationSpec = tween(300)) togetherWith fadeOut(animationSpec = tween(300))
                        },
                        label = "QualityTimerSwitcher"
                    ) { boxState ->
                        when (boxState) {
                            0 -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.sleep_timer),
                                        contentDescription = null,
                                        tint = textBackgroundColor.copy(alpha = 0.8f),
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = makeTimeString(sleepTimerTimeLeft.coerceAtLeast(0)),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.5.sp
                                        ),
                                        color = textBackgroundColor.copy(alpha = 0.8f),
                                        maxLines = 1,
                                    )
                                }
                            }
                            1 -> {
                                val alphaState: State<Float>? = if (perfProfile.allowLiveShaders) {
                                    val infiniteTransition = rememberInfiniteTransition(label = "ShiningCrossfade")
                                    infiniteTransition.animateFloat(
                                        initialValue = 0.3f,
                                        targetValue = 1f,
                                        animationSpec = infiniteRepeatable(
                                            animation = tween(800, easing = LinearEasing),
                                            repeatMode = RepeatMode.Reverse
                                        ),
                                        label = "CrossfadeAlpha"
                                    )
                                } else {
                                    null
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.graphicsLayer { alpha = alphaState?.value ?: 0.85f }
                                ) {
                                    Icon(
                                        painter = painterResource(if (isAutomixing) R.drawable.graphic_eq else R.drawable.sync),
                                        contentDescription = if (isAutomixing) "Automixing" else "Crossfading",
                                        tint = textBackgroundColor,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = stringResource(if (isAutomixing) R.string.automixing else R.string.crossfading),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.sp
                                        ),
                                        color = textBackgroundColor,
                                        maxLines = 1,
                                    )
                                }
                            }
                            2 -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    androidx.compose.material3.CircularProgressIndicator(
                                        modifier = Modifier.size(10.dp),
                                        color = textBackgroundColor.copy(alpha = 0.8f),
                                        strokeWidth = 1.5.dp
                                    )
                                    Text(
                                        text = stringResource(R.string.loading),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.sp
                                        ),
                                        color = textBackgroundColor.copy(alpha = 0.8f),
                                        maxLines = 1,
                                    )
                                }
                            }
                            3 -> {
                                Text(
                                    text = formatText,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.sp,
                                        fontSize = 10.sp
                                    ),
                                    color = textBackgroundColor.copy(alpha = 0.8f),
                                    maxLines = 1,
                                )
                            }
                            4 -> {
                                val beatAlphaState: State<Float>? = if (perfProfile.allowLiveShaders) {
                                    val beatTransition = rememberInfiniteTransition(label = "MixCountdownBeat")
                                    beatTransition.animateFloat(
                                        initialValue = 1f,
                                        targetValue = 0.35f,
                                        animationSpec = infiniteRepeatable(
                                            animation = tween(mixBeatMs.toInt().coerceIn(200, 1000), easing = LinearEasing),
                                            repeatMode = RepeatMode.Restart
                                        ),
                                        label = "MixCountdownAlpha"
                                    )
                                } else {
                                    null
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.graphicsLayer { alpha = beatAlphaState?.value ?: 0.85f }
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.graphic_eq),
                                        contentDescription = null,
                                        tint = textBackgroundColor,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.automix_mix_in, mixBeatsLeft ?: 0),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.5.sp
                                        ),
                                        color = textBackgroundColor,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Text(
            text = if (duration != C.TIME_UNSET) makeTimeString(duration) else "",
            style = MaterialTheme.typography.labelMedium,
            color = textBackgroundColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }

    automixDebugOverlay()
}

private const val OUT_OF_SIGHT_PX = 100_000

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun InlineLyricsView(
    mediaMetadata: MediaMetadata?,
    showLyrics: Boolean,
    positionProvider: () -> Long,
    modifier: Modifier = Modifier
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val currentLyrics by playerConnection.currentLyrics.collectAsState()
    val lyrics = remember(currentLyrics) { currentLyrics?.lyrics?.trim() }
    val context = LocalContext.current
    val database = LocalDatabase.current
    val coroutineScope = rememberCoroutineScope()

    val song = mediaMetadata?.original
    LaunchedEffect(song?.id, currentLyrics) {
        if (song != null && currentLyrics == null) {
            delay(500)
            coroutineScope.launch(Dispatchers.IO) {
                try {
                    val existing = database.lyrics(song.id).firstOrNull()
                    if (existing != null) return@launch
                    val entryPoint = EntryPointAccessors.fromApplication(
                        context.applicationContext,
                        hyro.music.bish4l.di.LyricsHelperEntryPoint::class.java
                    )
                    val lyricsHelper = entryPoint.lyricsHelper()
                    val fetchedLyricsWithProvider = lyricsHelper.getLyrics(song)
                    database.query {
                        upsert(LyricsEntity(song.id, fetchedLyricsWithProvider.lyrics ?: "", fetchedLyricsWithProvider.providerName))
                    }
                } catch (e: Exception) {

                }
            }
        }
    }

    Box (
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .clip(RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        ProvideTextStyle(
            value = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.sp,
                textAlign = TextAlign.Center
            )
        ) {
            Lyrics(
                sliderPositionProvider = positionProvider,
                modifier = Modifier.padding(horizontal = 24.dp),
                showLyrics = showLyrics
            )
        }
    }
}


@Composable
fun MoreActionsButton(
    mediaMetadata: MediaMetadata,
    navController: NavController,
    state: BottomSheetState,
    textButtonColor: Color,
    iconButtonColor: Color,
    hazeState: HazeState? = null,
) {
    val menuState = LocalMenuState.current
    val bottomSheetPageState = LocalBottomSheetPageState.current
    val effectiveHazeState = hazeState ?: LocalHazeState.current

    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(textButtonColor)
            .clickable {
                menuState.show(hazeState = effectiveHazeState) {
                    PlayerMenu(
                        mediaMetadata = mediaMetadata,
                        navController = navController,
                        playerBottomSheetState = state,
                        onShowDetailsDialog = {
                            mediaMetadata.id.let {
                                bottomSheetPageState.show {
                                    ShowMediaInfo(it)
                                }
                            }
                        },
                        onDismiss = menuState::dismiss,
                        hazeState = effectiveHazeState,
                    )
                }
            }
    ) {
        Image(
            painter = painterResource(R.drawable.more_vert),
            contentDescription = null,
            colorFilter = ColorFilter.tint(iconButtonColor)
        )
    }
}

@Composable
private fun PlayerMoreMenuButton(
    mediaMetadata: MediaMetadata,
    navController: NavController,
    state: BottomSheetState,
    textButtonColor: Color,
    iconButtonColor: Color,
    hazeState: HazeState? = null,
) {
    val menuState = LocalMenuState.current
    val bottomSheetPageState = LocalBottomSheetPageState.current
    val effectiveHazeState = hazeState ?: LocalHazeState.current

    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(textButtonColor)
                .clickable {
                    menuState.show(hazeState = effectiveHazeState) {
                        PlayerMenu(
                            mediaMetadata = mediaMetadata,
                            navController = navController,
                            playerBottomSheetState = state,
                            onShowDetailsDialog = {
                                mediaMetadata.id.let {
                                    bottomSheetPageState.show {
                                        ShowMediaInfo(it)
                                    }
                                }
                            },
                            onDismiss = menuState::dismiss,
                            hazeState = effectiveHazeState,
                        )
                    }
                },
    ) {
        Image(
            painter = painterResource(R.drawable.more_horiz),
            contentDescription = null,
            colorFilter = ColorFilter.tint(iconButtonColor),
        )
    }
}

@Composable
private fun BackgroundVideoView(
    videoUrl: String,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val perfProfile = LocalPerformanceProfile.current
    var isVideoReady by remember(videoUrl) { mutableStateOf(false) }

    val trackSelector = remember {
        DefaultTrackSelector(context).apply {
            parameters = buildUponParameters()
                .setMaxVideoSize(Int.MAX_VALUE, perfProfile.maxCanvasVideoHeight)
                .setForceHighestSupportedBitrate(false)
                .build()
        }
    }

    LaunchedEffect(trackSelector, perfProfile.maxCanvasVideoHeight) {
        trackSelector.parameters = trackSelector.buildUponParameters()
            .setMaxVideoSize(Int.MAX_VALUE, perfProfile.maxCanvasVideoHeight)
            .setForceHighestSupportedBitrate(false)
            .build()
    }

    val exoPlayer = remember {
        ExoPlayer.Builder(context)
            .setTrackSelector(trackSelector)
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setTargetBufferBytes(8 * 1024 * 1024)
                    .build()
            )
            .build().apply {
                repeatMode = Player.REPEAT_MODE_ONE
                volume = 0f
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                playWhenReady = isPlaying
            }
    }

    val aspectRatioFrameLayout = remember {
        AspectRatioFrameLayout(context).apply {
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    aspectRatioFrameLayout.setAspectRatio(videoSize.width.toFloat() / videoSize.height)
                }
            }
            override fun onRenderedFirstFrame() {
                isVideoReady = true
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }

    LaunchedEffect(videoUrl) {
        isVideoReady = false
        val mediaItem = MediaItem.Builder()
            .setUri(videoUrl)
            .setMimeType(if (videoUrl.contains("m3u8")) MimeTypes.APPLICATION_M3U8 else MimeTypes.VIDEO_MP4)
            .build()
        exoPlayer.setMediaItem(mediaItem)
        exoPlayer.prepare()
    }

    LaunchedEffect(isPlaying) {
        exoPlayer.playWhenReady = isPlaying
    }

    DisposableEffect(Unit) {
        onDispose {
            exoPlayer.release()
        }
    }

    val alphaState = animateFloatAsState(
        targetValue = if (isVideoReady) 1f else 0f,
        animationSpec = tween(800),
        label = "videoAlpha"
    )

    AndroidView(
        factory = { _ ->
            aspectRatioFrameLayout.apply {

                isEnabled = false
                isClickable = false
                isFocusable = false


                if (childCount == 0) {
                    val textureView = TextureView(context).apply {
                        layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)
                    }
                    addView(textureView)
                    exoPlayer.setVideoTextureView(textureView)
                }
            }
        },
        modifier = modifier.graphicsLayer { alpha = alphaState.value }
    )
}

