package hyro.music.desktop.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sun.jna.Native
import com.sun.jna.Pointer
import hyro.music.desktop.player.StreamResolver
import hyro.music.desktop.player.mpv.MpvLibrary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * How one song's lyrics are kept in step. Timing belongs to the [source] it was set for, because
 * another source can time the same song differently. [found] was measured, [chosen] is the user's.
 * Positive values show the lyrics later.
 */
@Serializable
data class SyncFix(val source: String, val found: Int = 0, val chosen: Int = 0)

/** Remembers every corrected song on this PC. */
class SyncFixes(private val file: File) {
    private val format = MapSerializer(String.serializer(), SyncFix.serializer())
    private var all by mutableStateOf(runCatching { Json.decodeFromString(format, file.readText()) }.getOrDefault(emptyMap()))

    fun of(song: String): SyncFix? = all[song]

    /** Milliseconds to show this song's lyrics later, when they come from [source]. */
    fun delay(song: String, source: String?): Int = all[song]?.takeIf { it.source == source }?.let { it.found + it.chosen } ?: 0

    fun set(song: String, fix: SyncFix) {
        // The most recently corrected song goes last, and the oldest make room.
        all = (all - song + (song to fix)).entries.toList().takeLast(2000).associate { it.key to it.value }
        runCatching {
            file.parentFile.mkdirs()
            val temp = File(file.path + ".tmp")
            temp.writeText(Json.encodeToString(format, all))
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}

/**
 * Finds out how far lyrics are from the singing. Every word that starts makes the sound change
 * suddenly, so the starts in the lyrics are moved over the song until they meet the most changes.
 */
object Singing {
    const val Rate = 16_000
    private const val Hop = Rate / 100
    private const val Window = 512
    private const val Bands = 40

    /** How far lyrics may be off, in steps of 10 ms. */
    private const val Reach = 200

    /** Where well-timed lyrics end up: a sound needs a moment to be heard as one. */
    private const val Usual = 50

    /** [delay] is how much later the lyrics should show. [clear] tells whether the sound really says so. */
    class Match(val delay: Int, val score: Float, val clear: Boolean)

    /** Sudden changes between 250 and 4000 Hz, where voices are, for every 10 ms of [sound] at [Rate]. */
    fun changes(sound: ShortArray): FloatArray {
        val frames = (sound.size - Window) / Hop
        if (frames < 500) return FloatArray(0)
        val shape = FloatArray(Window) { (0.5 - 0.5 * cos(2 * PI * it / (Window - 1))).toFloat() }
        val band = IntArray(Window / 2) { i ->
            val hz = i * Rate / Window.toDouble()
            if (hz < 250 || hz >= 4000) -1 else (ln(hz / 250) / ln(4000 / 250.0) * Bands).toInt().coerceAtMost(Bands - 1)
        }
        val real = FloatArray(Window)
        val imaginary = FloatArray(Window)
        val levels = Array(frames) { frame ->
            for (i in 0 until Window) real[i] = sound[frame * Hop + i] / 32768f * shape[i]
            imaginary.fill(0f)
            transform(real, imaginary)
            val sums = FloatArray(Bands)
            for (i in band.indices) if (band[i] >= 0) sums[band[i]] += sqrt(real[i] * real[i] + imaginary[i] * imaginary[i])
            for (b in sums.indices) sums[b] = ln(1 + 200 * sums[b])
            sums
        }
        val rise = FloatArray(frames)
        for (t in 2 until frames - 1) for (b in 0 until Bands) rise[t] += (levels[t + 1][b] - levels[t - 2][b]).coerceAtLeast(0f)
        // Compared with the second around it, so loud parts of the song don't outweigh quiet ones.
        val sum = DoubleArray(frames + 1)
        for (t in 0 until frames) sum[t + 1] = sum[t] + rise[t]
        val out = FloatArray(frames) { t ->
            val a = (t - 40).coerceAtLeast(0)
            val b = (t + 41).coerceAtMost(frames)
            rise[t] - ((sum[b] - sum[a]) / (b - a)).toFloat()
        }
        val spread = sqrt(out.fold(0.0) { s, v -> s + v.toDouble().pow(2) } / frames).toFloat().coerceAtLeast(1e-6f)
        for (t in out.indices) out[t] /= spread
        return out
    }

    fun match(changes: FloatArray, starts: List<Long>): Match? {
        if (changes.isEmpty() || starts.size < 16) return null
        val sorted = starts.sorted()
        val whole = curve(changes, sorted)
        val best = whole.indices.maxBy { whole[it] }
        // Both halves of the song have to say the same. That also rules out lyrics that drift.
        val halves = sorted.chunked((sorted.size + 1) / 2).map { half -> curve(changes, half).let { c -> c.indices.maxBy { c[it] } } }
        val mean = whole.average().toFloat()
        val spread = sqrt(whole.fold(0.0) { s, v -> s + (v - mean).toDouble().pow(2) } / whole.size).toFloat().coerceAtLeast(1e-6f)
        val height = (whole[best] - mean) / spread
        return Match((best - Reach) * 10 - Usual, height, height >= 3f && halves.all { abs(it - best) <= 10 })
    }

    private fun curve(changes: FloatArray, starts: List<Long>): FloatArray {
        val raw = FloatArray(Reach * 2 + 1) { step ->
            var sum = 0f
            var count = 0
            for (start in starts) {
                val at = (start / 10).toInt() + step - Reach
                if (at in changes.indices) {
                    sum += changes[at]
                    count++
                }
            }
            if (count == 0) 0f else sum / count
        }
        val weights = floatArrayOf(0.083f, 0.167f, 0.25f, 0.25f, 0.167f, 0.083f)
        return FloatArray(raw.size) { i -> weights.indices.fold(0f) { s, w -> s + weights[w] * raw[(i + w - 2).coerceIn(raw.indices)] } }
    }

    /** Fast Fourier transform, in place. */
    private fun transform(re: FloatArray, im: FloatArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j or bit
            if (i < j) {
                re[i] = re[j].also { re[j] = re[i] }
                im[i] = im[j].also { im[j] = im[i] }
            }
        }
        var size = 2
        while (size <= n) {
            val angle = -2 * PI / size
            val stepRe = cos(angle).toFloat()
            val stepIm = sin(angle).toFloat()
            for (start in 0 until n step size) {
                var wRe = 1f
                var wIm = 0f
                for (k in start until start + size / 2) {
                    val m = k + size / 2
                    val xRe = re[m] * wRe - im[m] * wIm
                    val xIm = re[m] * wIm + im[m] * wRe
                    re[m] = re[k] - xRe
                    im[m] = im[k] - xIm
                    re[k] += xRe
                    im[k] += xIm
                    val next = wRe * stepRe - wIm * stepIm
                    wIm = wRe * stepIm + wIm * stepRe
                    wRe = next
                }
            }
            size *= 2
        }
    }
}

/** Reads a whole song silently, next to the one that is playing. */
object SongReader {
    /** The song as sound at [Singing.Rate], or null when it can't be had. The copy on disk is deleted right away. */
    suspend fun read(track: Track): ShortArray? = withContext(Dispatchers.IO) {
        val stream = StreamResolver.resolveStream(track.id).getOrNull() ?: return@withContext null
        // The player has already found the library, and told JNA where it is.
        val mpv = listOf("libmpv-2", "mpv-2").firstNotNullOfOrNull { runCatching { Native.load(it, MpvLibrary::class.java) }.getOrNull() } ?: return@withContext null
        val file = File.createTempFile("hyro-sync", ".pcm")
        try {
            if (!decode(mpv, stream.url, stream.headers, file) { ensureActive() }) return@withContext null
            val samples = ByteBuffer.wrap(file.readBytes()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            ShortArray(samples.remaining()).also(samples::get)
        } finally {
            file.delete()
        }
    }

    private fun decode(mpv: MpvLibrary, url: String, headers: Map<String, String>, to: File, check: () -> Unit): Boolean {
        val handle: Pointer = mpv.mpv_create() ?: return false
        try {
            val options = mapOf(
                "vid" to "no", "ytdl" to "no", "terminal" to "no",
                // Writes to a file instead of the speakers, as fast as the song arrives.
                "ao" to "pcm", "ao-pcm-file" to to.path.replace('\\', '/'), "ao-pcm-waveheader" to "no",
                "audio-samplerate" to Singing.Rate.toString(), "audio-channels" to "mono", "audio-format" to "s16",
            )
            if (options.any { (name, value) -> mpv.mpv_set_option_string(handle, name, value) < 0 } || mpv.mpv_initialize(handle) < 0) return false
            headers["User-Agent"]?.let { mpv.mpv_set_property_string(handle, "user-agent", it) }
            val others = headers.filterKeys { it != "User-Agent" }
            if (others.isNotEmpty()) mpv.mpv_set_property_string(handle, "http-header-fields", others.entries.joinToString(",") { "${it.key}: ${it.value}" })
            mpv.mpv_command(handle, arrayOf("loadfile", url, "replace", null))
            val deadline = System.nanoTime() + 90_000_000_000
            while (System.nanoTime() < deadline) {
                check()
                val event = MpvLibrary.mpv_event(mpv.mpv_wait_event(handle, 0.2) ?: continue)
                if (event.event_id == MpvLibrary.MPV_EVENT_END_FILE) return MpvLibrary.mpv_event_end_file(event.data).reason == MpvLibrary.MPV_END_FILE_REASON_EOF
            }
            return false
        } finally {
            mpv.mpv_terminate_destroy(handle)
        }
    }
}
