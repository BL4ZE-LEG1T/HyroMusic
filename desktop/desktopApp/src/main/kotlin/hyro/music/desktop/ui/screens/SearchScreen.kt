package hyro.music.desktop.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hyro.music.desktop.data.Collection
import hyro.music.desktop.data.Kind
import hyro.music.desktop.data.Media
import hyro.music.desktop.data.Mood
import hyro.music.desktop.data.ResultPage
import hyro.music.desktop.data.SearchTab
import hyro.music.desktop.data.Section
import hyro.music.desktop.data.Track
import hyro.music.desktop.theme.Corner
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.theme.IconSize
import hyro.music.desktop.theme.Space
import hyro.music.desktop.ui.AppState
import hyro.music.desktop.ui.LocalApp
import hyro.music.desktop.ui.LocalWindowEdges
import hyro.music.desktop.ui.Route
import hyro.music.desktop.ui.components.Art
import hyro.music.desktop.ui.components.CellRow
import hyro.music.desktop.ui.components.Chip
import hyro.music.desktop.ui.components.Glyph
import hyro.music.desktop.ui.components.HyroIcons
import hyro.music.desktop.ui.components.IconBtn
import hyro.music.desktop.ui.components.Load
import hyro.music.desktop.ui.components.LoadFailed
import hyro.music.desktop.ui.components.Message
import hyro.music.desktop.ui.components.Page
import hyro.music.desktop.ui.components.PageMargin
import hyro.music.desktop.ui.components.PlayButton
import hyro.music.desktop.ui.components.RowsSkeleton
import hyro.music.desktop.ui.components.SectionHeader
import hyro.music.desktop.ui.components.Segmented
import hyro.music.desktop.ui.components.ShelfSkeleton
import hyro.music.desktop.ui.components.TextBtn
import hyro.music.desktop.ui.components.TextInput
import hyro.music.desktop.ui.components.TrackRow
import hyro.music.desktop.ui.components.bleed
import hyro.music.desktop.ui.components.cardGrid
import hyro.music.desktop.ui.components.columnsFor
import hyro.music.desktop.ui.components.contextMenu
import hyro.music.desktop.ui.components.fallbackIcon
import hyro.music.desktop.ui.components.frostedBar
import hyro.music.desktop.ui.components.loadMore
import hyro.music.desktop.ui.components.pressScale
import hyro.music.desktop.ui.components.rememberLoad
import hyro.music.desktop.ui.components.shelf
import hyro.music.desktop.ui.components.tap
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

@Composable
fun SearchScreen() {
    val app = LocalApp.current
    val typed = app.query.text.trim()
    // Waits for a short pause in typing before asking the server.
    var query by remember { mutableStateOf(typed) }
    LaunchedEffect(typed) {
        if (typed.isNotEmpty()) delay(300)
        query = typed
    }
    Box(Modifier.fillMaxSize()) {
        if (query.isEmpty()) Browse(app) else Results(app, query)
        SearchHeader(app, tabs = query.isNotEmpty())
    }
}

private val SearchHeaderHeight = 68.dp + 41.dp + Space.m + 40.dp + Space.l
private val TabsHeight = 36.dp + Space.m

/** Stays in place while results scroll under it, so the field keeps its focus. */
@Composable
private fun SearchHeader(app: AppState, tabs: Boolean) {
    val c = HyroTheme.colors
    val sides = LocalWindowEdges.current
    val shade = animateFloatAsState(if (app.page.scrolled) 1f else 0f, HyroTheme.motion.fast())
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(app.wantsSearch) {
        if (app.wantsSearch) app.searchFocus.requestFocus()
        app.wantsSearch = false
    }
    Box(Modifier.fillMaxWidth().height(SearchHeaderHeight + if (tabs) TabsHeight else 0.dp)) {
        // Gradients are slow to draw without a graphics card, so the shade is plain there.
        if (app.glass.noGpu) Box(Modifier.fillMaxSize().graphicsLayer { alpha = shade.value }.background(c.base))
        else Box(Modifier.fillMaxSize().frostedBar(app.showsGlass, c, 18.dp) { shade.value })
        Column(Modifier.padding(start = sides.start + PageMargin, end = sides.end + PageMargin, top = 68.dp), Arrangement.spacedBy(Space.m)) {
            Text("Search", style = HyroTheme.type.largeTitle)
            Row(
                Modifier.fillMaxWidth().widthIn(max = 640.dp).height(40.dp).onGloballyPositioned { app.searchField = it }
                    .background(c.raised, Corner.control).border(2.dp, if (focused) c.textPrimary else Color.Transparent, Corner.control)
                    .padding(start = Space.sm, end = Space.xs),
                Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
            ) {
                Glyph(HyroIcons.Search, c.textSecondary, 18.dp)
                TextInput(
                    app.query, app::search, "Songs, albums, artists",
                    Modifier.weight(1f).focusRequester(app.searchFocus).onPreviewKeyEvent {
                        if (it.key != Key.Enter || it.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        app.store.addSearch(app.query.text)
                        true
                    },
                    onFocus = { focused = it },
                )
                if (app.query.text.isNotEmpty()) {
                    IconBtn(HyroIcons.Close, "Clear search", { app.search(TextFieldValue()) }, size = 30.dp, iconSize = IconSize.small)
                }
            }
            if (tabs) Segmented(SearchTab.entries, app.searchTab, SearchTab::label, { app.searchTab = it })
        }
    }
}

/** The list comes as moods from A to Z followed by genres from A to Z, so the split is where the alphabet restarts. */
internal fun splitMoods(all: List<Mood>): Pair<List<Mood>, List<Mood>> {
    val restarts = (1 until all.size).filter { all[it].title.compareTo(all[it - 1].title, ignoreCase = true) < 0 }
    return restarts.singleOrNull()?.let { all.take(it) to all.drop(it) } ?: (emptyList<Mood>() to all)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Browse(app: AppState) {
    val explore = rememberLoad("explore") { app.repo.explore() }
    Page(top = SearchHeaderHeight) { width ->
        val recent = app.store.settings.recentSearches
        if (recent.isNotEmpty()) {
            item("recent") {
                Column(Modifier.padding(bottom = Space.xl)) {
                    SectionHeader("Recent searches", action = "Clear") { app.store.updateSettings { it.copy(recentSearches = emptyList()) } }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s),
                    ) { recent.forEach { Chip(it, false, { app.searchFor(it) }) } }
                }
            }
        }
        val state = explore.state
        when {
            state == null -> item { RowsSkeleton(6) }
            state.isFailure -> item { LoadFailed("moods and genres", explore.retry) }
            else -> {
                val (moods, genres) = splitMoods(state.getOrThrow().moods)
                if (moods.isNotEmpty()) {
                    val columns = columnsFor(width, 220.dp, Space.m)
                    item("moods") { SectionHeader("Moods") }
                    itemsIndexed(moods.chunked(columns), key = { row, _ -> "mood $row" }) { row, cells ->
                        val last = row == (moods.size - 1) / columns
                        CellRow(cells, columns, Space.m, Modifier.padding(bottom = if (last) Space.xl else Space.m)) { _, mood ->
                            MoodTile(app, mood, Modifier.weight(1f)) { app.go(Route.MoodPage(mood)) }
                        }
                    }
                }
                val columns = columnsFor(width, 190.dp, Space.s)
                item("genres") { SectionHeader(if (moods.isEmpty()) "Moods and genres" else "Genres") }
                itemsIndexed(genres.chunked(columns), key = { row, _ -> "genre $row" }) { _, cells ->
                    CellRow(cells, columns, Space.s, Modifier.padding(bottom = Space.s)) { _, genre ->
                        GenreTile(genre, Modifier.weight(1f)) { app.go(Route.MoodPage(genre)) }
                    }
                }
            }
        }
    }
}

/** Covers come from each mood's own page, a few at a time, so opening one afterwards is instant. */
private val CoverSlots = Semaphore(4)

@Composable
private fun MoodTile(app: AppState, mood: Mood, modifier: Modifier, onClick: () -> Unit) {
    val c = HyroTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val cover = rememberLoad(mood) {
        CoverSlots.withPermit { app.repo.mood(mood.browseId, mood.params) }
            .map { page -> page.firstNotNullOfOrNull { s -> s.items.firstOrNull { it.thumb != null }?.thumb } }
    }.state?.getOrNull()
    Row(
        modifier.height(88.dp).pressScale(source).clip(Corner.card).background(if (hovered) c.raised else c.surface)
            .tap(source, Corner.card, mood.title, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            mood.title, Modifier.weight(1f).padding(horizontal = Space.m), style = HyroTheme.type.headline.copy(fontSize = 16.sp),
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        if (cover != null) Art(cover, 240, Modifier.size(88.dp), Corner.none)
    }
}

@Composable
private fun GenreTile(genre: Mood, modifier: Modifier, onClick: () -> Unit) {
    val c = HyroTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Box(
        modifier.height(48.dp).pressScale(source).clip(Corner.control).background(if (hovered) c.raised else c.surface)
            .tap(source, Corner.control, genre.title, onClick = onClick).padding(horizontal = Space.m),
        Alignment.CenterStart,
    ) { Text(genre.title, style = HyroTheme.type.nav, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

@Composable
private fun Results(app: AppState, query: String) {
    val tab = app.searchTab
    val all = rememberLoad("$query/all/${tab == SearchTab.ALL}") {
        if (tab == SearchTab.ALL) app.repo.search(query) else Result.success(emptyList())
    }
    val filtered = rememberLoad("$query/$tab") {
        if (tab == SearchTab.ALL) Result.success(ResultPage(emptyList(), null)) else app.repo.search(query, tab)
    }
    val played = { app.store.addSearch(query) }
    Page(top = SearchHeaderHeight + TabsHeight) { width ->
        val state = if (tab == SearchTab.ALL) all.state else filtered.state
        when {
            state == null -> item { RowsSkeleton(8) }
            state.isFailure -> item { LoadFailed("results", if (tab == SearchTab.ALL) all.retry else filtered.retry) }
            tab == SearchTab.ALL -> overview(app, all.state!!.getOrThrow(), query, width, played)
            else -> list(app, filtered, query, tab, width, played)
        }
    }
}

private fun LazyListScope.nothingFound(query: String) = item("nothing") {
    Box(Modifier.fillMaxWidth(), Alignment.Center) {
        Message(HyroIcons.Search, "Nothing found for “$query”", "Check the spelling, or try fewer words.")
    }
}

/** Best match beside the top songs, then one shelf each for everything else. */
private fun LazyListScope.overview(app: AppState, sections: List<Section>, query: String, width: Dp, played: () -> Unit) {
    val best = sections.firstOrNull()?.items?.firstOrNull() ?: return nothingFound(query)
    val songs = sections.flatMap { it.items }.filterIsInstance<Track>().filter { it != best }.distinctBy { it.id }
    item("best") {
        val side = width >= 760.dp
        val rows: @Composable (Modifier) -> Unit = { m ->
            Column(m) {
                SectionHeader("Songs", onOpen = { app.searchTab = SearchTab.SONGS })
                Column(Modifier.bleed()) {
                    songs.take(5).forEachIndexed { i, t -> TrackRow(t, { played(); app.player.play(songs, i) }, divider = i > 0) }
                }
            }
        }
        if (side) {
            Row(Modifier.padding(bottom = Space.xl), Arrangement.spacedBy(32.dp)) {
                Column(Modifier.width((width * 0.32f).coerceAtMost(420.dp))) { SectionHeader("Best match"); BestMatch(app, best, played) }
                if (songs.isNotEmpty()) rows(Modifier.weight(1f))
            }
        } else {
            Column(Modifier.padding(bottom = Space.xl), Arrangement.spacedBy(28.dp)) {
                Column { SectionHeader("Best match"); BestMatch(app, best, played) }
                if (songs.isNotEmpty()) rows(Modifier)
            }
        }
    }
    val cards = sections.flatMap { it.items }.filterIsInstance<Collection>().distinctBy { it.id }.groupBy { it.kind }
    listOf(Kind.ALBUM to "Albums", Kind.ARTIST to "Artists", Kind.PLAYLIST to "Playlists").forEach { (kind, title) ->
        shelf(Section(title, cards[kind].orEmpty()), width, title)
    }
}

@Composable
private fun BestMatch(app: AppState, item: Media, played: () -> Unit) {
    val c = HyroTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val shape = Corner.card
    Column(
        Modifier.fillMaxWidth().contextMenu { app.menuFor(item) }.pressScale(source).clip(shape)
            .background(if (hovered) c.raised else c.surface)
            .tap(source, shape, item.title) { played(); app.openOrPlay(item) }.padding(20.dp),
    ) {
        val round = item is Collection && item.kind == Kind.ARTIST
        Art(item.thumb, 240, Modifier.size(112.dp), if (round) CircleShape else Corner.control, item.fallbackIcon)
        Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(item.title, style = HyroTheme.type.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val kind = if (item is Track) "Song · " else ""
                Text(kind + item.subtitle, style = HyroTheme.type.body, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            PlayButton(44.dp, "Play ${item.title}", { played(); app.play(item) })
        }
    }
}

private fun LazyListScope.list(
    app: AppState, load: Load<ResultPage>, query: String, tab: SearchTab, width: Dp, played: () -> Unit,
) {
    val page = load.state!!.getOrThrow()
    if (page.items.isEmpty()) return nothingFound(query)
    if (tab == SearchTab.SONGS) {
        val songs = page.items.filterIsInstance<Track>()
        itemsIndexed(songs, key = { _, t -> t.id }) { i, t ->
            TrackRow(t, { played(); app.player.play(songs, i) }, Modifier.bleed(), showAlbum = width > 700.dp, divider = i > 0)
        }
    } else {
        cardGrid(page.items, width, tab.name)
    }
    loadMore(page.continuation) { load.update(app.repo.extendSearch(query, tab, page)) }
}

@Composable
fun MoodScreen(mood: Mood) {
    val app = LocalApp.current
    val load = rememberLoad(mood) { app.repo.mood(mood.browseId, mood.params) }
    Page(mood.title) { width ->
        val state = load.state
        when {
            state == null -> items(3) { ShelfSkeleton(width) }
            state.isFailure -> item { LoadFailed(mood.title, load.retry) }
            else -> {
                val sections = state.getOrThrow()
                if (sections.size == 1) cardGrid(sections.first().items, width, "mood")
                else sections.forEachIndexed { i, s -> shelf(s, width, "mood $i") }
                if (sections.isEmpty()) item { Message(HyroIcons.Note, "Nothing here yet", "This category has no playlists right now.") }
            }
        }
    }
}

/** Everything behind a shelf's heading. */
@Composable
fun ItemsScreen(section: Section) {
    val app = LocalApp.current
    val songs = section.items.filterIsInstance<Track>()
    Page(section.title) { width ->
        if (songs.size == section.items.size) {
            item("play") { TextBtn("Play all", { app.player.play(songs) }, Modifier.padding(bottom = Space.l), icon = HyroIcons.Play) }
        }
        cardGrid(section.items, width, "items")
    }
}
