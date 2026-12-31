

package hyro.music.bish4l.ui.screens.playlist

import hyro.music.bish4l.ui.utils.cardRatio
import androidx.compose.ui.semantics.contentDescription
import hyro.music.bish4l.utils.joinByBullet
import hyro.music.bish4l.utils.formatListeningDuration
import hyro.music.bish4l.ui.component.pageInk
import hyro.music.bish4l.ui.component.FrostedRoundButton
import hyro.music.bish4l.ui.component.CollectionHeader
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastAny
import androidx.compose.ui.util.fastForEachReversed
import androidx.media3.exoplayer.offline.Download
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.WatchEndpoint
import hyro.music.bish4l.LocalDatabase
import hyro.music.bish4l.LocalDownloadUtil
import hyro.music.bish4l.LocalPlayerAwareWindowInsets
import hyro.music.bish4l.LocalPlayerConnection
import hyro.music.bish4l.R
import hyro.music.bish4l.ui.component.HeartBurstIcon
import hyro.music.bish4l.constants.HideExplicitKey
import hyro.music.bish4l.db.entities.Playlist
import hyro.music.bish4l.db.entities.PlaylistEntity
import hyro.music.bish4l.db.entities.PlaylistSongMap
import hyro.music.bish4l.models.toMediaMetadata
import hyro.music.bish4l.playback.queues.YouTubePlaylistQueue
import hyro.music.bish4l.ui.component.IconButton
import hyro.music.bish4l.ui.component.LocalBottomSheetPageState
import hyro.music.bish4l.ui.component.LocalMenuState
import hyro.music.bish4l.ui.component.NavigationTitle
import hyro.music.bish4l.ui.component.YouTubeGridItem
import hyro.music.bish4l.ui.component.YouTubeListItem
import hyro.music.bish4l.ui.menu.YouTubeAlbumMenu
import hyro.music.bish4l.ui.menu.YouTubeArtistMenu
import hyro.music.bish4l.ui.menu.YouTubePlaylistMenu
import hyro.music.bish4l.ui.menu.YouTubeSelectionSongMenu
import hyro.music.bish4l.ui.menu.YouTubeSongMenu
import hyro.music.bish4l.utils.listItemShape
import hyro.music.bish4l.utils.rememberPreference
import hyro.music.bish4l.viewmodels.OnlinePlaylistViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

import hyro.music.bish4l.playback.queues.YouTubeQueue
import hyro.music.bish4l.ui.component.PlaylistTopBar
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OnlinePlaylistScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    viewModel: OnlinePlaylistViewModel = hiltViewModel(),
) {
    val menuState = LocalMenuState.current
    val database = LocalDatabase.current
    val haptic = LocalHapticFeedback.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val coroutineScope = rememberCoroutineScope()

    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()

    val playlist by viewModel.playlist.collectAsState()
    val songs by viewModel.playlistSongs.collectAsState()
    val dbPlaylist by viewModel.dbPlaylist.collectAsState()
    val relatedItems by viewModel.relatedItems.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isLoadingMore by viewModel.isLoadingMore.collectAsState()
    val error by viewModel.error.collectAsState()

    val hideExplicit by rememberPreference(key = HideExplicitKey, defaultValue = false)

    val lazyListState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }

    var isSearching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    val downloadUtil = LocalDownloadUtil.current
    val context = LocalContext.current

    var downloadState by remember {
        mutableIntStateOf(Download.STATE_STOPPED)
    }

    LaunchedEffect(songs) {
        if (songs.isNullOrEmpty()) return@LaunchedEffect
        downloadUtil.downloads.collect { downloads ->
            downloadState =
                if (songs.all { downloads[it.id]?.state == Download.STATE_COMPLETED }) {
                    Download.STATE_COMPLETED
                } else if (songs.all {
                        downloads[it.id]?.state == Download.STATE_QUEUED ||
                                downloads[it.id]?.state == Download.STATE_DOWNLOADING ||
                                downloads[it.id]?.state == Download.STATE_COMPLETED
                    }
                ) {
                    Download.STATE_DOWNLOADING
                } else {
                    Download.STATE_STOPPED
                }
        }
    }

    val filteredSongs = remember(songs, query) {
        if (query.text.isEmpty()) songs.mapIndexed { i, s -> i to s }
        else songs.mapIndexed { i, s -> i to s }.filter {
            it.second.title.contains(query.text, true) ||
                    it.second.artists.fastAny { a -> a.name.contains(query.text, true) }
        }
    }

    var inSelectMode by rememberSaveable { mutableStateOf(false) }
    val selection = rememberSaveable(
        saver = listSaver<MutableList<String>, String>(
            save = { it.toList() },
            restore = { it.toMutableStateList() }
        )
    ) { mutableStateListOf() }
    val onExitSelectionMode = {
        inSelectMode = false
        selection.clear()
    }

    LaunchedEffect(filteredSongs) {
        selection.fastForEachReversed { songId ->
            if (filteredSongs.find { it.second.id == songId } == null) {
                selection.remove(songId)
            }
        }
    }

    val hazeState = remember { HazeState() }

    val bottomSheetPageState = LocalBottomSheetPageState.current
    if (isSearching) {
        BackHandler(enabled = !menuState.isVisible && !bottomSheetPageState.isVisible) {
            isSearching = false
            query = TextFieldValue()
        }
    } else if (inSelectMode) {
        BackHandler(enabled = !menuState.isVisible && !bottomSheetPageState.isVisible, onBack = onExitSelectionMode)
    }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().haze(hazeState)) {
            hyro.music.bish4l.ui.component.AnimatedPlaylistGradient(
                thumbnailUrl = playlist?.thumbnail,
                modifier = Modifier.fillMaxSize(),
                scrollState = lazyListState
            )
            LazyColumn(
                state = lazyListState,
                contentPadding = LocalPlayerAwareWindowInsets.current.union(WindowInsets.ime).asPaddingValues(),
            ) {
                if (playlist == null || songs.isEmpty()) {
                    if (isLoading) {
                        item(key = "loading_placeholder") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                ContainedLoadingIndicator()
                            }
                        }
                    }
                } else {
                    playlist?.let { playlist ->
                        if (!isSearching) {
                            item(key = "playlist_header") {
                                OnlinePlaylistHeader(
                                    playlist = playlist,
                                    songs = songs,
                                    dbPlaylist = dbPlaylist,
                                    coroutineScope = coroutineScope,
                                    continuation = viewModel.continuation
                                )
                            }
                        }

                        itemsIndexed(filteredSongs, contentType = { _, _ -> "song" }) { index, (_, songItem) ->
                            val onCheckedChange: (Boolean) -> Unit = {
                                if (it) {
                                    selection.add(songItem.id)
                                } else {
                                    selection.remove(songItem.id)
                                }
                            }

                            YouTubeListItem(
                                item = songItem,
                                color = androidx.compose.ui.graphics.Color.Transparent,
                                isActive = mediaMetadata?.id == songItem.id,
                                isPlaying = isPlaying,
                                isSelected = inSelectMode && songItem.id in selection,
                                shape = listItemShape(index, filteredSongs.size),
                                modifier = Modifier
                                    .combinedClickable(
                                        enabled = !hideExplicit || !songItem.explicit,
                                        onClick = {
                                            if (inSelectMode) {
                                                onCheckedChange(songItem.id !in selection)
                                            } else if (songItem.id == mediaMetadata?.id) {
                                                playerConnection.togglePlayPause()
                                            } else {
                                                playerConnection.playQueue(
                                                    YouTubePlaylistQueue(
                                                        playlistId = playlist.id,
                                                        playlistTitle = playlist.title,
                                                        initialSongs = filteredSongs.map { it.second },
                                                        initialContinuation = viewModel.continuation,
                                                        startIndex = index
                                                    )
                                                )
                                            }
                                        },
                                        onLongClick = {
                                            if (!inSelectMode) {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                inSelectMode = true
                                                onCheckedChange(true)
                                            }
                                        }
                                    )
                                    .animateItem(),
                                trailingContent = {
                                    if (inSelectMode) {
                                        Checkbox(
                                            checked = songItem.id in selection,
                                            onCheckedChange = onCheckedChange
                                        )
                                    } else {
                                        IconButton(onClick = {
                                            menuState.show {
                                                YouTubeSongMenu(songItem, navController, menuState::dismiss)
                                            }
                                        }) {
                                            Icon(painterResource(R.drawable.more_vert), null)
                                        }
                                    }
                                }
                            )
                        }

                        if (isLoadingMore) {
                            item(key = "loading_more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    ContainedLoadingIndicator()
                                }
                            }
                        }

                        if (relatedItems.isNotEmpty() && !isSearching) {
                            item(key = "related_title") {
                                NavigationTitle(
                                    title = stringResource(R.string.you_might_also_like),
                                    modifier = Modifier.animateItem()
                                )
                            }

                            item(key = "related_items") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .animateItem()
                                ) {
                                    items(relatedItems) { item ->
                                        YouTubeGridItem(
                                            item = item,
                                            modifier = (if (cardRatio(item) > 1f) Modifier else Modifier.width(160.dp))
                                                .combinedClickable(
                                                    onClick = {
                                                        when (item) {
                                                            is PlaylistItem -> navController.navigate("online_playlist/${item.id}")
                                                            is AlbumItem -> navController.navigate("album/${item.browseId}")
                                                            is ArtistItem -> navController.navigate("artist/${item.id}")
                                                            is SongItem -> playerConnection.playQueue(
                                                                YouTubeQueue(WatchEndpoint(videoId = item.id))
                                                            )
                                                        }
                                                    },
                                                    onLongClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        menuState.show {
                                                            when (item) {
                                                                is PlaylistItem -> YouTubePlaylistMenu(
                                                                    playlist = item,
                                                                    coroutineScope = coroutineScope,
                                                                    onDismiss = menuState::dismiss
                                                                )
                                                                is SongItem -> YouTubeSongMenu(
                                                                    song = item,
                                                                    navController = navController,
                                                                    onDismiss = menuState::dismiss
                                                                )
                                                                is AlbumItem -> YouTubeAlbumMenu(
                                                                    albumItem = item,
                                                                    navController = navController,
                                                                    onDismiss = menuState::dismiss
                                                                )
                                                                is ArtistItem -> YouTubeArtistMenu(
                                                                    artist = item,
                                                                    onDismiss = menuState::dismiss
                                                                )
                                                            }
                                                        }
                                                    }
                                                )
                                        )
                                    }
                                }
                            }
                        }

                        item(key = "bottom_spacer") {
                            Spacer(Modifier.height(50.dp))
                        }
                    }
                }
            }
        }

        PlaylistTopBar(
            navController = navController,
            hazeState = hazeState,
            lazyListState = lazyListState,
            title = playlist?.title.orEmpty(),
            inSelectMode = inSelectMode,
            selectionTitle = pluralStringResource(R.plurals.n_song, selection.size, selection.size),
            isSearching = isSearching,
            query = query,
            onQueryChange = { query = it },
            onStartSearch = { isSearching = true },
            onDismissSearch = {
                isSearching = false
                query = TextFieldValue()
            },
            onExitSelectionMode = onExitSelectionMode,
            onMore = playlist?.let { shown ->
                {
                    menuState.show {
                        YouTubePlaylistMenu(
                            playlist = shown,
                            songs = songs,
                            coroutineScope = coroutineScope,
                            onDismiss = menuState::dismiss,
                        )
                    }
                }
            },
            selectionActions = {
                Checkbox(
                    checked = selection.size == filteredSongs.size && selection.isNotEmpty(),
                    onCheckedChange = {
                        if (selection.size == filteredSongs.size) {
                            selection.clear()
                        } else {
                            selection.clear()
                            selection.addAll(filteredSongs.map { it.second.id })
                        }
                    }
                )
                IconButton(
                    enabled = selection.isNotEmpty(),
                    onClick = {
                        menuState.show {
                            YouTubeSelectionSongMenu(
                                songSelection = filteredSongs.filter { it.second.id in selection }
                                    .map { it.second },
                                onDismiss = menuState::dismiss,
                                clearAction = onExitSelectionMode
                            )
                        }
                    }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.more_vert),
                        contentDescription = null
                    )
                }
            }
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@Composable
private fun OnlinePlaylistHeader(
    playlist: PlaylistItem,
    songs: List<SongItem>,
    dbPlaylist: Playlist?,
    coroutineScope: CoroutineScope,
    continuation: String?,
    modifier: Modifier = Modifier
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val database = LocalDatabase.current
    val saved = dbPlaylist?.playlist?.bookmarkedAt != null
    val seconds = songs.sumOf { it.duration ?: 0 }

    CollectionHeader(
        title = playlist.title,
        owner = playlist.author?.name,
        details = joinByBullet(
            pluralStringResource(R.plurals.n_song, songs.size, songs.size),
            if (seconds > 0) formatListeningDuration(seconds * 1000L) else null,
        ),
        explicit = remember(songs) { songs.any { it.explicit } },
        onPlay = {
            if (songs.isNotEmpty()) {
                playerConnection.playQueue(
                    YouTubePlaylistQueue(
                        playlistId = playlist.id,
                        playlistTitle = playlist.title,
                        initialSongs = songs,
                        initialContinuation = continuation
                    )
                )
            }
        },
        onShuffle = {
            if (songs.isNotEmpty()) {
                playerConnection.playQueue(
                    YouTubePlaylistQueue(
                        playlistId = playlist.id,
                        playlistTitle = playlist.title,
                        initialSongs = songs,
                        initialContinuation = continuation,
                        startIndex = kotlin.random.Random.nextInt(songs.size),
                    ),
                    startShuffled = true,
                )
            }
        },
        trailing = {
            val description = stringResource(if (saved) R.string.saved else R.string.save)
            FrostedRoundButton(
                modifier = Modifier.semantics { contentDescription = description },
                onClick = {
                    coroutineScope.launch(Dispatchers.IO) {
                        if (dbPlaylist != null) {
                            database.withTransaction {
                                val currentPlaylist = dbPlaylist.playlist
                                update(currentPlaylist, playlist)
                                update(currentPlaylist.toggleLike())
                            }
                        } else {
                            database.withTransaction {
                                val playlistEntity = PlaylistEntity(
                                    name = playlist.title,
                                    browseId = playlist.id,
                                    thumbnailUrl = playlist.thumbnail,
                                    isEditable = playlist.isEditable,
                                    remoteSongCount = playlist.songCountText?.let {
                                        Regex("""\d+""").find(it)?.value?.toIntOrNull()
                                    },
                                    playEndpointParams = playlist.playEndpoint?.params,
                                    shuffleEndpointParams = playlist.shuffleEndpoint?.params,
                                    radioEndpointParams = playlist.radioEndpoint?.params
                                ).toggleLike()
                                insert(playlistEntity)
                                songs.map { it.toMediaMetadata() }
                                    .onEach { insert(it) }
                                    .mapIndexed { index, song ->
                                        PlaylistSongMap(
                                            songId = song.id,
                                            playlistId = playlistEntity.id,
                                            position = index,
                                            setVideoId = song.setVideoId
                                        )
                                    }
                                    .forEach { insert(it) }
                            }
                        }
                    }
                },
            ) {
                HeartBurstIcon(isLiked = saved, iconSize = 22.dp, unlikedColor = pageInk)
            }
        },
        modifier = modifier,
    ) {
        AsyncImage(
            model = playlist.thumbnail,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
