package hyro.music.bish4l.ui.screens.playlist

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import hyro.music.bish4l.LocalDatabase
import hyro.music.bish4l.LocalPlayerConnection
import hyro.music.bish4l.R
import hyro.music.bish4l.db.entities.PlaylistMixEntity
import hyro.music.bish4l.db.entities.PlaylistSongMixEntity
import hyro.music.bish4l.db.entities.SongMixInfoEntity
import hyro.music.bish4l.playback.MIX_INFO_VERSION
import hyro.music.bish4l.playback.mix.MixPlanner
import hyro.music.bish4l.playback.toShape
import hyro.music.bish4l.ui.component.FrostedRoundButton
import hyro.music.bish4l.ui.component.frosted
import hyro.music.bish4l.ui.component.pageInk
import kotlinx.coroutines.flow.flowOf
import kotlin.math.roundToInt

/** Mix on one playlist's page. */
@Immutable
class PlaylistMix(
    val available: Boolean,
    val on: Boolean,
    private val infos: Map<String, SongMixInfoEntity>,
    private val saved: Map<Pair<String, String>, PlaylistSongMixEntity>,
    val ready: Int,
    val total: Int,
    val reading: Boolean,
    val toggle: () -> Unit,
) {
    fun info(songId: String): SongMixInfoEntity? = if (on) infos[songId] else null

    /** How two songs go together. */
    fun between(first: String, second: String): MixState {
        saved[first to second]?.let { return MixState.Yours(it.bars) }
        val a = info(first) ?: return MixState.Unknown
        val b = info(second) ?: return MixState.Unknown
        val plan = MixPlanner.plan(a.toShape(), b.toShape(), a.durationMs)
        return if (plan == null || !plan.onBeat) MixState.Soft else if (!plan.beatsMeet) MixState.Blend else MixState.Auto(plan.bars)
    }
}

sealed interface MixState {
    /** The songs are not read yet. */
    data object Unknown : MixState
    data object Soft : MixState
    /** Their beats can't meet. */
    data object Blend : MixState
    data class Auto(val bars: Int) : MixState
    data class Yours(val bars: Int) : MixState
}

@Composable
fun rememberPlaylistMix(playlistId: String, editable: Boolean, songIds: List<String>): PlaylistMix {
    val database = LocalDatabase.current
    val service = LocalPlayerConnection.current?.service
    val available = editable && songIds.size > 1
    val saved by remember(playlistId) { database.isPlaylistMixOn(playlistId) }.collectAsState(false)
    val on = saved && available
    val list by remember(playlistId, on) {
        if (on) database.playlistMixInfo(playlistId, MIX_INFO_VERSION) else flowOf(emptyList())
    }.collectAsState(emptyList())
    val mixes by remember(playlistId, on) {
        if (on) database.playlistSongMixes(playlistId) else flowOf(emptyList())
    }.collectAsState(emptyList())
    val reading by (service?.isReadingForMix ?: remember { flowOf(false) }).collectAsState(false)

    val wanted = if (on) songIds else emptyList()
    LaunchedEffect(service, wanted) { service?.readForMix(wanted) }
    DisposableEffect(service) { onDispose { service?.readForMix(emptyList()) } }

    return remember(playlistId, available, on, list, mixes, reading, songIds) {
        val infos = list.associateBy { it.songId }
        val different = songIds.distinct()
        PlaylistMix(available, on, infos, mixes.associateBy { it.firstSongId to it.secondSongId }, different.count { it in infos }, different.size, reading) {
            database.query { upsert(PlaylistMixEntity(playlistId, !saved)) }
        }
    }
}

/** Lit while Mix is on. */
@Composable
fun MixButton(mix: PlaylistMix) {
    val name = stringResource(R.string.mix)
    val state = Modifier.semantics { toggleableState = if (mix.on) ToggleableState.On else ToggleableState.Off }
    if (!mix.on) {
        FrostedRoundButton(icon = R.drawable.mix, description = name, onClick = mix.toggle, modifier = state)
    } else {
        Box(
            contentAlignment = Alignment.Center,
            modifier = state
                .size(50.dp)
                .clip(CircleShape)
                .background(pageInk)
                .clickable(role = Role.Button, onClick = mix.toggle),
        ) {
            Icon(
                painter = painterResource(R.drawable.mix),
                contentDescription = name,
                tint = MaterialTheme.colorScheme.surface.copy(alpha = 1f),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/** How many songs are ready, under the buttons. Gone when all are. */
@Composable
fun MixProgress(mix: PlaylistMix, modifier: Modifier = Modifier) {
    if (!mix.on || mix.ready >= mix.total) return
    Text(
        text = stringResource(if (mix.reading) R.string.mix_getting_ready else R.string.mix_songs_ready, mix.ready, mix.total),
        style = MaterialTheme.typography.bodySmall,
        color = pageInk.copy(alpha = 0.7f),
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth(),
    )
}

/** BPM and key at the end of a song's row. */
@Composable
fun MixSongInfo(info: SongMixInfoEntity?) {
    val bpm = info?.bpm ?: return
    Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 8.dp)) {
        Text(
            text = stringResource(R.string.mix_bpm, bpm.roundToInt()),
            style = MaterialTheme.typography.labelMedium,
            color = pageInk.copy(alpha = 0.85f),
            maxLines = 1,
        )
        val key = info.keyPitchClass
        val minor = info.keyIsMinor
        if (key != null && minor != null) {
            Text(
                text = MixPlanner.camelot(key, minor),
                style = MaterialTheme.typography.labelMedium,
                color = pageInk.copy(alpha = 0.6f),
                maxLines = 1,
            )
        }
    }
}

/** The line between two songs that says how they go together. A tap opens the editor. */
@Composable
fun MixBetween(state: MixState, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 24.dp),
    ) {
        val line = Modifier.weight(1f).height(1.dp).background(pageInk.copy(alpha = 0.13f))
        Box(line)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.height(32.dp).frosted(CircleShape).clickable(role = Role.Button, onClick = onClick).padding(start = 12.dp, end = 8.dp),
        ) {
            Icon(painterResource(R.drawable.mix), null, tint = pageInk.copy(alpha = 0.8f), modifier = Modifier.size(14.dp))
            Text(
                text = when (state) {
                    MixState.Unknown -> stringResource(R.string.mix_edit)
                    MixState.Soft -> stringResource(R.string.mix_soft_fade)
                    MixState.Blend -> stringResource(R.string.mix_blend)
                    is MixState.Auto -> pluralStringResource(R.plurals.mix_auto_bars, state.bars, state.bars)
                    is MixState.Yours -> pluralStringResource(R.plurals.mix_your_bars, state.bars, state.bars)
                },
                style = MaterialTheme.typography.labelMedium,
                color = pageInk.copy(alpha = if (state is MixState.Yours) 1f else 0.8f),
                maxLines = 1,
            )
            Icon(painterResource(R.drawable.chevron_right_px), null, tint = pageInk.copy(alpha = 0.6f), modifier = Modifier.size(14.dp))
        }
        Box(line)
    }
}
