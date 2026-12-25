package hyro.music.desktop.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import hyro.music.desktop.data.Collection
import hyro.music.desktop.data.Library
import hyro.music.desktop.data.Section
import hyro.music.desktop.theme.Space
import hyro.music.desktop.ui.AppState
import hyro.music.desktop.ui.LocalApp
import hyro.music.desktop.ui.Route
import hyro.music.desktop.ui.components.Load
import hyro.music.desktop.ui.components.LoadFailed
import hyro.music.desktop.ui.components.Page
import hyro.music.desktop.ui.components.SectionHeader
import hyro.music.desktop.ui.components.ShelfSkeleton
import hyro.music.desktop.ui.components.SongColumns
import hyro.music.desktop.ui.components.bleed
import hyro.music.desktop.ui.components.loadMore
import hyro.music.desktop.ui.components.rememberLoad
import hyro.music.desktop.ui.components.shelf
import hyro.music.desktop.ui.components.songColumns
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** The artists you like and play most, best first. A like counts as much as three plays. */
internal fun Library.topArtists(count: Int): List<String> {
    val score = HashMap<String, Int>()
    liked.forEach { t -> t.artists.firstOrNull()?.id?.let { score.merge(it, 3, Int::plus) } }
    recent.forEach { t -> t.artists.firstOrNull()?.id?.let { score.merge(it, 1, Int::plus) } }
    return score.entries.sortedByDescending { it.value }.take(count).map { it.key }
}

/** Their pictures come from the artist pages, which are then ready when you open one. */
@Composable
internal fun rememberTopArtists(app: AppState): Load<List<Collection>> {
    // Fixed while the page is open.
    val favorites = remember { app.store.library.topArtists(12) }
    return rememberLoad(favorites) {
        val found = coroutineScope { favorites.map { async { app.repo.artist(it).getOrNull()?.item } }.awaitAll() }
        Result.success(found.filterNotNull().distinctBy { it.title })
    }
}

@Composable
fun HomeScreen() {
    val app = LocalApp.current
    val feed = rememberLoad("home") { app.repo.home(null) }
    val explore = rememberLoad("explore") { app.repo.explore() }
    // Fixed while the page is open, so nothing reshuffles with every song you play.
    val recent = remember { app.store.library.recent.take(9) }
    val artists = rememberTopArtists(app)

    Page("Home") { width ->
        val state = feed.state
        val sections = state?.getOrNull()?.sections.orEmpty()
        // The feed leads, so the page opens with large covers.
        sections.firstOrNull()?.let { shelf(it, width, "section 0") }
        if (state == null) item("loading") { ShelfSkeleton(width) }
        if (recent.isNotEmpty()) {
            item("recent") {
                Column(Modifier.padding(bottom = Space.xl)) {
                    SectionHeader("Keep listening", onOpen = { app.go(Route.History) })
                    // Whole rows only, so no song sits alone on the last one.
                    val columns = songColumns(width)
                    val shown = if (recent.size > columns) recent.take(recent.size / columns * columns) else recent
                    SongColumns(shown, width, Modifier.bleed()) { app.player.play(recent, it) }
                }
            }
        }
        artists.state?.getOrNull()?.takeIf { it.size > 2 }?.let { found: List<Collection> ->
            shelf(Section("Your top artists", found), width, "artists")
        }
        explore.state?.getOrNull()?.let { shelf(Section("New releases", it.newReleases), width, "new", onOpen = { app.go(Route.New) }) }
        when {
            state == null -> items(2) { ShelfSkeleton(width) }
            state.isFailure -> item("failed") { LoadFailed("your music", feed.retry) }
            else -> {
                sections.drop(1).forEachIndexed { i, section -> shelf(section, width, "section ${i + 1}") }
                val home = state.getOrThrow()
                loadMore(home.continuation) { feed.update(app.repo.extendHome(null, home)) }
            }
        }
    }
}
