package hyro.music.bish4l.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import hyro.music.bish4l.LocalDatabase
import hyro.music.bish4l.LocalPlayerConnection
import hyro.music.bish4l.R
import hyro.music.bish4l.db.entities.SongMixInfoEntity
import hyro.music.bish4l.models.MediaMetadata
import hyro.music.bish4l.playback.MIX_INFO_VERSION
import hyro.music.bish4l.playback.MixOutlook
import hyro.music.bish4l.playback.mix.MixLines
import hyro.music.bish4l.playback.mix.MixPlan
import hyro.music.bish4l.playback.mix.MixPlanner
import hyro.music.bish4l.playback.mix.MixTool
import hyro.music.bish4l.playback.mix.SongWave
import hyro.music.bish4l.playback.mix.does
import hyro.music.bish4l.playback.mix.placeInNew
import hyro.music.bish4l.playback.mix.placeInOld
import hyro.music.bish4l.playback.mix.used
import hyro.music.bish4l.ui.component.FrostedPopup
import hyro.music.bish4l.ui.component.MixStage
import hyro.music.bish4l.ui.component.MixWaveColors
import hyro.music.bish4l.ui.component.color
import hyro.music.bish4l.ui.component.isTone
import hyro.music.bish4l.ui.component.mixLine
import hyro.music.bish4l.ui.component.mixWavePaths
import hyro.music.bish4l.utils.makeTimeString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private val Ink = Color.White
private val Quiet = Color.White.copy(alpha = 0.7f)
private val Fill = Color.White.copy(alpha = 0.07f)
private val Edge = Color.White.copy(alpha = 0.14f)
private const val GAP = 14f
private const val SIDE = 42f

/** What is known of a song's sound. */
private class Heard(val info: SongMixInfoEntity?, val wave: SongWave?)

/** The song that plays, the one after it, and how the first will go over into the second. Only to look at. */
@Composable
fun AutomixOverview(onDismiss: () -> Unit) {
    val connection = LocalPlayerConnection.current ?: return
    val outlook by connection.mixOutlook.collectAsState()
    // Switched off meanwhile, by a room or in the settings on another screen
    LaunchedEffect(outlook.state == MixOutlook.State.OFF) { if (outlook.state == MixOutlook.State.OFF) onDismiss() }

    FrostedPopup(anchor = null, onDismiss = onDismiss, widthFraction = 0.93f, maxWidth = 420.dp) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(top = 6.dp, bottom = 4.dp)) {
            Text(
                stringResource(R.string.automix_title), color = Ink, fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 18.dp).padding(bottom = 12.dp),
            )
            val first = heard(outlook.first?.id, outlook.songsRead)
            val second = heard(outlook.second?.id, outlook.songsRead)
            outlook.first?.let { SongLine(it, first?.info) }
            val plan = outlook.plan
            val lines = outlook.lines
            val asleep = connection.service.sleepTimer.pauseWhenSongEnd && outlook.state != MixOutlook.State.RUNNING
            if (plan != null && lines != null && !asleep) {
                Mix(plan, lines, outlook.state == MixOutlook.State.RUNNING, first, second)
            } else {
                val playing by connection.isPlaying.collectAsState()
                Box(Modifier.fillMaxWidth().height(STAGE_ROOM), Alignment.Center) {
                    why(outlook.state, asleep, playing)?.let {
                        Text(
                            stringResource(it), color = Quiet, textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 36.dp),
                        )
                    }
                }
            }
            outlook.second?.let { SongLine(it, second?.info) }
            Legend(lines?.takeIf { !asleep }?.used().orEmpty())
        }
    }
}

/** The stage with the space around it, the same with and without a mix, so that the card keeps its size. */
private val STAGE = 250.dp
private val STAGE_ROOM = STAGE + 14.dp + 28.dp

private fun why(state: MixOutlook.State, asleep: Boolean, playing: Boolean): Int? = when (state) {
    MixOutlook.State.ELSEWHERE -> R.string.automix_elsewhere
    MixOutlook.State.REPEATS_ONE -> R.string.automix_repeats
    MixOutlook.State.NO_NEXT -> R.string.automix_no_next
    else -> if (asleep) R.string.automix_sleep else when (state) {
        MixOutlook.State.ALBUM -> R.string.automix_album
        MixOutlook.State.NOT_READ -> if (playing) R.string.automix_not_read else R.string.automix_not_read_paused
        MixOutlook.State.TOO_LATE -> R.string.automix_too_late
        else -> null
    }
}

/** Looks again when another song is [read]. */
@Composable
private fun heard(id: String?, read: Int): Heard? {
    val database = LocalDatabase.current
    var known by remember(id) { mutableStateOf<Heard?>(null) }
    LaunchedEffect(id, read) {
        id ?: return@LaunchedEffect
        known = withContext(Dispatchers.IO) {
            Heard(database.songMixInfo(id, MIX_INFO_VERSION), database.songWave(id, MIX_INFO_VERSION)?.let { SongWave(it.wave) })
        }
    }
    return known
}

@Composable
private fun SongLine(playing: MediaMetadata, info: SongMixInfoEntity?) {
    val song = playing.original
    Row(
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    ) {
        AsyncImage(
            model = song.thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.size(46.dp).clip(RoundedCornerShape(9.dp)).background(Fill).border(1.dp, Edge, RoundedCornerShape(9.dp)),
        )
        Column(Modifier.weight(1f)) {
            Text(song.title, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyLarge)
            Text(song.artists.joinToString { it.name }, color = Quiet, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            info?.bpm?.let { Pill(stringResource(R.string.mix_bpm, it.roundToInt())) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                val pitch = info?.keyPitchClass
                val minor = info?.keyIsMinor
                if (pitch != null && minor != null) Pill(stringResource(if (minor) R.string.mix_key_minor else R.string.mix_key_major, MixPlanner.keyName(pitch, minor)))
                val length = playing.duration.takeIf { it > 0 }?.times(1000L) ?: info?.durationMs?.toLong()?.takeIf { it > 0 }
                length?.let { Text(makeTimeString(it), color = Quiet, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

@Composable
private fun Pill(text: String) = Text(
    text, color = Ink.copy(alpha = 0.85f), maxLines = 1, style = MaterialTheme.typography.labelMedium,
    modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Fill).border(1.dp, Edge, RoundedCornerShape(8.dp)).padding(horizontal = 7.dp, vertical = 2.dp),
)

@Composable
private fun Mix(plan: MixPlan, lines: MixLines, running: Boolean, first: Heard?, second: Heard?) {
    val connection = LocalPlayerConnection.current ?: return
    // How far the mix is, and how long until it starts
    var at by remember { mutableFloatStateOf(Float.NaN) }
    var leftMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(plan, running) {
        while (true) {
            // The player changes with the song.
            val player = connection.player
            val now = player.currentPosition.toDouble()
            at = if (running) plan.placeInNew(now) else plan.placeInOld(now)
            leftMs = ((plan.outStartMs - now) / player.playbackParameters.speed).toLong().coerceAtLeast(0)
            // Every frame only while the line can be seen moving
            if (player.isPlaying && at > -0.3f && at < 1.3f) withFrameNanos { } else delay(200)
        }
    }
    Box(Modifier.padding(top = 14.dp, bottom = 28.dp).fillMaxWidth().height(STAGE)) {
        Box(
            Modifier.fillMaxSize().drawWithCache {
                val place = MixStage(size, density, GAP, SIDE)
                val waves = listOf(true, false).mapNotNull { old ->
                    val wave = (if (old) first else second)?.wave ?: return@mapNotNull null
                    val start = if (old) plan.outStartMs else plan.inStartMs
                    val length = if (old) plan.outLengthMs else plan.inLengthMs
                    mixWavePaths(wave, place, old, start, length, null) to mixWavePaths(wave, place, old, start, length, lines)
                }
                onDrawBehind {
                    drawRoundRect(Color.White.copy(alpha = 0.07f), Offset(place.left, 0f), Size(place.width, size.height), CornerRadius(18 * density))
                    for (bar in 1 until plan.bars) {
                        val x = place.x(bar.toFloat() / plan.bars)
                        drawLine(Color.White.copy(alpha = 0.08f), Offset(x, 0f), Offset(x, size.height), density)
                    }
                    for ((whole, mixed) in waves) {
                        clipRect(place.left, 0f, place.left + place.width, size.height, ClipOp.Difference) {
                            for (i in whole.indices) drawPath(whole[i], MixWaveColors[i], alpha = 0.35f)
                        }
                        clipRect(place.left, 0f, place.left + place.width, size.height) {
                            for (i in whole.indices) drawPath(whole[i], MixWaveColors[i], alpha = 0.16f)
                            for (i in mixed.indices) drawPath(mixed[i], MixWaveColors[i])
                        }
                    }
                    for (old in listOf(true, false)) for (tool in MixTool.entries.reversed()) {
                        if (tool != MixTool.VOLUME && !lines.does(old, tool)) continue
                        mixLine(place, old, tool, lines.line(old, tool), Color.Black.copy(alpha = 0.5f), 5.5f)
                        mixLine(place, old, tool, lines.line(old, tool), tool.color, 3f)
                    }
                }
            },
        )
        // On its own, so that only this is drawn again while the song plays
        Canvas(Modifier.fillMaxSize()) {
            val x = MixStage(size, density, GAP, SIDE).x(at)
            if (x in 0f..size.width) drawLine(Ink, Offset(x, 0f), Offset(x, size.height), 2.5f * density, StrokeCap.Round)
        }
        val seconds by remember { derivedStateOf { (leftMs + 999) / 1000 } }
        val time = makeTimeString(seconds * 1000)
        Text(
            when {
                running -> stringResource(R.string.automix_now)
                plan.onBeat -> pluralStringResource(R.plurals.automix_starts_in, plan.bars, plan.bars, time)
                else -> stringResource(R.string.automix_fade_starts_in, time)
            },
            color = Ink, maxLines = 1, style = MaterialTheme.typography.labelLarge,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .offset(y = 12.dp)
                .clip(CircleShape)
                .background(Color(0xFF3A3A3D))
                .border(1.dp, Edge, CircleShape)
                .padding(horizontal = 14.dp, vertical = 6.dp),
        )
    }
}

/** What the colours of the lines mean. */
@Composable
private fun Legend(tools: List<MixTool>) {
    val groups = listOf(
        tools.filter { it == MixTool.VOLUME }, tools.filter { it.isTone }, tools.filter { it == MixTool.FILTER },
    ).filter { it.isNotEmpty() }
    Row(
        horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp).height(18.dp),
    ) {
        for (group in groups) Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(width = 12.dp, height = 3.dp).clip(CircleShape).background(group.first().color))
            Spacer(Modifier.size(6.dp))
            Text(group.map { stringResource(it.label) }.joinToString(), color = Quiet, maxLines = 1, style = MaterialTheme.typography.labelMedium)
        }
    }
}

private val MixTool.label: Int
    get() = when (this) {
        MixTool.VOLUME -> R.string.mix_volume
        MixTool.BASS -> R.string.mix_bass
        MixTool.MID -> R.string.mix_mid
        MixTool.HIGH -> R.string.mix_high
        MixTool.FILTER -> R.string.mix_filter
    }
