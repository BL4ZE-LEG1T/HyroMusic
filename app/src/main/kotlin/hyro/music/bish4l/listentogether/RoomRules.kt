package hyro.music.bish4l.listentogether

import hyro.music.link.together.RoomPlayback
import hyro.music.link.together.RoomTrack
import kotlinx.serialization.json.Json

/** Why the music is paused on this phone while the room plays on. Never sent to the room. */
enum class LocalPause {
    /** Headphones unplugged or Bluetooth gone: silent until the person presses play. */
    HEADPHONES,

    /** A phone call or alarm: carries on by itself when that is over. */
    CALL,

    /** Another app took over the sound for good. */
    OTHER_SOUND,
    SLEEP_TIMER,

    /** "Pause when muted" is on and the volume is at zero. */
    MUTED,

    /** Someone who can't control the room pressed pause. */
    PERSON,
}

/**
 * Song ends, handled once each. The room numbers its playback states: a song's end belongs to the
 * state it was playing in, and is over when a newer state arrives. Until then the player waits,
 * and the host moves the room on exactly once.
 */
internal class SongEnds {
    private var endedIn = -1
    private var movedOnFrom = -1
    var endedAtMs = 0L
        private set

    fun ended(seq: Int, nowMs: Long) {
        if (endedIn == seq) return
        endedIn = seq
        endedAtMs = nowMs
    }

    /** The song of state [seq] is over and nothing newer has come. */
    fun waiting(seq: Int): Boolean = endedIn == seq

    /** True the first time only: moving on twice would skip a song. */
    fun moveOnFrom(seq: Int): Boolean {
        if (movedOnFrom == seq) return false
        movedOnFrom = seq
        return true
    }

    fun clear() {
        endedIn = -1
        movedOnFrom = -1
        endedAtMs = 0
    }
}

/** What the server accepts, and how to stay within it. */
internal object RoomLimits {
    /** Songs that may wait after the current one (maxUpcoming in the server's model.ts). */
    const val UPCOMING = 25

    /** Songs already played that go along with a new queue, for "previous". */
    const val BEFORE = 5

    /** The server silently drops messages over 16 * 1024 characters; this leaves plenty of room. */
    const val MESSAGE_CHARS = 12_000

    private val json = Json { explicitNulls = false }

    fun encode(track: RoomTrack): String = json.encodeToString(RoomTrack.serializer(), track)

    /** The same song, without anything the server would cut off anyway. */
    fun tidy(track: RoomTrack): RoomTrack = track.copy(
        title = track.title.take(300),
        artist = track.artist.take(300),
        thumbnailUrl = track.thumbnailUrl?.takeIf { it.startsWith("https://") && it.length <= 1_000 },
    )

    private fun size(track: RoomTrack) = encode(track).length + 1

    /** [tracks] in order, in groups that each fit in one message. */
    fun chunks(tracks: List<RoomTrack>): List<List<RoomTrack>> {
        val out = ArrayList<List<RoomTrack>>()
        var group = ArrayList<RoomTrack>()
        var used = 0
        for (track in tracks) {
            val size = size(track)
            if (group.isNotEmpty() && used + size > MESSAGE_CHARS) {
                out += group
                group = ArrayList()
                used = 0
            }
            group += track
            used += size
        }
        if (group.isNotEmpty()) out += group
        return out
    }

    /** Songs waiting after the current one. */
    fun upcoming(playback: RoomPlayback, queueSize: Int): Int {
        val length = maxOf(playback.queueLength, queueSize)
        return if (playback.queueIndex >= 0) (length - 1 - playback.queueIndex).coerceAtLeast(0) else length
    }

    /**
     * A new queue around [start]: [first] goes in the message that replaces the queue, with the
     * song to play at [index]; [rest] is added after it. Songs beyond the server's limit are left
     * out ([skipped]).
     */
    class NewQueue(val first: List<RoomTrack>, val index: Int, val rest: List<RoomTrack>, val skipped: Int)

    fun newQueue(tracks: List<RoomTrack>, start: Int): NewQueue {
        val at = start.coerceIn(tracks.indices)
        val before = tracks.subList((at - BEFORE).coerceAtLeast(0), at)
        val waiting = tracks.drop(at + 1)
        val upcoming = waiting.take(UPCOMING)
        val first = ArrayList(before)
        first += tracks[at]
        var used = first.sumOf(::size)
        // While an older song is still current, the server keeps only this many of a new queue.
        var taken = 0
        while (taken < upcoming.size && first.size < 1 + UPCOMING && used + size(upcoming[taken]) <= MESSAGE_CHARS) {
            used += size(upcoming[taken])
            first += upcoming[taken++]
        }
        return NewQueue(first, before.size, upcoming.drop(taken), waiting.size - upcoming.size)
    }
}
