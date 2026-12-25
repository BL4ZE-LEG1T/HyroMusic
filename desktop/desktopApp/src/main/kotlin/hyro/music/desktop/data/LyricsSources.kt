package hyro.music.desktop.data

import com.music.innertube.YouTube
import com.music.innertube.models.WatchEndpoint
import com.music.kugou.KuGou
import com.music.lrclib.LrcLib
import com.music.simpmusic.SimpMusicLyrics
import hyro.music.bish4l.betterlyrics.BetterLyrics
import hyro.music.bish4l.betterlyrics.TTMLParser
import hyro.music.bish4l.unison.Unison
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import kotlin.math.abs

/** A place lyrics come from. [find] throws or returns null when it has none. */
internal class LyricsSource(val name: String, val find: suspend (Track) -> String?)

/**
 * The Android app's sources through the same shared code, in the same order. PaxSenix is missing
 * because it is written for Android only.
 */
internal val LyricsSources = listOf(
    // Asked by the desktop itself, which keeps the words of syllable-timed lines together.
    LyricsSource("YouLyPlus") { YouLyPlusWords.lyrics(it.title, it.artistNames, it.length, it.album, it.id) },
    LyricsSource("Better Lyrics") { BetterLyrics.getLyrics(it.title, it.artistNames, it.length, it.album).getOrThrow() },
    LyricsSource("SimpMusic") { SimpMusicLyrics.getLyrics(it.id, it.length).getOrThrow() },
    LyricsSource("Unison") { track ->
        Unison.getLyrics(track.id, track.title, track.artistNames, track.album, track.length).getOrThrow().let {
            if (it.trimStart().startsWith("<tt", ignoreCase = true)) TTMLParser.toLRC(TTMLParser.parseTTML(it)) else it
        }
    },
    LyricsSource("LrcLib") { LrcLib.getLyrics(it.title, it.artists.firstOrNull()?.name.orEmpty(), it.length, it.album).getOrThrow() },
    LyricsSource("KuGou") { KuGou.getLyrics(it.title, it.artistNames, it.length, it.album).getOrThrow() },
    LyricsSource("YouTube subtitles") { YouTube.transcript(it.id).getOrThrow() },
    LyricsSource("YouTube Music") { track ->
        YouTube.next(WatchEndpoint(videoId = track.id)).getOrThrow().lyricsEndpoint?.let { YouTube.lyrics(it).getOrThrow() }
    },
)

private val Track.artistNames get() = artists.joinToString { it.name }
private val Track.length get() = durationSec ?: -1

/**
 * Whose word timing was on time more often when compared with the songs themselves. Only decides when
 * there are too few sources for a vote.
 */
private val OnTime = listOf("Better Lyrics", "Unison")

/** With this many timed answers there is little left to learn from the rest. */
private const val EnoughVoices = 4

/** What one source has for a song. */
internal class Found(val source: LyricsSource, val lines: List<LyricLine>) {
    val timed = lines.first().timeMs != null
    val words = timed && lines.any { it.words.isNotEmpty() }
    val starts by lazy { lines.filter { !it.backing && it.text.isNotBlank() }.mapNotNull { it.timeMs } }
}

private class Answers(val found: List<Found>, val reachable: Boolean)

/**
 * Asks all [sources] at once, until everyone has answered or [enough] says how many milliseconds more
 * to wait: 0 stops right away, null leaves the [limit] as it is.
 */
private suspend fun ask(track: Track, sources: List<LyricsSource>, limit: Long, fewest: Int, enough: (List<Found>) -> Long?): Answers = coroutineScope {
    val answers = Channel<Pair<LyricsSource, Result<List<LyricLine>>>>(sources.size)
    val search = launch {
        sources.forEach { source ->
            launch {
                val found = try {
                    Result.success(source.find(track)?.takeIf { it.isNotBlank() }?.let(::parseLyrics).orEmpty())
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Result.failure(e)
                }
                answers.send(source to found)
            }
        }
    }
    val found = ArrayList<Found>()
    var unreachable = 0
    var answered = 0
    val started = System.nanoTime()
    var deadline = limit
    while (answered < sources.size) {
        val now = (System.nanoTime() - started) / 1_000_000
        val (source, result) = withTimeoutOrNull((deadline - now).coerceAtLeast(1)) { answers.receive() } ?: break
        answered++
        result.exceptionOrNull()?.let { if (it is IOException || it.cause is IOException) unreachable++ }
        // One or two lines are a notice, such as "instrumental", and not lyrics.
        val lines = result.getOrNull()?.takeIf { it.count { line -> line.text.isNotBlank() } >= fewest } ?: continue
        found += Found(source, lines)
        val more = enough(found) ?: continue
        if (more <= 0) break
        deadline = minOf(deadline, (System.nanoTime() - started) / 1_000_000 + more)
    }
    search.cancel()
    Answers(found, answered == 0 || unreachable < answered)
}

/**
 * The lyrics to show. Timing for every word beats timing for lines, and text without timing is the
 * last resort. The first timed answer waits [grace] for better ones. [prefer] names the source this
 * song was synced with before. Returns empty lyrics when nobody has any, and fails only when nobody
 * could be reached.
 */
internal suspend fun findLyrics(
    track: Track, sources: List<LyricsSource> = LyricsSources, grace: Long = 1500, limit: Long = 15_000, fewest: Int = 3, prefer: String? = null,
): Result<Lyrics> {
    var waiting = false
    val answers = ask(track, sources, limit, fewest) { found ->
        val newest = found.last()
        when {
            newest.source.name == prefer && newest.timed -> 0
            prefer == null && found.any { it.words } && found.count { it.timed } >= EnoughVoices -> 0
            newest.timed && !waiting -> {
                waiting = true
                // Worth more patience for the timing that was already set right.
                if (prefer != null) grace * 2 else grace
            }
            else -> null
        }
    }
    val best = answers.found.firstOrNull { it.source.name == prefer && it.timed } ?: ranked(answers.found, track, sources).firstOrNull()
    return when {
        best != null -> Result.success(Lyrics(best.lines, best.source.name))
        answers.reachable -> Result.success(Lyrics(emptyList()))
        else -> Result.failure(IOException("No lyrics source could be reached"))
    }
}

/** Everything the sources have, the most promising first. Null when nobody could be reached. */
internal suspend fun allLyrics(track: Track, sources: List<LyricsSource> = LyricsSources, limit: Long = 10_000): List<Found>? {
    var patience: Long? = null
    val answers = ask(track, sources, limit, 3) { found ->
        // Some sources only answer by running out of time. With enough to compare, they get a moment more.
        if (patience == null && found.count { it.timed } >= EnoughVoices) 1500L.also { patience = it } else null
    }
    return if (answers.reachable) ranked(answers.found, track, sources) else null
}

/**
 * Puts lyrics of another version of the song last and timing for words first. Between those, the
 * sources vote: many carry timing made for another shop's copy of the song, so whoever is closest to
 * the middle is most likely on time.
 */
internal fun ranked(found: List<Found>, track: Track, sources: List<LyricsSource>): List<Found> {
    val length = (track.durationSec ?: 0) * 1000L
    val timed = found.filter { it.timed }
    fun fits(it: Found) = length <= 0 || (it.starts.lastOrNull() ?: 0) <= length + 1500
    // Outvoted: two others tell the same story, and this one doesn't.
    fun alone(it: Found): Boolean {
        val others = timed.filter { o -> o !== it }
        return others.all { o -> sameSong(it, o) < 0.2f } && others.indices.any { a -> (a + 1..others.lastIndex).any { b -> sameSong(others[a], others[b]) >= 0.5f } }
    }
    val away = distances(timed.filter { fits(it) && !alone(it) })
    return found.sortedWith(
        compareBy(
            { it.timed && (!fits(it) || alone(it)) },
            { if (it.words) 0 else if (it.timed) 1 else 2 },
            { away[it] ?: 0 },
            { if (it.words) OnTime.indexOf(it.source.name).let { at -> if (at < 0) OnTime.size else at } else 0 },
            { sources.indexOf(it.source) },
        ),
    )
}

/** How far each source is from the middle of all, in steps nobody would notice. Empty with fewer than three opinions. */
private fun distances(timed: List<Found>): Map<Found, Int> {
    val base = timed.maxByOrNull { a -> timed.sumOf { b -> sameSong(a, b).toDouble() } } ?: return emptyMap()
    val places = timed.mapNotNull { f -> (if (f === base) 0 to 1f else steadyShift(base, f))?.takeIf { it.second >= 0.35f }?.let { f to it.first } }
    // Sources often copy each other. The same timing is one opinion, however often it comes.
    val opinions = ArrayList<Found>()
    for ((f, _) in places) if (opinions.none { o -> steadyShift(o, f)?.let { abs(it.first) <= 40 && it.second >= 0.9f } == true }) opinions += f
    if (opinions.size < 3) return emptyMap()
    val at = places.toMap()
    val sorted = opinions.map { at.getValue(it) }.sorted()
    val middle = if (sorted.size % 2 == 1) sorted[sorted.size / 2] else (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2
    return timed.associateWith { f -> at[f]?.let { abs(it - middle) / 60 } ?: 20 }
}

/** The share of lines that start together, allowing for one shift of up to four seconds. */
private fun sameSong(a: Found, b: Found): Float = steadyShift(a, b)?.second ?: 0f

/** How much later [b] starts its lines than [a], in milliseconds, and the share of lines that agree. */
internal fun steadyShift(a: Found, b: Found): Pair<Int, Float>? {
    if (a.starts.isEmpty() || b.starts.isEmpty()) return null
    val others = b.starts.sorted().toLongArray()
    /** From [start] to the closest line of [b]. */
    fun gap(start: Long): Long {
        val at = others.binarySearch(start).let { if (it < 0) -it - 1 else it }
        return listOfNotNull(others.getOrNull(at), others.getOrNull(at - 1)).map { it - start }.minBy { abs(it) }
    }
    val shift = (-4000L..4000L step 50).maxBy { by -> a.starts.count { abs(gap(it + by)) <= 90 } * 100 - abs(by) / 100 }
    val close = a.starts.map { gap(it + shift) }.filter { abs(it) <= 90 }.sorted()
    if (close.isEmpty()) return null
    return (shift + close[close.size / 2]).toInt() to close.size.toFloat() / minOf(a.starts.size, b.starts.size).coerceAtLeast(1).let { maxOf(it, close.size) }
}
