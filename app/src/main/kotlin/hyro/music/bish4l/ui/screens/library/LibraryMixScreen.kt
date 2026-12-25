package hyro.music.bish4l.ui.screens.library

import androidx.compose.foundation.shape.CircleShape
import hyro.music.bish4l.ui.component.pageInk
import hyro.music.bish4l.ui.component.frosted
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import hyro.music.bish4l.LocalPlayerAwareWindowInsets
import hyro.music.bish4l.R
import hyro.music.bish4l.constants.CONTENT_TYPE_HEADER
import hyro.music.bish4l.constants.CONTENT_TYPE_PLAYLIST
import hyro.music.bish4l.constants.LibraryViewType
import hyro.music.bish4l.constants.PlaylistViewTypeKey
import hyro.music.bish4l.constants.YtmSyncKey
import hyro.music.bish4l.ui.component.AnimatedLibraryPlaylistPair
import hyro.music.bish4l.ui.component.CreatePlaylistActionButton
import hyro.music.bish4l.ui.component.LocalMenuState
import hyro.music.bish4l.ui.component.PlaylistMorphDurationMs
import hyro.music.bish4l.ui.component.PlaylistMorphEasing
import hyro.music.bish4l.utils.rememberEnumPreference
import hyro.music.bish4l.utils.rememberPreference
import hyro.music.bish4l.viewmodels.LibraryMixViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun LibraryMixScreen(
    navController: NavController,
    viewModel: LibraryMixViewModel = hiltViewModel(),
) {
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var playlistViewType by rememberEnumPreference(PlaylistViewTypeKey, LibraryViewType.GRID)
    val (ytmSync) = rememberPreference(YtmSyncKey, true)

    val stats by viewModel.libraryStats.collectAsState()
    val playlistState = viewModel.playlists.collectAsState()

    val reduceMotion = remember(context) {
        try {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.TRANSITION_ANIMATION_SCALE, 1f) == 0f ||
                Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        } catch (e: Exception) {
            false
        }
    }

    val allPlaylists = remember(playlistState.value) {
        val sorted = playlistState.value.sortedByDescending { it.playlist.createdAt }
        val pinned = sorted.filter { it.playlist.isPinned }
        val other = sorted.filterNot { it.playlist.isPinned }
        (pinned + other).distinctBy { it.id }
    }
    val playlistPairs = remember(allPlaylists) {
        allPlaylists.chunked(2)
    }

    val lazyGridState = rememberLazyGridState()
    val isList = playlistViewType == LibraryViewType.LIST
    val listProgressState = animateFloatAsState(
        targetValue = if (isList) 1f else 0f,
        animationSpec = if (reduceMotion) {
            snap()
        } else {
            tween(durationMillis = PlaylistMorphDurationMs, easing = PlaylistMorphEasing)
        },
        label = "MixPlaylistListProgress"
    )

    val backStackEntry by navController.currentBackStackEntryAsState()
    val scrollToTop =
        backStackEntry?.savedStateHandle?.getStateFlow("scrollToTop", false)?.collectAsState()

    LaunchedEffect(scrollToTop?.value) {
        if (scrollToTop?.value == true) {
            lazyGridState.animateScrollToItem(0)
            backStackEntry?.savedStateHandle?.set("scrollToTop", false)
        }
    }

    val navigateToSubPage: (String) -> Unit = remember(navController) {
        var lastNavTime = 0L
        { route ->
            val now = android.os.SystemClock.uptimeMillis()
            if (now - lastNavTime > 500L) {
                val currentRoute = navController.currentBackStackEntry?.destination?.route
                if (currentRoute != route) {
                    lastNavTime = now
                    navController.navigate(route) {
                        launchSingleTop = true
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (ytmSync) {
            withContext(Dispatchers.IO) {
                viewModel.syncAllLibrary()
            }
        }
    }

    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val pullRefreshState = rememberPullToRefreshState()

    PullToRefreshBox(
        state = pullRefreshState,
        isRefreshing = isRefreshing,
        onRefresh = viewModel::refresh,
        indicator = {
            PullToRefreshDefaults.LoadingIndicator(
                state = pullRefreshState,
                isRefreshing = isRefreshing,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
    ) {
        val playerInsets = LocalPlayerAwareWindowInsets.current.asPaddingValues()
        val layoutDirection = LocalLayoutDirection.current

        LazyVerticalGrid(
            state = lazyGridState,
            columns = GridCells.Fixed(1),
            contentPadding = PaddingValues(
                start = playerInsets.calculateStartPadding(layoutDirection),
                end = playerInsets.calculateEndPadding(layoutDirection),
                top = playerInsets.calculateTopPadding() + 18.dp,
                bottom = playerInsets.calculateBottomPadding() + 84.dp
            ),
            modifier = Modifier.fillMaxSize()
        ) {
            // 1. LISTENING TIME, TOP SONG AND TOP LIST
            item(
                key = "listening_card",
                span = { GridItemSpan(maxLineSpan) },
                contentType = CONTENT_TYPE_HEADER,
            ) {
                LibraryListeningCard(
                    stats = stats,
                    onOpenListening = { navigateToSubPage("stats") },
                    onOpenTopSong = { navigateToSubPage("stats") },
                    onOpenTopList = { navigateToSubPage("top_playlist/${stats.topSize.ifBlank { "50" }}") },
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
            }

            // 2. LIKED, DOWNLOADS, LOCAL
            item(
                key = "shortcuts",
                span = { GridItemSpan(maxLineSpan) },
                contentType = CONTENT_TYPE_HEADER,
            ) {
                LibraryShortcuts(
                    onOpen = navigateToSubPage,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp),
                )
            }

            // 3. PLAYLISTS SECTION HEADING ROW
            item(
                key = "playlists_section_header",
                span = { GridItemSpan(maxLineSpan) },
                contentType = CONTENT_TYPE_HEADER,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 26.dp, bottom = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.filter_playlists),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = pageInk
                        )
                    )

                    Spacer(modifier = Modifier.weight(1f))

                    CreatePlaylistActionButton(
                        navController = navController,
                        useCustomPillStyle = true
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Box(
                        modifier = Modifier
                            .height(46.dp)
                            .frosted(CircleShape)
                            .padding(3.dp)
                    ) {
                        val isGrid = playlistViewType == LibraryViewType.GRID
                        val pillDensity = LocalDensity.current
                        val gridIconTint by animateColorAsState(
                            targetValue = if (isGrid) pageInk else pageInk.copy(alpha = 0.55f),
                            animationSpec = if (reduceMotion) snap() else tween(durationMillis = 480, easing = PlaylistMorphEasing),
                            label = "GridIconTint"
                        )
                        val listIconTint by animateColorAsState(
                            targetValue = if (!isGrid) pageInk else pageInk.copy(alpha = 0.55f),
                            animationSpec = if (reduceMotion) snap() else tween(durationMillis = 480, easing = PlaylistMorphEasing),
                            label = "ListIconTint"
                        )

                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .graphicsLayer {
                                    val rtlSign = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f
                                    translationX = rtlSign * listProgressState.value * with(pillDensity) { 40.dp.toPx() }
                                }
                                .clip(CircleShape)
                                .background(pageInk.copy(alpha = 0.16f))
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        if (playlistViewType != LibraryViewType.GRID) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            playlistViewType = LibraryViewType.GRID
                                        }
                                    }
                                    .semantics {
                                        role = Role.RadioButton
                                        selected = isGrid
                                        contentDescription = "Box view"
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.grid_view),
                                    contentDescription = "Box view",
                                    tint = gridIconTint,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        if (playlistViewType != LibraryViewType.LIST) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            playlistViewType = LibraryViewType.LIST
                                        }
                                    }
                                    .semantics {
                                        role = Role.RadioButton
                                        selected = !isGrid
                                        contentDescription = "List view"
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.list),
                                    contentDescription = "List view",
                                    tint = listIconTint,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 4. PLAYLISTS (Animated List <-> Grid)
            items(
                items = playlistPairs,
                key = { pair -> "pair_${pair[0].id}" },
                contentType = { CONTENT_TYPE_PLAYLIST }
            ) { pair ->
                AnimatedLibraryPlaylistPair(
                    navController = navController,
                    menuState = menuState,
                    coroutineScope = coroutineScope,
                    leftPlaylist = pair[0],
                    rightPlaylist = pair.getOrNull(1),
                    isList = isList,
                    listProgress = listProgressState,
                    // The covers keep 12 dp themselves: together they line up with the cards above.
                    modifier = Modifier.padding(horizontal = 8.dp).fillMaxWidth()
                )
            }
        }
    }
}
