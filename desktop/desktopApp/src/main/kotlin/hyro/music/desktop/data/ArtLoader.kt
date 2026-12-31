package hyro.music.desktop.data

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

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

    /** Finds the picture that was kept on this PC with a downloaded song. */
    var kept: (url: String) -> File? = { null }

    /** An address for a picture on this PC. The size at its end is asked for like any other, and made here. */
    fun address(file: File) = "${file.toURI()}#=w800-h800"

    /** One name for the same picture at every size. */
    fun fileName(url: String): String {
        val same = VideoThumb.matchEntire(url)?.groupValues?.get(1) ?: url.replace(SizeSuffix, "")
        return MessageDigest.getInstance("SHA-256").digest(same.toByteArray()).take(12).joinToString("") { "%02x".format(it) }
    }

    /** Keeps the picture in [to], large enough for the player. */
    fun save(url: String, to: File) {
        val bytes = read(if (VideoThumb.matches(url)) sized(url, 400) else sized(url, 800))
        Image.makeFromEncoded(bytes).close()
        val temp = File(to.path + ".tmp")
        temp.writeBytes(bytes)
        Files.move(temp.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    suspend fun load(url: String): ImageBitmap? {
        val job = synchronized(this) {
            memory[url]?.let { return it }
            running.getOrPut(url) { scope.async { fetch(url) } }
        }
        return job.await()
    }

    private fun fetch(url: String): ImageBitmap? {
        val own = if (url.startsWith("file:")) File(URI(url.substringBefore('#'))) else null
        fun online() = runCatching { Image.makeFromEncoded(read(url)).toComposeImageBitmap() }.getOrNull()
        fun here() = (own ?: kept(url))?.let { file -> runCatching { shrink(Image.makeFromEncoded(file.readBytes()), url).toComposeImageBitmap() }.getOrNull() }
        // Of a video only the small picture is kept, so a large one is asked for first.
        val image = if (own != null) here() else if (VideoThumb.matches(url) && "/mqdefault." !in url) online() ?: here() else here() ?: online()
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

    /** What is at [url], as it was sent. */
    fun read(url: String): ByteArray {
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        connection.connectTimeout = 8000
        connection.readTimeout = 10000
        connection.setRequestProperty("User-Agent", "Mozilla/5.0")
        return connection.inputStream.use { it.readBytes() }
    }

    /** Down to the size [url] asks for, so long lists stay light. */
    private fun shrink(image: Image, url: String): Image {
        val wanted = SizeSuffix.find(url)?.value?.substringAfter("=w")?.substringBefore('-')?.toIntOrNull() ?: return image
        if (image.width <= wanted || image.height <= 0) return image
        val height = (image.height * wanted / image.width).coerceAtLeast(1)
        return Surface.makeRasterN32Premul(wanted, height).use { surface ->
            val whole = Rect.makeWH(image.width.toFloat(), image.height.toFloat())
            surface.canvas.drawImageRect(image, whole, Rect.makeWH(wanted.toFloat(), height.toFloat()), FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), null, true)
            surface.makeImageSnapshot()
        }
    }

    private val ImageBitmap.size: Long get() = width.toLong() * height * 4
}
