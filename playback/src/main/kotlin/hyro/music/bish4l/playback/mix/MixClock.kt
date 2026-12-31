package hyro.music.bish4l.playback.mix

/**
 * Says when a sound that was handed to the phone is heard. The player asks the phone about a hundred
 * times a second how far it has got; one answer can be off by a few ms, the middle of many is not.
 */
class MixClock {
    private val gap = LongArray(SIZE)
    private var count = 0
    private var first = 0L
    private var last = 0L

    fun clear() { count = 0 }

    /** At [now] on the phone's clock, [played] of the sound had been heard. Both in microseconds. */
    fun add(played: Long, now: Long) {
        val g = now - played
        // Paused, stuck, or played on after a pause: what was measured before no longer holds.
        if (count > 0 && (now - last > 400_000 || kotlin.math.abs(g - middle()) > 60_000)) count = 0
        if (count == 0) first = now
        gap[count % SIZE] = g
        count++
        last = now
    }

    /** When [played] is or was heard, or null while there is too little to go by. */
    fun heardAt(played: Long): Long? = if (count >= 30 && last - first >= 1_000_000) played + middle() else null

    private fun middle(): Long {
        val n = minOf(count, SIZE)
        return gap.copyOf(n).also { it.sort() }[n / 2]
    }

    private companion object { const val SIZE = 101 }
}
