package hyro.music.bish4l.playback

import androidx.media3.common.C

/** The places in the queue of the next [limit] songs after [current], in the order they will play. */
internal fun upcomingIndices(current: Int, limit: Int, next: (Int) -> Int): List<Int> =
    generateSequence(next(current), next)
        .takeWhile { it != C.INDEX_UNSET }
        .take(limit.coerceAtLeast(0))
        .toList()
