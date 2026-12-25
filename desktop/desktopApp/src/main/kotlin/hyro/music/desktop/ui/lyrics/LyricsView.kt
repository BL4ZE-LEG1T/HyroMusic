@file:OptIn(ExperimentalComposeUiApi::class)

package hyro.music.desktop.ui.lyrics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hyro.music.desktop.data.LineLeadMs
import hyro.music.desktop.data.LyricLine
import hyro.music.desktop.data.Lyrics
import hyro.music.desktop.data.Romanized
import hyro.music.desktop.data.Romanizer
import hyro.music.desktop.data.Track
import hyro.music.desktop.data.Voice
import hyro.music.desktop.data.cues
import hyro.music.desktop.data.lineAt
import hyro.music.desktop.data.rewritten
import hyro.music.desktop.data.timing
import hyro.music.desktop.theme.Corner
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.ui.AppState
import hyro.music.desktop.ui.Dialog
import hyro.music.desktop.ui.LocalApp
import hyro.music.desktop.ui.components.HyroIcons
import hyro.music.desktop.ui.components.LoadFailed
import hyro.music.desktop.ui.components.Message
import hyro.music.desktop.ui.components.Skeleton
import hyro.music.desktop.ui.components.TextBtn
import hyro.music.desktop.ui.components.contextMenu
import hyro.music.desktop.ui.components.frostedPanel
import hyro.music.desktop.ui.components.rememberLoad
import hyro.music.desktop.ui.components.tap
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Lyrics that follow the song word by word. Click a line to jump there; scrolling by hand stops the
 * following for a few seconds. [side] is the space left and right, [gap] the space between lines.
 */
@Composable
fun LyricsView(track: Track, style: TextStyle, side: Dp, gap: Dp, modifier: Modifier = Modifier, bottom: Dp = 0.dp) {
    val app = LocalApp.current
    val load = rememberLoad(track.id) { app.repo.lyrics(track, app.lyrics.sourceOf(track)) }
    // Refreshed lyrics take the place of the ones loaded first.
    val lyrics = app.lyrics.refreshed(track) ?: load.state?.getOrNull()
    when {
        lyrics == null && load.state == null -> Column(modifier.fillMaxSize().padding(horizontal = side), Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
            listOf(0.8f, 0.6f, 0.9f, 0.5f, 0.7f).forEach { Skeleton(Modifier.fillMaxWidth(it).height(18.dp)) }
        }
        lyrics == null -> Box(modifier.fillMaxSize(), Alignment.Center) { LoadFailed("lyrics", load.retry) }
        lyrics.lines.isEmpty() -> Box(modifier.fillMaxSize(), Alignment.Center) {
            LaunchedEffect(track.id, lyrics) { app.lyrics.show(track, lyrics) }
            Message(HyroIcons.Lyrics, "Lyrics not available", "Nobody has added lyrics for this song yet.")
            Working("Looking for lyrics…", app.lyrics.isSyncing(track), side)
        }
        else -> WithExtras(app, track, lyrics, style, side, gap, modifier, bottom)
    }
}

/** Adds what the user asked for to the lyrics: other letters, a translation, or choosing lines to share. */
@Composable
private fun WithExtras(app: AppState, track: Track, lyrics: Lyrics, style: TextStyle, side: Dp, gap: Dp, modifier: Modifier, bottom: Dp) {
    val extras = app.lyrics
    val settings = app.store.settings
    LaunchedEffect(track.id, lyrics, settings.translateTo, settings.translateMode) { extras.show(track, lyrics) }
    val on = settings.romanized != Romanized.OFF
    var latin by remember(lyrics) { mutableStateOf<List<String?>?>(null) }
    LaunchedEffect(lyrics, on) { if (on && latin == null) latin = withContext(Dispatchers.Default) { Romanizer.romanize(lyrics.lines.map { it.text }) } }
    val instead = settings.romanized == Romanized.INSTEAD
    val letters = latin.takeIf { on }
    val shown = remember(lyrics, letters, instead) {
        if (!instead || letters == null) lyrics else lyrics.copy(lines = lyrics.lines.mapIndexed { i, line -> letters[i]?.let(line::rewritten) ?: line })
    }
    val translated = extras.translationOf(lyrics)
    val notes = remember(lyrics, letters, instead, translated) {
        lyrics.lines.mapIndexed { i, line ->
            listOfNotNull(letters?.get(i)?.takeIf { !instead }, translated?.get(i)?.takeIf { it.isNotBlank() && !it.equals(line.text, ignoreCase = true) })
        }
    }
    val picking = extras.picked != null
    Box(modifier.fillMaxSize().contextMenu(extras::menu)) {
        // The bar for sharing covers the end of the list.
        val end = if (picking) bottom + 96.dp else bottom
        if (lyrics.lines.first().timeMs == null) PlainLyrics(app, shown, notes, style, side, end) else SungLyrics(app, track, shown, notes, style, side, gap, end)
        val syncing = extras.isSyncing(track)
        Working(if (syncing) "Syncing lyrics…" else "Translating…", syncing || extras.isTranslating(lyrics), side)
        val bar = Modifier.align(Alignment.BottomCenter).padding(start = 10.dp, end = 10.dp, bottom = bottom + 14.dp)
        extras.picked?.let { PickBar(app, track, shown, it, bar) }
        if (extras.adjusting && !picking && lyrics.lines.first().timeMs != null) AdjustBar(app, bar)
    }
}

/** Says what is being worked on, in a corner of the lyrics. */
@Composable
private fun BoxScope.Working(text: String, on: Boolean, side: Dp) {
    if (on) Text(
        text, Modifier.align(Alignment.TopStart).padding(start = side, top = 10.dp).background(HyroTheme.colors.menu, Corner.small).padding(horizontal = 9.dp, vertical = 5.dp),
        HyroTheme.colors.textSecondary, style = HyroTheme.type.footnote,
    )
}

/** Moves the lyrics a little, while they keep running. */
@Composable
private fun AdjustBar(app: AppState, modifier: Modifier) {
    val extras = app.lyrics
    val by = extras.chosenDelay
    BottomBar(modifier) {
        Text(
            when {
                by == 0 -> "Adjust sync"
                by < 0 -> "${seconds(-by)} earlier"
                else -> "${seconds(by)} later"
            },
            style = HyroTheme.type.headline, maxLines = 1,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextBtn("Earlier", { extras.adjust(-LyricsExtras.Step) }, label = "Show lyrics a quarter second earlier")
            TextBtn("Later", { extras.adjust(LyricsExtras.Step) }, label = "Show lyrics a quarter second later")
            TextBtn("Reset", extras::resetAdjust, enabled = by != 0, label = "Reset sync")
            TextBtn("Done", { extras.adjusting = false }, primary = true, label = "Done adjusting")
        }
    }
}

/** "0.25s", "1s" */
internal fun seconds(ms: Int) = (ms / 1000.0).toString().removeSuffix(".0") + "s"

@Composable
private fun BottomBar(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.widthIn(max = 380.dp).frostedPanel(LocalApp.current.showsGlass, HyroTheme.colors, Corner.popupRadius).pointerInput(Unit) { detectTapGestures {} }.padding(12.dp),
    Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally, content,
)

/** How many lines are chosen and what to do with them. */
@Composable
private fun PickBar(app: AppState, track: Track, lyrics: Lyrics, picked: Set<Int>, modifier: Modifier) {
    val text = picked.sorted().mapNotNull { lyrics.lines.getOrNull(it)?.text }.joinToString("\n")
    BottomBar(modifier) {
        Text(if (picked.isEmpty()) "Click up to ${LyricsExtras.MostLines} lines to share" else "${picked.size} of ${LyricsExtras.MostLines} lines", style = HyroTheme.type.headline, maxLines = 1)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextBtn("Cancel", { app.lyrics.picked = null })
            TextBtn("Copy text", {
                app.copyText("$text\n\n${track.title} by ${track.subtitle}", "Lyrics copied")
                app.lyrics.picked = null
            }, enabled = picked.isNotEmpty())
            TextBtn("Image", {
                app.dialog = Dialog.ShareLyrics(track, text)
                app.lyrics.picked = null
            }, primary = true, enabled = picked.isNotEmpty(), label = "Make an image")
        }
    }
}

/** Text under a line: smaller, and quieter than the line itself. */
private fun TextStyle.forNotes(base: TextStyle) = copy(
    fontSize = (base.fontSize.value * 0.58f).coerceAtLeast(13f).sp, lineHeight = (base.fontSize.value * 0.58f).coerceAtLeast(13f).sp * 1.36f,
    fontWeight = FontWeight.Medium, fontStyle = FontStyle.Normal,
)

private const val NoteStrength = 0.74f

@Composable
private fun Credit(lyrics: Lyrics, modifier: Modifier = Modifier) {
    if (lyrics.source != null) Text("Lyrics from ${lyrics.source}", modifier, HyroTheme.colors.textSecondary, style = HyroTheme.type.caption)
}

/** Without timing there is nothing to follow, so everything is equally readable. */
@Composable
private fun PlainLyrics(app: AppState, lyrics: Lyrics, notes: List<List<String>>, style: TextStyle, side: Dp, bottom: Dp) {
    val c = HyroTheme.colors
    val picked = app.lyrics.picked
    val size = style.fontSize * 0.72f
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(side - 6.dp, 72.dp, side - 6.dp, 72.dp + bottom)) {
        itemsIndexed(lyrics.lines) { i, line ->
            val choose = if (picked == null || line.text.isBlank()) Modifier else Modifier
                .background(if (i in picked) c.fill else Color.Transparent, Corner.small)
                .tap(remember { MutableInteractionSource() }, Corner.small, "Choose: ${line.text}") { app.lyrics.pick(i) }
            Column(choose.fillMaxWidth().padding(horizontal = 6.dp, vertical = 3.dp)) {
                Text(line.text.ifEmpty { " " }, color = c.textPrimary, style = style.copy(fontSize = size, lineHeight = size * 1.4f).suiting(line.text))
                notes[i].forEach { Text(it, color = c.textSecondary, style = style.forNotes(style).suiting(it)) }
            }
        }
        item { Credit(lyrics, Modifier.padding(start = 6.dp, top = 24.dp)) }
    }
}

/** Where the song is, for drawing, and which line that means. */
private class Progress(private val lines: List<LyricLine>) {
    var position by mutableLongStateOf(0L)
        private set
    var active by mutableIntStateOf(-1)
        private set

    /** The line before, whose last word may still be sung while it fades. */
    var leaving by mutableIntStateOf(-1)
        private set

    /** Backing vocals being sung right now, next to the active line. */
    var backing by mutableStateOf(emptySet<Int>())
        private set
    private val clock = SongClock()
    private val cues = lines.cues()
    private val backings = lines.indices.filter { lines[it].backing }

    /** When each line has come to rest. Between that and the next line nothing needs drawing. */
    private val rests = lines.map { line -> line.timing().maxOfOrNull { it.toMs + 1400 } ?: line.timeMs ?: 0L }

    /** [delay] shows the lyrics that much later than their own timing says. */
    fun update(reported: Long, playing: Boolean, now: Long, delay: Int) {
        position = clock.at(reported, playing, now) - delay
        val line = lines.lineAt(cues, position)
        if (line != active) {
            leaving = active
            active = line
        }
        if (backings.isNotEmpty()) {
            val on = backings.filterTo(HashSet()) { i -> position + LineLeadMs >= lines[i].timeMs!! && position < (lines[i].timing().lastOrNull()?.toMs ?: 0) + 250 }
            if (on != backing) backing = on
        }
    }

    val resting: Boolean
        get() {
            val next = cues.getOrNull(active + 1) ?: Long.MAX_VALUE
            return backing.isEmpty() && position > (rests.getOrNull(active) ?: 0) && position + 120 < next
        }
}

@Composable
private fun SungLyrics(app: AppState, track: Track, lyrics: Lyrics, notes: List<List<String>>, style: TextStyle, side: Dp, gap: Dp, bottom: Dp) {
    val lines = lyrics.lines
    val c = HyroTheme.colors
    val picked = app.lyrics.picked
    val picking = picked != null
    val motion = HyroTheme.motion
    val strength = if (HyroTheme.colors.isDark) 1f else 1.6f
    val quiet = LyricsFlow.resting(1) * strength
    // Without a graphics card every frame is expensive, so lines light up whole and nothing moves in between.
    val simple = app.glass.noGpu
    val engine = app.player.engine
    val playing by engine.isPlaying.collectAsState()
    val loading by engine.isBuffering.collectAsState()
    val delayed = app.lyrics.delay(track, lyrics)
    val progress = remember(lines) { Progress(lines) }
    val flow = remember(lines) { LyricsFlow() }
    val list = remember(lines) { LazyListState() }
    var following by remember(lines) { mutableStateOf(true) }
    var touched by remember { mutableIntStateOf(0) }
    var moved by remember { mutableIntStateOf(0) }
    var pointing by remember { mutableStateOf(false) }
    val duet = remember(lines) { lines.any { it.voice == Voice.SECOND } }

    LaunchedEffect(progress, playing, loading, simple, delayed) {
        if (!playing || loading) return@LaunchedEffect engine.positionMs.collect { progress.update(app.player.toSongTime(it), false, System.nanoTime() / 1_000_000, delayed) }
        while (true) {
            // Draws every frame while something moves and only looks up now and then in between.
            if (simple) delay(80) else if (progress.resting) delay(40) else withFrameNanos {}
            progress.update(app.player.toSongTime(engine.positionMs.value), true, System.nanoTime() / 1_000_000, delayed)
        }
    }
    LaunchedEffect(touched) {
        if (following) return@LaunchedEffect
        delay(4000)
        following = true
    }
    LaunchedEffect(moved) {
        if (moved == 0) return@LaunchedEffect
        pointing = true
        delay(2000)
        pointing = false
    }
    LaunchedEffect(progress.active, following, lines, notes, picking) {
        // Lines hold still while they are being chosen.
        if (picking) flow.settle(progress.active) else if (following) list.follow(flow, progress.active.coerceAtLeast(0), motion.reduced || simple)
    }

    val byHand = {
        flow.settle(progress.active)
        following = false
        touched++
    }
    BoxWithConstraints(Modifier.fillMaxSize().onPointerEvent(PointerEventType.Scroll) { byHand() }.onMouseMoved { moved++ }) {
        val density = LocalDensity.current
        val margin = maxWidth * 0.12f
        val full = with(density) { (maxWidth - side * 2).roundToPx() }
        val narrow = with(density) { (maxWidth - side * 2 - margin).roundToPx() }
        // Enough room for the first and the last line to reach the middle.
        LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(top = maxHeight * 0.46f, bottom = maxHeight * 0.5f + bottom)) {
            itemsIndexed(lines) { i, line ->
                val chosen = picked != null && i in picked
                val on = !picking && (i == progress.active || i in progress.backing)
                val align = when {
                    !duet -> TextAlign.Left
                    line.voice == Voice.SECOND -> TextAlign.Right
                    line.voice == Voice.TOGETHER -> TextAlign.Center
                    else -> TextAlign.Left
                }
                val source = remember { MutableInteractionSource() }
                val hovered by source.collectIsHoveredAsState()
                // Goes into the color of the text. Fading a picture of each line would cost far more.
                val fade = {
                    when {
                        picking -> if (chosen) 1f else if (hovered) 0.7f else 0.45f
                        on && line.backing -> 0.75f
                        on -> if (following) flow.alpha(i).coerceAtLeast(quiet) else 1f
                        hovered && pointing -> maxOf(0.6f, flow.alpha(i))
                        // Easier to read while looking around.
                        !following -> 0.42f
                        // Faint black on a light cover needs more than faint white on a dark one.
                        else -> (flow.alpha(i) * strength).coerceAtMost(1f)
                    }
                }
                Box(
                    Modifier.fillMaxWidth().graphicsLayer {
                        translationY = flow.shift(i)
                    }.background(if (chosen) c.fill else Color.Transparent, Corner.card).tap(source, Corner.card, if (picking) "Choose: ${line.text}" else "Play from: ${line.text}") {
                        if (picking) {
                            if (line.text.isNotBlank()) app.lyrics.pick(i)
                            return@tap
                        }
                        following = true
                        app.player.seekTo(app.player.toPlayingTime((line.timeMs!! + delayed).coerceAtLeast(0)))
                    }.padding(horizontal = side, vertical = gap),
                    when (align) {
                        TextAlign.Right -> Alignment.CenterEnd
                        TextAlign.Center -> Alignment.Center
                        else -> Alignment.CenterStart
                    },
                ) { Line(line, notes[i], i, progress, on, simple, quiet, fade, style.copy(textAlign = align), if (duet && align != TextAlign.Center) narrow else full) }
            }
            item { Credit(lyrics, Modifier.padding(horizontal = side, vertical = 40.dp)) }
        }
    }
}

@Composable
private fun Line(line: LyricLine, notes: List<String>, index: Int, progress: Progress, on: Boolean, simple: Boolean, quiet: Float, fade: () -> Float, base: TextStyle, width: Int) {
    val measurer = rememberTextMeasurer(0)
    val ink = HyroTheme.colors.textPrimary
    val motion = HyroTheme.motion
    val shape = if (line.backing) base.copy(fontSize = base.fontSize * 0.7f, lineHeight = base.lineHeight * 0.72f, fontStyle = FontStyle.Italic) else base
    val text = line.text.ifEmpty { "♪" }
    val style = shape.suiting(text)
    val layout = remember(text, style, width) { measurer.measure(AnnotatedString(text), style, constraints = Constraints.fixedWidth(width.coerceAtLeast(1))) }
    // Words are only taken apart for lines that are sung now or next.
    val near = on || index == progress.active + 1 || index == progress.leaving
    val sung = if (simple || !near) null else remember(layout, line) { SungLine(layout, if (line.text.isEmpty()) emptyList() else line.timing(), measurer, style) }
    val joined = remember(text) { text.joins() }
    val small = style.forNotes(base)
    val under = remember(notes, small, width) {
        notes.map { measurer.measure(AnnotatedString(it), small.suiting(it), constraints = Constraints.fixedWidth(width.coerceAtLeast(1))) to it.joins() }
    }
    val density = LocalDensity.current
    val space = with(density) { 4.dp.toPx() }
    val height = with(density) { (layout.size.height + under.sumOf { (note, _) -> (note.size.height + space).toDouble() }.toFloat()).toDp() }
    Canvas(Modifier.fillMaxWidth().height(height)) {
        val x = when (style.textAlign) {
            TextAlign.Right -> size.width - width
            TextAlign.Center -> (size.width - width) / 2
            else -> 0f
        }
        val shade = ink.copy(alpha = fade())
        translate(x) {
            if ((on || index == progress.leaving) && sung != null && line.text.isNotEmpty()) {
                sung.draw(this, progress.position, shade, unsung(shade.alpha, quiet) / shade.alpha, glow = !motion.reduced, wave = if (motion.reduced) 0 else progress.position)
            } else {
                drawFaint(layout, shade, joined)
            }
            var y = layout.size.height + space
            for ((note, noteJoined) in under) {
                translate(0f, y) { drawFaint(note, shade.copy(alpha = shade.alpha * NoteStrength), noteJoined) }
                y += note.size.height + space
            }
        }
    }
}

/** Brings [line] to the middle: flowing for the next line, at once after a jump. */
private suspend fun LazyListState.follow(flow: LyricsFlow, line: Int, still: Boolean) {
    snapshotFlow { layoutInfo.viewportSize.height > 0 && layoutInfo.totalItemsCount > line }.first { it }
    fun distance(): Float? {
        val item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == line } ?: return null
        return item.offset + item.size / 2f - (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
    }
    val start = distance()
    val far = flow.active < 0 || abs(line - flow.active) > 3 || start == null || abs(start) > layoutInfo.viewportSize.height / 2f
    if (far || still) {
        if (start == null) scrollToItem(line)
        flow.settle(line)
        scrollBy(distance() ?: 0f)
        return
    }
    val by = start
    flow.begin(line, by)
    scroll {
        var done = 0f
        val began = withFrameNanos { it }
        while (flow.time < LyricsFlow.Total) {
            flow.time = withFrameNanos { (it - began) / 1_000_000f }.coerceAtMost(LyricsFlow.Total)
            val now = by * flow.scrolled()
            scrollBy(now - done)
            done = now
        }
    }
}
