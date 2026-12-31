package hyro.music.bish4l.playback

import hyro.music.bish4l.models.MediaMetadata
import hyro.music.bish4l.playback.mix.MixLines
import hyro.music.bish4l.playback.mix.MixPlan

/** What the player tells of the mix that comes next, for its overview. */
data class MixOutlook(
    val state: State = State.OFF,
    val first: MediaMetadata? = null,
    val second: MediaMetadata? = null,
    /** How many of the two songs are read. */
    val songsRead: Int = 0,
    val plan: MixPlan? = null,
    val lines: MixLines? = null,
) {
    enum class State {
        /** Songs are not mixed at all. */
        OFF,
        /** In a room, or on another device: songs change there. */
        ELSEWHERE,
        REPEATS_ONE,
        NO_NEXT,
        /** Two songs of an album, with no gap between them. */
        ALBUM,
        /** The next look at both songs is about to come. */
        LOOKING,
        NOT_READ,
        /** There isn't enough left of the song. */
        TOO_LATE,
        PLANNED,
        RUNNING,
    }

    /** Whether this already tells how [to] goes on, so that a new look at the same two songs doesn't blank the overview. */
    fun covers(to: MixOutlook): Boolean =
        first?.id == to.first?.id && second?.id == to.second?.id && state in listOf(State.NOT_READ, State.TOO_LATE, State.PLANNED)
}
