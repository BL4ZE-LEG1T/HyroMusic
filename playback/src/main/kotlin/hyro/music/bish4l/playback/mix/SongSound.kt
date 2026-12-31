package hyro.music.bish4l.playback.mix

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * The sound of one song for the mix editor. It is read in short chunks, several at the same time and each only
 * once, so that a mix can be heard before all of it is read, and again without waiting.
 *
 * @param read reads a part of the song into a chunk
 * @param run does some work on another thread; what is handed over first should begin first
 */
class SongSound(private val read: (fromMs: Double, toMs: Double, into: Chunk) -> Unit, private val run: (() -> Unit) -> Unit) {
    /** Filled by one thread while others already read what is there. */
    class Chunk {
        internal val data = ShortArray((LENGTH + OVER + 8) * 2)
        /** Where in the song it starts, in frames; below 0 while nothing is known. */
        @Volatile internal var start = -1L
        @Volatile internal var frames = 0
        /** Nothing more comes. */
        @Volatile internal var over = false
        @Volatile internal var failed = false

        fun begin(startMs: Double) { start = (startMs * SongPiece.RATE / 1000).roundToLong() }

        /** Two channels at [SongPiece.RATE] */
        fun add(x: ShortArray, fromFrame: Int, count: Int) {
            val n = min(count, data.size / 2 - frames)
            if (n <= 0) return
            System.arraycopy(x, fromFrame * 2, data, frames * 2, n * 2)
            frames += n
        }

        internal fun at(i: Int, channel: Int): Int = if (i < 0 || i >= frames) 0 else data[i * 2 + channel].toInt()
    }

    private val chunks = HashMap<Int, Chunk>()

    private fun chunk(k: Int): Chunk {
        val (chunk, isNew) = synchronized(chunks) {
            val known = chunks[k]
            if (known != null && !known.failed) known to false else Chunk().also { chunks[k] = it } to true
        }
        if (isNew) run {
            try {
                read(k * CHUNK_MS, (k + 1) * CHUNK_MS + OVER * 1000.0 / SongPiece.RATE, chunk)
                if (chunk.start < 0) chunk.failed = true
            } catch (e: Throwable) {
                chunk.failed = true
            } finally { chunk.over = true }
        }
        return chunk
    }

    /** Begins to put a part of the song together. Call [Filling.go] until it is done. */
    fun fill(fromMs: Double, toMs: Double): Filling {
        val from = max(0L, (fromMs * SongPiece.RATE / 1000).roundToLong())
        val count = max(1, ((toMs * SongPiece.RATE / 1000).roundToLong() - from).toInt())
        val needed = (from / LENGTH).toInt()..((from + count) / LENGTH).toInt()
        synchronized(chunks) { if (chunks.size + needed.count() > MOST) chunks.keys.retainAll { it in needed } }
        return Filling(needed.map(::chunk), needed.first, from, count)
    }

    class Filling internal constructor(private val chunks: List<Chunk>, private val firstChunk: Int, private val from: Long, private val count: Int) {
        /** Can be played while it is still being filled. */
        val piece = SongPiece(ShortArray(count * 2), from * 1000.0 / SongPiece.RATE, ready = 0)
        /** Not even the beginning could be read. */
        val failed: Boolean get() = chunks[0].failed

        private var k = 0
        private var done = 0
        private var shift = 0
        private var joined = true

        /** Takes over what has been read by now. @return true when nothing is missing any more */
        fun go(): Boolean {
            while (done < count) {
                if (k >= chunks.size) break
                val c = chunks[k]
                // In this order: once it is over, all its frames are there.
                val over = c.over
                val have = c.frames
                if (c.start < 0) { if (over) break else return false }
                val now = from + done
                val border = (firstChunk + k).toLong() * LENGTH
                if (!joined) {
                    if (!over && have < border + JOIN_AT + JOIN + REACH - c.start) return false
                    val old = chunks[k - 1]
                    val oldShift = shift
                    shift = match(old, oldShift, c, border + JOIN_AT)
                    for (i in 0 until min(JOIN, count - done)) for (ch in 0..1) {
                        val t = (i + 0.5f) / JOIN
                        val a = old.at((now + i - old.start).toInt() + oldShift, ch)
                        val b = c.at((now + i - c.start).toInt() + shift, ch)
                        piece.data[(done + i) * 2 + ch] = (a + (b - a) * t).roundToInt().toShort()
                    }
                    done = min(count, done + JOIN)
                    piece.ready = done
                    joined = true
                    continue
                }
                val end = min(border + LENGTH + JOIN_AT, from + count)
                if (now >= end) { k++; joined = false; continue }
                val at = (now - c.start).toInt() + shift
                // Before the first sound of the song there is silence.
                if (at < 0) { done = min(count, done - at); piece.ready = done; continue }
                val n = min((end - now).toInt(), have - at)
                if (n <= 0) { if (over) break else return false }
                System.arraycopy(c.data, at * 2, piece.data, done * 2, n * 2)
                done += n
                piece.ready = done
            }
            // What is missing now lies behind the end of the song, and stays silent.
            done = count
            piece.ready = count
            return true
        }

        /**
         * Files give the time of a sound only to about a millisecond, so two chunks may lie a little apart.
         * Finds how many frames, by laying the end of one over the beginning of the other.
         */
        private fun match(old: Chunk, oldShift: Int, new: Chunk, at: Long): Int {
            val a = (at - old.start).toInt() + oldShift
            val b = (at - new.start).toInt()
            var best = 0
            var least = Long.MAX_VALUE
            for (step in 0..REACH * 2) {
                val d = if (step % 2 == 0) step / 2 else -(step + 1) / 2
                var sum = 0L
                for (i in 0 until JOIN step 2) for (ch in 0..1) sum += abs(old.at(a + i, ch) - new.at(b + i + d, ch))
                if (sum < least) { least = sum; best = d }
            }
            return best
        }
    }

    companion object {
        const val CHUNK_MS = 2_000.0
        private const val LENGTH = 2 * SongPiece.RATE
        private const val JOIN_AT = 96
        private const val JOIN = 480
        private const val REACH = 72
        private const val OVER = JOIN_AT + JOIN + 2 * REACH
        /** About 23 MB */
        private const val MOST = 60
    }
}
