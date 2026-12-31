package hyro.music.bish4l.playback.mix

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** A growing row of samples, all channels side by side. */
class Samples {
    var data = ShortArray(8192)
        private set
    var size = 0
        private set

    fun clear() { size = 0 }

    fun room(more: Int) { if (size + more > data.size) data = data.copyOf(max(data.size * 2, size + more)) }

    fun add(v: Int) {
        room(1)
        data[size++] = v.coerceIn(-32768, 32767).toShort()
    }

    fun add(from: ShortArray, at: Int, count: Int) {
        room(count)
        System.arraycopy(from, at, data, size, count)
        size += count
    }

    fun silence(count: Int) {
        room(count)
        java.util.Arrays.fill(data, size, size + count, 0)
        size += count
    }

    /** Drops samples from the front. */
    fun drop(count: Int) {
        System.arraycopy(data, count, data, 0, size - count)
        size -= count
    }
}

/**
 * Everything a mix does to one song's sound. Left alone, samples go through untouched.
 *
 * It can hold a song back in silence and let it begin on an exact sample, run it a little faster or
 * slower without changing its pitch or leaving a seam when the speed changes, and move its volume
 * and tone along [MixLines].
 *
 * "In" counts frames taken from the song, "out" counts frames given to the phone, both since [reset].
 * Not safe for use from two threads; [MixAudioProcessor] takes care of that.
 */
class MixSound(private val rate: Int, private val channels: Int) {
    private inner class Fade(val start: Long, val length: Long, var lines: MixLines, val old: Boolean, val from: Long = start) {

        /** The new song is let in a little early, or in the middle of its lines: not at the start of a sound, so without a click. */
        private val eased = from < start || from - start > rate / 10

        /** The new song needs a moment to get back to itself when its lines don't end there. */
        val over: Long get() = start + length + backFrames

        fun read(frame: Long, to: Levels) {
            val f = frame - start
            if (old && frame <= from) return to.neutral()
            to.read(lines, old, (f.toDouble() / length).coerceIn(0.0, 1.0))
            if (old) {
                if (frame - from < easeFrames) to.ease(1 - (frame - from) / easeFrames.toFloat())
                if (f > length) to.volume *= max(0f, 1 - (f - length) / easeFrames.toFloat())
            } else {
                if (f > length) to.ease(min(1f, (f - length) / backFrames.toFloat()))
                if (eased) to.volume *= ((frame - from) / easeFrames.toFloat()).coerceIn(0f, 1f)
            }
        }
    }

    private val easeFrames = rate / 50
    private val backFrames = rate / 4

    var totalIn = 0L
        private set
    var totalOut = 0L
        private set

    // Holding back
    private var holding = false
    private var beginAt = Long.MAX_VALUE

    // Speed
    private var speed = 1.0
    private var speedUntil = Long.MAX_VALUE
    private var speedBack = 1L
    private var speedFrom = 1.0
    private val hop = rate * 3 / 100
    private val lap = rate / 100
    private val reach = rate * 8 / 1000
    private val wait = Samples()
    private var waitBase = 0L
    private var ideal = 0.0
    private var next = 0L
    private var stretching = false

    // The old song moves to the speed of the mix before it starts
    private var rampAt = Long.MAX_VALUE
    private var rampLength = 0L
    private var rampFrom = 0L
    private var rampTo = 1.0
    private var echo: EchoOut? = null
    private val echoed = Samples()

    // Where each moment that is heard lies in the song
    private val mapOut = ArrayDeque<Long>()
    private val mapIn = ArrayDeque<Long>()

    private var outFade: Fade? = null
    private var inFade: Fade? = null
    private val tone = SongTone(rate, channels)
    private val now = Levels()
    private val then = Levels()
    private val scratch = Samples()

    val waitsForBegin: Boolean get() = holding

    /** Every sample came out where it went in. */
    val untouched: Boolean get() = !holding && mapOut.isEmpty()

    val idle: Boolean get() = !holding && !stretching && outFade == null && inFade == null

    fun reset() {
        totalIn = 0; totalOut = 0
        holding = false; beginAt = Long.MAX_VALUE
        speed = 1.0; speedUntil = Long.MAX_VALUE; speedFrom = 1.0
        stretching = false; wait.clear(); waitBase = 0; ideal = 0.0; next = 0
        mapOut.clear(); mapIn.clear()
        rampAt = Long.MAX_VALUE; rampLength = 0; rampTo = 1.0; echo = null
        outFade = null; inFade = null
        tone.reset()
    }

    /** Gives out silence until [begin] says where the song starts. Only before the first sample. */
    fun hold() { if (totalIn == 0L) holding = true }

    /** Counts [frames] that went straight through while [idle]. */
    fun passed(frames: Int) { totalIn += frames; totalOut += frames }

    /** Where in-frame [frame], not taken yet, will come out. Null while the speed is not the song's own. */
    fun outAt(frame: Long): Long? = if (holding || stretching) null else frame + totalOut - totalIn

    /**
     * Ends the hold: the song's first sample is heard as out-frame [frame].
     * @param lead frames after that at which the mix starts; may be negative
     * @return false when that moment has already been given to the phone
     */
    fun begin(frame: Long, lead: Long, lengthFrames: Long, songSpeed: Double, backFrames: Long, lines: MixLines): Boolean {
        if (!holding || frame < totalOut) return false
        beginAt = frame
        val start = frame + lead
        inFade = Fade(start, lengthFrames, lines, old = false, from = frame)
        if (songSpeed != 1.0) {
            speed = songSpeed; speedFrom = songSpeed
            speedUntil = start + lengthFrames
            speedBack = max(1, backFrames)
            stretching = true
        }
        return true
    }

    /**
     * The old song goes out along [lines], which begin at in-frame [start]; nothing is heard of them before [from].
     * @param lengthFrames how much of the song the mix takes
     * @param songSpeed how fast it runs from [from] on
     * @param rampFrames how much of the song before [fastAt] it takes to get there; see [rampOut]
     * @param fastAt in-frame from which it runs at [songSpeed]
     * @param echoBeat above 0: the song stops at [start], and its last [echoBeat] frames are heard as an echo
     * @return false when it is too late for that; nothing has changed then
     */
    fun leave(
        start: Long, lengthFrames: Long, lines: MixLines, from: Long = start,
        songSpeed: Double = 1.0, rampFrames: Long = 0, fastAt: Long = from, echoBeat: Int = 0,
    ): Boolean {
        if (songSpeed != 1.0 && (stretching || fastAt - rampFrames < totalIn)) return false
        if (echoBeat > 0 && start - echoBeat - rate / 100 < totalIn) return false
        outFade = Fade(start, lengthFrames, lines, old = true, from = from)
        echo = if (echoBeat > 0) EchoOut(rate, channels, start, echoBeat) else null
        if (songSpeed != 1.0) { rampAt = fastAt - rampFrames; rampLength = rampFrames; rampTo = songSpeed }
        return true
    }

    /** The lines are being moved while the mix is heard. */
    fun redraw(lines: MixLines) { outFade?.lines = lines; inFade?.lines = lines }

    /** The mix is off after all. */
    fun stay() {
        outFade = null; tone.reset(); echo = null
        rampAt = Long.MAX_VALUE
        if (rampTo != 1.0) {
            // On its way to another speed already: back to its own without a jump
            rampTo = 1.0
            speedFrom = speed; speedUntil = totalOut; speedBack = rate * 4L
        }
    }

    /** Which in-frame is heard at out-frame [out]. */
    fun inAt(out: Long): Long {
        if (mapOut.isEmpty()) return if (holding) 0 else out
        var i = mapOut.binarySearch(out)
        if (i < 0) i = -i - 2
        if (i < 0) return mapIn.first()
        if (i + 1 < mapOut.size) {
            val span = max(1L, mapOut[i + 1] - mapOut[i])
            return mapIn[i] + (out - mapOut[i]) * (mapIn[i + 1] - mapIn[i]) / span
        }
        return mapIn[i] + if (holding) 0L else ((out - mapOut[i]) * speed).toLong()
    }

    private fun mark(out: Long, into: Long) {
        mapOut += out; mapIn += into
        // Kept long enough for what is still on its way to the speaker.
        while (mapOut.size > 2 && mapOut[1] < out - rate * 5L) { mapOut.removeFirst(); mapIn.removeFirst() }
    }

    /**
     * Takes up to [frames] frames from [x] and adds what should be heard to [to].
     * @return how many frames were taken; fewer than offered while the song is held back
     */
    fun process(x: ShortArray, frames: Int, to: Samples): Int {
        if (holding) {
            if (totalOut == 0L && mapOut.isEmpty()) mark(0, 0)
            val left = beginAt - totalOut
            if (left > 0) {
                val n = min(left, (rate / 50).toLong()).toInt()
                to.silence(n * channels)
                totalOut += n
                return 0
            }
            holding = false
            mark(totalOut, 0)
        }
        if (idle) {
            to.add(x, 0, frames * channels)
            totalIn += frames; totalOut += frames
            return frames
        }
        val old = outFade
        val src: ShortArray
        if (old != null) {
            var from = x
            echo?.let { echoed.clear(); it.run(x, frames, totalIn, echoed); from = echoed.data }
            scratch.clear()
            shape(from, 0, frames, totalIn, old, scratch)
            src = scratch.data
        } else src = x
        val first = totalIn
        totalIn += frames

        if (!stretching && rampAt < totalIn) {
            val alone = max(0L, rampAt - first).toInt()
            if (alone > 0) give(src, 0, alone, to)
            next = first + alone
            // So far every sample came out where it went in; what is on its way to the speaker still needs that.
            if (mapOut.isEmpty()) min(totalOut, rate * 5L).let { mark(totalOut - it, next - it) }
            mark(totalOut, next)
            waitBase = next; ideal = next.toDouble(); rampFrom = next
            wait.clear()
            rampAt = Long.MAX_VALUE
            stretching = true
            wait.add(src, alone * channels, (frames - alone) * channels)
            stretch(to)
        } else if (stretching) {
            wait.add(src, 0, frames * channels)
            stretch(to)
        } else {
            give(src, 0, frames, to)
        }
        return frames
    }

    /** The song is over; gives out what is still waiting. */
    fun finish(to: Samples) {
        if (stretching) flushWait(to)
    }

    private fun give(x: ShortArray, at: Int, frames: Int, to: Samples) {
        val fade = inFade
        if (fade == null) to.add(x, at * channels, frames * channels)
        else {
            shape(x, at, frames, totalOut, fade, to)
            if (totalOut + frames >= fade.over) inFade = null
        }
        totalOut += frames
    }

    /** Moves volume and tone along the lines, a little with every sample. */
    private fun shape(x: ShortArray, at: Int, frames: Int, firstFrame: Long, fade: Fade, to: Samples) {
        var i = 0
        fade.read(firstFrame, now)
        while (i < frames) {
            val n = min(32, frames - i)
            fade.read(firstFrame + i + n, then)
            tone.set((now.mid + then.mid) / 2, (now.filter + then.filter) / 2)
            for (k in 0 until n) {
                val t = k / n.toFloat()
                val v = now.volume + (then.volume - now.volume) * t
                val b = now.bass + (then.bass - now.bass) * t
                val h = now.high + (then.high - now.high) * t
                for (c in 0 until channels) to.add((tone.run(x[(at + i + k) * channels + c].toFloat(), c, b, h) * v).roundToInt())
            }
            fade.read(firstFrame + i + n, now)
            i += n
        }
    }

    companion object {
        /** How much better a place at the edge must fit than one in the middle. */
        private const val AWAY = 0.5
        private const val LEAN = 0.0035

        /** How long a piece of song is heard while its speed goes evenly from its own to [speed]. */
        fun rampOut(length: Double, speed: Double): Double = if (abs(speed - 1) < 1e-9) length else length * ln(speed) / (speed - 1)
    }

    // --- Speed: short pieces of the song, laid over each other where they fit best ---

    private fun stretch(to: Samples) {
        val have = waitBase + wait.size / channels
        while (stretching) {
            val need = max(ideal.toLong() + reach + hop, next + lap + hop) + lap
            if (need > have) break
            if (rampTo != 1.0) {
                // Measured in the middle of the piece, so that the ramp takes exactly as long as rampOut says
                val t = if (rampLength > 0) ((ideal + hop * speed / 2 - rampFrom) / rampLength).coerceIn(0.0, 1.0) else 1.0
                speed = 1 + (rampTo - 1) * t
            } else if (totalOut >= speedUntil) {
                val t = (totalOut - speedUntil).toDouble() / speedBack
                speed = if (t >= 1) 1.0 else speedFrom + (1 - speedFrom) * t
            }
            if (speed == 1.0) {
                stretching = false
                flushWait(to)
                break
            }
            val from = if (next == 0L) 0L else bestFit(next)
            piece.clear()
            for (i in 0 until hop) for (c in 0 until channels) {
                val now = sample(from + i, c)
                if (i < lap && from != next) {
                    val g = 0.5 - 0.5 * cos(PI * (i + 0.5) / lap)
                    piece.add((sample(next + i, c) * (1 - g) + now * g).roundToInt())
                } else piece.add(now)
            }
            give(piece.data, 0, hop, to)
            next = from + hop
            ideal += hop * speed
            mark(totalOut, next)
            val keep = min(next, ideal.toLong() - reach) - 8
            if (keep - waitBase > rate / 5) {
                wait.drop(((keep - waitBase) * channels).toInt())
                waitBase = keep
            }
        }
    }

    private val piece = Samples()

    private fun flushWait(to: Samples) {
        val left = (waitBase + wait.size / channels - next).toInt()
        if (left > 0) give(wait.data, (next - waitBase).toInt(), left, to)
        next += max(0, left)
        mark(totalOut, next)
        speed = 1.0
        stretching = false
        wait.clear()
    }

    private fun sample(frame: Long, c: Int): Int = wait.data[((frame - waitBase) * channels).toInt() + c].toInt()

    private fun mono(frame: Long): Float {
        var s = 0
        for (c in 0 until channels) s += sample(frame, c)
        return s.toFloat()
    }

    /** The place near the ideal one that carries on most smoothly from [goesOn]. */
    private fun bestFit(goesOn: Long): Long {
        val lo = max(waitBase, ideal.toLong() - reach)
        val hi = ideal.toLong() + reach
        // What counts is the middle of the piece, inside which the song runs at its own speed. And because going
        // straight on fits best, a song leans the way it drifts: [LEAN] is how much, measured with music.
        val middle = ideal + hop * (speed - 1) / 2
        val lean = rate * LEAN * (if (speed > 1) 1 else -1)
        fun fit(s: Long, step: Int): Double {
            var xy = 0.0
            var yy = 1.0
            var i = 0
            while (i < lap) {
                val a = mono(goesOn + i)
                val b = mono(s + i)
                xy += a * b; yy += b * b
                i += step
            }
            val f = xy / sqrt(yy)
            // Going straight on always fits, so without this a song would be at the edge of what is allowed most of the time.
            val off = (s - middle) / reach
            val leaning = (s - middle - lean) / reach
            // Where it is silent everything fits, and the exact place is best.
            return f - abs(f) * AWAY * leaning * leaning - off * off
        }
        var best = goesOn.coerceIn(lo, hi)
        var score = fit(best, 6)
        var s = lo
        while (s <= hi) { val f = fit(s, 6); if (f > score) { score = f; best = s }; s += 3 }
        val around = best
        score = fit(best, 2)
        for (t in around - 2..around + 2) if (t in lo..hi) { val f = fit(t, 2); if (f > score) { score = f; best = t } }
        return best
    }
}
