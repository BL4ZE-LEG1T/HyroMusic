package hyro.music.desktop.ui.components

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.theme.Space
import hyro.music.desktop.ui.Edges
import hyro.music.desktop.ui.LocalApp
import hyro.music.desktop.ui.LocalPageEdges
import hyro.music.desktop.ui.LocalWindowEdges
import hyro.music.desktop.ui.ScrollWatcher
import hyro.music.desktop.ui.shell.PillSpace
import kotlinx.coroutines.flow.collectLatest

/** Something being fetched: null while loading, then a success or a failure that can be retried. */
class Load<T>(val state: Result<T>?, val retry: () -> Unit, val update: (T) -> Unit)

@Composable
fun <T> rememberLoad(key: Any?, fetch: suspend () -> Result<T>): Load<T> {
    var attempt by remember(key) { mutableIntStateOf(0) }
    var state by remember(key) { mutableStateOf<Result<T>?>(null) }
    LaunchedEffect(key, attempt) { state = fetch() }
    return Load(state, retry = { state = null; attempt++ }, update = { state = Result.success(it) })
}

/** Space between the floating panels and what is on the page. */
val PageMargin = 28.dp

/**
 * The scrolling body of every screen, as wide as the window so rows of covers can slide under the
 * sidebar. [content] gets the width that is clear of the sidebar and side panel; on ultrawide
 * windows that stops growing at 2000dp and stays centered. [title] is the large one at the top.
 * [name] is what the bar above shows once that has scrolled away. Scrolling also tells the floating
 * player when to shrink. [top] leaves room for a page's own fixed header. [actions] are round
 * buttons that stay at the top right.
 */
@Composable
fun Page(
    title: String? = null,
    name: String = title.orEmpty(),
    top: Dp = 68.dp,
    actions: @Composable RowScope.() -> Unit = {},
    content: LazyListScope.(width: Dp) -> Unit,
) {
    val sides = LocalWindowEdges.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val clear = maxWidth - sides.start - sides.end - PageMargin * 2
        val spare = ((clear - 2000.dp) / 2).coerceAtLeast(0.dp)
        val edges = Edges(sides.start + PageMargin + spare, sides.end + PageMargin + spare)
        val width = maxWidth - edges.start - edges.end
        val list = rememberLazyListState()
        ReportScrolling(list)
        ReportTitle(list, title, name, actions)
        CompositionLocalProvider(LocalPageEdges provides edges) {
            LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(edges.start, top, edges.end, PillSpace)) {
                if (title != null) item("title") { PageTitle(title) }
                content(width)
            }
        }
        VerticalScrollbar(
            rememberScrollbarAdapter(list),
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = sides.end + 2.dp, top = 44.dp, bottom = Space.s),
        )
    }
}

@Composable
fun PageTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(bottom = Space.l), style = HyroTheme.type.largeTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
private fun ReportTitle(list: LazyListState, title: String?, name: String, actions: @Composable RowScope.() -> Unit) {
    val page = LocalApp.current.page
    val latest by rememberUpdatedState(actions)
    val height = with(LocalDensity.current) { 40.dp.toPx() }
    LaunchedEffect(list, name) {
        page.name = name
        page.actions = { latest() }
        snapshotFlow { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }.collect { (index, offset) ->
            page.scrolled = index > 0 || offset > 8
            page.titleGone = index > 0 || (title != null && offset > height)
        }
    }
}

@Composable
private fun ReportScrolling(list: LazyListState) {
    val app = LocalApp.current
    val threshold = with(LocalDensity.current) { 24.dp.roundToPx() }
    LaunchedEffect(list) {
        app.pill.scrolledAway = false
        app.pill.scrollPage = { list.dispatchRawDelta(it) }
        val watcher = ScrollWatcher(threshold, list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        // Reads the position at most once per frame, however many wheel events arrive.
        snapshotFlow { Triple(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset, list.isScrollInProgress) }
            .collect { (index, offset, scrolling) -> app.pill.scrolledAway = watcher.moveTo(index, offset, scrolling) }
    }
    val watched = app.pillShown && app.showsGlass
    LaunchedEffect(list, watched) {
        if (watched) snapshotFlow { list.isScrollInProgress }.collectLatest { scrolling ->
            var last = 0L
            while (scrolling) withFrameNanos { now ->
                if (last != 0L && app.glass.onScrollFrame((now - last) / 1e6f)) app.say("Scrolling is slow here. You can turn off Glass effects in Settings.")
                last = now
            }
        }
    }
}

/** Widens rows by their own inner padding, so covers line up with the headings above them. */
fun Modifier.bleed(by: Dp = 8.dp): Modifier = layout { measurable, constraints ->
    val extra = by.roundToPx()
    val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = constraints.maxWidth + extra * 2))
    layout(placeable.width - extra * 2, placeable.height) { placeable.place(-extra, 0) }
}

/** Runs [load] when the end of a list scrolls into view. */
fun LazyListScope.loadMore(token: String?, load: suspend () -> Unit) {
    if (token == null) return
    item("more/$token") {
        LaunchedEffect(token) { load() }
        RowsSkeleton(1)
    }
}

@Composable
fun LoadFailed(what: String, onRetry: () -> Unit) {
    Box(Modifier.fillMaxWidth(), Alignment.Center) {
        Message(HyroIcons.Alert, "Couldn't load $what", "Check your internet connection, then try again.", action = "Try again", onAction = onRetry)
    }
}

/** Lets a row touch both window edges. Its content starts at [LocalPageEdges] again. */
@Composable
fun Modifier.toWindowEdges(): Modifier {
    val edges = LocalPageEdges.current
    return layout { measurable, constraints ->
        val start = edges.start.roundToPx()
        val width = constraints.maxWidth + start + edges.end.roundToPx()
        val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
        layout(constraints.maxWidth, placeable.height) { placeable.place(-start, 0) }
    }
}
