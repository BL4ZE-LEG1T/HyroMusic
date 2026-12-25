package hyro.music.bish4l.ui.player

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import hyro.music.bish4l.LocalPlayerConnection
import hyro.music.bish4l.R
import hyro.music.bish4l.playback.PlayerConnection
import hyro.music.bish4l.playback.video.MusicVideoButtons
import hyro.music.bish4l.playback.video.MusicVideoEngine
import hyro.music.bish4l.playback.video.MusicVideoQualityList
import hyro.music.bish4l.playback.video.MusicVideoSurface
import hyro.music.bish4l.playback.video.convertedVideoChannel
import hyro.music.bish4l.ui.component.LocalMenuState
import hyro.music.bish4l.ui.component.PlayerSliderTrack
import hyro.music.bish4l.utils.makeTimeString
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private const val HIDE_CONTROLS_AFTER_MS = 3_500L
private const val LEAVE_AFTER_MS = 2_000L

/** How long a phone gets to turn. In a split screen, for example, it never does. */
private const val TURN_MS = 700L

/** Android turns a picture of the screen, so the black has to be on it first. */
private const val BLACK_FIRST_MS = 100L

/**
 * The playing song's video over the whole screen, turned to fit it. Turning builds the app's screen
 * again, so this stays black from the first moment until the phone has turned, and again on the way
 * back: otherwise the page behind, or the player lying on its side, shows for a moment.
 */
@Composable
fun MusicVideoScreen(onClose: () -> Unit) {
    // Not there yet while the screen is being built again.
    val connection = LocalPlayerConnection.current
    val video by MusicVideoEngine.state.collectAsState()
    val menuState = LocalMenuState.current
    val activity = LocalActivity.current
    val configuration = LocalConfiguration.current
    val isTablet = configuration.smallestScreenWidthDp >= 600
    val isTall = video.aspect < 1f

    val openedIn = rememberSaveable { configuration.orientation }
    var leaving by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = !menuState.isVisible) { leaving = true }

    LaunchedEffect(activity, isTablet, isTall, leaving) {
        if (!isTablet && !leaving) {
            withFrameNanos {}
            delay(BLACK_FIRST_MS)
            activity?.requestedOrientation =
                if (isTall) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }
    val bars = remember(activity) { activity?.window?.let { WindowInsetsControllerCompat(it, it.decorView) } }
    fun giveBack() {
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        bars?.show(WindowInsetsCompat.Type.systemBars())
    }
    DisposableEffect(activity) {
        if (!leaving) {
            bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars?.hide(WindowInsetsCompat.Type.systemBars())
        }
        // Turning builds this screen again: only leaving it turns the phone back.
        onDispose { if (activity?.isChangingConfigurations != true) giveBack() }
    }

    val wanted = if (isTall) Configuration.ORIENTATION_PORTRAIT else Configuration.ORIENTATION_LANDSCAPE
    var waited by remember(wanted) { mutableStateOf(false) }
    LaunchedEffect(wanted) {
        delay(TURN_MS)
        waited = true
    }

    // Closes once the phone is back the way it was and the player behind can be drawn.
    val isBack = configuration.orientation == openedIn
    LaunchedEffect(leaving, isBack, connection == null) {
        if (leaving && connection != null) {
            if (!isBack) {
                withFrameNanos {}
                delay(BLACK_FIRST_MS)
            }
            giveBack()
            if (!isBack) delay(TURN_MS)
            onClose()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
    ) {
        if (connection != null && !leaving && (isTablet || waited || configuration.orientation == wanted)) {
            MusicVideoContent(connection, onLeave = { leaving = true })
        }
    }
}

/**
 * The video and its controls, which come and go with a tap. The layout follows BitChord's
 * FullscreenVideoPlayer (https://github.com/kushagrasinghx/BitChord, GPL-3.0).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MusicVideoContent(connection: PlayerConnection, onLeave: () -> Unit) {
    val video by MusicVideoEngine.state.collectAsState()
    val song by connection.mediaMetadata.collectAsState()
    val isPlaying by connection.isPlaying.collectAsState()
    val canSkipPrevious by connection.canSkipPrevious.collectAsState()
    val canSkipNext by connection.canSkipNext.collectAsState()
    val menuState = LocalMenuState.current
    // Someone listening along in a room follows its host.
    val mayControl = connection.roomController?.let { !it.isInRoom || it.mayControl } ?: true

    // The next song may have no video. The pause lets a new screen, or a moment without network, catch up.
    LaunchedEffect(video.expected) {
        if (!video.expected) {
            delay(LEAVE_AFTER_MS)
            onLeave()
        }
    }

    var controls by remember { mutableStateOf(true) }
    var touches by remember { mutableIntStateOf(0) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf(false) }
    var dragTo by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(controls, touches, isPlaying, dragging, menuState.isVisible) {
        if (controls && isPlaying && !dragging && !menuState.isVisible) {
            delay(HIDE_CONTROLS_AFTER_MS)
            controls = false
        }
    }
    LaunchedEffect(controls) {
        while (controls && isActive) {
            position = connection.player.currentPosition.coerceAtLeast(0L)
            duration = connection.player.duration.coerceAtLeast(0L)
            delay(250)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(remember { MutableInteractionSource() }, indication = null) { controls = !controls },
    ) {
        MusicVideoSurface(video, visible = true, isPlaying = isPlaying, modifier = Modifier.fillMaxSize(), corner = 0.dp)

        AnimatedVisibility(controls, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.75f), 0.3f to Color.Black.copy(alpha = 0.2f),
                            0.7f to Color.Black.copy(alpha = 0.2f), 1f to Color.Black.copy(alpha = 0.7f),
                        ),
                    )
                    .safeDrawingPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(Modifier.fillMaxWidth().align(Alignment.TopCenter), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 16.dp)) {
                        Text(
                            song?.title.orEmpty(), color = Color.White, style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            song?.artists?.joinToString { it.name }.orEmpty(), color = Color.White.copy(alpha = 0.75f),
                            style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        convertedVideoChannel(song)?.let {
                            Text(
                                stringResource(R.string.convert_video_channel, it), color = Color.White.copy(alpha = 0.6f),
                                style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    MusicVideoButtons(
                        state = video,
                        fullScreen = true,
                        onQuality = { menuState.show { MusicVideoQualityList(menuState::dismiss) } },
                        onFullScreen = onLeave,
                    )
                }

                if (mayControl) {
                    Row(
                        Modifier.align(Alignment.Center),
                        horizontalArrangement = Arrangement.spacedBy(36.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ControlButton(R.drawable.skip_previous, R.string.music_video_previous, 32, canSkipPrevious) {
                            touches++
                            connection.seekToPrevious()
                        }
                        ControlButton(
                            if (isPlaying) R.drawable.pause else R.drawable.play,
                            if (isPlaying) R.string.music_video_pause else R.string.music_video_play, 48,
                        ) {
                            touches++
                            connection.togglePlayPause()
                        }
                        ControlButton(R.drawable.skip_next, R.string.music_video_next, 32, canSkipNext) {
                            touches++
                            connection.seekToNext()
                        }
                    }
                }

                Row(
                    Modifier.fillMaxWidth().align(Alignment.BottomCenter),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val shown = if (dragging) dragTo else position.toFloat()
                    Text(makeTimeString(shown.toLong()), color = Color.White, style = MaterialTheme.typography.labelMedium)
                    val sliderColors = SliderDefaults.colors(
                        thumbColor = Color.White, activeTrackColor = Color.White,
                        inactiveTrackColor = Color.White.copy(alpha = 0.3f),
                    )
                    Slider(
                        value = shown.coerceIn(0f, duration.toFloat().coerceAtLeast(1f)),
                        onValueChange = {
                            dragging = true
                            dragTo = it
                        },
                        onValueChangeFinished = {
                            connection.seekTo(dragTo.toLong())
                            position = dragTo.toLong()
                            dragging = false
                        },
                        valueRange = 0f..duration.toFloat().coerceAtLeast(1f),
                        enabled = mayControl && duration > 0L,
                        colors = sliderColors,
                        thumb = { Box(Modifier.size(14.dp).background(Color.White, CircleShape)) },
                        track = { PlayerSliderTrack(it, colors = sliderColors, trackHeight = 4.dp) },
                        modifier = Modifier.weight(1f),
                    )
                    Text(makeTimeString(duration), color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun ControlButton(icon: Int, label: Int, iconSize: Int, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick, Modifier.size(64.dp), enabled = enabled) {
        Icon(
            painterResource(icon), contentDescription = stringResource(label),
            tint = Color.White.copy(alpha = if (enabled) 1f else 0.4f), modifier = Modifier.size(iconSize.dp),
        )
    }
}
