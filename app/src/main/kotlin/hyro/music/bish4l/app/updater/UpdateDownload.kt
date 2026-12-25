package hyro.music.bish4l.app.updater

import androidx.annotation.StringRes
import hyro.music.bish4l.BuildConfig
import hyro.music.bish4l.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest

/** Something went wrong, in words for the listener. */
class UpdateProblem(@StringRes val text: Int, val canRetry: Boolean = true) : IOException()

/**
 * Where updates come from, and the only addresses that are ever opened for them: the releases of
 * one GitHub repository, over HTTPS, and the GitHub storage those redirect to.
 */
class UpdateSource private constructor(private val root: String, private val local: Boolean) {
    val updateFile = "$root/releases/latest/download/update.json"

    fun isReleaseApk(url: String): Boolean {
        val rest = url.removePrefix("$root/releases/download/")
        return rest != url && ReleaseApk.matches(rest)
    }

    /** The checksum list published next to [apk]. */
    fun checksumsFor(apk: String): String = apk.substringBeforeLast('/') + "/checksums.txt"

    fun mayOpen(url: HttpUrl): Boolean {
        if (url.toString().startsWith("$root/releases/")) return true
        return !local && url.isHttps && url.port == 443 && url.username.isEmpty() && url.host.endsWith(".githubusercontent.com")
    }

    /** The smaller file for phones it fits, else the one for every phone. Null when neither is a release file. */
    fun apkFor(abis: List<String>, universal: String, arm64: String): String? =
        listOfNotNull(arm64.takeIf { "arm64-v8a" in abis }, universal).firstOrNull(::isReleaseApk)

    companion object {
        /** A tag and a file name: no further folders, dots that climb up, or parameters. */
        private val ReleaseApk = Regex("""[A-Za-z0-9][A-Za-z0-9._+-]*/[A-Za-z0-9][A-Za-z0-9._+-]*\.apk""")

        val GitHub = UpdateSource("https://github.com/${BuildConfig.UPDATE_REPO}", local = false)

        /** For trying out updates in a test build: a server that answers with the same paths as GitHub. */
        fun onThisPhone(port: Int) = UpdateSource("http://127.0.0.1:$port/test", local = true)
    }
}

/** The SHA-256 of [name] in a list of "<sha256>  <file name>" lines. */
internal fun checksumOf(list: String, name: String): String? = list.removePrefix("\uFEFF").lineSequence()
    .map { it.trim().split(Regex("""\s+\*?"""), limit = 2) }
    .firstOrNull { it.size == 2 && it[1] == name }
    ?.get(0)?.lowercase()?.takeIf { Regex("[0-9a-f]{64}").matches(it) }

/** Downloads an update into [folder] and checks it. */
class UpdateDownload(
    private val source: UpdateSource,
    private val folder: File,
    http: OkHttpClient,
    private val retryDelayMs: Long = 2_000,
) {
    /** Follows redirects itself, to check each address. */
    private val http = http.newBuilder().followRedirects(false).followSslRedirects(false).build()

    /** The finished, checked file of this version, also from before a restart. */
    fun finished(versionCode: Int): File? =
        folder.listFiles()?.firstOrNull { it.name.startsWith("$versionCode-") && it.name.endsWith(".apk") }

    /** Deletes everything but the files of [versionCode]. */
    fun tidy(versionCode: Int?) {
        folder.listFiles()?.forEach { if (versionCode == null || !it.name.startsWith("$versionCode-")) it.delete() }
    }

    /**
     * An interrupted download goes on where it stopped, also after a restart: the checksum is part
     * of the file name, so parts of different files never mix. Without a published checksum nothing
     * is downloaded.
     */
    suspend fun fetch(apk: String, versionCode: Int, progress: (done: Long, total: Long) -> Unit): File {
        val list = try {
            open(source.checksumsFor(apk)) { response ->
                if (response.code != 200) refuse(response.code)
                response.peekBody(MaxText).string()
            }
        } catch (e: UpdateProblem) {
            throw e
        } catch (e: IOException) {
            throw UpdateProblem(R.string.update_problem_connection)
        }
        val sha256 = checksumOf(list, apk.substringAfterLast('/')) ?: throw UpdateProblem(R.string.update_problem_unverified, canRetry = false)
        val file = File(folder, "$versionCode-${sha256.take(12)}.apk")
        if (file.exists()) return file
        folder.mkdirs()
        val part = File(folder, file.name + ".part")
        var failures = 0
        while (true) {
            val before = part.length()
            try {
                open(apk, from = before) { save(it, part, progress) }
                break
            } catch (e: UpdateProblem) {
                throw e
            } catch (e: IOException) {
                // Counts only tries that brought nothing, so a shaky connection still gets there.
                failures = if (part.length() > before) 1 else failures + 1
                if (failures > 3) throw UpdateProblem(R.string.update_problem_connection)
                delay(retryDelayMs * failures)
            }
        }
        if (withContext(Dispatchers.IO) { sha256Of(part) } != sha256) {
            part.delete()
            throw UpdateProblem(R.string.update_problem_damaged)
        }
        if (!part.renameTo(file)) throw UpdateProblem(R.string.update_problem_space)
        return file
    }

    private fun save(response: Response, part: File, progress: (Long, Long) -> Unit) {
        val have = part.length()
        val range = response.header("Content-Range").orEmpty()
        when (response.code) {
            200, 206 -> {}
            416 -> {
                // Either all of it is here already, or it is not a part of this file.
                if (have > 0 && range.substringAfter('/').toLongOrNull() == have) return
                part.delete()
                throw IOException("range refused")
            }
            else -> refuse(response.code)
        }
        val resumes = response.code == 206
        if (resumes && !range.startsWith("bytes $have-")) {
            part.delete()
            throw IOException("wrong range")
        }
        var done = if (resumes) have else 0L
        val total = response.body.contentLength().let { if (it < 0) throw IOException("no size") else it + done }
        // The rest of the file, and room for Android to unpack it.
        if (folder.usableSpace < total - done + total * 2) throw UpdateProblem(R.string.update_problem_space)
        FileOutputStream(part, resumes).use { out ->
            val buffer = ByteArray(64 * 1024)
            val body = response.body.byteStream()
            progress(done, total)
            while (true) {
                val count = body.read(buffer)
                if (count < 0) break
                out.write(buffer, 0, count)
                done += count
                progress(done, total)
            }
        }
        if (done != total) throw IOException("ended early")
    }

    private fun refuse(code: Int): Nothing = when (code) {
        404 -> throw UpdateProblem(R.string.update_problem_missing, canRetry = false)
        403, 429 -> throw UpdateProblem(R.string.update_problem_server)
        else -> throw IOException("HTTP $code")
    }

    /** Opens [url] and every address it redirects to, as long as each one is allowed. */
    private suspend fun <T> open(url: String, from: Long = 0, read: (Response) -> T): T {
        var at = url.toHttpUrlOrNull()
        repeat(6) {
            val address = at?.takeIf(source::mayOpen) ?: throw UpdateProblem(R.string.update_problem_unverified, canRetry = false)
            val request = Request.Builder().url(address)
                .header("User-Agent", "HyroMusic")
                // Plain bytes: a compressed answer has no size and can't be continued.
                .header("Accept-Encoding", "identity")
                .apply { if (from > 0) header("Range", "bytes=$from-") }
                .build()
            var next: HttpUrl? = null
            val result = answer(request) { response ->
                if (response.code in Redirects) {
                    next = address.resolve(response.header("Location").orEmpty())
                    null
                } else {
                    Result.success(read(response))
                }
            }
            if (result != null) return result.getOrThrow()
            at = next
        }
        throw IOException("too many redirects")
    }

    /** Cancelling stops the connection at once, and returns only when nothing is written any more. */
    private suspend fun <T> answer(request: Request, read: (Response) -> T): T = withContext(Dispatchers.IO) {
        val call = http.newCall(request)
        suspendCancellableCoroutine { waiting ->
            waiting.invokeOnCancellation { call.cancel() }
            waiting.resumeWith(runCatching { call.execute().use(read) })
        }
    }

    companion object {
        private const val MaxText = 1024L * 1024
        private val Redirects = listOf(301, 302, 303, 307, 308)

        fun sha256Of(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
