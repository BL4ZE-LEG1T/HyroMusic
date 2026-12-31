package hyro.music.bish4l.playback.mix

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** A steady beat near one end of a song. [anchorMs] is the first beat of a bar; four beats to a bar. */
data class BeatGrid(val anchorMs: Double, val beatMs: Double, val strength: Float) {
    val barMs: Double get() = beatMs * 4

    fun barAtOrAfter(ms: Double): Double = anchorMs + kotlin.math.ceil((ms - anchorMs) / barMs - 1e-6) * barMs

    fun barAtOrBefore(ms: Double): Double = anchorMs + kotlin.math.floor((ms - anchorMs) / barMs + 1e-6) * barMs
}

/** What mixing needs to know about a song. Grids are null where no steady beat was found. */
data class SongShape(
    val durationMs: Double,
    val bpm: Float?,
    val head: BeatGrid?,
    val tail: BeatGrid?,
    val soundStartMs: Double,
    val soundEndMs: Double,
    /** Where the intro is over. */
    val bodyStartMs: Double,
    /** Where the outro begins. */
    val bodyEndMs: Double,
    /** 0 = C ... 11 = B. */
    val keyPitchClass: Int?,
    val keyIsMinor: Boolean?,
    /** Where one of the phrases near the end starts, when that is clear. See [Phrases]. */
    val phraseMs: Double? = null,
    /** The beat in the middle, when the one from the start does not simply go on to the end. */
    val beats: BeatMap? = null,
) {
    /** Up to here [head] was measured, and from there on [tail]. */
    val headToMs: Double get() = max(soundStartMs, bodyStartMs - BeatFinder.AROUND_MS) + BeatFinder.WINDOW_MS
    val tailFromMs: Double get() = min(soundEndMs, bodyEndMs + BeatFinder.AROUND_MS) - BeatFinder.WINDOW_MS

    /** The length of a beat when a whole number of them fits between both ends of the song. */
    fun steadyBeat(): Double? {
        val a = head ?: return null
        val b = tail ?: return null
        val span = b.anchorMs - a.anchorMs
        val beat = (a.beatMs + b.beatMs) / 2
        if (span < beat * 16) return beat.takeIf { abs(a.beatMs - b.beatMs) < beat * 0.001 }
        val count = span / beat
        val whole = count.roundToInt()
        if (abs(count - whole) > 0.2) return null
        val steady = span / whole
        return steady.takeIf { abs(it - a.beatMs) < beat * 0.0015 && abs(it - b.beatMs) < beat * 0.0015 }
    }

    /** With the beat of every part of the song, where that takes more than both ends. */
    fun followed(wave: SongWave): SongShape =
        if (head == null || tail == null || steadyBeat() != null) this
        else copy(beats = BeatMap.of(wave, head, tail, headToMs, tailFromMs, soundEndMs))

    /** The bars at the end of the song. Without a clear beat there, the ones from its start go on: good enough for one blend. */
    fun outGrid(): BeatGrid? = tail ?: head

    fun firstBarMs(): Double = head?.barAtOrAfter(kotlin.math.max(0.0, soundStartMs - head.beatMs / 4)) ?: soundStartMs
}

/**
 * Finds beats, bars, key, intro and outro in a whole song. No Android here, so it can be tested
 * with made-up songs. Input is mono at about 11 to 12 kHz.
 */
object BeatFinder {
    private const val FFT = 512
    private const val KEY_FFT = 4096
    const val WINDOW_MS = 48_000.0

    /** So much of the intro and outro is looked at too. */
    const val AROUND_MS = 8_000.0

    /** Below this the "beat" is no better than chance. */
    const val MIN_STRENGTH = 2.8f

    /** A hit shows this long after the middle of the piece of sound it was found in, in ms. Measured. */
    private const val HIT_LATE_MS = 1.4

    fun find(x: FloatArray, rate: Int, cancelled: () -> Boolean = { false }): SongShape? {
        val durationMs = x.size * 1000.0 / rate
        if (durationMs < 20_000) return null
        val hop = (rate * 0.005).roundToInt()
        val frameMs = hop * 1000.0 / rate
        val frames = (x.size - FFT) / hop
        if (frames < 1000) return null

        val loud = loudness(x, rate)
        val body = percentile(loud, 0.7f)
        if (body < 1e-4f) return null
        val blockMs = 100.0
        val first = loud.indexOfFirst { it > body * 0.04f }
        val last = loud.indexOfLast { it > body * 0.04f }
        val soundStart = first * blockMs
        val soundEnd = min(durationMs, (last + 1) * blockMs)

        val (hits, low, thump) = hits(x, hop, rate, frames, cancelled) ?: return null
        val beat = tempo(hits, frameMs)?.let { realBeat(thump, it) } ?: return null
        if (cancelled()) return null

        val rough = bodyBounds(loud, body, blockMs, 2_000.0)
        val headFrom = max(soundStart, rough.first - AROUND_MS)
        val head = grid(x, rate, hits, low, frameMs, beat, headFrom, min(soundEnd, headFrom + WINDOW_MS))
        val tailTo = min(soundEnd, rough.second + AROUND_MS)
        val tail = grid(x, rate, hits, low, frameMs, beat, max(soundStart, tailTo - WINDOW_MS), tailTo)
        if (cancelled()) return null

        val key = key(x, rate, rough.first, rough.second)
        val sure = listOfNotNull(head, tail).maxByOrNull { it.strength }
        return SongShape(
            durationMs = durationMs,
            bpm = sure?.let { (60_000 / it.beatMs).toFloat() },
            head = head,
            tail = tail,
            soundStartMs = soundStart,
            soundEndMs = soundEnd,
            bodyStartMs = rough.first,
            bodyEndMs = rough.second,
            keyPitchClass = key?.first,
            keyIsMinor = key?.second,
        )
    }

    /** Loudness per 100 ms. */
    private fun loudness(x: FloatArray, rate: Int): FloatArray {
        val n = rate / 10
        return FloatArray(x.size / n) { b ->
            var s = 0.0
            for (i in b * n until (b + 1) * n) s += x[i] * x[i]
            sqrt(s / n).toFloat()
        }
    }

    /** The first and the last moment the song is at its usual loudness and stays there. */
    private fun bodyBounds(loud: FloatArray, body: Float, blockMs: Double, holdMs: Double): Pair<Double, Double> {
        val n = (holdMs / blockMs).toInt()
        if (loud.size < n * 4) return 0.0 to loud.size * blockMs
        val sum = DoubleArray(loud.size + 1)
        for (i in loud.indices) sum[i + 1] = sum[i] + loud[i] * loud[i]
        fun level(from: Int) = sqrt((sum[from + n] - sum[from]) / n)
        val need = body * 0.6
        val a = (0..loud.size - n).firstOrNull { level(it) >= need } ?: 0
        val b = (loud.size - n downTo 0).firstOrNull { level(it) >= need } ?: (loud.size - n)
        // A window that is loud enough can still start with a quiet bit; step in to where it is loud.
        var from = a
        while (from < a + n && loud[from] < need * 0.8) from++
        var to = b + n
        while (to > b && loud[to - 1] < need * 0.8) to--
        return from * blockMs to to * blockMs
    }

    /** How much new sound appears every 5 ms: over all pitches, in the bass alone, and how hard the hits are. */
    private fun hits(x: FloatArray, hop: Int, rate: Int, frames: Int, cancelled: () -> Boolean): Triple<FloatArray, FloatArray, FloatArray>? {
        val window = FloatArray(FFT) { (0.5 - 0.5 * cos(2 * PI * it / FFT)).toFloat() }
        val bins = FFT / 2
        val lowBins = max(3, (160.0 * FFT / rate).roundToInt())
        val back = 3
        val past = Array(back) { FloatArray(bins) }
        val all = FloatArray(frames)
        val low = FloatArray(frames)
        val force = FloatArray(frames)
        val level = FloatArray(frames)
        val fft = Fft(FFT)
        for (f in 0 until frames) {
            if (f and 1023 == 0 && cancelled()) return null
            val at = f * hop
            for (i in 0 until FFT) { fft.re[i] = x[at + i] * window[i]; fft.im[i] = 0f }
            fft.run()
            val old = past[f % back]
            var s = 0f
            var l = 0f
            var power = 0f
            for (b in 1 until bins) {
                val e = fft.re[b] * fft.re[b] + fft.im[b] * fft.im[b]
                power += e
                val p = ln(1f + 20f * sqrt(e))
                val d = p - old[b]
                if (d > 0 && f >= back) { s += d; if (b <= lowBins) l += d }
                old[b] = p
            }
            all[f] = s
            low[f] = l
            level[f] = sqrt(power)
            if (f >= back) force[f] = max(0f, level[f] - level[f - back])
        }
        val a = peaksOnly(all)
        val b = peaksOnly(low)
        val c = peaksOnly(force)
        for (v in listOf(a, b, c)) { val m = v.average().toFloat().coerceAtLeast(1e-6f); for (i in v.indices) v[i] /= m }
        for (i in a.indices) a[i] += 0.5f * b[i] + c[i]
        return Triple(a, b, c)
    }

    /** Takes away the slow part, so only sudden rises are left. */
    private fun peaksOnly(v: FloatArray): FloatArray {
        val reach = 60
        val sum = DoubleArray(v.size + 1)
        for (i in v.indices) sum[i + 1] = sum[i] + v[i]
        return FloatArray(v.size) { i ->
            val lo = max(0, i - reach)
            val hi = min(v.size, i + reach + 1)
            max(0f, v[i] - ((sum[hi] - sum[lo]) / (hi - lo)).toFloat())
        }
    }

    /** The usual time between beats, in frames of [frameMs]. */
    private fun tempo(hits: FloatArray, frameMs: Double): Double? {
        val maxLag = (60_000 / 55.0 / frameMs * 4).toInt() + 2
        if (hits.size < maxLag * 2) return null
        fun alike(lag: Int): Double {
            var s = 0.0
            for (i in 0 until hits.size - lag) s += hits[i] * hits[i + lag]
            return s / (hits.size - lag)
        }
        val ac = DoubleArray(maxLag + 1) { if (it == 0) 0.0 else alike(it) }
        val base = ac.drop(20).average()
        fun at(lag: Double): Double {
            val i = lag.toInt()
            if (i + 1 > maxLag) return 0.0
            val t = lag - i
            return ac[i] * (1 - t) + ac[i + 1] * t - base
        }
        fun score(lag: Double): Double {
            // Bars count as much as beats: a half or double speed fits only some of these.
            val fit = at(lag) + at(lag * 2) + 0.5 * at(lag * 3) + at(lag * 4)
            return fit * exp(-0.5 * (log2(60_000 / frameMs / lag / 118.0) / 0.7).let { it * it })
        }
        var best = 0.0
        var bestLag = 0.0
        var bpm = 60.0
        while (bpm <= 195.0) {
            val lag = 60_000 / bpm / frameMs
            val score = score(lag)
            if (score > best) { best = score; bestLag = lag }
            bpm += 0.25
        }
        if (best <= 0) return null

        // Many grooves have a hit every three sixteenths. That fits better than the beat, but not from bar to bar.
        fun bars(beat: Double): Double = listOf(4, 8).sumOf { n ->
            val lag = (beat * n).roundToInt()
            if (lag + 3 >= hits.size / 2) 0.0 else (-3..3).maxOf { alike(lag + it) } - base
        }
        val beat = bestLag * 4 / 3
        if (bars(beat) <= bars(bestLag)) return bestLag
        return listOf(beat, beat / 2).filter { 60_000 / frameMs / it in 60.0..195.0 }.maxByOrNull(::score) ?: bestLag
    }

    /** When every other beat is hardly there, those were the halves of a slower beat. */
    private fun realBeat(hits: FloatArray, beat: Double): Double {
        if (beat * 2 > hits.size / 64) return beat
        // In short stretches, so that a small error in the speed doesn't blur it.
        val span = (beat * 16).toInt()
        var strong = 0.0
        var weak = 0.0
        var at = 0
        while (at + span + beat * 2 < hits.size) {
            val sums = DoubleArray((beat * 2).toInt()) { p ->
                var s = 0.0
                for (k in 0 until 8) { val i = (at + p + k * 2 * beat).roundToInt(); s += max(hits[i], hits[i + 1]) }
                s
            }
            val top = sums.indices.maxByOrNull { sums[it] } ?: 0
            val other = (top + beat).roundToInt()
            strong += sums[top]
            weak += (-3..3).maxOf { sums[Math.floorMod(other + it, sums.size)] }
            at += span
        }
        return if (strong > 0 && weak / strong < 0.4 && beat * 5 in 60_000 / 165.0..60_000 / 116.0) beat * 2 else beat
    }

    /** The exact beat between two moments, and which beat starts the bar. */
    private fun grid(
        x: FloatArray, rate: Int, hits: FloatArray, low: FloatArray, frameMs: Double,
        beat: Double, fromMs: Double, toMs: Double,
    ): BeatGrid? {
        val a = (fromMs / frameMs).toInt().coerceIn(0, hits.size - 1)
        val b = (toMs / frameMs).toInt().coerceIn(0, hits.size - 1)
        val span = b - a
        val beats = (span / beat).toInt()
        if (beats < 16) return null
        // A little blur forgives players who are a few ms early or late.
        val soft = FloatArray(hits.size) { i ->
            0.25f * hits[max(0, i - 1)] + 0.5f * hits[i] + 0.25f * hits[min(hits.size - 1, i + 1)]
        }
        fun score(first: Double, every: Double): Double {
            var s = 0.0
            var n = 0
            var t = first
            while (t < b - 1) {
                val i = t.toInt()
                val r = (t - i).toFloat()
                s += soft[i] * (1 - r) + soft[i + 1] * r
                n++
                t += every
            }
            return if (n == 0) 0.0 else s / n
        }
        var best = -1.0
        var every = beat
        var first = a.toDouble()
        val fine = 1.0 / beats
        var e = beat * 0.985
        while (e <= beat * 1.015) {
            var p = 0.0
            while (p < e) {
                val s = score(a + p, e)
                if (s > best) { best = s; every = e; first = a + p }
                p += 1.0
            }
            e += fine
        }
        // Settle between the steps.
        for (step in doubleArrayOf(0.5, 0.25, 0.1)) for (dp in -2..2) for (de in -2..2) {
            val e2 = every + de * step * fine
            val p2 = first + dp * step
            if (p2 < a) continue
            val s = score(p2, e2)
            if (s > best) { best = s; every = e2; first = p2 }
        }
        var mean = 0.0
        for (i in a until b) mean += soft[i]
        mean /= span
        if (mean <= 0) return null
        val strength = (best / mean).toFloat()
        if (strength < MIN_STRENGTH) return null

        val beatMs = every * frameMs
        val firstMs = first * frameMs + FFT * 500.0 / rate + HIT_LATE_MS
        val bar = barStart(x, rate, hits, low, first, every, b, firstMs, beatMs)
        return BeatGrid(firstMs + bar * beatMs, beatMs, strength)
    }

    /** Bars start where the bass hits and the harmony changes. Returns 0 to 3 beats. */
    private fun barStart(
        x: FloatArray, rate: Int, hits: FloatArray, low: FloatArray,
        first: Double, every: Double, end: Int, firstMs: Double, beatMs: Double,
    ): Int {
        val n = ((end - 2 - first) / every).toInt()
        if (n < 12) return 0
        fun near(v: FloatArray, k: Int): Float {
            val c = (first + k * every).roundToInt()
            var m = 0f
            for (i in max(0, c - 4)..min(v.size - 1, c + 4)) m = max(m, v[i])
            return m
        }
        val bass = FloatArray(n) { near(low, it) }
        val rest = FloatArray(n) { max(0f, near(hits, it) - 0.5f * bass[it]) }
        val chords = Array(n) { chroma(x, rate, ((firstMs + (it + 0.5) * beatMs) * rate / 1000).toInt()) }
        val change = FloatArray(n) { k ->
            if (k == 0) 0f else {
                var dot = 0f
                for (i in 0 until 12) dot += chords[k][i] * chords[k - 1][i]
                1f - dot
            }
        }
        val score = DoubleArray(4)
        for ((v, w) in listOf(bass to 1.0, change to 1.5, rest to -0.4)) {
            val m = v.average()
            val sd = sqrt(v.sumOf { (it - m) * (it - m) } / n).coerceAtLeast(1e-9)
            for (c in 0 until 4) {
                var s = 0.0
                var count = 0
                for (k in c until n step 4) { s += v[k]; count++ }
                score[c] += w * (s / count - m) / sd
            }
        }
        return score.indices.maxByOrNull { score[it] } ?: 0
    }

    private val keyWindow = FloatArray(KEY_FFT) { (0.5 - 0.5 * cos(2 * PI * it / KEY_FFT)).toFloat() }

    /** How strong each of the twelve notes is around one moment; length 1. */
    private fun chroma(x: FloatArray, rate: Int, centre: Int, fft: Fft = Fft(KEY_FFT)): FloatArray {
        val from = centre - KEY_FFT / 2
        for (i in 0 until KEY_FFT) {
            fft.re[i] = if (from + i in x.indices) x[from + i] * keyWindow[i] else 0f
            fft.im[i] = 0f
        }
        fft.run()
        val out = FloatArray(12)
        val hz = rate.toDouble() / KEY_FFT
        val lo = (100 / hz).toInt()
        val hi = min(KEY_FFT / 2 - 2, (2000 / hz).toInt())
        fun p(b: Int) = fft.re[b] * fft.re[b] + fft.im[b] * fft.im[b]
        for (b in lo..hi) {
            val c = p(b)
            val l = p(b - 1)
            val r = p(b + 1)
            if (c < l || c <= r || c <= 0f) continue
            // The true pitch lies between the bins.
            val la = ln(l + 1e-12f); val lc = ln(c + 1e-12f); val lr = ln(r + 1e-12f)
            val shift = (0.5f * (la - lr) / (la - 2 * lc + lr)).coerceIn(-0.5f, 0.5f)
            val note = 69 + 12 * log2((b + shift) * hz / 440)
            val whole = note.roundToInt()
            val off = abs(note - whole)
            out[Math.floorMod(whole, 12)] += (sqrt(sqrt(c)) * (1 - off)).toFloat()
        }
        val len = sqrt(out.sumOf { (it * it).toDouble() }).toFloat()
        if (len > 0) for (i in out.indices) out[i] /= len
        return out
    }

    // How well each step of the scale fits a key (Krumhansl and Kessler's listening tests).
    private val major = doubleArrayOf(6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88)
    private val minor = doubleArrayOf(6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17)

    private fun key(x: FloatArray, rate: Int, fromMs: Double, toMs: Double): Pair<Int, Boolean>? {
        val sum = DoubleArray(12)
        val fft = Fft(KEY_FFT)
        var at = (fromMs * rate / 1000).toInt() + KEY_FFT / 2
        val end = (toMs * rate / 1000).toInt() - KEY_FFT / 2
        while (at < end) {
            val c = chroma(x, rate, at, fft)
            for (i in 0 until 12) sum[i] += c[i]
            at += KEY_FFT
        }
        if (sum.sum() <= 0) return null
        fun fit(profile: DoubleArray, tonic: Int): Double {
            val ms = sum.average()
            val mp = profile.average()
            var a = 0.0; var b = 0.0; var c = 0.0
            for (i in 0 until 12) {
                val s = sum[(i + tonic) % 12] - ms
                val p = profile[i] - mp
                a += s * p; b += s * s; c += p * p
            }
            return a / sqrt(b * c + 1e-12)
        }
        val best = (0 until 24).maxByOrNull { fit(if (it < 12) major else minor, it % 12) } ?: return null
        if (fit(if (best < 12) major else minor, best % 12) < 0.35) return null
        return best % 12 to (best >= 12)
    }

    private fun percentile(v: FloatArray, p: Float): Float {
        val s = v.sortedArray()
        return s[((s.size - 1) * p).roundToInt()]
    }

    /** In place, length a power of two. */
    private class Fft(val n: Int) {
        val re = FloatArray(n)
        val im = FloatArray(n)
        private val c = FloatArray(n / 2) { cos(2 * PI * it / n).toFloat() }
        private val s = FloatArray(n / 2) { -sin(2 * PI * it / n).toFloat() }

        fun run() {
            var j = 0
            for (i in 1 until n) {
                var bit = n shr 1
                while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
                j = j or bit
                if (i < j) {
                    val r = re[i]; re[i] = re[j]; re[j] = r
                    val m = im[i]; im[i] = im[j]; im[j] = m
                }
            }
            var len = 2
            while (len <= n) {
                val half = len / 2
                val step = n / len
                var i = 0
                while (i < n) {
                    var k = 0
                    for (a in i until i + half) {
                        val b = a + half
                        val vr = re[b] * c[k] - im[b] * s[k]
                        val vi = re[b] * s[k] + im[b] * c[k]
                        re[b] = re[a] - vr; im[b] = im[a] - vi
                        re[a] += vr; im[a] += vi
                        k += step
                    }
                    i += len
                }
                len = len shl 1
            }
        }
    }
}
