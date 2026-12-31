package hyro.music.bish4l.playback

/**
 * Which song [MixSongs] reads next. First the two of the next mix, then the few that come after them,
 * and then the rest of a playlist, which costs too much data for anything but free Wi-Fi.
 */
internal class SongsToRead(private val now: () -> Long = System::currentTimeMillis) {
    enum class Kind { SOON, AHEAD, LATER }

    private var soon = emptyList<String>()
    private val ahead = LinkedHashMap<String, List<String>>()
    private val later = LinkedHashMap<String, List<String>>()
    private val done = HashSet<String>()
    private val failed = HashMap<String, Pair<Int, Long>>()
    private var failuresInARow = 0

    val isEmpty get() = soon.isEmpty() && ahead.values.all { it.isEmpty() } && later.values.all { it.isEmpty() }

    fun soon(ids: List<String>) { soon = ids.distinct() }

    /** An empty list stops what [who] asked for. */
    fun ahead(who: String, ids: List<String>) = put(ahead, who, ids)
    fun later(who: String, ids: List<String>) = put(later, who, ids)

    private fun put(to: MutableMap<String, List<String>>, who: String, ids: List<String>) {
        if (to[who].orEmpty() != ids) failuresInARow = 0
        to[who] = ids
    }

    fun clear() { soon = emptyList(); ahead.clear(); later.clear() }

    fun read(id: String) { done += id; failed -= id; failuresInARow = 0 }

    fun failed(id: String) {
        failed[id] = ((failed[id]?.first ?: 0) + 1) to now()
        failuresInARow++
    }

    /** Whether a song of the next mix waits. */
    fun isUrgent() = soon.any(::open)

    fun next(mayReadAhead: () -> Boolean, mayReadAll: () -> Boolean): Pair<String, Kind>? {
        soon.firstOrNull(::open)?.let { return it to Kind.SOON }
        if (failuresInARow >= 3) return null
        ahead.values.firstNotNullOfOrNull { it.firstOrNull(::open) }?.let { if (mayReadAhead()) return it to Kind.AHEAD }
        later.values.firstNotNullOfOrNull { ids -> ids.firstOrNull { it !in done && it !in failed } }?.let { if (mayReadAll()) return it to Kind.LATER }
        return null
    }

    private fun open(id: String): Boolean {
        if (id in done) return false
        val (times, at) = failed[id] ?: return true
        return times < 3 && now() - at > 30_000L * times
    }
}
