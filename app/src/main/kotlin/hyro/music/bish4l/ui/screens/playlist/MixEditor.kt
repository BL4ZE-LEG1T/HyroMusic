package hyro.music.bish4l.ui.screens.playlist

import android.graphics.Color as AndroidColor
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.splineBasedDecay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import hyro.music.bish4l.LocalDatabase
import hyro.music.bish4l.LocalPlayerConnection
import hyro.music.bish4l.R
import hyro.music.bish4l.db.entities.Song
import hyro.music.bish4l.playback.MixPreview
import hyro.music.bish4l.playback.MixSongs
import hyro.music.bish4l.playback.mix.MixEdit
import hyro.music.bish4l.playback.mix.MixLine
import hyro.music.bish4l.playback.mix.MixLines
import hyro.music.bish4l.playback.mix.MixPair
import hyro.music.bish4l.playback.mix.MixPlan
import hyro.music.bish4l.playback.mix.MixPlanner
import hyro.music.bish4l.playback.mix.MixPreset
import hyro.music.bish4l.playback.mix.MixTool
import hyro.music.bish4l.playback.mix.SongPiece
import hyro.music.bish4l.playback.mix.SongWave
import hyro.music.bish4l.playback.toEdit
import hyro.music.bish4l.playback.toEntity
import hyro.music.bish4l.playback.toShape
import hyro.music.bish4l.ui.component.MixStage
import hyro.music.bish4l.ui.component.MixWaveColors
import hyro.music.bish4l.ui.component.color
import hyro.music.bish4l.ui.component.isTone
import hyro.music.bish4l.ui.component.mixLine
import hyro.music.bish4l.ui.component.mixWavePaths
import hyro.music.bish4l.ui.theme.OnDarkGlass
import hyro.music.bish4l.ui.theme.extractThemeColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val Ink = Color.White
private val Fill = Color.White.copy(alpha = 0.07f)
private val Edge = Color.White.copy(alpha = 0.14f)
private val Soft = Color.White.copy(alpha = 0.7f)

/** Three tones of a cover's colour, for the page behind. */
private class Tones(private val hue: Float, val deep: Color, val mid: Color, val pale: Color) {
    /** The same, or moved on when it could be mistaken for [other]: covers often have the same colour. */
    fun apartFrom(other: Tones): Tones {
        val between = abs((hue - other.hue + 540) % 360 - 180)
        return if (between >= 25) this else of((other.hue + 50) % 360)
    }

    companion object {
        fun of(color: Color): Tones {
            return of(FloatArray(3).also { AndroidColor.colorToHSV(color.toArgb(), it) }[0])
        }
        fun of(hue: Float): Tones {
            fun tone(s: Float, v: Float) = Color(AndroidColor.HSVToColor(floatArrayOf(hue, s, v)))
            return Tones(hue, tone(0.78f, 0.48f), tone(0.62f, 0.93f), tone(0.15f, 1f))
        }
        val FIRST = of(Color(0xFFEC5A92))
        val SECOND = of(Color(0xFF2DB8A8))
    }
}

@Composable
private fun rememberTones(cover: String?, start: Tones): Tones {
    val context = LocalContext.current
    var tones by remember(cover) { mutableStateOf(start) }
    LaunchedEffect(cover) {
        cover ?: return@LaunchedEffect
        val request = ImageRequest.Builder(context).data(cover).size(100, 100).allowHardware(false).build()
        val color = withContext(Dispatchers.Default) {
            runCatching { context.imageLoader.execute(request).image?.toBitmap()?.extractThemeColor() }.getOrNull()
        }
        if (color != null) tones = Tones.of(color)
    }
    return tones
}

/** What the editor knows once both songs are read. */
private class Loaded(val pair: MixPair, val auto: MixEdit, val start: MixEdit, val waves: Array<SongWave>, val infos: Array<MixSongs.Ready>)

private enum class Problem { NOT_READ, NOT_MIXABLE }

/** The mix between two songs that follow each other in a playlist, to be heard and changed by hand. */
@Composable
fun MixEditor(playlistId: String, first: Song, second: Song, nextSongIds: List<String>, onClose: () -> Unit) {
    var askToLeave by remember { mutableStateOf(false) }
    var changed by remember { mutableStateOf(false) }
    val leave = { if (changed) askToLeave = true else onClose() }
    Dialog(
        onDismissRequest = leave,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false, dismissOnClickOutside = false),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        LaunchedEffect(window) {
            window ?: return@LaunchedEffect
            window.setDimAmount(0f)
            WindowCompat.getInsetsController(window, window.decorView).run {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
        OnDarkGlass {
            val top = rememberTones(first.song.thumbnailUrl, Tones.FIRST)
            val bottom = rememberTones(second.song.thumbnailUrl, Tones.SECOND).apartFrom(top)
            fun shade(c: Color, a: Float) = Color(c.red * a, c.green * a, c.blue * a)
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to shade(top.deep, 0.62f), 0.26f to shade(top.deep, 0.28f), 0.5f to Color(0xFF050506),
                            0.76f to shade(bottom.deep, 0.28f), 1f to shade(bottom.deep, 0.6f),
                        ),
                    ),
            ) {
                Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                    EditorPage(playlistId, first, second, nextSongIds, top, bottom, leave, onClose) { changed = it }
                }
                if (askToLeave) LeaveQuestion(onStay = { askToLeave = false }, onLeave = onClose)
            }
        }
    }
}

@Composable
private fun EditorPage(
    playlistId: String,
    first: Song,
    second: Song,
    nextSongIds: List<String>,
    top: Tones,
    bottom: Tones,
    onLeave: () -> Unit,
    onClose: () -> Unit,
    onChanged: (Boolean) -> Unit,
) {
    val database = LocalDatabase.current
    val songs = LocalPlayerConnection.current?.service?.songsForMixing
    val context = LocalContext.current
    var loaded by remember { mutableStateOf<Loaded?>(null) }
    var problem by remember { mutableStateOf<Problem?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var edit by remember { mutableStateOf<MixEdit?>(null) }
    // Survives turning the phone.
    var kept by rememberSaveable { mutableStateOf<ArrayList<String>?>(null) }

    LaunchedEffect(songs, attempt) {
        if (loaded != null) return@LaunchedEffect
        problem = null
        val (a, b) = coroutineScope {
            val one = async { songs?.forEditor(first.song.id) }
            val two = async { songs?.forEditor(second.song.id) }
            one.await() to two.await()
        }
        if (a == null || b == null) { problem = Problem.NOT_READ; return@LaunchedEffect }
        val pair = withContext(Dispatchers.Default) {
            val old = a.info.toShape(a.wave)
            val new = b.info.toShape(b.wave)
            if (old != null && new != null) MixPair(old, new) else null
        }
        if (pair == null || pair.lengths.isEmpty() || a.wave == null || b.wave == null) { problem = Problem.NOT_MIXABLE; return@LaunchedEffect }
        val auto = pair.auto()
        val saved = withContext(Dispatchers.IO) { database.playlistSongMixes(playlistId).first() }
            .firstOrNull { it.firstSongId == first.song.id && it.secondSongId == second.song.id }?.toEdit()?.let(pair::fitted)
        val start = saved ?: auto
        edit = kept?.toEdit()?.let(pair::fitted) ?: start
        loaded = Loaded(pair, auto, start, arrayOf(a.wave, b.wave), arrayOf(a, b))
    }
    // Only when these two are there: they must not wait for the ones after them.
    LaunchedEffect(loaded != null || problem != null) {
        if (loaded != null || problem != null) songs?.readAhead(MixSongs.EDITOR, nextSongIds)
    }
    val ready = loaded
    val now = edit
    LaunchedEffect(now) {
        if (now != null && ready != null) {
            kept = now.toStrings()
            onChanged(now != ready.start)
        }
    }

    // --- listening ---
    val preview = remember { MixPreview(context) }
    var wanted by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(Float.NaN) }
    var cantPlay by remember { mutableStateOf(false) }
    DisposableEffect(preview) {
        preview.onLost = { wanted = false; preview.stop() }
        onDispose {
            preview.release()
            songs?.editorClosed()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { wanted = false; preview.stop() }
    LaunchedEffect(now?.lines) { now?.let { preview.lines = it.lines } }
    val lines = rememberUpdatedState(now?.lines)
    LaunchedEffect(wanted, now?.outStartMs, now?.inStartMs, now?.bars) {
        if (!wanted || now == null || ready == null || songs == null) return@LaunchedEffect
        // A wave is still being dragged: wait until it rests.
        if (preview.playing) delay(350)
        val began = android.os.SystemClock.elapsedRealtime()
        val plan = ready.pair.plan(now)
        val (old, new) = songs.pieces(first.song.id, second.song.id, plan)
        timber.log.Timber.tag("Mix").d("ready to play after %d ms", android.os.SystemClock.elapsedRealtime() - began)
        if (old == null || new == null || !preview.start(old, new, plan, lines.value ?: now.lines)) {
            preview.stop(); wanted = false; cantPlay = true
        }
    }
    // Read ahead, so that the sound is there when play is pressed
    LaunchedEffect(ready, now?.outStartMs, now?.inStartMs, now?.bars) {
        if (now == null || ready == null || songs == null) return@LaunchedEffect
        delay(200)
        songs.pieces(first.song.id, second.song.id, ready.pair.plan(now))
    }
    LaunchedEffect(preview.playing) {
        while (preview.playing) withFrameNanos { progress = preview.progress() ?: Float.NaN }
        progress = Float.NaN
    }
    LaunchedEffect(cantPlay) { if (cantPlay) { delay(3_500); cantPlay = false } }

    // --- the page ---
    var tool by rememberSaveable { mutableStateOf(MixTool.VOLUME) }
    val toned = tool.isTone
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val low = maxHeight < 560.dp
        Column(Modifier.align(Alignment.TopCenter).widthIn(max = 640.dp).fillMaxHeight()) {
            Box(contentAlignment = Alignment.Center) {
            Text(
                stringResource(R.string.mix_edit), color = Ink, maxLines = 1,
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = if (low) 4.dp else 8.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(44.dp).clip(CircleShape).background(Fill).border(1.dp, Edge, CircleShape).clickable(role = Role.Button, onClick = onLeave),
                ) { Icon(painterResource(R.drawable.close), stringResource(R.string.close), tint = Ink, modifier = Modifier.size(20.dp)) }
                Box(Modifier.weight(1f))
                val canSave = ready != null && now != null
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.height(44.dp).clip(CircleShape).background(if (canSave) Ink else Fill)
                        .clickable(enabled = canSave, role = Role.Button) {
                            val mix = edit ?: return@clickable
                            val isAuto = mix == ready?.auto
                            database.query {
                                if (isAuto) deleteSongMix(playlistId, first.song.id, second.song.id)
                                else upsert(mix.toEntity(playlistId, first.song.id, second.song.id))
                            }
                            onClose()
                        }
                        .padding(horizontal = 20.dp),
                ) { Text(stringResource(R.string.save), color = if (canSave) Color.Black else Soft, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium) }
            }
            }
            if (ready == null || now == null) {
                Waiting(problem) { attempt++ }
                return@Column
            }
            if (!low) SongLine(first, ready.infos[0])
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Stage(ready, now, tool, { progress }, showTimes = !toned) { edit = it }
                PlayButton(
                    wanted = wanted, sounding = preview.playing,
                    modifier = Modifier.align(Alignment.Center).then(if (toned) Modifier.padding(end = 190.dp) else Modifier),
                ) { if (wanted) { wanted = false; preview.stop() } else wanted = true }
                if (toned) Row(Modifier.align(Alignment.CenterEnd).padding(end = 12.dp)) {
                    for ((t, name) in listOf(MixTool.BASS to R.string.mix_bass, MixTool.MID to R.string.mix_mid, MixTool.HIGH to R.string.mix_high)) {
                        val on = t == tool
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.height(40.dp).clip(CircleShape)
                                .then(if (on) Modifier.background(Fill).border(1.dp, Ink.copy(alpha = 0.5f), CircleShape) else Modifier)
                                .semantics { selected = on }.clickable(role = Role.Tab) { tool = t }.padding(horizontal = 12.dp),
                        ) { Text(stringResource(name), color = if (on) Ink else Soft, style = MaterialTheme.typography.labelLarge, maxLines = 1) }
                    }
                }
            }
            if (!low) SongLine(second, ready.infos[1])
            val note = when {
                cantPlay -> R.string.mix_cant_play
                !ready.pair.beatsMeet -> R.string.mix_no_match
                else -> null
            }
            if (note != null) Text(
                stringResource(note), color = Soft, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = if (low) 2.dp else 5.dp),
            ) {
                Text(stringResource(R.string.mix_bars), color = Ink, style = MaterialTheme.typography.bodyMedium)
                Segments(40.dp) {
                    for (n in ready.pair.lengths) Segment("$n", now.bars == n, Modifier.widthIn(min = 44.dp)) {
                        val preset = now.preset
                        edit = ready.pair.fitted(now.copy(bars = n, lines = preset?.let { ready.pair.lines(it, n) } ?: now.lines))
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = if (low) 2.dp else 5.dp),
            ) {
                if (now.preset == null) Chip(stringResource(R.string.mix_yours), true) {}
                for (preset in MixPreset.entries) Chip(stringResource(preset.title), now.preset == preset) {
                    edit = if (preset == MixPreset.AUTO) ready.auto else now.copy(preset = preset, lines = ready.pair.lines(preset, now.bars))
                }
            }
            Box(Modifier.padding(horizontal = 18.dp, vertical = if (low) 4.dp else 8.dp)) {
                ToolTabs(if (toned) 1 else if (tool == MixTool.FILTER) 2 else 0) {
                    tool = when (it) {
                        0 -> MixTool.VOLUME
                        1 -> if (toned) tool else MixTool.BASS
                        else -> MixTool.FILTER
                    }
                }
            }
        }
    }
}

private val MixPreset.title: Int
    get() = when (this) {
        MixPreset.AUTO -> R.string.mix_auto
        MixPreset.SMOOTH -> R.string.mix_smooth
        MixPreset.BUILD_UP -> R.string.mix_build_up
        MixPreset.BASS_SWAP -> R.string.mix_bass_swap
        MixPreset.QUICK_CUT -> R.string.mix_quick_cut
    }

private fun MixEdit.toStrings() = toEntity("", "", "").let { arrayListOf("${it.outStartMs}", "${it.inStartMs}", "${it.bars}", it.preset.orEmpty(), it.lines) }

private fun ArrayList<String>.toEdit(): MixEdit? =
    hyro.music.bish4l.db.entities.PlaylistSongMixEntity("", "", "", this[0].toDouble(), this[1].toDouble(), this[2].toInt(), this[3].ifEmpty { null }, this[4]).toEdit()

@Composable
private fun Waiting(problem: Problem?, onRetry: () -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxSize().padding(horizontal = 40.dp),
    ) {
        if (problem == null) CircularProgressIndicator(color = Ink, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
        Text(
            stringResource(
                when (problem) {
                    null -> R.string.mix_reading_two
                    Problem.NOT_READ -> R.string.mix_not_read
                    Problem.NOT_MIXABLE -> R.string.mix_not_mixable
                },
            ),
            color = Ink, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge,
        )
        if (problem == Problem.NOT_READ) Chip(stringResource(R.string.retry), true, onRetry)
    }
}

@Composable
private fun SongLine(song: Song, ready: MixSongs.Ready) {
    Row(
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 7.dp),
    ) {
        AsyncImage(
            model = song.song.thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.size(46.dp).clip(RoundedCornerShape(9.dp)).background(Fill).border(1.dp, Edge, RoundedCornerShape(9.dp)),
        )
        Column(Modifier.weight(1f)) {
            Text(song.song.title, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyLarge)
            Text(song.artists.joinToString { it.name }, color = Soft, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        }
        Column(horizontalAlignment = Alignment.End) {
            ready.info.bpm?.let { Text(stringResource(R.string.mix_bpm, it.roundToInt()), color = Ink, style = MaterialTheme.typography.labelLarge, maxLines = 1) }
            val key = ready.info.keyPitchClass
            val minor = ready.info.keyIsMinor
            if (key != null && minor != null) Text(MixPlanner.camelot(key, minor), color = Soft, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
private fun PlayButton(wanted: Boolean, sounding: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val name = stringResource(if (wanted) R.string.mix_stop else R.string.mix_play)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(width = 64.dp, height = 46.dp).clip(CircleShape).background(Ink)
            .semantics { contentDescription = name }.clickable(role = Role.Button, onClick = onClick),
    ) {
        when {
            wanted && !sounding -> CircularProgressIndicator(color = Color.Black, strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
            wanted -> Box(Modifier.size(16.dp).clip(RoundedCornerShape(3.dp)).background(Color.Black))
            else -> Icon(painterResource(R.drawable.play_applemusic), null, tint = Color.Black, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun Segments(height: Dp, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.height(height).clip(CircleShape).background(Fill).border(1.dp, Edge, CircleShape).padding(3.dp),
        content = content,
    )
}

@Composable
private fun Segment(name: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.fillMaxHeight().clip(CircleShape).then(if (on) Modifier.background(Ink) else Modifier)
            .semantics { selected = on }.clickable(role = Role.Tab, onClick = onClick).padding(horizontal = 8.dp),
    ) {
        Text(name, color = if (on) Color.Black else Soft, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
    }
}

/** What the lines on the waves change. The pill slides to the one that is tapped. */
@Composable
private fun ToolTabs(chosen: Int, onPick: (Int) -> Unit) {
    val names = listOf(R.string.mix_volume, R.string.mix_tone, R.string.mix_filter)
    val pill = animateFloatAsState(chosen.toFloat(), spring(dampingRatio = 0.8f, stiffness = 420f), label = "tool pill")
    Row(
        Modifier.fillMaxWidth().height(48.dp).clip(CircleShape).background(Fill).border(1.dp, Edge, CircleShape).padding(3.dp)
            .drawBehind {
                val wide = size.width / names.size
                val at = pill.value.coerceIn(0f, names.lastIndex.toFloat())
                val left = if (layoutDirection == LayoutDirection.Rtl) size.width - (at + 1) * wide else at * wide
                drawRoundRect(Ink, Offset(left, 0f), Size(wide, size.height), CornerRadius(size.height / 2))
            },
    ) {
        names.forEachIndexed { i, name ->
            val on = i == chosen
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.weight(1f).fillMaxHeight().clip(CircleShape).semantics { selected = on }
                    .clickable(interactionSource = null, indication = null, role = Role.Tab) { onPick(i) }.padding(horizontal = 8.dp),
            ) {
                BasicText(
                    stringResource(name),
                    // Dark exactly where the pill is, on its way too
                    color = { lerp(Soft, Color.Black, (1f - abs(pill.value - i)).coerceIn(0f, 1f)) },
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun Chip(name: String, on: Boolean, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.height(40.dp).clip(CircleShape).background(if (on) Ink else Fill).border(1.dp, if (on) Ink else Edge, CircleShape)
            .semantics { selected = on }.clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp),
    ) {
        Text(name, color = if (on) Color.Black else Ink, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
    }
}

@Composable
private fun LeaveQuestion(onStay: () -> Unit, onLeave: () -> Unit) {
    BackHandler(onBack = onStay)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.65f)).clickable(interactionSource = null, indication = null, onClick = onStay),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(28.dp).widthIn(max = 340.dp).clip(RoundedCornerShape(28.dp)).background(Color(0xFF0B0B0D))
                .border(1.dp, Edge, RoundedCornerShape(28.dp)).clickable(interactionSource = null, indication = null) {}.padding(22.dp),
        ) {
            Text(stringResource(R.string.mix_leave_title), color = Ink, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.mix_leave_text), color = Soft, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp, bottom = 18.dp))
            for ((name, action, strong) in listOf(Triple(R.string.mix_keep_editing, onStay, true), Triple(R.string.mix_throw_away, onLeave, false))) Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(min = 46.dp).clip(CircleShape).background(if (strong) Ink else Fill)
                    .border(1.dp, if (strong) Ink else Edge, CircleShape).clickable(role = Role.Button, onClick = action),
            ) { Text(stringResource(name), color = if (strong) Color.Black else Ink, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

// --- Waves and lines ---

/** What a finger holds: a point of a line, or a whole wave. */
private data class Held(val old: Boolean, val point: Int?)

@Composable
private fun Stage(
    ready: Loaded,
    edit: MixEdit,
    tool: MixTool,
    progress: () -> Float,
    showTimes: Boolean,
    onEdit: (MixEdit) -> Unit,
) {
    val density = LocalDensity.current.density
    val haptic = LocalHapticFeedback.current
    val current by rememberUpdatedState(edit)
    val change by rememberUpdatedState(onEdit)
    var held by remember { mutableStateOf<Held?>(null) }
    val hint = stringResource(R.string.mix_stage)
    val gliding = rememberCoroutineScope()
    val start = remember(ready, edit.outStartMs, edit.inStartMs, edit.bars) {
        ready.pair.plan(edit).let { -(MixPreview.leadMs(it) / it.lengthMs).toFloat() }
    }

    Box(
        Modifier
            .fillMaxSize()
            .semantics { contentDescription = hint }
            .pointerInput(ready, tool) {
                var lastTap = 0L
                var lastPoint: Held? = null
                var glide: kotlinx.coroutines.Job? = null
                awaitEachGesture {
                    val down = awaitFirstDown()
                    glide?.cancel()
                    val speed = VelocityTracker().apply { addPointerInputChange(down) }
                    // Its own copy: the page may not have caught up between two movements.
                    var mine = current
                    fun set(to: MixEdit) { mine = to; change(to) }
                    val place = MixStage(Size(size.width.toFloat(), size.height.toFloat()), density)
                    val at = down.position
                    // The nearest point within reach of a finger
                    var grabbed: Held? = null
                    var nearest = 30 * density
                    for (old in listOf(true, false)) mine.lines.line(old, tool).points.forEachIndexed { i, (p, level) ->
                        val d = hypot(place.x(p) - at.x, place.y(old, level, tool) - at.y)
                        if (d < nearest) { nearest = d; grabbed = Held(old, i) }
                    }
                    var grab = grabbed
                    fun redraw(old: Boolean, points: List<Pair<Float, Float>>) =
                        set(mine.copy(preset = null, lines = mine.lines.with(old, tool, MixLine(*points.toTypedArray(), even = tool == MixTool.FILTER))))
                    var offset = Offset.Zero
                    var travelled = 0f
                    if (grab?.point != null) {
                        val points = mine.lines.line(grab.old, tool).points
                        val i = grab.point!!
                        if (grab == lastPoint && down.uptimeMillis - lastTap < 320 && i > 0 && i < points.lastIndex) {
                            // Tapped twice: the point goes away
                            down.consume()
                            lastPoint = null
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            redraw(grab.old, points.filterIndexed { k, _ -> k != i })
                            return@awaitEachGesture
                        }
                        lastPoint = grab; lastTap = down.uptimeMillis
                        offset = Offset(place.x(points[i].first), place.y(grab.old, points[i].second, tool)) - at
                    } else {
                        val old = at.y < size.height / 2f
                        val line = mine.lines.line(old, tool)
                        val p = place.p(at.x)
                        if (p in 0.03f..0.97f && line.points.size < 8 && abs(place.y(old, line.valueAt(p.toDouble()), tool) - at.y) < 20 * density) {
                            // Touched the line itself: a new point
                            val i = line.points.indexOfFirst { it.first > p }
                            redraw(old, line.points.toMutableList().apply { add(i, p to place.level(old, at.y, tool)) })
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            grab = Held(old, i)
                        } else grab = Held(old, null)
                    }
                    held = grab
                    val startMs = if (grab.old) mine.outStartMs else mine.inStartMs
                    val barMs = if (grab.old) ready.pair.outGrid(startMs).barMs else ready.pair.inGrid(startMs).barMs
                    val barWide = place.width / mine.bars
                    /** The wave moved by [px], from where it was when the finger came down. */
                    fun moved(from: MixEdit, px: Float): MixEdit {
                        val bars = (-px / barWide).roundToInt()
                        return ready.pair.fitted(if (grab.old) from.copy(outStartMs = startMs + bars * barMs) else from.copy(inStartMs = startMs + bars * barMs))
                    }
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val finger = event.changes.firstOrNull { it.id == down.id } ?: break
                            speed.addPointerInputChange(finger)
                            if (!finger.pressed) break
                            if (finger.position == finger.previousPosition) continue
                            finger.consume()
                            val i = grab.point
                            if (i == null) {
                                val to = moved(mine, finger.position.x - at.x)
                                if (to != mine) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); set(to) }
                                travelled = finger.position.x - at.x
                            } else {
                                val points = mine.lines.line(grab.old, tool).points.toMutableList()
                                val to = finger.position + offset
                                var level = place.level(grab.old, to.y, tool)
                                if (tool == MixTool.FILTER && abs(level - 0.5f) < 0.035f) level = 0.5f
                                val p = if (i == 0) 0f else if (i == points.lastIndex) 1f else place.p(to.x).coerceIn(points[i - 1].first + 0.005f, max(points[i - 1].first + 0.005f, points[i + 1].first - 0.005f))
                                points[i] = p to level
                                redraw(grab.old, points)
                            }
                        }
                    } finally { held = null }
                    // Flicked: the wave glides on, so that any part of the song is near.
                    val flick = speed.calculateVelocity().x
                    if (grab.point == null && travelled != 0f && abs(flick) > 300 * density) glide = gliding.launch {
                        var last = mine
                        AnimationState(travelled, flick).animateDecay(splineBasedDecay(this@pointerInput)) {
                            val to = moved(current, value)
                            if (to != last) { last = to; change(to) }
                        }
                    }
                }
            },
    ) {
        Box(
            Modifier.fillMaxSize().drawWithCache {
                val place = MixStage(size, density)
                val waves = listOf(true, false).map { old ->
                    val start = if (old) edit.outStartMs else edit.inStartMs
                    val barMs = (if (old) ready.pair.outGrid(start) else ready.pair.inGrid(start)).barMs
                    val wave = ready.waves[if (old) 0 else 1]
                    Pair(
                        mixWavePaths(wave, place, old, start, barMs * edit.bars, null),
                        mixWavePaths(wave, place, old, start, barMs * edit.bars, edit.lines),
                    )
                }
                onDrawBehind {
                    // One window for both songs, with a line for every bar and a faint one for every beat
                    val window = Size(place.width, size.height)
                    drawRoundRect(Color(0xE61B191D), Offset(place.left, 0f), window, CornerRadius(16 * density))
                    for (i in 1 until edit.bars * 4) {
                        val bar = i % 4 == 0
                        if (!bar && edit.bars > 8) continue
                        val x = place.x(i / (edit.bars * 4f))
                        drawLine(Color.White.copy(alpha = if (bar) 0.17f else 0.06f), Offset(x, 0f), Offset(x, size.height), (if (bar) 1.8f else 1f) * density)
                    }
                    for ((ghost, real) in waves) {
                        for (i in ghost.indices) drawPath(ghost[i], MixWaveColors[i].copy(alpha = 0.2f))
                        for (i in real.indices) drawPath(real[i], MixWaveColors[i])
                    }
                }
            },
        )
        Canvas(Modifier.fillMaxSize()) {
            val place = MixStage(size, density)
            for (old in listOf(true, false)) {
                if (tool == MixTool.FILTER) drawLine(
                    Color.White.copy(alpha = 0.35f), Offset(place.x(0f), place.y(old, 0.5f, tool)), Offset(place.x(1f), place.y(old, 0.5f, tool)), density,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * density, 5 * density)),
                )
                // The lines that aren't being changed, where they do something
                for (t in listOf(MixTool.FILTER, MixTool.HIGH, MixTool.MID, MixTool.BASS, MixTool.VOLUME)) {
                    val other = edit.lines.line(old, t)
                    if (t == tool || other.points.all { it.second == (if (t == MixTool.FILTER) 0.5f else 1f) }) continue
                    mixLine(place, old, t, other, Color.Black.copy(alpha = 0.45f), 4f)
                    mixLine(place, old, t, other, if (t.isTone && tool.isTone) t.color.copy(alpha = 0.45f) else t.color, 2f)
                }
                val line = edit.lines.line(old, tool)
                mixLine(place, old, tool, line, Color.Black.copy(alpha = 0.55f), 6f)
                mixLine(place, old, tool, line, tool.color, 3f)
                line.points.forEachIndexed { i, (p, level) ->
                    val at = Offset(place.x(p), place.y(old, level, tool))
                    val r = (if (held == Held(old, i)) 12 else 8) * density
                    drawCircle(Color.Black.copy(alpha = 0.6f), r + 2 * density, at)
                    drawCircle(Ink, r, at)
                }
            }
        }
        // On its own, so that only this is drawn again while the mix plays
        Canvas(Modifier.fillMaxSize()) {
            val at = progress()
            // Before it plays, the line waits where it will start.
            val x = MixStage(size, density).x(if (at.isNaN()) start else at).let { if (at.isNaN()) max(it, 3 * density) else it }
            if (x in 0f..size.width) drawLine(Ink, Offset(x, 0f), Offset(x, size.height), 3.5f * density, StrokeCap.Round)
        }
        if (showTimes) Row(
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 18.dp),
        ) {
            Text(stringResource(R.string.mix_leaves_at, time(edit.outStartMs)), color = Ink.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium, maxLines = 1)
            Text(stringResource(R.string.mix_enters_at, time(edit.inStartMs)), color = Ink.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
        if (tool == MixTool.FILTER) BoxWithConstraints(Modifier.fillMaxSize()) {
            val lane = (maxHeight - 60.dp) / 2
            for (y in listOf(0.dp, lane + 60.dp)) Column(
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.padding(start = 50.dp).padding(top = y).height(lane).padding(vertical = 5.dp),
            ) {
                Text(stringResource(R.string.mix_thin), color = Soft, style = MaterialTheme.typography.labelSmall)
                Text(stringResource(R.string.mix_muffled), color = Soft, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

private fun time(ms: Double): String = (ms / 1000).toInt().let { "%d:%02d".format(it / 60, it % 60) }

/** What is heard of both songs when the mix is played in the editor. */
private suspend fun MixSongs.pieces(first: String, second: String, plan: MixPlan): Pair<SongPiece?, SongPiece?> = coroutineScope {
    val old = async { piece(first, plan.outStartMs - MixPreview.leadMs(plan) * plan.outSpeed - 50, plan.outStartMs + plan.outLengthMs + 100) }
    val new = async { piece(second, plan.inStartMs - plan.enterEarlyMs, plan.inStartMs + plan.lengthMs * plan.inSpeed + plan.beatMs * 9.6 + 500) }
    old.await() to new.await()
}
