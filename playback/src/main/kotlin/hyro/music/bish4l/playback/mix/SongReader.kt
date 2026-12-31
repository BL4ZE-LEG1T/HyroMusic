package hyro.music.bish4l.playback.mix

import android.content.Context
import android.media.MediaCodec
import android.media.MediaFormat
import android.net.Uri
import android.os.Process
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.FileDataSource
import androidx.media3.exoplayer.MediaExtractorCompat
import androidx.media3.extractor.DefaultExtractorsFactory
import timber.log.Timber
import java.io.File
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin

/** Reads a whole song once and finds out how it can be mixed. */
@UnstableApi
object SongReader {
    /** [shape] is null when the song was read but nothing in it can be used, for example a long talk. */
    class Read(val shape: SongShape?, val wave: SongWave? = null)

    private const val TAG = "SongReader"
    private const val MOST_BYTES = 16 * 1024 * 1024L
    private const val LONGEST_US = 12 * 60 * 1_000_000L

    /** @return null when the song could not be fetched completely; worth another try later. */
    fun fromStream(source: DataSource.Factory, mediaId: String, dir: File, parts: Int, cancelled: () -> Boolean): Read? {
        val file = File(dir, "mix_${mediaId.hashCode()}.tmp")
        try {
            return when (fetch(source, mediaId, file, cancelled)) {
                Fetched.ALL -> fromFile(file, parts, waiting = false, cancelled)
                Fetched.TOO_LONG -> Read(null)
                Fetched.NOT -> null
            }
        } finally {
            file.delete()
        }
    }

    enum class Fetched { ALL, TOO_LONG, NOT }

    /** Copies a song into [file]. What it holds after anything but [Fetched.ALL] is of no use. */
    fun fetch(source: DataSource.Factory, mediaId: String, file: File, cancelled: () -> Boolean): Fetched {
        val from = source.createDataSource()
        try {
            from.open(DataSpec.Builder().setUri(Uri.parse(mediaId)).setKey(mediaId).build())
            file.outputStream().use { to ->
                val buffer = ByteArray(64 * 1024)
                var size = 0L
                while (true) {
                    if (cancelled()) return Fetched.NOT
                    val n = from.read(buffer, 0, buffer.size)
                    if (n == C.RESULT_END_OF_INPUT) break
                    size += n
                    if (size > MOST_BYTES) return Fetched.TOO_LONG
                    to.write(buffer, 0, n)
                }
                return if (size == 0L) Fetched.NOT else Fetched.ALL
            }
        } catch (e: Exception) {
            // The message may hold a stream link, so only the kind of error is noted.
            Timber.tag(TAG).d("Could not fetch %s: %s", mediaId, e.javaClass.simpleName)
            return Fetched.NOT
        } finally {
            runCatching { from.close() }
        }
    }

    /**
     * @param parts how many parts are read at the same time; more is faster and busier
     * @param waiting whether someone looks at the screen until it is done
     */
    fun fromFile(file: File, parts: Int, waiting: Boolean, cancelled: () -> Boolean): Read? = read(cancelled, parts, waiting) { open(file) }

    /** Reads a part of a song as it sounds, for listening to a mix in the editor. */
    fun sound(fromMs: Double, toMs: Double, into: SongSound.Chunk, cancelled: () -> Boolean, open: () -> MediaExtractorCompat) {
        var opened: MediaExtractorCompat? = null
        try {
            val extractor = open().also { opened = it }
            val format = extractor.openAudio() ?: return
            // Decoders need a moment to get going.
            extractor.goTo(max(0L, ((fromMs - 300) * 1000).toLong()))
            val kept = Samples()
            var rate = 0
            var channels = 0
            var frame = 0L
            var firstUs = 0L
            // Most songs come as they are needed; the others are changed once all of the part is there.
            var direct = false
            val whole = eachBlock(extractor, format, cancelled) { x, n, c, r, atUs ->
                if (rate == 0) {
                    rate = r; channels = c; firstUs = atUs
                    direct = r == SongPiece.RATE && c == 2
                    if (direct) into.begin(max(fromMs, firstUs / 1000.0))
                }
                val from = ((fromMs * 1000 - firstUs) * r / 1e6).roundToLong()
                val to = ((toMs * 1000 - firstUs) * r / 1e6).roundToLong()
                val frames = n / c
                val a = max(0L, from - frame).coerceAtMost(frames.toLong()).toInt()
                val b = (to - frame).coerceIn(a.toLong(), frames.toLong()).toInt()
                if (direct) into.add(x, a, b - a)
                else for (f in a until b) for (k in 0 until minOf(c, 2)) kept.add(x[f * c + k].toInt())
                frame += frames
                frame < to
            }
            if (!whole || rate == 0 || direct) return
            val start = max(fromMs, firstUs / 1000.0)
            into.begin(start)
            if (kept.size > 0) SongPiece.of(kept.data.copyOf(kept.size), minOf(channels, 2), rate, start).let { into.add(it.data, 0, it.data.size / 2) }
        } finally {
            opened?.release()
        }
    }

    // The player's own reader and not Android's: that one can take ten seconds to find a place in a song.
    fun open(file: File): MediaExtractorCompat = open(Uri.fromFile(file), FileDataSource.Factory())
    fun open(context: Context, uri: Uri): MediaExtractorCompat = open(uri, DefaultDataSource.Factory(context))

    private fun open(uri: Uri, source: DataSource.Factory): MediaExtractorCompat {
        val extractor = MediaExtractorCompat(DefaultExtractorsFactory(), source)
        try {
            extractor.setDataSource(uri, 0)
        } catch (e: Exception) {
            extractor.release()
            throw e
        }
        return extractor
    }

    /** To the first packet from [us] on. Files only list a place every few seconds. */
    private fun MediaExtractorCompat.goTo(us: Long) {
        seekTo(us, MediaExtractorCompat.SEEK_TO_PREVIOUS_SYNC)
        while (sampleTime in 0 until us) if (!advance()) break
    }

    private fun MediaExtractorCompat.openAudio(): MediaFormat? {
        val track = (0 until trackCount).firstOrNull {
            getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: return null
        selectTrack(track)
        return getTrackFormat(track)
    }

    fun fromPhone(context: Context, uri: Uri, parts: Int, waiting: Boolean, cancelled: () -> Boolean): Read? =
        read(cancelled, parts, waiting) { open(context, uri) }

    private fun read(cancelled: () -> Boolean, parts: Int, waiting: Boolean, open: () -> MediaExtractorCompat): Read? {
        var opened: MediaExtractorCompat? = null
        try {
            val extractor = open().also { opened = it }
            val format = extractor.openAudio() ?: return Read(null)
            if (format.containsKey(MediaFormat.KEY_DURATION) && format.getLong(MediaFormat.KEY_DURATION) > LONGEST_US) return Read(null)
            val began = System.nanoTime()
            val inParts = if (parts > 1 && format.containsKey(MediaFormat.KEY_DURATION)) decodeInParts(format.getLong(MediaFormat.KEY_DURATION), parts, waiting, cancelled, open) else null
            if (cancelled()) return null
            val (sound, rate, startMs) = inParts ?: decode(extractor, format, cancelled) ?: return null
            val decoded = System.nanoTime()
            val shape = BeatFinder.find(sound, rate, cancelled)
            if (cancelled()) return null
            Timber.tag(TAG).d("read %d s: decoded in %d ms (in parts: %b), beats found in %d ms",
                sound.size / rate, (decoded - began) / 1_000_000, inParts != null, (System.nanoTime() - decoded) / 1_000_000)
            return Read(shape?.movedBy(startMs), shape?.let { SongWave.of(sound, rate, startMs) })
        } catch (e: Exception) {
            Timber.tag(TAG).d("Could not read a song: %s", e.javaClass.simpleName)
            return Read(null)
        } finally {
            opened?.release()
        }
    }

    private fun SongShape.movedBy(ms: Double) = if (ms == 0.0) this else copy(
        head = head?.let { it.copy(anchorMs = it.anchorMs + ms) },
        tail = tail?.let { it.copy(anchorMs = it.anchorMs + ms) },
        soundStartMs = soundStartMs + ms, soundEndMs = soundEndMs + ms,
        bodyStartMs = bodyStartMs + ms, bodyEndMs = bodyEndMs + ms,
    )

    /** The song in mono at about 12 kHz, its rate, and the time of its first sample. */
    private fun decode(extractor: MediaExtractorCompat, format: MediaFormat, cancelled: () -> Boolean): Triple<FloatArray, Int, Double>? {
        var small: Shrinker? = null
        var startUs = 0L
        val whole = eachBlock(extractor, format, cancelled) { x, n, channels, rate, atUs ->
            val to = small ?: Shrinker(rate).also { small = it; startUs = atUs }
            for (f in 0 until n / channels) {
                var s = 0
                for (c in 0 until channels) s += x[f * channels + c]
                to.add(s / (32768f * channels))
            }
            true
        }
        if (!whole) return null
        return small?.let { Triple(it.result(), it.rate, startUs / 1000.0) }
    }

    /**
     * The same as [decode], with several parts of the song decoded at the same time: a decoder spends
     * most of its time waiting for the next packet to be handed over. Null when the parts don't fit
     * together; then the song has to be read in one go.
     */
    private fun decodeInParts(durationUs: Long, parts: Int, waiting: Boolean, cancelled: () -> Boolean, open: () -> MediaExtractorCompat): Triple<FloatArray, Int, Double>? {
        if (durationUs < parts * 10_000_000L) return null
        class Part(val sound: FloatArray, val rate: Int, val startUs: Long)
        val done = arrayOfNulls<Part>(parts)
        val failed = AtomicBoolean()
        (0 until parts).map { k ->
            thread(name = "mix-part-$k") {
                // The screen takes much of the processor, so someone who waits comes first. Otherwise the screen does,
                // but not everything else: a thread in the background takes over a minute for a song.
                Process.setThreadPriority(if (waiting) Process.THREAD_PRIORITY_URGENT_DISPLAY else Process.THREAD_PRIORITY_DEFAULT + Process.THREAD_PRIORITY_LESS_FAVORABLE)
                var opened: MediaExtractorCompat? = null
                try {
                    val extractor = open().also { opened = it }
                    val format = extractor.openAudio()!!
                    val songStartUs = extractor.sampleTime
                    // Half a second early: the decoder and the filter need sound from before the seam.
                    if (k > 0) extractor.goTo(songStartUs + durationUs * k / parts - 500_000)
                    var small: Shrinker? = null
                    var skip = 0
                    var drop = 0
                    var want = 0
                    val whole = eachBlock(extractor, format, { cancelled() || failed.get() }) { x, n, channels, rate, atUs ->
                        val to = small ?: Shrinker(rate, (durationUs / 1e6 / parts + 2).toInt()).also {
                            small = it
                            // Counted in the small samples of the whole song, so that the seams fit to the sample.
                            fun seam(i: Int) = (durationUs / 1e6 * i / parts * it.rate).roundToInt()
                            val first = ((atUs - songStartUs) * rate / 1e6).roundToInt()
                            skip = (it.step - first % it.step) % it.step
                            drop = seam(k) - (first + skip) / it.step
                            want = if (k == parts - 1) Int.MAX_VALUE else drop + seam(k + 1) - seam(k)
                            check(k == 0 || drop > 40) { "seam" }
                        }
                        for (f in 0 until n / channels) {
                            if (skip > 0) { skip--; continue }
                            var s = 0
                            for (c in 0 until channels) s += x[f * channels + c]
                            to.add(s / (32768f * channels))
                        }
                        to.size < want
                    }
                    val got = small
                    if (whole && got != null && (want == Int.MAX_VALUE || got.size >= want)) {
                        done[k] = Part(got.result(drop, minOf(want, got.size)), got.rate, songStartUs)
                    } else failed.set(true)
                } catch (e: Throwable) {
                    Timber.tag(TAG).d("Part %d of a song: %s", k, e.javaClass.simpleName)
                    failed.set(true)
                } finally {
                    opened?.release()
                }
            }
        }.forEach { it.join() }
        val all = done.filterNotNull()
        if (all.size < parts || all.any { it.rate != all[0].rate }) return null
        val sound = FloatArray(all.sumOf { it.sound.size })
        var at = 0
        for (part in all) { part.sound.copyInto(sound, at); at += part.sound.size }
        return Triple(sound, all[0].rate, all[0].startUs / 1000.0)
    }

    /**
     * Decodes from where [extractor] stands and hands over block after block: samples, how many,
     * channels, rate and time in the song, until there is no more or [take] says no.
     * @return false when [cancelled]
     */
    private fun eachBlock(
        extractor: MediaExtractorCompat,
        format: MediaFormat,
        cancelled: () -> Boolean,
        take: (ShortArray, Int, Int, Int, Long) -> Boolean,
    ): Boolean {
        val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        try {
            codec.configure(format, null, null, 0)
            codec.start()
            val info = MediaCodec.BufferInfo()
            var fed = false
            var block = ShortArray(8192)
            // Asked for once: every question to the decoder takes time.
            var channels = 0
            var rate = 0
            while (true) {
                if (cancelled()) return false
                // As many packets as the decoder takes, so that it never has to wait for the next one.
                while (!fed) {
                    val i = codec.dequeueInputBuffer(0)
                    if (i < 0) break
                    run {
                        val size = extractor.readSampleData(codec.getInputBuffer(i)!!, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            fed = true
                        } else {
                            codec.queueInputBuffer(i, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 5_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) channels = 0
                if (o < 0) continue
                var more = true
                if (info.size > 0) {
                    if (channels == 0) {
                        val now = codec.outputFormat
                        channels = now.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        rate = now.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    }
                    val buffer = codec.getOutputBuffer(o)!!
                    buffer.position(info.offset)
                    buffer.limit(info.offset + info.size)
                    val shorts = buffer.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    val n = shorts.remaining()
                    if (block.size < n) block = ShortArray(n)
                    // All at once: asking for single samples is slow.
                    shorts.get(block, 0, n)
                    more = take(block, n, channels, rate, info.presentationTimeUs)
                }
                val ended = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                codec.releaseOutputBuffer(o, false)
                if (ended || !more) return true
            }
        } finally {
            runCatching { codec.stop() }
            codec.release()
        }
    }

    /** Keeps every fourth sample or so, after taking out what is too high to be kept. */
    internal class Shrinker(rate: Int, seconds: Int = 240) {
        val step = max(1, (rate / 12_000.0).roundToInt())
        val rate = rate / step
        private val taps = if (step == 1) 1 else step * 12 + 1
        private val filter = FloatArray(taps) { i ->
            if (step == 1) 1f else {
                val t = i - (taps - 1) / 2.0
                val cut = 0.9 / step
                val ideal = if (t == 0.0) cut else sin(PI * cut * t) / (PI * t)
                (ideal * (0.54 - 0.46 * cos(2 * PI * i / (taps - 1)))).toFloat()
            }
        }
        // Every sample is kept twice, so that the last ones always lie in one row.
        private val past = FloatArray(taps * 2)
        private var at = 0
        private var seen = 0
        private var due = (taps - 1) / 2
        private var out = FloatArray(this.rate * seconds)
        var size = 0
            private set

        fun add(x: Float) {
            past[at] = x
            past[at + taps] = x
            if (++at == taps) at = 0
            if (seen == due) {
                var s = 0f
                // The filter is the same from both ends.
                for (i in 0 until taps) s += past[at + i] * filter[i]
                if (size == out.size) out = out.copyOf(size * 3 / 2)
                out[size++] = s
                due += step
            }
            seen++
        }

        fun result(from: Int = 0, to: Int = size): FloatArray = out.copyOfRange(from, to)
    }
}
