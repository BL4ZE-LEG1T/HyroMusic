package hyro.music.bish4l.playback

import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Timeline

/** The places in the queue of the next [limit] songs after [current], in the order they will play. */
internal fun upcomingIndices(current: Int, limit: Int, next: (Int) -> Int): List<Int> =
    generateSequence(next(current), next)
        .takeWhile { it != C.INDEX_UNSET }
        .take(limit.coerceAtLeast(0))
        .toList()

/** The places in [timeline] of the next [limit] songs after [current]; the end of the queue is the end. */
internal fun upcomingIndices(timeline: Timeline, current: Int, limit: Int, shuffled: Boolean): List<Int> {
    // An empty timeline still names a next place, and asking the player for that song crashes.
    if (timeline.isEmpty) return emptyList()
    return upcomingIndices(current, limit) { timeline.getNextWindowIndex(it, Player.REPEAT_MODE_OFF, shuffled) }
}
