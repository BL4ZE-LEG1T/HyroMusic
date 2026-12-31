package hyro.music.bish4l.playback

/**
 * YouTube hands out the link of a song through several sources, and now and then one of them gives links
 * that are refused right away. Such a source is asked last for that song for a while: asked first, it
 * would only give the next link that doesn't work.
 */
object RefusedSources {
    /** A link refused later than this has more likely run out, or the phone has changed networks. */
    private const val NEW_LINK_MS = 5 * 60 * 1000L
    private const val LAST_FOR_MS = 10 * 60 * 1000L
    private const val LINKS_KEPT = 200

    private class Link(val videoId: String, val source: String, val since: Long)

    private val links = object : LinkedHashMap<String, Link>() {
        override fun removeEldestEntry(eldest: Map.Entry<String, Link>) = size > LINKS_KEPT
    }

    /** Song and source, and when the source was refused. */
    private val refusals = HashMap<Pair<String, String>, Long>()

    /** [source] gave this [link] for a song. */
    @Synchronized
    fun served(link: String, videoId: String, source: String, now: Long = System.currentTimeMillis()) {
        links[link] = Link(videoId, source, now)
    }

    /** YouTube refused [link]. True when another source is asked first from now on. */
    @Synchronized
    fun refused(link: String, now: Long = System.currentTimeMillis()): Boolean {
        val from = links.remove(link) ?: return false
        if (now - from.since > NEW_LINK_MS) return false
        refusals.values.removeAll { now - it >= LAST_FOR_MS }
        return refusals.put(from.videoId to from.source, now) == null
    }

    /** [sources] in the order to ask them for a song. None is left out. */
    @Synchronized
    fun <T> order(videoId: String, sources: List<T>, now: Long = System.currentTimeMillis(), name: (T) -> String): List<T> =
        sources.sortedBy { source -> refusals[videoId to name(source)]?.let { now - it < LAST_FOR_MS } == true }
}
