package hyro.music.desktop.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import hyro.music.desktop.data.RepeatMode
import hyro.music.desktop.data.Track
import kotlin.random.Random

/** One place in the queue. [uid] stays unique when the same song is queued twice. */
data class QueueEntry(val uid: Long, val track: Track)

/** What plays and in which order. Holds no audio, so it can be tested on its own. */
class PlayQueue(private val random: Random = Random.Default) {
    var entries by mutableStateOf<List<QueueEntry>>(emptyList())
        private set
    var index by mutableIntStateOf(-1)
        private set
    var shuffle by mutableStateOf(false)
        private set
    var repeat by mutableStateOf(RepeatMode.OFF)

    /** The order before shuffling, so turning shuffle off restores it. */
    private var ordered: List<QueueEntry> = emptyList()
    private var nextUid = 0L

    val current: Track? get() = entries.getOrNull(index)?.track
    val upNext: List<QueueEntry> get() = entries.drop(index + 1)
    val isLast: Boolean get() = index == entries.lastIndex

    private fun wrap(tracks: List<Track>) = tracks.map { QueueEntry(nextUid++, it) }

    fun set(tracks: List<Track>, start: Int) {
        ordered = wrap(tracks)
        entries = ordered
        index = if (tracks.isEmpty()) -1 else start.coerceIn(tracks.indices)
        if (shuffle && index >= 0) {
            val first = ordered[index]
            entries = listOf(first) + (ordered - first).shuffled(random)
            index = 0
        }
    }

    /** Exactly these songs in this order, as a Listen Together room holds them: never shuffled. */
    fun replace(tracks: List<Track>, start: Int) {
        ordered = wrap(tracks)
        entries = ordered
        index = if (tracks.isEmpty()) -1 else start.coerceIn(tracks.indices)
    }

    fun shuffleTo(on: Boolean) {
        if (on == shuffle) return
        shuffle = on
        val now = entries.getOrNull(index) ?: return
        if (on) {
            ordered = entries
            entries = entries.take(index + 1) + entries.drop(index + 1).shuffled(random)
        } else {
            entries = ordered
            index = ordered.indexOf(now)
        }
    }

    fun insertNext(tracks: List<Track>) {
        val new = wrap(tracks)
        val now = entries.getOrNull(index)
        entries = entries.take(index + 1) + new + entries.drop(index + 1)
        val at = ordered.indexOf(now) + 1
        ordered = ordered.take(at) + new + ordered.drop(at)
    }

    fun append(tracks: List<Track>) {
        val new = wrap(tracks)
        entries = entries + new
        ordered = ordered + new
    }

    /** Removes an upcoming or past entry. The song that is playing stays. */
    fun remove(uid: Long) {
        val at = entries.indexOfFirst { it.uid == uid }
        if (at < 0 || at == index) return
        entries = entries.filter { it.uid != uid }
        ordered = ordered.filter { it.uid != uid }
        if (at < index) index--
    }

    fun clearUpNext() {
        val keep = entries.take(index + 1)
        entries = keep
        ordered = ordered.filter { it in keep }
    }

    fun jumpTo(uid: Long): Boolean {
        val at = entries.indexOfFirst { it.uid == uid }
        if (at < 0) return false
        index = at
        return true
    }

    /** Moves on. [auto] means the song ended by itself, which is when repeat-one applies. */
    fun advance(auto: Boolean): Boolean = when {
        index < 0 -> false
        auto && repeat == RepeatMode.ONE -> true
        index < entries.lastIndex -> { index++; true }
        repeat == RepeatMode.ALL -> { index = 0; true }
        else -> false
    }

    fun back(): Boolean = when {
        index > 0 -> { index--; true }
        repeat == RepeatMode.ALL && entries.size > 1 -> { index = entries.lastIndex; true }
        else -> false
    }
}
