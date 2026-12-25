package hyro.music.bish4l.ui.utils

import androidx.compose.runtime.saveable.Saver

/**
 * Keeps the home page steady while more of it loads. What the listener has scrolled past stays where
 * it was; everything else follows in the order the page wants, so new sections only appear below.
 */
class HomeOrder(private var shown: List<String> = emptyList(), seen: Collection<String> = emptyList()) {
    private val seen = seen.toMutableSet()

    fun saw(ids: Collection<String>) {
        seen += ids
    }

    /** The page starts over, as after pulling down to refresh. */
    fun forget() {
        seen.clear()
    }

    fun arrange(wanted: List<String>): List<String> {
        val passed = shown.take(shown.indexOfLast { it in seen } + 1).filter { it in wanted }
        shown = passed + (wanted - passed.toSet())
        return shown
    }

    companion object {
        val Saver = Saver<HomeOrder, List<ArrayList<String>>>(
            save = { listOf(ArrayList(it.shown), ArrayList(it.seen)) },
            restore = { HomeOrder(it[0], it[1]) },
        )
    }
}
