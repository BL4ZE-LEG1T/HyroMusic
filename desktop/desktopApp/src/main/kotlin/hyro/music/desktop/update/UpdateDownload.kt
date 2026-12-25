package hyro.music.desktop.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.time.Duration

/** Something went wrong, in words for the person; [detail] is for the log. */
class UpdateProblem(message: String, val detail: String = message, val canRetry: Boolean = true) : IOException(message)

/** Everything the updater reads from the internet. Follows redirects itself, to check each address. */
class UpdateDownload(private val source: UpdateSource, private val folder: File, private val retryDelayMs: Long = 2_000) {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val http by lazy {
        HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).connectTimeout(Duration.ofSeconds(15)).build()
    }

    /** The newest Windows version, whatever is installed. Null when the release has none. */
    suspend fun latest(): Update? {
        val file = try {
            json.decodeFromString(UpdateFile.serializer(), text(source.updateFile))
        } catch (e: IllegalArgumentException) {
            throw UpdateProblem("The update information couldn't be read. Try again later.", "update.json: ${e.javaClass.simpleName}")
        }
        val version = Version.of(file.windowsVersion) ?: return null
        val url = runCatching { URI(file.windowsUrl.orEmpty()) }.getOrNull()
        if (url == null || !source.isReleaseFile(url, ".msi")) {
            throw UpdateProblem("The update has no valid download address.", "windowsUrl is not a release file of ${source.name}", canRetry = false)
        }
        return Update(version, url, (file.windowsChangelog ?: file.changelog).take(20_000), size(url))
    }

    /** The checksum published for this update. Without one nothing is installed. */
    suspend fun checksum(update: Update): String {
        val name = update.url.path.substringAfterLast('/')
        return checksumOf(text(source.checksumsFor(update.url)), name)
            ?: throw UpdateProblem("This update has no checksum, so it can't be verified.", "$name is missing in checksums.txt", canRetry = false)
    }

    fun fileFor(update: Update, sha256: String) = File(folder, "HyroMusic-${update.version}-${sha256.take(12)}.msi")

    /**
     * Downloads and verifies the installer. An interrupted download goes on where it stopped, also
     * after a restart: the checksum is part of the file name, so parts of different files never mix.
     */
    suspend fun fetch(update: Update, sha256: String, progress: (Long) -> Unit): File {
        val file = fileFor(update, sha256)
        if (file.exists()) {
            if (sha256Of(file) == sha256) return file
            file.delete()
        }
        folder.mkdirs()
        val part = File(folder, file.name + ".part")
        // The installer itself, and room for Windows to unpack it.
        if (folder.usableSpace < update.size - part.length() + 600L * 1024 * 1024) {
            throw UpdateProblem("There isn't enough free space on this PC. The update needs about ${(update.size shr 20) + 600} MB.")
        }
        var failures = 0
        while (true) {
            val before = part.length()
            try {
                transfer(update, part, progress)
                break
            } catch (e: UpdateProblem) {
                throw e
            } catch (e: IOException) {
                // Counts only tries that brought nothing, so a shaky connection still gets there.
                failures = if (part.length() > before) 1 else failures + 1
                if (failures > 3) throw UpdateProblem("The download stopped. Check your internet connection and try again.", describe(e))
                delay(retryDelayMs * failures)
            }
        }
        if (sha256Of(part) != sha256) {
            part.delete()
            throw UpdateProblem("The downloaded file doesn't match the published checksum, so it was deleted and not installed.", "checksum mismatch for ${file.name}")
        }
        withContext(Dispatchers.IO) { Files.move(part.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING) }
        return file
    }

    private suspend fun transfer(update: Update, part: File, progress: (Long) -> Unit) {
        val have = part.length()
        if (have > 0 && have == update.size) return
        val response = open(update.url) { if (have > 0) header("Range", "bytes=$have-") }
        response.body().use { body ->
            when (response.statusCode()) {
                200, 206 -> {}
                // More than the whole file is here: start over.
                416 -> { part.delete(); throw IOException("range refused") }
                else -> refuse(response.statusCode())
            }
            val resumes = response.statusCode() == 206 && response.headers().firstValue("Content-Range").orElse("").startsWith("bytes $have-")
            if (response.statusCode() == 206 && !resumes) { part.delete(); throw IOException("wrong range") }
            var done = if (resumes) have else 0L
            FileOutputStream(part, resumes).use { out ->
                val buffer = ByteArray(128 * 1024)
                progress(done)
                while (true) {
                    val count = withTimeoutOrNull(30_000) { runInterruptible(Dispatchers.IO) { body.read(buffer) } } ?: throw IOException("no data for 30 seconds")
                    if (count < 0) break
                    if (done + count > update.size) { out.close(); part.delete(); throw UpdateProblem("The download is larger than it should be, so it was deleted.", "more than ${update.size} bytes") }
                    withContext(Dispatchers.IO) { out.write(buffer, 0, count) }
                    done += count
                    progress(done)
                }
            }
            if (done < update.size) throw IOException("ended early")
        }
    }

    private suspend fun size(url: URI): Long {
        val response = open(url) { method("HEAD", HttpRequest.BodyPublishers.noBody()) }
        response.body().close()
        if (response.statusCode() != 200) refuse(response.statusCode())
        return response.headers().firstValueAsLong("Content-Length").orElse(0).takeIf { it in 1..MaxInstaller }
            ?: throw UpdateProblem("The update file has an unexpected size.", "Content-Length missing or too large")
    }

    private suspend fun text(url: URI): String {
        val response = try {
            open(url) {}
        } catch (e: UpdateProblem) {
            throw e
        } catch (e: IOException) {
            throw UpdateProblem("Couldn't reach the update server. Check your internet connection.", describe(e))
        }
        return response.body().use { body ->
            if (response.statusCode() != 200) refuse(response.statusCode())
            val bytes = try {
                runInterruptible(Dispatchers.IO) { body.readNBytes(MaxText + 1) }
            } catch (e: IOException) {
                throw UpdateProblem("Couldn't reach the update server. Check your internet connection.", describe(e))
            }
            if (bytes.size > MaxText) throw UpdateProblem("The update information couldn't be read. Try again later.", "text file too large")
            bytes.decodeToString().removePrefix("\uFEFF")
        }
    }

    private fun refuse(code: Int): Nothing = throw UpdateProblem(
        when (code) {
            404 -> "The update couldn't be found on GitHub. Try again later."
            403, 429 -> "GitHub is refusing downloads for now. Try again later."
            else -> "The update server has a problem. Try again later."
        },
        "HTTP $code",
    )

    /** Opens [url] and every address it redirects to, as long as each one is allowed. */
    private suspend fun open(url: URI, change: HttpRequest.Builder.() -> Unit): HttpResponse<InputStream> {
        var at = url
        repeat(6) {
            if (!source.mayOpen(at)) throw UpdateProblem("The update points to an address that isn't trusted, so it was stopped.", "refused host ${at.host}", canRetry = false)
            val request = HttpRequest.newBuilder(at).timeout(Duration.ofSeconds(30)).header("User-Agent", "HyroMusic-desktop").apply(change).build()
            val response = runInterruptible(Dispatchers.IO) { http.send(request, HttpResponse.BodyHandlers.ofInputStream()) }
            currentCoroutineContext().ensureActive()
            if (response.statusCode() !in listOf(301, 302, 303, 307, 308)) return response
            response.body().close()
            at = runCatching { at.resolve(response.headers().firstValue("Location").orElse("")) }.getOrElse { throw UpdateProblem("The update server has a problem. Try again later.", "bad redirect") }
        }
        throw UpdateProblem("The update server has a problem. Try again later.", "too many redirects")
    }

    companion object {
        private const val MaxText = 1024 * 1024
        private const val MaxInstaller = 1024L * 1024 * 1024

        /** The kind of error, without addresses: GitHub's storage links carry temporary keys. */
        private fun describe(e: Exception) = e.javaClass.simpleName

        suspend fun sha256Of(file: File): String = runInterruptible(Dispatchers.IO) {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(1024 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
