package hyro.music.desktop.data

import com.music.youlyplus.models.LyricsItem
import com.music.youlyplus.models.LyricsResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.future.await
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.atomic.AtomicReference

/**
 * YouLyPlus, asked by the desktop itself. The shared module puts a space after every timed
 * syllable, which splits words apart ("prom ise"). The server ends a syllable with a space only
 * where a word ends, so here each syllable keeps the spacing of the line it belongs to. The same
 * servers are raced, and the one that answered last time is asked first.
 */
internal object YouLyPlusWords {
    private val Servers = listOf(
        "https://lyricsplus.prjktla.my.id",
        "https://lyricsplus.atomix.one",
        "https://lyricsplus.binimum.org",
        "https://lyricsplus.prjktla.workers.dev",
        "https://lyricsplus-seven.vercel.app",
        "https://lyrics-plus-backend.vercel.app",
    )

    private val lastWorking = AtomicReference<String?>(null)
    private val client by lazy {
        HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).followRedirects(HttpClient.Redirect.NORMAL).build()
    }
    private val json = Json { isLenient = true; ignoreUnknownKeys = true }

    /** The first usable answer, or null when no server has the song. */
    suspend fun lyrics(title: String, artist: String, duration: Int, album: String?, id: String?): String? = coroutineScope {
        val order = lastWorking.get()?.let { first -> listOf(first) + Servers.filter { it != first } } ?: Servers
        val answers = Channel<Pair<String, String?>>(order.size)
        val asking = order.map { server ->
            launch(Dispatchers.IO) {
                val lrc = runCatching { fetch(server, title, artist, duration, album, id)?.toLrc() }.getOrNull()
                answers.send(server to lrc)
            }
        }
        try {
            repeat(order.size) {
                val (server, lrc) = answers.receive()
                if (!lrc.isNullOrBlank()) {
                    lastWorking.set(server)
                    return@coroutineScope lrc
                }
            }
            null
        } finally {
            asking.forEach { it.cancel() }
        }
    }

    private suspend fun fetch(server: String, title: String, artist: String, duration: Int, album: String?, id: String?): LyricsResponse? {
        val query = listOfNotNull("title" to title, "artist" to artist, "duration" to duration.toString(), album?.let { "album" to it }, id?.let { "id" to it })
            .joinToString("&") { (key, value) -> key + "=" + URLEncoder.encode(value, Charsets.UTF_8) }
        val request = HttpRequest.newBuilder(URI("$server/v2/lyrics/get?$query")).timeout(Duration.ofSeconds(8)).GET().build()
        val response = client.sendAsync(request, HttpResponse.BodyHandlers.ofString()).await()
        if (response.statusCode() !in 200..299) return null
        return json.decodeFromString(LyricsResponse.serializer(), response.body())
    }
}

/** Ready-made timed lyrics first, then lines built from syllables, then plain text. */
internal fun LyricsResponse.toLrc(): String? =
    syncedLyrics?.takeIf { it.isNotBlank() } ?: lyrics?.toLrc()?.takeIf { it.isNotBlank() } ?: plainLyrics?.takeIf { it.isNotBlank() }

internal fun List<LyricsItem>.toLrc(): String? {
    if (isEmpty()) return null
    return joinToString("\n") { item ->
        val backing = if (item.syllabus?.any { it.isBackground == true } == true) "{bg}" else ""
        val syllables = item.syllabus
        if (syllables.isNullOrEmpty()) return@joinToString stamp(item.time ?: 0L, '[', ']') + backing + item.text.orEmpty()
        val parts = spaced(syllables.map { it.text.orEmpty() }, item.text)
        stamp(item.time ?: 0L, '[', ']') + backing + syllables.indices.joinToString("") { stamp(syllables[it].time ?: 0L, '<', '>') + parts[it] }.trimEnd()
    }
}

/**
 * Each syllable followed by a space only where the line's own text has one. Where the two can't be
 * matched up, the syllables stay as they came, which already end words with a space.
 */
internal fun spaced(parts: List<String>, line: String?): List<String> {
    if (line.isNullOrBlank()) return parts
    var at = 0
    val out = ArrayList<String>(parts.size)
    for (part in parts) {
        val core = part.trim()
        if (core.isEmpty()) return parts
        val found = line.indexOf(core, at)
        if (found < 0 || line.substring(at, found).isNotBlank()) return parts
        at = found + core.length
        out += if (at < line.length && line[at].isWhitespace()) "$core " else core
    }
    return out
}

private fun stamp(ms: Long, open: Char, close: Char) =
    "%c%02d:%02d.%03d%c".format(open, ms / 60_000, ms / 1000 % 60, ms % 1000, close)
