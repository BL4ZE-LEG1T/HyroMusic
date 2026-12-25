package hyro.music.desktop.data

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import org.jetbrains.skia.Image
import java.net.HttpURLConnection
import java.net.URI

/** Loads cover art once per size, and keeps the most recent covers in memory. */
@OptIn(ExperimentalCoroutinesApi::class)
object ArtLoader {
    private const val MaxBytes = 96L * 1024 * 1024
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(8))
    private val running = HashMap<String, Deferred<ImageBitmap?>>()
    private val memory = LinkedHashMap<String, ImageBitmap>(128, 0.75f, true)
    private var bytes = 0L

    private val SizeSuffix = Regex("""=w\d+-h\d+""")
    private val VideoThumb = Regex("""(https://i\d?\.ytimg\.com/vi(?:_webp)?/[^/]+/)[^/?]+\.(jpg|webp).*""")

    /** Asks the server for roughly the size that is drawn, so lists stay light. */
    fun sized(url: String, px: Int): String {
        val size = when {
            px <= 120 -> 120
            px <= 240 -> 240
            px <= 400 -> 400
            else -> 800
        }
        VideoThumb.matchEntire(url)?.let { m ->
            // "mqdefault" is the widescreen still without black bars.
            return if (size > 400) url else "${m.groupValues[1]}mqdefault.${m.groupValues[2]}"
        }
        return url.replace(SizeSuffix, "=w$size-h$size")
    }

    fun cached(url: String): ImageBitmap? = synchronized(this) { memory[url] }

    /** A copy at any other size, to show while the right one loads. */
    fun anySize(url: String): ImageBitmap? = listOf(800, 400, 240, 120).firstNotNullOfOrNull { cached(sized(url, it)) }

    suspend fun load(url: String): ImageBitmap? {
        val job = synchronized(this) {
            memory[url]?.let { return it }
            running.getOrPut(url) { scope.async { fetch(url) } }
        }
        return job.await()
    }

    private fun fetch(url: String): ImageBitmap? {
        val image = runCatching {
            val connection = URI(url).toURL().openConnection() as HttpURLConnection
            connection.connectTimeout = 8000
            connection.readTimeout = 10000
            connection.setRequestProperty("User-Agent", "Mozilla/5.0")
            Image.makeFromEncoded(connection.inputStream.use { it.readBytes() }).toComposeImageBitmap()
        }.getOrNull()
        synchronized(this) {
            running.remove(url)
            if (image != null) {
                memory.put(url, image)?.let { bytes -= it.size }
                bytes += image.size
                val oldest = memory.entries.iterator()
                while (bytes > MaxBytes && oldest.hasNext()) {
                    bytes -= oldest.next().value.size
                    oldest.remove()
                }
            }
        }
        return image
    }

    private val ImageBitmap.size: Long get() = width.toLong() * height * 4
}
