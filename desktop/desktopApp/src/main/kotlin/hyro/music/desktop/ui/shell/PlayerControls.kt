package hyro.music.desktop.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
import hyro.music.desktop.ui.components.pressScale
import hyro.music.desktop.ui.components.tap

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

@Composable
internal fun SeekBar(app: AppState, track: Track, modifier: Modifier = Modifier) {
    val c = HyroTheme.colors
    val engine = app.player.engine
    val playedTo = engine.positionMs.collectAsState()
    // A queue brought back after an update shows where its song goes on.
    val position = remember(app) { derivedStateOf { app.player.resumeAt ?: playedTo.value } }
    val duration by engine.durationMs.collectAsState()
    // While the next stream loads, the engine still reports the old song, so use the listed length.
    val total = if (app.player.isResolving || duration <= 0) ((app.player.playing?.takeIf { app.player.current?.id == track.id } ?: track).durationSec ?: 0) * 1000L else duration
    var dragging by remember { mutableStateOf<Float?>(null) }
    val second by remember(total) { derivedStateOf { (dragging?.let { (it * total).toLong() } ?: position.value) / 1000 } }
    Column(modifier) {
        ThinSlider(
            value = { dragging ?: if (total > 0) position.value.toFloat() / total else 0f },
            label = "Seek",
            onDrag = { dragging = it },
            onRelease = {
                dragging?.let { app.player.seekTo((it * total).toLong()) }
                dragging = null
            },
            onStep = { app.player.seekBy(it * 5000L) },
            modifier = Modifier.fillMaxWidth(),
            enabled = total > 0,
        )
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(formatTime(second * 1000), style = HyroTheme.type.number, color = c.textSecondary)
            Text(formatTime(total), style = HyroTheme.type.number, color = c.textSecondary)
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
