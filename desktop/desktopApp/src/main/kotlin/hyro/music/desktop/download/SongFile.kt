package hyro.music.desktop.download

import hyro.music.desktop.player.ResolvedStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/** The disk is full, so trying the next song makes no sense either. */
class NoSpace : IOException("Not enough free space")

/** Brings the sound of one song onto this PC, in pieces: some of YouTube's servers answer nothing else. */
class SongFile(private val piece: Long = 4L * 1024 * 1024, private val retryDelayMs: Long = 1_500, private val spare: Long = 200L * 1024 * 1024) {
    private val http by lazy {
        HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(15)).build()
    }

    /**
     * Fills [part] and returns the stream it came from. Links expire and connections drop, so a new
     * link is asked for with [find] after a problem, and the download goes on where it stopped.
     * Messages never hold the link: it works like a key.
     */
    suspend fun fetch(part: File, find: suspend () -> Result<ResolvedStream>, progress: (Float) -> Unit): ResolvedStream {
        var stream: ResolvedStream? = null
        var kind: Int? = null
        var total = -1L
        var failures = 0
        while (true) {
            val before = part.length()
            try {
                val from = stream ?: find().also { currentCoroutineContext().ensureActive() }.getOrElse { throw IOException("No stream for this song") }
                stream = from
                // Another format is another file.
                if (kind != null && kind != from.itag) { part.delete(); total = -1 }
                kind = from.itag
                while (total < 0 || part.length() < total) total = next(from, part, total, progress)
                return from
            } catch (e: NoSpace) {
                throw e
            } catch (e: IOException) {
                stream = null
                // Counts only tries that brought nothing, so a shaky connection still gets there.
                failures = if (part.length() > before) 1 else failures + 1
                if (failures > 2) throw e
                delay(retryDelayMs * failures)
            }
        }
    }

    /** Adds the next piece to [part] and returns how large the whole file is. */
    private suspend fun next(stream: ResolvedStream, part: File, known: Long, progress: (Float) -> Unit): Long {
        val have = part.length()
        val request = HttpRequest.newBuilder(URI(stream.url)).timeout(Duration.ofSeconds(30)).apply {
            stream.headers.forEach { (name, value) -> header(name, value) }
            header("Range", "bytes=$have-${have + piece - 1}")
        }.build()
        val response = runInterruptible(Dispatchers.IO) { http.send(request, HttpResponse.BodyHandlers.ofInputStream()) }
        response.body().use { body ->
            val type = response.headers().firstValue("Content-Type").orElse("")
            if (response.statusCode() !in listOf(200, 206)) throw IOException("HTTP ${response.statusCode()}")
            if (!type.startsWith("audio/") && !type.startsWith("video/")) throw IOException("Not a sound file")
            val pieces = response.statusCode() == 206
            val range = if (pieces) Range.find(response.headers().firstValue("Content-Range").orElse("")) else null
            val total = if (pieces) range?.groupValues?.get(2)?.toLongOrNull() ?: -1 else response.headers().firstValueAsLong("Content-Length").orElse(-1)
            if (total !in 1..MaxSong) throw IOException("Unknown size")
            if (known >= 0 && known != total || pieces && range?.groupValues?.get(1)?.toLongOrNull() != have) {
                part.delete()
                throw IOException("Another file than before")
            }
            if (part.absoluteFile.parentFile.usableSpace < total - have + spare) throw NoSpace()
            var done = if (pieces) have else 0L
            FileOutputStream(part, pieces).use { out ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = withTimeoutOrNull(20_000) { runInterruptible(Dispatchers.IO) { body.read(buffer) } } ?: throw IOException("No data for 20 seconds")
                    if (count < 0) break
                    if (done + count > total) { out.close(); part.delete(); throw IOException("Longer than announced") }
                    withContext(Dispatchers.IO) { out.write(buffer, 0, count) }
                    done += count
                    progress(done.toFloat() / total)
                }
            }
            if (done == have && done < total) throw IOException("Ended early")
            return total
        }
    }

    private companion object {
        const val MaxSong = 2L * 1024 * 1024 * 1024
        val Range = Regex("""bytes (\d+)-\d+/(\d+)""")
    }
}
