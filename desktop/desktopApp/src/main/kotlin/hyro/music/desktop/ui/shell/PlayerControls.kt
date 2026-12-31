package hyro.music.desktop.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import hyro.music.desktop.data.RepeatMode
import hyro.music.desktop.data.Track
import hyro.music.desktop.data.formatTime
import hyro.music.desktop.theme.Corner
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.theme.IconSize
import hyro.music.desktop.theme.Space
import hyro.music.desktop.ui.AppState
import hyro.music.desktop.ui.MenuEntry
import hyro.music.desktop.ui.OpenMenu
import hyro.music.desktop.ui.components.CircleBtn
import hyro.music.desktop.ui.components.Glyph
import hyro.music.desktop.ui.components.HyroIcons
import hyro.music.desktop.ui.components.IconBtn
import hyro.music.desktop.ui.components.ThinSlider
import hyro.music.desktop.ui.components.Wave
import hyro.music.desktop.ui.components.frostedPanel
import hyro.music.desktop.ui.components.pressScale
import hyro.music.desktop.ui.components.tap
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

// Controls shared by the floating player and Now Playing.

@Composable
internal fun PlayToggle(app: AppState, size: Dp, iconSize: Dp) {
    val c = HyroTheme.colors
    val player = app.player
    val playing by player.engine.isPlaying.collectAsState()
    val buffering by player.engine.isBuffering.collectAsState()
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Box(
        Modifier.size(size).pressScale(source, 0.88f).background(if (hovered) c.hover else c.hover.copy(alpha = 0f), Corner.round)
            .tap(source, Corner.round, if (playing) "Pause" else "Play", enabled = player.current != null, onClick = player::toggle),
        Alignment.Center,
    ) {
        if (player.isResolving || (buffering && player.current != null)) {
            CircularProgressIndicator(Modifier.size(iconSize * 0.85f), color = c.textPrimary, strokeWidth = 2.dp)
        } else {
            Glyph(if (playing) HyroIcons.Pause else HyroIcons.Play, c.textPrimary, iconSize)
        }
    }
}

/** Shuffle, previous, play, next and repeat. [scale] grows the middle three for Now Playing. */
@Composable
internal fun Transport(app: AppState, modifier: Modifier = Modifier, gap: Dp = Space.xs / 2, scale: Float = 1f) {
    val player = app.player
    val hasSong = player.current != null
    val c = HyroTheme.colors
    Row(modifier, Arrangement.spacedBy(gap), Alignment.CenterVertically) {
        IconBtn(HyroIcons.Shuffle, "Shuffle", player::toggleShuffle, active = player.queue.shuffle, shortcut = "S")
        IconBtn(
            HyroIcons.Previous, "Previous", player::previous, enabled = hasSong, size = 34.dp * scale, iconSize = IconSize.normal * scale,
            shortcut = "Ctrl + Left", tint = c.textPrimary,
        )
        PlayToggle(app, 44.dp * scale, 26.dp * scale)
        IconBtn(
            HyroIcons.Next, "Next", player::next, enabled = hasSong, size = 34.dp * scale, iconSize = IconSize.normal * scale,
            shortcut = "Ctrl + Right", tint = c.textPrimary,
        )
        val repeat = player.queue.repeat
        IconBtn(
            if (repeat == RepeatMode.ONE) HyroIcons.RepeatOne else HyroIcons.Repeat,
            when (repeat) {
                RepeatMode.OFF -> "Repeat"
                RepeatMode.ALL -> "Repeating the queue"
                RepeatMode.ONE -> "Repeating this song"
            },
            player::cycleRepeat, active = repeat != RepeatMode.OFF, shortcut = "R",
        )
    }
}

/** Whether the song is moving on right now, which the timelines show as a wave. */
@Composable
internal fun musicRuns(app: AppState): Boolean {
    val playing by app.player.engine.isPlaying.collectAsState()
    val buffering by app.player.engine.isBuffering.collectAsState()
    return playing && !buffering && !app.player.isResolving
}

/** Where the song is and where it is being dragged to, for every timeline. */
internal class Seek(private val app: AppState, private val position: State<Long>, val total: Long, private val dragging: MutableState<Float?>) {
    val isDragging: Boolean get() = dragging.value != null
    val second: Long by derivedStateOf { (dragging.value?.let { (it * total).toLong() } ?: position.value) / 1000 }

    fun value(): Float = dragging.value ?: if (total > 0) position.value.toFloat() / total else 0f

    fun drag(to: Float) {
        dragging.value = to
    }

    fun release() {
        dragging.value?.let { app.player.seekTo((it * total).toLong()) }
        dragging.value = null
    }

    fun step(direction: Int) = app.player.seekBy(direction * 5000L)
}

@Composable
internal fun rememberSeek(app: AppState, track: Track): Seek {
    val engine = app.player.engine
    val playedTo = engine.positionMs.collectAsState()
    // A queue brought back after an update shows where its song goes on.
    val position = remember(app) { derivedStateOf { app.player.resumeAt ?: playedTo.value } }
    val duration by engine.durationMs.collectAsState()
    // While the next stream loads, the engine still reports the old song, so use the listed length.
    val total = if (app.player.isResolving || duration <= 0) ((app.player.playing?.takeIf { app.player.current?.id == track.id } ?: track).durationSec ?: 0) * 1000L else duration
    val dragging = remember { mutableStateOf<Float?>(null) }
    return remember(app, position, total) { Seek(app, position, total, dragging) }
}

@Composable
internal fun SeekBar(app: AppState, track: Track, modifier: Modifier = Modifier) {
    val c = HyroTheme.colors
    val seek = rememberSeek(app, track)
    Column(modifier) {
        ThinSlider(seek::value, "Seek", seek::drag, seek::release, seek::step, Modifier.fillMaxWidth(), enabled = seek.total > 0, line = 4.dp, handle = 8.dp, wave = Wave(musicRuns(app)))
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(formatTime(seek.second * 1000), style = HyroTheme.type.number, color = c.textSecondary)
            Text(formatTime(seek.total), style = HyroTheme.type.number, color = c.textSecondary)
        }
    }
}

@Composable
internal fun VolumeRow(app: AppState, modifier: Modifier = Modifier) {
    val player = app.player
    Row(modifier, Arrangement.spacedBy(Space.s), Alignment.CenterVertically) {
        IconBtn(
            if (player.volume == 0) HyroIcons.Muted else HyroIcons.Volume, if (player.volume == 0) "Unmute" else "Mute",
            player::toggleMute, shortcut = "M",
        )
        ThinSlider(
            value = { player.volume / 100f },
            label = "Volume",
            onDrag = { player.changeVolume((it * 100).toInt()) },
            onRelease = {},
            onStep = { player.changeVolume(player.volume + it * 5) },
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * The player bar's volume: a click mutes, the wheel turns it, and pointing at it opens a slider above.
 * The slider stays while it is being dragged, even with the pointer outside.
 */
@Composable
internal fun VolumeButton(app: AppState) {
    val player = app.player
    val pill = app.pill
    val muted = player.volume == 0
    val button = remember { MutableInteractionSource() }
    val panel = remember { MutableInteractionSource() }
    val overButton by button.collectIsHoveredAsState()
    val overPanel by panel.collectIsHoveredAsState()
    var sliding by remember { mutableStateOf(false) }
    val wanted = overButton || overPanel || sliding
    LaunchedEffect(wanted) {
        // Time to cross the gap between the button and the slider, and none of it for a pointer passing by.
        delay(if (wanted) 120 else 220)
        pill.volumeOpen = wanted
    }
    DisposableEffect(Unit) { onDispose { pill.volumeOpen = false } }
    Box(Modifier.hoverable(button).turnsVolume(app)) {
        IconBtn(
            if (muted) HyroIcons.Muted else HyroIcons.Volume, if (muted) "Unmute" else "Mute", player::toggleMute,
            active = pill.volumeOpen, shortcut = "M", tooltip = false,
        )
        if (pill.volumeOpen) {
            val above = with(LocalDensity.current) { (VolumeHeight + VolumeGap).roundToPx() }
            Popup(Alignment.TopCenter, IntOffset(0, -above)) {
                val c = HyroTheme.colors
                // The gap down to the button counts too, so a slow hand doesn't lose the slider on the way.
                Column(
                    Modifier.hoverable(panel).turnsVolume(app).padding(bottom = VolumeGap).frostedPanel(app.showsGlass, c, Corner.popupRadius)
                        .size(44.dp, VolumeHeight).padding(vertical = 10.dp),
                    Arrangement.spacedBy(Space.xs), Alignment.CenterHorizontally,
                ) {
                    Text("${player.volume}", style = HyroTheme.type.number, color = c.textPrimary)
                    ThinSlider(
                        value = { player.volume / 100f },
                        label = "Volume",
                        onDrag = {
                            sliding = true
                            player.changeVolume((it * 100).roundToInt())
                        },
                        onRelease = { sliding = false },
                        onStep = { player.changeVolume(player.volume + it * 5) },
                        modifier = Modifier.weight(1f),
                        vertical = true,
                    )
                }
            }
        }
    }
}

private val VolumeHeight = 148.dp
private val VolumeGap = 16.dp

@OptIn(ExperimentalComposeUiApi::class)
private fun Modifier.turnsVolume(app: AppState) = composed {
    // A wheel turns in whole notches, a touchpad in many small parts of one that have to add up.
    val rest = remember { floatArrayOf(0f) }
    onPointerEvent(PointerEventType.Scroll) { event ->
        val change = event.changes.first()
        rest[0] -= change.scrollDelta.y * 5
        val step = rest[0].toInt()
        rest[0] -= step
        if (step != 0) app.player.changeVolume(app.player.volume + step)
        change.consume()
    }
}

/** A "..." button that opens [entries] next to itself. */
@Composable
internal fun MoreButton(app: AppState, label: String, modifier: Modifier = Modifier, round: Boolean = false, entries: () -> List<MenuEntry?>) {
    val at = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val open = {
        at[0]?.takeIf { it.isAttached }?.let { app.menu = OpenMenu(it.localToRoot(Offset(0f, it.size.height + 4f)), entries()) }
        Unit
    }
    val placed = modifier.onPlaced { at[0] = it }
    if (round) CircleBtn(HyroIcons.More, label, open, placed) else IconBtn(HyroIcons.More, label, open, placed)
}
