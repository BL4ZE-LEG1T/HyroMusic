package hyro.music.bish4l.playback.mix

import kotlin.random.Random

/** The order of a shuffled queue while Mix is on: still by chance, but songs that go well together come together. */
object MixOrder {
    /** So many songs are drawn for each place; the one that fits best gets it. */
    private const val CANDIDATES = 4

    /**
     * @param songs the song at each place of the queue
     * @param places the places to put in order
     * @param first the song that plays already comes first; null when it is not one of [places]
     * @param after who comes before the first of [places], if not [first]
     * @param own pairs with a mix made by hand: they stay together, in their order
     * @param shapes what is known of the songs
     */
    fun shuffled(
        songs: List<String>, places: List<Int>, first: Int?, own: Set<Pair<String, String>>,
        shapes: Map<String, SongShape>, after: Int? = null, random: Random = Random.Default,
    ): List<Int> {
        val rest = chains(songs, places, first, own, random).toMutableList()
        val out = ArrayList<Int>(places.size)
        if (first != null) rest.indexOfFirst { it.first() == first }.let { out += rest.removeAt(it) }
        rest.shuffle(random)
        while (rest.isNotEmpty()) {
            val last = (out.lastOrNull() ?: after)?.let { shapes[songs[it]] }
            val next = (0 until minOf(CANDIDATES, rest.size)).minBy { misfit(last, shapes[songs[rest[it].first()]]) }
            out += rest.removeAt(next)
        }
        return out
    }

    /** Songs that must follow each other, in rows; most rows are one song long. */
    private fun chains(songs: List<String>, places: List<Int>, first: Int?, own: Set<Pair<String, String>>, random: Random): List<List<Int>> {
        val next = HashMap<Int, Int>()
        val before = HashMap<Int, Int>()
        val placesOf = places.groupBy { songs[it] }
        // By chance which one counts when a song has mixes into several others.
        for ((a, b) in own.shuffled(random)) {
            val from = placesOf[a]?.firstOrNull { it !in next } ?: continue
            val to = placesOf[b]?.firstOrNull { it !in before && it != first && it != from } ?: continue
            // No rings: they have no start.
            var end = to
            while (true) end = next[end] ?: break
            if (end == from) continue
            next[from] = to; before[to] = from
        }
        return places.filter { it !in before }.map { start -> generateSequence(start) { next[it] }.toList() }
    }

    /** How badly [new] follows [old]; 0 is best. Songs not read yet are neither good nor bad. */
    private fun misfit(old: SongShape?, new: SongShape?): Int {
        if (old == null || new == null) return 2
        val a = old.tail
        val b = new.head
        val match = (if (a != null && b != null) MixPlanner.speedToMatch(a, b) else null) ?: return 4
        return (if (MixPlanner.shared(match).first == 1.0) 0 else 1) + if (MixPlanner.keysFit(old, new)) 0 else 2
    }
}
