package hyro.music.bish4l.ui.screens.library

import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.music.innertube.utils.parseCookieString
import hyro.music.bish4l.LocalPlayerAwareWindowInsets
import hyro.music.bish4l.R
import hyro.music.bish4l.constants.CONTENT_TYPE_HEADER
import hyro.music.bish4l.constants.CONTENT_TYPE_PLAYLIST
import hyro.music.bish4l.constants.GridItemSize
import hyro.music.bish4l.constants.GridItemsSizeKey
import hyro.music.bish4l.constants.InnerTubeCookieKey
import hyro.music.bish4l.constants.LibraryViewType
import hyro.music.bish4l.constants.PlaylistSortDescendingKey
import hyro.music.bish4l.constants.PlaylistSortType
import hyro.music.bish4l.constants.PlaylistSortTypeKey
import hyro.music.bish4l.constants.PlaylistViewTypeKey
import hyro.music.bish4l.constants.ShowCachedPlaylistKey
import hyro.music.bish4l.constants.ShowDownloadedPlaylistKey
import hyro.music.bish4l.constants.ShowExportedPlaylistKey
import hyro.music.bish4l.constants.ShowLikedPlaylistKey
import hyro.music.bish4l.constants.ShowTopPlaylistKey
import hyro.music.bish4l.constants.ShowUploadedPlaylistKey
import hyro.music.bish4l.constants.YtmSyncKey
import hyro.music.bish4l.db.entities.Playlist
import hyro.music.bish4l.db.entities.PlaylistEntity
import hyro.music.bish4l.ui.component.AnimatedLibraryPlaylistPair
import hyro.music.bish4l.ui.component.AutoPlaylistButton
import hyro.music.bish4l.ui.component.CreatePlaylistActionButton
import hyro.music.bish4l.ui.component.LocalMenuState
import hyro.music.bish4l.ui.component.PlaylistMorphDurationMs
import hyro.music.bish4l.ui.component.PlaylistMorphEasing
import hyro.music.bish4l.ui.component.PlaylistViewToggle
import hyro.music.bish4l.ui.component.SortHeader
import hyro.music.bish4l.utils.rememberEnumPreference
import hyro.music.bish4l.utils.rememberPreference
import hyro.music.bish4l.viewmodels.LibraryPlaylistsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LibraryPlaylistsScreen(
    navController: NavController,
    filterContent: @Composable () -> Unit,
    viewModel: LibraryPlaylistsViewModel = hiltViewModel(),
    initialTextFieldValue: String? = null,
    allowSyncing: Boolean = true,
) {
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val reduceMotion = remember(context) {
        try {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.TRANSITION_ANIMATION_SCALE, 1f) == 0f ||
                Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        } catch (e: Exception) {
            false
        }
    }

    var viewType by rememberEnumPreference(PlaylistViewTypeKey, LibraryViewType.GRID)
    val (sortType, onSortTypeChange) = rememberEnumPreference(
        PlaylistSortTypeKey,
        PlaylistSortType.CREATE_DATE
    )
    val (sortDescending, onSortDescendingChange) = rememberPreference(
        PlaylistSortDescendingKey,
        true
    )
    val gridItemSize by rememberEnumPreference(GridItemsSizeKey, GridItemSize.BIG)

    val playlists by viewModel.allPlaylists.collectAsState()
    val topSize by viewModel.topValue.collectAsState(initial = 50)

    val (showLiked) = rememberPreference(ShowLikedPlaylistKey, true)
    val (showDownloaded) = rememberPreference(ShowDownloadedPlaylistKey, true)
    val (showExported) = rememberPreference(ShowExportedPlaylistKey, false)
    val (showTop) = rememberPreference(ShowTopPlaylistKey, true)
    val (showCached) = rememberPreference(ShowCachedPlaylistKey, true)

    val lazyGridState = rememberLazyGridState()

    val backStackEntry by navController.currentBackStackEntryAsState()
    val scrollToTop =
        backStackEntry?.savedStateHandle?.getStateFlow("scrollToTop", false)?.collectAsState()

    val (innerTubeCookie) = rememberPreference(InnerTubeCookieKey, "")
    val isLoggedIn = remember(innerTubeCookie) {
        "SAPISID" in parseCookieString(innerTubeCookie)
    }

    val (ytmSync) = rememberPreference(YtmSyncKey, true)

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
                viewModel.sync()
            }
        }
    }

    LaunchedEffect(scrollToTop?.value) {
        if (scrollToTop?.value == true) {
            lazyGridState.animateScrollToItem(0)
            backStackEntry?.savedStateHandle?.set("scrollToTop", false)
        }
    }

    val headerContent: @Composable (Modifier) -> Unit = { modifier ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = modifier,
        ) {
            SortHeader(
                sortType = sortType,
                sortDescending = sortDescending,
                onSortTypeChange = onSortTypeChange,
                onSortDescendingChange = onSortDescendingChange,
                sortTypeText = { sortType ->
                    when (sortType) {
                        PlaylistSortType.CREATE_DATE -> R.string.sort_by_create_date
                        PlaylistSortType.NAME -> R.string.sort_by_name
                        PlaylistSortType.SONG_COUNT -> R.string.sort_by_song_count
                        PlaylistSortType.LAST_UPDATED -> R.string.sort_by_last_updated
                    }
                },
            )

            Spacer(Modifier.weight(1f))

            Text(
                text = pluralStringResource(
                    R.plurals.n_playlist,
                    playlists.size,
                    playlists.size
                ),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.secondary,
            )

            Spacer(modifier = Modifier.width(16.dp))
        }
    }

    val isList = viewType == LibraryViewType.LIST
    val listProgressState = animateFloatAsState(
        targetValue = if (isList) 1f else 0f,
        animationSpec = if (reduceMotion) {
            snap()
        } else {
            tween(durationMillis = PlaylistMorphDurationMs, easing = PlaylistMorphEasing)
        },
        label = "LibraryPlaylistsListProgress"
    )
    val playlistPairs = remember(playlists) {
        playlists.distinctBy { it.id }.chunked(2)
    }
    val playerInsets = LocalPlayerAwareWindowInsets.current.asPaddingValues()
    val layoutDirection = LocalLayoutDirection.current

    LazyVerticalGrid(
        state = lazyGridState,
        columns = GridCells.Fixed(1),
        contentPadding = PaddingValues(
            start = playerInsets.calculateStartPadding(layoutDirection),
            end = playerInsets.calculateEndPadding(layoutDirection),
            top = playerInsets.calculateTopPadding(),
            bottom = playerInsets.calculateBottomPadding() + 24.dp
        ),
        modifier = Modifier.fillMaxSize()
    ) {
            item(
                key = "filter",
                span = { GridItemSpan(maxLineSpan) },
                contentType = CONTENT_TYPE_HEADER,
            ) {
                filterContent()
            }

            item(
                key = "header",
                span = { GridItemSpan(maxLineSpan) },
                contentType = CONTENT_TYPE_HEADER,
            ) {
                headerContent(Modifier.padding(start = 16.dp))
            }

            item(
                key = "auto_playlists_grid",
                span = { GridItemSpan(maxLineSpan) },
                contentType = CONTENT_TYPE_HEADER,
            ) {
                FlowRow(
                    maxItemsInEachRow = 2,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    val itemModifier = Modifier.weight(1f)
                    if (showLiked) {
                        AutoPlaylistButton(
                            title = stringResource(R.string.liked),
                            icon = R.drawable.favorite,
                            iconTint = Color(0xFFE57373),
                            onClick = { navigateToSubPage("auto_playlist/liked") },
                            modifier = itemModifier
                        )
                    }
                    if (showDownloaded) {
                        AutoPlaylistButton(
                            title = stringResource(R.string.offline),
                            icon = R.drawable.offline,
                            iconTint = MaterialTheme.colorScheme.onSurface,
                            onClick = { navigateToSubPage("auto_playlist/downloaded") },
                            modifier = itemModifier
                        )
                    }
                    if (showExported) {
                        AutoPlaylistButton(
                            title = stringResource(R.string.action_exported),
                            icon = R.drawable.download,
                            iconTint = MaterialTheme.colorScheme.onSurface,
                            onClick = { navigateToSubPage("auto_playlist/exported") },
                            modifier = itemModifier
                        )
                    }
                    if (showCached) {
                        AutoPlaylistButton(
                            title = stringResource(R.string.cached_playlist),
                            icon = R.drawable.cached,
                            iconTint = MaterialTheme.colorScheme.onSurface,
                            onClick = { navigateToSubPage("cache_playlist/cached") },
                            modifier = itemModifier
                        )
                    }
                    if (showTop) {
                        AutoPlaylistButton(
                            title = stringResource(R.string.my_top) + " $topSize",
                            icon = R.drawable.trending_up,
                            iconTint = MaterialTheme.colorScheme.onSurface,
                            onClick = { navigateToSubPage("top_playlist/$topSize") },
                            modifier = itemModifier
                        )
                    }
                }
            }

            item(
                key = "playlists_header",
                span = { GridItemSpan(maxLineSpan) },
                contentType = CONTENT_TYPE_HEADER,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Playlists",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.weight(1f))
                    CreatePlaylistActionButton(navController = navController)
                    PlaylistViewToggle(
                        viewType = viewType,
                        onToggle = {
                            viewType = if (viewType == LibraryViewType.LIST) LibraryViewType.GRID else LibraryViewType.LIST
                        }
                    )
                }
            }

            if (playlists.isEmpty()) {
                item(
                    key = "empty_placeholder",
                    span = { GridItemSpan(maxLineSpan) }
                ) {
                }
            }

            items(
                items = playlistPairs,
                key = { pair -> "pair_${pair[0].id}" },
                contentType = { CONTENT_TYPE_PLAYLIST },
            ) { pair ->
                AnimatedLibraryPlaylistPair(
                    navController = navController,
                    menuState = menuState,
                    coroutineScope = coroutineScope,
                    leftPlaylist = pair[0],
                    rightPlaylist = pair.getOrNull(1),
                    isList = isList,
                    listProgress = listProgressState,
                    modifier = Modifier.fillMaxWidth()
                )
            }
    }
}
