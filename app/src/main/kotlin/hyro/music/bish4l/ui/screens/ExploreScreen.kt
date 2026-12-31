package hyro.music.bish4l.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint
import com.music.innertube.models.filterExplicit
import com.music.innertube.models.filterVideoSongs
import com.music.innertube.pages.NewMusicVideos
import hyro.music.bish4l.LocalPlayerAwareWindowInsets
import hyro.music.bish4l.LocalPlayerConnection
import hyro.music.bish4l.R
import hyro.music.bish4l.constants.HideExplicitKey
import hyro.music.bish4l.constants.HideVideoSongsKey
import hyro.music.bish4l.constants.ListItemHeight
import hyro.music.bish4l.constants.SelectedLanguagesKey
import hyro.music.bish4l.models.toMediaMetadata
import hyro.music.bish4l.playback.queues.YouTubeQueue
import hyro.music.bish4l.ui.component.LocalMenuState
import hyro.music.bish4l.ui.component.ScrollToTopOnTabTap
import hyro.music.bish4l.ui.component.TabPageSide
import hyro.music.bish4l.ui.component.TabSectionTitle
import hyro.music.bish4l.ui.component.YouTubeGridItem
import hyro.music.bish4l.ui.component.YouTubeListItem
import hyro.music.bish4l.ui.component.frosted
import hyro.music.bish4l.ui.component.pageInk
import hyro.music.bish4l.ui.component.shimmer.GridItemPlaceHolder
import hyro.music.bish4l.ui.component.shimmer.ListItemPlaceHolder
import hyro.music.bish4l.ui.component.shimmer.ShimmerHost
import hyro.music.bish4l.ui.component.shimmer.TextPlaceholder
import hyro.music.bish4l.ui.menu.YouTubeAlbumMenu
import hyro.music.bish4l.ui.menu.YouTubePlaylistMenu
import hyro.music.bish4l.ui.menu.YouTubeSongMenu
import hyro.music.bish4l.ui.screens.search.ExploreGenreTile
import hyro.music.bish4l.ui.screens.search.pickedFirst
import hyro.music.bish4l.ui.utils.SnapLayoutInfoProvider
import hyro.music.bish4l.utils.dataStore
import hyro.music.bish4l.utils.listItemShape
import hyro.music.bish4l.utils.rememberPreference
import hyro.music.bish4l.viewmodels.ChartsViewModel
import hyro.music.bish4l.viewmodels.ExploreViewModel
import hyro.music.bish4l.viewmodels.MoodAndGenresViewModel
import kotlinx.coroutines.flow.map

/** So many rows of a section show before "Show all", so that charts and albums are not too far down. */
private const val MoodRows = 4
private val MoodCardHeight = 84.dp

/** The Explore tab, and the first part of the Search page. */
@Composable
fun ExploreScreen(
    navController: NavController,
    contentPadding: PaddingValues = LocalPlayerAwareWindowInsets.current.asPaddingValues(),
    route: String = Screens.Explore.route,
    exploreViewModel: ExploreViewModel = hiltViewModel(),
    chartsViewModel: ChartsViewModel = hiltViewModel(),
    moodsViewModel: MoodAndGenresViewModel = hiltViewModel(),
) {
    val explorePage by exploreViewModel.explorePage.collectAsState()
    val exploreFailed by exploreViewModel.failed.collectAsState()
    val chartsPage by chartsViewModel.chartsPage.collectAsState()
    val chartsError by chartsViewModel.error.collectAsState()
    val (hideExplicit) = rememberPreference(HideExplicitKey, false)
    val (hideVideos) = rememberPreference(HideVideoSongsKey, false)

    // YouTube sometimes sends the same thing twice, and a list that shows one id twice closes the app.
    val trending = remember(explorePage, hideExplicit, hideVideos) {
        explorePage?.trending.orEmpty().distinctBy { it.id }.filterExplicit(hideExplicit).filterVideoSongs(hideVideos)
    }
    val videos = remember(explorePage, hideExplicit, hideVideos) {
        explorePage?.newMusicVideos.orEmpty().distinctBy { it.id }.filterExplicit(hideExplicit).filterVideoSongs(hideVideos)
    }
    val charts = remember(chartsPage) {
        chartsPage?.sections.orEmpty().flatMap { it.items }.filterIsInstance<PlaylistItem>().distinctBy { it.id }
    }
    val albums = remember(explorePage) { explorePage?.newReleaseAlbums.orEmpty().distinctBy { it.id } }
    val moodSections by moodsViewModel.moodAndGenres.collectAsState()
    val moodsFailed by moodsViewModel.failed.collectAsState()
    val context = LocalContext.current
    // Null until read, so the cards don't change places right after they appear.
    val languages by remember { context.dataStore.data.map { it[SelectedLanguagesKey].orEmpty() } }.collectAsState(initial = null)
    val moods = remember(moodSections, languages) {
        languages?.let { picked -> moodSections?.distinctBy { it.title }?.map { section ->
                section.copy(items = section.items.distinctBy { it.title }.pickedFirst(picked))
            } }
    }
    var openSections by rememberSaveable { mutableStateOf(emptyList<String>()) }

    // Only what is missing, so a part that is there doesn't go away for another one.
    val loadMissing = {
        if (moodsViewModel.moodAndGenres.value == null) moodsViewModel.reload()
        if (exploreViewModel.explorePage.value == null) exploreViewModel.reload()
        if (chartsViewModel.chartsPage.value == null && !chartsViewModel.isLoading.value) chartsViewModel.loadCharts()
    }
    LaunchedEffect(Unit) {
        if (chartsViewModel.chartsPage.value == null) chartsViewModel.loadCharts()
    }
    NetworkReload(loadMissing)

    val listState = rememberLazyListState()
    ScrollToTopOnTabTap(navController, route, listState)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val moodColumns = if (maxWidth >= 600.dp) 3 else 2
        LazyColumn(
            state = listState,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize(),
        ) {
            moods.orEmpty().forEach { section ->
                val isOpen = section.title in openSections
                val cards = if (isOpen) section.items else section.items.take(MoodRows * moodColumns)
                item(key = "moods_" + section.title) { TabSectionTitle(section.title) }
                items(cards.chunked(moodColumns), key = { row -> "mood_${section.title}_${row.first().title}" }) { row ->
                    CardRow {
                        row.forEach { mood ->
                            ExploreGenreTile(
                                item = mood,
                                onClick = {
                                    navController.navigate("youtube_browse/${mood.endpoint.browseId}?params=${mood.endpoint.params}")
                                },
                                modifier = Modifier.weight(1f).height(MoodCardHeight),
                            )
                        }
                        repeat(moodColumns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                if (section.items.size > MoodRows * moodColumns) {
                    item(key = "more_" + section.title) {
                        Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                            FrostedTextButton(stringResource(if (isOpen) R.string.explore_show_less else R.string.explore_show_all)) {
                                openSections = if (isOpen) openSections - section.title else openSections + section.title
                            }
                        }
                    }
                }
            }
            if (moods == null && !moodsFailed) {
                item(key = "moods_loading") {
                    ShimmerHost {
                        repeat(4) {
                            CardRow {
                                repeat(moodColumns) { TextPlaceholder(height = MoodCardHeight, modifier = Modifier.weight(1f).clip(CardShape)) }
                            }
                        }
                    }
                }
            }

            if (trending.isNotEmpty()) {
                item(key = "trending") {
                    Column {
                        TabSectionTitle(stringResource(R.string.trending))
                        TrendingSongs(trending, navController)
                    }
                }
            } else if (explorePage == null && !exploreFailed) {
                item(key = "trending_loading") {
                    ShimmerHost(Modifier.padding(top = 24.dp)) { repeat(4) { ListItemPlaceHolder() } }
                }
            }

            if (charts.isNotEmpty()) {
                item(key = "charts") {
                    Column {
                        TabSectionTitle(stringResource(R.string.charts))
                        ChartPlaylists(charts, navController)
                    }
                }
            }

            if (albums.isNotEmpty()) {
                item(key = "albums") {
                    Column {
                        TabSectionTitle(stringResource(R.string.new_release_albums), onClick = { navController.navigate("new_release") })
                        NewAlbums(albums, navController)
                    }
                }
            } else if (explorePage == null && !exploreFailed) {
                item(key = "albums_loading") {
                    ShimmerHost(Modifier.padding(top = 24.dp)) { Row { repeat(3) { GridItemPlaceHolder() } } }
                }
            }

            if (videos.isNotEmpty()) {
                item(key = "videos") {
                    Column {
                        TabSectionTitle(stringResource(R.string.new_music_videos), onClick = { navController.navigate("youtube_browse/${NewMusicVideos.BROWSE_ID}") })
                        NewVideos(videos, navController)
                    }
                }
            }

            if (moodsFailed && moods == null && exploreFailed && explorePage == null && chartsError != null && chartsPage == null) {
                item(key = "failed") { LoadFailed(stringResource(R.string.explore_failed), loadMissing) }
            }
        }
    }
}

private val CardShape = RoundedCornerShape(18.dp)

@Composable
private fun CardRow(content: @Composable RowScope.() -> Unit) = Row(
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxWidth().padding(horizontal = TabPageSide, vertical = 6.dp),
    content = content,
)

@Composable
internal fun LoadFailed(message: String, onRetry: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 96.dp),
    ) {
        Text(message, color = pageInk.copy(alpha = 0.7f), textAlign = TextAlign.Center)
        FrostedTextButton(stringResource(R.string.retry), onRetry)
    }
}

@Composable
private fun FrostedTextButton(text: String, onClick: () -> Unit) = Box(
    Modifier
        .frosted(RoundedCornerShape(50))
        .clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 22.dp, vertical = 11.dp),
) {
    Text(text, color = pageInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrendingSongs(songs: List<SongItem>, navController: NavController) {
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val widthFactor = if (maxWidth * 0.475f >= 320.dp) 0.475f else 0.9f
        val itemWidth = maxWidth * widthFactor
        val rows = songs.size.coerceAtMost(4)
        val gridState = rememberLazyGridState()
        val snap = remember(gridState) {
            SnapLayoutInfoProvider(
                lazyGridState = gridState,
                positionInLayout = { layoutSize, itemSize -> layoutSize * widthFactor / 2f - itemSize / 2f },
            )
        }
        LazyHorizontalGrid(
            state = gridState,
            rows = GridCells.Fixed(rows),
            flingBehavior = rememberSnapFlingBehavior(snap),
            modifier = Modifier.fillMaxWidth().height(ListItemHeight * rows),
        ) {
            itemsIndexed(songs, key = { _, song -> song.id }) { index, song ->
                val openMenu = {
                    menuState.show { YouTubeSongMenu(song = song, navController = navController, onDismiss = menuState::dismiss) }
                }
                YouTubeListItem(
                    item = song,
                    isActive = song.id == mediaMetadata?.id,
                    isPlaying = isPlaying,
                    isSwipeable = false,
                    shape = listItemShape(index % rows, rows),
                    trailingContent = {
                        IconButton(onClick = openMenu) {
                            Icon(painterResource(R.drawable.more_vert), contentDescription = null)
                        }
                    },
                    modifier = Modifier
                        .width(itemWidth)
                        .combinedClickable(
                            onClick = {
                                if (song.id == mediaMetadata?.id) playerConnection.togglePlayPause()
                                else playerConnection.playQueue(YouTubeQueue(WatchEndpoint(videoId = song.id), song.toMediaMetadata()))
                            },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                openMenu()
                            },
                        ),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChartPlaylists(charts: List<PlaylistItem>, navController: NavController) {
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    LazyRow(contentPadding = PaddingValues(horizontal = 4.dp)) {
        items(charts, key = { it.id }) { chart ->
            YouTubeGridItem(
                item = chart,
                coroutineScope = scope,
                modifier = Modifier.combinedClickable(
                    onClick = { navController.navigate("online_playlist/${chart.id}") },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuState.show { YouTubePlaylistMenu(playlist = chart, coroutineScope = scope, onDismiss = menuState::dismiss) }
                    },
                ),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NewAlbums(albums: List<AlbumItem>, navController: NavController) {
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val scope = rememberCoroutineScope()

    LazyRow(contentPadding = PaddingValues(horizontal = 4.dp)) {
        items(albums, key = { it.id }) { album ->
            YouTubeGridItem(
                item = album,
                isActive = mediaMetadata?.album?.id == album.id,
                isPlaying = isPlaying,
                coroutineScope = scope,
                modifier = Modifier.combinedClickable(
                    onClick = { navController.navigate("album/${album.id}") },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuState.show { YouTubeAlbumMenu(albumItem = album, navController = navController, onDismiss = menuState::dismiss) }
                    },
                ),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NewVideos(videos: List<SongItem>, navController: NavController) {
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val scope = rememberCoroutineScope()

    LazyRow(contentPadding = PaddingValues(horizontal = 4.dp)) {
        items(videos, key = { it.id }) { video ->
            YouTubeGridItem(
                item = video,
                isActive = video.id == mediaMetadata?.id,
                isPlaying = isPlaying,
                coroutineScope = scope,
                modifier = Modifier.combinedClickable(
                    onClick = {
                        if (video.id == mediaMetadata?.id) playerConnection.togglePlayPause()
                        else playerConnection.playQueue(YouTubeQueue(WatchEndpoint(videoId = video.id), video.toMediaMetadata()))
                    },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuState.show { YouTubeSongMenu(song = video, navController = navController, onDismiss = menuState::dismiss) }
                    },
                ),
            )
        }
    }
}
