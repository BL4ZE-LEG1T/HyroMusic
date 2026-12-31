

package hyro.music.bish4l.ui.screens.playlist
import androidx.compose.material3.SnackbarDuration
import hyro.music.bish4l.ui.component.pageInk
import hyro.music.bish4l.utils.joinByBullet
import hyro.music.bish4l.utils.formatListeningDuration
import hyro.music.bish4l.ui.component.FrostedRoundButton
import hyro.music.bish4l.ui.component.CollectionHeader
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.calculateEndPadding
import android.annotation.SuppressLint
import androidx.compose.foundation.background

import android.content.Context

import android.content.Intent

import android.graphics.Bitmap

import android.net.Uri

import androidx.activity.compose.BackHandler

import androidx.activity.compose.rememberLauncherForActivityResult

import androidx.activity.result.PickVisualMediaRequest

import androidx.activity.result.contract.ActivityResultContracts

import androidx.compose.foundation.ExperimentalFoundationApi

import androidx.compose.foundation.combinedClickable

import androidx.compose.foundation.isSystemInDarkTheme


import androidx.compose.foundation.layout.Box

import androidx.compose.foundation.layout.Column


import androidx.compose.foundation.layout.Row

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


import androidx.compose.foundation.layout.windowInsetsPadding

import androidx.compose.foundation.lazy.LazyColumn

import androidx.compose.foundation.lazy.itemsIndexed

import androidx.compose.foundation.lazy.rememberLazyListState


import androidx.compose.foundation.shape.RoundedCornerShape


import androidx.compose.material3.Checkbox

import androidx.compose.material3.ExperimentalMaterial3Api

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi


import androidx.compose.material3.Icon

import androidx.compose.material3.IconButton

import androidx.compose.material3.MaterialTheme

import androidx.compose.material3.PlainTooltip

import androidx.compose.material3.SnackbarHost

import androidx.compose.material3.SnackbarHostState

import androidx.compose.material3.Surface

import androidx.compose.material3.SwipeToDismissBox

import androidx.compose.material3.SwipeToDismissBoxValue

import androidx.compose.material3.Text

import androidx.compose.material3.TextButton



import androidx.compose.material3.TooltipAnchorPosition

import androidx.compose.material3.TooltipBox

import androidx.compose.material3.TooltipDefaults


import androidx.compose.material3.TopAppBarScrollBehavior

import androidx.compose.material3.rememberSwipeToDismissBoxState

import androidx.compose.material3.rememberTooltipState

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState

import androidx.compose.ui.res.painterResource
import androidx.compose.ui.Alignment
import hyro.music.bish4l.constants.MiniPlayerHeight

import androidx.compose.runtime.LaunchedEffect

import androidx.compose.runtime.collectAsState


import androidx.compose.runtime.getValue

import androidx.compose.runtime.mutableIntStateOf

import androidx.compose.runtime.mutableStateListOf

import androidx.compose.runtime.mutableStateOf

import androidx.compose.runtime.remember

import androidx.compose.runtime.rememberCoroutineScope

import androidx.compose.runtime.rememberUpdatedState

import androidx.compose.runtime.saveable.listSaver

import androidx.compose.runtime.saveable.rememberSaveable

import androidx.compose.runtime.setValue

import androidx.compose.runtime.toMutableStateList


import androidx.compose.ui.Modifier



import androidx.compose.ui.focus.FocusRequester

import androidx.compose.ui.focus.focusRequester

import androidx.compose.ui.graphics.Color

import androidx.compose.ui.graphics.toArgb

import androidx.compose.ui.hapticfeedback.HapticFeedbackType

import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import androidx.compose.ui.layout.ContentScale

import androidx.compose.ui.platform.LocalContext



import androidx.compose.ui.platform.LocalHapticFeedback


import androidx.compose.ui.res.pluralStringResource

import androidx.compose.ui.res.stringResource

import androidx.compose.ui.text.TextRange



import androidx.compose.ui.text.input.TextFieldValue



import androidx.compose.ui.unit.dp

import androidx.compose.ui.util.fastAny

import androidx.compose.ui.util.fastForEachIndexed

import androidx.compose.ui.util.fastForEachReversed

import androidx.compose.ui.util.fastSumBy

import androidx.core.content.FileProvider

import androidx.core.net.toUri

import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel

import androidx.lifecycle.viewModelScope

import androidx.media3.exoplayer.offline.Download

import androidx.media3.exoplayer.offline.DownloadRequest

import androidx.media3.exoplayer.offline.DownloadService

import androidx.navigation.NavController

import coil3.compose.AsyncImage

import com.music.innertube.YouTube

import com.music.innertube.models.SongItem

import com.music.innertube.utils.completed

import hyro.music.bish4l.LocalDatabase

import hyro.music.bish4l.LocalDownloadUtil

import hyro.music.bish4l.LocalPlayerAwareWindowInsets

import hyro.music.bish4l.LocalPlayerConnection

import hyro.music.bish4l.LocalSyncUtils

import hyro.music.bish4l.R

import hyro.music.bish4l.constants.DarkModeKey

import hyro.music.bish4l.constants.PlaylistEditLockKey

import hyro.music.bish4l.constants.PlaylistSongSortDescendingKey

import hyro.music.bish4l.constants.PlaylistSongSortType

import hyro.music.bish4l.constants.PlaylistSongSortTypeKey

import hyro.music.bish4l.constants.SwipeToRemoveSongKey

import hyro.music.bish4l.db.entities.Playlist

import hyro.music.bish4l.db.entities.PlaylistSong

import hyro.music.bish4l.db.entities.PlaylistSongMap
import hyro.music.bish4l.db.entities.isChosenCover

import hyro.music.bish4l.extensions.move

import hyro.music.bish4l.extensions.toMediaItem

import hyro.music.bish4l.models.toMediaMetadata

import hyro.music.bish4l.playback.ExoDownloadService

import hyro.music.bish4l.playback.queues.ListQueue


import hyro.music.bish4l.ui.component.ActionPromptDialog

import hyro.music.bish4l.ui.component.DefaultDialog

import hyro.music.bish4l.ui.component.DraggableScrollbar

import hyro.music.bish4l.ui.component.EmptyPlaceholder

import hyro.music.bish4l.ui.component.IconButton

import hyro.music.bish4l.ui.component.LocalBottomSheetPageState
import hyro.music.bish4l.ui.component.LocalMenuState

import hyro.music.bish4l.ui.component.PlaylistTopBar

import hyro.music.bish4l.ui.component.OverlayEditButton

import hyro.music.bish4l.ui.component.SongListItem


import hyro.music.bish4l.ui.component.SortHeader

import hyro.music.bish4l.ui.component.TextFieldDialog

import hyro.music.bish4l.ui.menu.CustomThumbnailMenu


import hyro.music.bish4l.ui.menu.LocalPlaylistMenu

import hyro.music.bish4l.ui.menu.SelectionSongMenu

import hyro.music.bish4l.ui.menu.SongMenu

import hyro.music.bish4l.ui.screens.settings.DarkMode




import hyro.music.bish4l.utils.PlaylistCovers
import hyro.music.bish4l.utils.rememberEnumPreference

import hyro.music.bish4l.utils.rememberPreference

import android.widget.Toast

import hyro.music.bish4l.utils.reportException

import hyro.music.bish4l.viewmodels.LocalPlaylistViewModel

import com.yalantis.ucrop.UCrop

import io.ktor.client.plugins.ClientRequestException

import kotlinx.coroutines.Dispatchers

import kotlinx.coroutines.launch

import kotlinx.coroutines.withContext

import sh.calvin.reorderable.ReorderableItem

import sh.calvin.reorderable.rememberReorderableLazyListState

import java.time.LocalDateTime


@SuppressLint("RememberReturnType")
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LocalPlaylistScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    viewModel: LocalPlaylistViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val menuState = LocalMenuState.current
    val database = LocalDatabase.current
    val syncUtils = LocalSyncUtils.current
    val haptic = LocalHapticFeedback.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()

    val playlist by viewModel.playlist.collectAsState()
    val songs by viewModel.playlistSongs.collectAsState()

    val overrideThumbnail = remember { mutableStateOf<String?>(null) }
    val mutableSongs = remember { mutableStateListOf<PlaylistSong>() }
    val playlistLength =
        remember(songs) {
            songs.fastSumBy { it.song.song.duration }
        }
    val (sortType, onSortTypeChange) = rememberEnumPreference(
        PlaylistSongSortTypeKey,
        PlaylistSongSortType.CUSTOM
    )
    val (sortDescending, onSortDescendingChange) = rememberPreference(
        PlaylistSongSortDescendingKey,
        true
    )
    var locked by rememberPreference(PlaylistEditLockKey, defaultValue = true)

    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var isSearching by rememberSaveable { mutableStateOf(false) }
    var showSongPicker by rememberSaveable { mutableStateOf(false) }

    var query by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue())
    }

    val filteredSongs =
        remember(songs, query) {
            if (query.text.isEmpty()) {
                songs
            } else {
                songs.filter { song ->
                    song.song.song.title
                        .contains(query.text, ignoreCase = true) ||
                            song.song.artists
                                .fastAny { it.name.contains(query.text, ignoreCase = true) }
                }
            }
        }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(isSearching) {
        if (isSearching) {
            focusRequester.requestFocus()
        }
    }

    LaunchedEffect(songs) {
        if (songs.isNotEmpty()) {
            viewModel.fetchSuggestions()
        }
    }

    var inSelectMode by rememberSaveable { mutableStateOf(false) }
    val selection = rememberSaveable(
        saver = listSaver<MutableList<Int>, Int>(
            save = { it.toList() },
            restore = { it.toMutableStateList() }
        )
    ) { mutableStateListOf() }
    val onExitSelectionMode = {
        inSelectMode = false
        selection.clear()
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            coroutineScope.launch(Dispatchers.IO) {
                try {
                    context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                        outputStream.bufferedWriter().use { writer ->
                            writer.write("Title,Artist,Album,Duration,URL\n")
                            songs.forEach { playlistSong ->
                                val song = playlistSong.song
                                val title = song.song.title.replace("\"", "\"\"")
                                val artist = song.artists.joinToString(", ") { it.name }.replace("\"", "\"\"")
                                val album = song.album?.title?.replace("\"", "\"\"") ?: ""
                                val duration = song.song.duration
                                val url = "https://music.youtube.com/watch?v=${song.song.id}"
                                writer.write("\"$title\",\"$artist\",\"$album\",$duration,$url\n")
                            }
                        }
                    }
                    withContext(Dispatchers.Main) {
                        snackbarHostState.showSnackbar(context.getString(R.string.export_successful))
                    }
                } catch (e: Exception) {
                    hyro.music.bish4l.utils.ErrorReporter.record(e, hyro.music.bish4l.utils.ErrorReporter.Category.STORAGE, "playlist CSV export")
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Export failed", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    val bottomSheetPageState = LocalBottomSheetPageState.current
    if (isSearching) {
        BackHandler(enabled = !menuState.isVisible && !bottomSheetPageState.isVisible) {
            isSearching = false
            query = TextFieldValue()
        }
    } else if (inSelectMode) {
        BackHandler(enabled = !menuState.isVisible && !bottomSheetPageState.isVisible, onBack = onExitSelectionMode)
    }

    val downloadUtil = LocalDownloadUtil.current
    var downloadState by remember {
        mutableIntStateOf(Download.STATE_STOPPED)
    }

    val editable: Boolean = playlist?.playlist?.isEditable == true

    val songIds = remember(songs) { songs.map { it.song.id } }
    val mix = rememberPlaylistMix(viewModel.playlistId, editable, songIds)
    var mixToEdit by rememberSaveable { mutableStateOf<Pair<String, String>?>(null) }
    mixToEdit?.let { (first, second) ->
        val a = songs.firstOrNull { it.song.id == first }?.song
        val b = songs.firstOrNull { it.song.id == second }?.song
        if (a != null && b != null) {
            // The next two mixes are probably opened after this one.
            val next = songIds.zipWithNext().indexOf(first to second).let { if (it < 0) emptyList() else songIds.drop(it + 2).take(2) }
            MixEditor(viewModel.playlistId, a, b, next) { mixToEdit = null }
        }
    }

    LaunchedEffect(songs) {
        selection.fastForEachReversed { mapId ->
            if (songs.find { it.map.id == mapId } == null) {
                selection.remove(Integer.valueOf(mapId))
            }
        }
    }

    LaunchedEffect(songs) {
        mutableSongs.apply {
            clear()
            addAll(songs)
        }
        if (songs.isEmpty()) return@LaunchedEffect
        downloadUtil.downloads.collect { downloads ->
            downloadState =
                if (songs.all { downloads[it.song.id]?.state == Download.STATE_COMPLETED }) {
                    Download.STATE_COMPLETED
                } else if (songs.all {
                        downloads[it.song.id]?.state == Download.STATE_QUEUED ||
                                downloads[it.song.id]?.state == Download.STATE_DOWNLOADING ||
                                downloads[it.song.id]?.state == Download.STATE_COMPLETED
                    }
                ) {
                    Download.STATE_DOWNLOADING
                } else {
                    Download.STATE_STOPPED
                }
        }
    }

    var showEditDialog by remember {
        mutableStateOf(false)
    }

    if (showEditDialog) {
        playlist?.playlist?.let { playlistEntity ->
            TextFieldDialog(
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.edit),
                        contentDescription = null
                    )
                },
                title = { Text(text = stringResource(R.string.edit_playlist)) },
                onDismiss = { showEditDialog = false },
                initialTextFieldValue = TextFieldValue(
                    playlistEntity.name,
                    TextRange(playlistEntity.name.length)
                ),
                onDone = { name ->
                    database.query {
                        update(
                            playlistEntity.copy(
                                name = name,
                                lastUpdateTime = LocalDateTime.now()
                            )
                        )
                    }
                    viewModel.viewModelScope.launch(Dispatchers.IO) {
                        playlistEntity.browseId?.let { YouTube.renamePlaylist(it, name) }
                    }
                },
            )
        }
    }

    var showRemoveDownloadDialog by remember {
        mutableStateOf(false)
    }

    if (showRemoveDownloadDialog) {
        DefaultDialog(
            onDismiss = { showRemoveDownloadDialog = false },
            content = {
                Text(
                    text = stringResource(
                        R.string.remove_download_playlist_confirm,
                        playlist?.playlist!!.name
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
            },
            buttons = {
                TextButton(
                    onClick = { showRemoveDownloadDialog = false },
                ) {
                    Text(text = stringResource(android.R.string.cancel))
                }

                TextButton(
                    onClick = {
                        showRemoveDownloadDialog = false
                        if (!editable) {
                            database.transaction {
                                playlist?.id?.let { clearPlaylist(it) }
                            }
                        }
                        songs.forEach { song ->
                            DownloadService.sendRemoveDownload(
                                context,
                                ExoDownloadService::class.java,
                                song.song.id,
                                false
                            )
                        }
                    }
                ) {
                    Text(text = stringResource(android.R.string.ok))
                }
            },
        )
    }

    var showDeletePlaylistDialog by remember {
        mutableStateOf(false)
    }
    if (showDeletePlaylistDialog) {
        DefaultDialog(
            onDismiss = { showDeletePlaylistDialog = false },
            content = {
                Text(
                    text = stringResource(
                        R.string.delete_playlist_confirm,
                        playlist?.playlist!!.name
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = 18.dp)
                )
            },
            buttons = {
                TextButton(
                    onClick = {
                        showDeletePlaylistDialog = false
                    }
                ) {
                    Text(text = stringResource(android.R.string.cancel))
                }
                TextButton(
                    onClick = {
                        showDeletePlaylistDialog = false
                        database.query {
                            playlist?.let { delete(it.playlist) }
                        }
                        viewModel.viewModelScope.launch(Dispatchers.IO) {
                            playlist?.playlist?.browseId?.let { YouTube.deletePlaylist(it) }
                        }
                        navController.popBackStack()
                    }
                ) {
                    Text(text = stringResource(android.R.string.ok))
                }
            }
        )
    }

    val headerItems = 2
    val swipeRemoveEnabled by rememberPreference(SwipeToRemoveSongKey, defaultValue = false)
    val lazyListState = rememberLazyListState()
    var dragInfo by remember {
        mutableStateOf<Pair<Int, Int>?>(null)
    }
    val reorderableState = rememberReorderableLazyListState(
        lazyListState = lazyListState,
        scrollThresholdPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues()
    ) { from, to ->
        if (to.index >= headerItems && from.index >= headerItems) {
            val currentDragInfo = dragInfo
            dragInfo = if (currentDragInfo == null) {
                (from.index - headerItems) to (to.index - headerItems)
            } else {
                currentDragInfo.first to (to.index - headerItems)
            }

            mutableSongs.move(from.index - headerItems, to.index - headerItems)
        }
    }

    LaunchedEffect(reorderableState.isAnyItemDragging) {
        if (!reorderableState.isAnyItemDragging) {
            dragInfo?.let { (from, to) ->
                database.transaction {
                    move(viewModel.playlistId, from, to)
                }

                
                if (viewModel.playlist.value?.playlist?.browseId != null) {
                    viewModel.viewModelScope.launch(Dispatchers.IO) {
                        val playlistSongMap = database.playlistSongMaps(viewModel.playlistId, 0)
                        val successorIndex = if (from > to) to else to + 1
                        val successorSetVideoId = playlistSongMap.getOrNull(successorIndex)?.setVideoId

                        playlistSongMap.getOrNull(from)?.setVideoId?.let { setVideoId ->
                            YouTube.moveSongPlaylist(
                                viewModel.playlist.value?.playlist?.browseId!!,
                                setVideoId,
                                successorSetVideoId
                            )
                        }
                    }
                }

                dragInfo = null
            }
        }
    }

    val onDownload: () -> Unit = {
        when (downloadState) {
            Download.STATE_COMPLETED -> showRemoveDownloadDialog = true
            Download.STATE_DOWNLOADING -> {
                songs.forEach { song ->
                    DownloadService.sendRemoveDownload(
                        context,
                        ExoDownloadService::class.java,
                        song.song.id,
                        false
                    )
                }
            }
            else -> {
                songs.forEach { song ->
                    val downloadRequest = DownloadRequest
                        .Builder(song.song.id, song.song.id.toUri())
                        .setCustomCacheKey(song.song.id)
                        .setData(song.song.song.title.toByteArray())
                        .build()
                    DownloadService.sendAddDownload(
                        context,
                        ExoDownloadService::class.java,
                        downloadRequest,
                        false
                    )
                }
            }
        }
    }

    var showAiModifyDialog by rememberSaveable { mutableStateOf(false) }
    if (showAiModifyDialog) {
        AiModifyPlaylistDialog(
            playlistId = viewModel.playlistId,
            currentSongs = songs,
            onDismiss = { showAiModifyDialog = false }
        )
    }

    val hazeState = remember { dev.chrisbanes.haze.HazeState() }

    Box(
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(modifier = Modifier.fillMaxSize().haze(hazeState)) {
            hyro.music.bish4l.ui.component.AnimatedPlaylistGradient(
                thumbnailUrl = overrideThumbnail.value ?: playlist?.thumbnails?.firstOrNull(),
                modifier = Modifier.fillMaxSize(),
                scrollState = lazyListState,
                moving = mixToEdit == null,
            )
            val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
            val basePadding = LocalPlayerAwareWindowInsets.current.union(WindowInsets.ime).asPaddingValues()
            val bottomPadding = androidx.compose.foundation.layout.WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + hyro.music.bish4l.constants.MiniPlayerHeight

            LazyColumn(
                state = lazyListState,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    top = basePadding.calculateTopPadding(),
                    start = basePadding.calculateStartPadding(layoutDirection),
                    end = basePadding.calculateEndPadding(layoutDirection),
                    bottom = bottomPadding
                ),
            ) {
            playlist?.let { playlist ->
                if (playlist.songCount == 0 && (playlist.playlist.remoteSongCount ?: 0) == 0) {
                    item(key = "empty_placeholder", contentType = "empty") {
                        EmptyPlaceholder(
                            icon = R.drawable.music_note,
                            text = stringResource(R.string.playlist_is_empty),
                            modifier = Modifier.animateItem()
                        )
                    }
                } else {
                    if (!isSearching) {
                        item(key = "playlist_header", contentType = "header") {
                            LocalPlaylistHeader(
                                playlist = playlist,
                                songs = songs,
                                overrideThumbnail = overrideThumbnail,
                                mix = mix,
                                snackbarHostState = snackbarHostState,
                                modifier = Modifier.animateItem()
                            )
                        }
                    }

                    item(key = "controls_row", contentType = "controls") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .padding(start = 16.dp)
                                .animateItem(),
                        ) {
                            SortHeader(
                                sortType = sortType,
                                sortDescending = sortDescending,
                                onSortTypeChange = onSortTypeChange,
                                onSortDescendingChange = onSortDescendingChange,
                                sortTypeText = { sortType ->
                                    when (sortType) {
                                        PlaylistSongSortType.CUSTOM -> R.string.sort_by_custom
                                        PlaylistSongSortType.CREATE_DATE -> R.string.sort_by_create_date
                                        PlaylistSongSortType.NAME -> R.string.sort_by_name
                                        PlaylistSongSortType.ARTIST -> R.string.sort_by_artist
                                        PlaylistSongSortType.PLAY_TIME -> R.string.sort_by_play_time
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                            if (editable) {
                                val description = if (locked) "Unlock playlist" else "Lock playlist"
                                TooltipBox(
                                    positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
                                    tooltip = { PlainTooltip { Text(description) } },
                                    state = rememberTooltipState(),
                                ) {
                                    FrostedRoundButton(
                                        icon = if (locked) R.drawable.lock else R.drawable.lock_open,
                                        description = description,
                                        onClick = { locked = !locked },
                                        size = 44.dp,
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            itemsIndexed(
                items = if (isSearching) filteredSongs else mutableSongs,
                key = { _, song -> song.map.id },
                contentType = { _, _ -> "song" },
            ) { index, song ->
                ReorderableItem(
                    state = reorderableState,
                    key = song.map.id,
                ) {
                    val currentItem by rememberUpdatedState(song)

                    fun deleteFromPlaylist() {
                        database.transaction {
                            playlist?.playlist?.browseId?.let { syncUtils.removeFromAccount(it, currentItem.map.songId, currentItem.map.setVideoId) }
                            move(
                                currentItem.map.playlistId,
                                currentItem.map.position,
                                Int.MAX_VALUE
                            )
                            delete(currentItem.map.copy(position = Int.MAX_VALUE))
                        }
                    }

                    val onCheckedChange: (Boolean) -> Unit = {
                        if (it) {
                            selection.add(song.map.id)
                        } else {
                            selection.remove(Integer.valueOf(song.map.id))
                        }
                    }

                    val content: @Composable () -> Unit = {
                        val isCurrentlyPlaying = song.song.id == mediaMetadata?.id
                        val itemShape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
                        SongListItem(
                            song = song.song,
                            isActive = false, // Handle highlight manually below
                            isPlaying = isCurrentlyPlaying && isPlaying,
                            showInLibraryIcon = true,
                            shape = itemShape,
                            color = Color.Transparent,
                            trailingContent = {
                                if (inSelectMode) {
                                    Checkbox(
                                        checked = selection.contains(song.map.id),
                                        onCheckedChange = onCheckedChange
                                    )
                                } else {
                                    MixSongInfo(mix.info(song.song.id))
                                    IconButton(
                                        onClick = {
                                            menuState.show {
                                                SongMenu(
                                                    originalSong = song.song,
                                                    playlistSong = song,
                                                    playlistBrowseId = playlist?.playlist?.browseId,
                                                    navController = navController,
                                                    onDismiss = menuState::dismiss,
                                                )
                                            }
                                        },
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.more_vert),
                                            contentDescription = null,
                                        )
                                    }

                                    if (sortType == PlaylistSongSortType.CUSTOM && !locked && !inSelectMode && !isSearching && editable) {
                                        IconButton(
                                            onClick = { },
                                            modifier = Modifier.draggableHandle(),
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.drag_handle),
                                                contentDescription = null,
                                            )
                                        }
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (isCurrentlyPlaying) {
                                        Modifier.background(
                                            color = pageInk.copy(alpha = 0.10f),
                                            shape = itemShape
                                        )
                                    } else Modifier
                                )
                                .combinedClickable(
                                    onClick = {
                                        if (inSelectMode) {
                                            onCheckedChange(!selection.contains(song.map.id))
                                        } else if (song.song.id == mediaMetadata?.id) {
                                            playerConnection.togglePlayPause()
                                        } else {
                                            playerConnection.playQueue(
                                                ListQueue(
                                                    title = playlist!!.playlist.name,
                                                    items = songs.map { it.song.toMediaItem() },
                                                    startIndex = songs.indexOfFirst { it.map.id == song.map.id },
                                                    playlistId = viewModel.playlistId,
                                                ),
                                            )
                                        }
                                    },
                                    onLongClick = {
                                        if (!inSelectMode) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            inSelectMode = true
                                            onCheckedChange(true)
                                        }
                                    },
                                ),
                        )
                    }

                    val following = if (mix.on && !isSearching && !inSelectMode) mutableSongs.getOrNull(index + 1) else null
                    Column(modifier = Modifier.animateItem()) {
                        if (locked || inSelectMode || !swipeRemoveEnabled) {
                            content()
                        } else {
                            SwipeToRemove(onRemove = ::deleteFromPlaylist, content = content)
                        }
                        if (following != null) {
                            MixBetween(remember(mix, song.song.id, following.song.id) { mix.between(song.song.id, following.song.id) }) {
                                mixToEdit = song.song.id to following.song.id
                            }
                        }
                    }
                }
            }



        }

        DraggableScrollbar(
            modifier = Modifier
                .padding(
                    LocalPlayerAwareWindowInsets.current.union(WindowInsets.ime)
                        .asPaddingValues()
                )
                .align(Alignment.CenterEnd),
            scrollState = lazyListState,
            headerItems = 2
        )
        }



        PlaylistTopBar(
            navController = navController,
            hazeState = hazeState,
            lazyListState = lazyListState,
            title = playlist?.playlist?.name.orEmpty(),
            inSelectMode = inSelectMode,
            selectionTitle = pluralStringResource(R.plurals.n_selected, selection.size, selection.size),
            isSearching = isSearching,
            query = query,
            onQueryChange = { query = it },
            onStartSearch = { isSearching = true },
            onDismissSearch = {
                isSearching = false
                query = TextFieldValue()
            },
            onExitSelectionMode = onExitSelectionMode,
            downloadState = downloadState.takeIf { songs.isNotEmpty() },
            onDownload = onDownload,
            onMore = playlist?.let { shown ->
                {
                    menuState.show {
                        LocalPlaylistMenu(
                            playlist = shown,
                            songs = songs,
                            context = context,
                            downloadState = downloadState,
                            onEdit = { showEditDialog = true },
                            onSync = {
                                syncUtils.syncPlaylist(shown.playlist.browseId!!, shown.id)
                                coroutineScope.launch(Dispatchers.Main) {
                                    snackbarHostState.showSnackbar(context.getString(R.string.playlist_synced))
                                }
                            },
                            onDelete = { showDeletePlaylistDialog = true },
                            onModifyWithAi = { showAiModifyDialog = true },
                            onDownload = onDownload,
                            onExport = { exportCsvLauncher.launch("${shown.playlist.name}_export.csv") },
                            onQueue = {
                                playerConnection.addToQueue(items = songs.map { it.song.toMediaItem() })
                            },
                            onDismiss = { menuState.dismiss() }
                        )
                    }
                }
            },
            selectionActions = {
                Checkbox(
                    checked = selection.size == songs.size && selection.isNotEmpty(),
                    onCheckedChange = {
                        if (selection.size == songs.size) {
                            selection.clear()
                        } else {
                            selection.clear()
                            selection.addAll(songs.map { it.map.id })
                        }
                    }
                )
                IconButton(
                    enabled = selection.isNotEmpty(),
                    onClick = {
                        menuState.show {
                            SelectionSongMenu(
                                songSelection = selection.mapNotNull { mapId ->
                                    songs.find { it.map.id == mapId }?.song
                                },
                                songPosition = selection.mapNotNull { mapId ->
                                    songs.find { it.map.id == mapId }?.map
                                },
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
            modifier =
            Modifier
                .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.union(WindowInsets.ime))
                .align(Alignment.BottomCenter),
        )
    }
}

/** On its own, so that rows are only made ready for it where it is switched on. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeToRemove(onRemove: () -> Unit, content: @Composable () -> Unit) {
    val remove by rememberUpdatedState(onRemove)
    val state = rememberSwipeToDismissBoxState(positionalThreshold = { totalDistance -> totalDistance })
    var isRemoved by remember { mutableStateOf(false) }
    LaunchedEffect(state.currentValue) {
        if (state.currentValue == SwipeToDismissBoxValue.Settled) {
            isRemoved = false
        } else if (!isRemoved) {
            isRemoved = true
            remove()
        }
    }
    SwipeToDismissBox(state = state, backgroundContent = {}) { content() }
}

@Composable
fun LocalPlaylistHeader(
    playlist: Playlist,
    songs: List<PlaylistSong>,
    overrideThumbnail: MutableState<String?>,
    mix: PlaylistMix,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val context = LocalContext.current
    val database = LocalDatabase.current
    val menuState = LocalMenuState.current
    val syncUtils = LocalSyncUtils.current
    val scope = rememberCoroutineScope()

    val playlistLength =
        remember(songs) {
            songs.fastSumBy { it.song.song.duration }
        }

    val liked = playlist.playlist.bookmarkedAt != null
    val editable: Boolean = playlist.playlist.isEditable

    val overrideThumbnail = remember {mutableStateOf<String?>(null)}
    var isCustomThumbnail: Boolean = isChosenCover(playlist.playlist.thumbnailUrl)


    val result = remember { mutableStateOf<Uri?>(null) }
    var pendingCropDestUri by remember { mutableStateOf<Uri?>(null) }
    var showEditNoteDialog by remember { mutableStateOf(false) }

    val cropLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == android.app.Activity.RESULT_OK) {
            val output = res.data?.let { UCrop.getOutput(it) } ?: pendingCropDestUri
            if (output != null) result.value = output
        }
    }

    val (darkMode, _) = rememberEnumPreference(
        DarkModeKey,
        defaultValue = DarkMode.ON
    )

    val cropColor = MaterialTheme.colorScheme
    val darkTheme = darkMode == DarkMode.ON || (darkMode == DarkMode.AUTO && isSystemInDarkTheme())

    val pickLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { sourceUri ->
            val destFile = java.io.File(context.cacheDir, "playlist_cover_crop_${System.currentTimeMillis()}.jpg")
            val destUri = FileProvider.getUriForFile(context, "${context.packageName}.FileProvider", destFile)
            pendingCropDestUri = destUri
    
            val options = UCrop.Options().apply {
                setCompressionFormat(Bitmap.CompressFormat.JPEG)
                setCompressionQuality(90)
                setHideBottomControls(true)
                setToolbarTitle(context.getString(R.string.edit_playlist_cover))
                
                setStatusBarLight(!darkTheme)

                setToolbarColor(cropColor.surface.toArgb())
                setToolbarWidgetColor(cropColor.inverseSurface.toArgb())
                setRootViewBackgroundColor(cropColor.surface.toArgb())
                setLogoColor(cropColor.surface.toArgb())
            }

            val intent = UCrop.of(sourceUri, destUri)
                .withAspectRatio(1f, 1f)
                .withOptions(options)
                .getIntent(context)
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            cropLauncher.launch(intent)
        }
    }

    LaunchedEffect(result.value) {
        val uri = result.value ?: return@LaunchedEffect
        withContext(Dispatchers.IO) {
            val own = try {
                PlaylistCovers.keep(context, playlist.id, uri)
            } catch (e: Exception) {
                reportException(e)
                uri.toString()
            }
            when {
                playlist.playlist.browseId == null -> {
                    overrideThumbnail.value = own
                    isCustomThumbnail = true

                    
                    database.query {
                        update(playlist.playlist.copy(thumbnailUrl = own))
                    }
                }

                else -> {
                    val bytes = uriToByteArray(context, uri)
                    YouTube.uploadCustomThumbnailLink(
                        playlist.playlist.browseId!!,
                        bytes!!
                    ).onSuccess { answer ->
                        // YouTube doesn't always send the new address back; its next sync does.
                        val newThumbnailUrl = answer?.takeIf(::isChosenCover) ?: own
                        syncUtils.coverSent(playlist.playlist.browseId!!)
                        overrideThumbnail.value = newThumbnailUrl
                        isCustomThumbnail = true

                        
                        database.query {
                            update(playlist.playlist.copy(thumbnailUrl = newThumbnailUrl))
                        }
                    }.onFailure {
                        reportException(it)

                        syncUtils.coverRefused(playlist.playlist.browseId!!)
                        overrideThumbnail.value = own
                        isCustomThumbnail = true
                        database.query {
                            update(playlist.playlist.copy(thumbnailUrl = own))
                        }

                        val refused = (it as? ClientRequestException)?.response
                        if (refused != null) {
                            // Which of the three steps YouTube refused; the address holds nothing personal.
                            android.util.Log.w("PlaylistCover", "Refused: ${refused.status.value} at ${refused.call.request.url.encodedPath}")
                        }
                        snackbarHostState.showSnackbar(
                            message = context.getString(
                                if (refused?.status?.value == 403) R.string.playlist_cover_refused else R.string.playlist_cover_not_sent,
                            ),
                            duration = SnackbarDuration.Long,
                        )
                    }
                }
            }
        }
    }

        if (showEditNoteDialog) {
            ActionPromptDialog(
                title = stringResource(R.string.edit_playlist_cover),
                onDismiss = { showEditNoteDialog = false },
                onConfirm = {
                    showEditNoteDialog = false
                    pickLauncher.launch(
                        PickVisualMediaRequest(mediaType = ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onCancel = { showEditNoteDialog = false }
            ) {
                if (playlist.playlist.browseId != null) {
                    Text(
                        text = stringResource(R.string.edit_playlist_cover_note),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(8.dp))
                }
                Text(
                    text = stringResource(R.string.edit_playlist_cover_note_wait),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
        }
        
    // The count YouTube gave, until the songs themselves are here.
    val songCount = if (playlist.songCount == 0) playlist.playlist.remoteSongCount ?: 0 else playlist.songCount
    CollectionHeader(
        title = playlist.playlist.name,
        details = joinByBullet(
            pluralStringResource(R.plurals.n_song, songCount, songCount),
            if (playlistLength > 0) formatListeningDuration(playlistLength * 1000L) else null,
        ),
        onPlay = {
            playerConnection.playQueue(
                ListQueue(
                    title = playlist.playlist.name,
                    items = songs.map { it.song.toMediaItem() },
                    playlistId = playlist.id,
                )
            )
        },
        onShuffle = {
            playerConnection.playQueue(
                ListQueue(
                    title = playlist.playlist.name,
                    items = songs.map { it.song.toMediaItem() },
                    startIndex = if (songs.isNotEmpty()) kotlin.random.Random.nextInt(songs.size) else 0,
                    playlistId = playlist.id,
                ),
                startShuffled = true,
            )
        },
        trailing = {
            if (mix.available) MixButton(mix)
        },
        modifier = modifier,
        below = { MixProgress(mix, Modifier.padding(top = 14.dp)) },
    ) {
            when (playlist.thumbnails.size) {
                0 -> Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.queue_music),
                            contentDescription = null,
                            modifier = Modifier.size(80.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                1 -> {
                    AsyncImage(
                        model = overrideThumbnail.value ?: playlist.thumbnails[0],
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (editable) {
                        OverlayEditButton(
                            visible = true,
                            alignment = Alignment.BottomEnd,
                            onClick = {
                                if (isCustomThumbnail) {
                                    menuState.show {
                                        CustomThumbnailMenu(
                                            onEdit = {
                                                pickLauncher.launch(
                                                    PickVisualMediaRequest(mediaType = ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            },
                                            onRemove = {
                                                PlaylistCovers.forget(context, playlist.id)
                                                playlist.playlist.browseId?.let(syncUtils::coverSent)
                                                when {
                                                    playlist.playlist.browseId == null -> {
                                                        overrideThumbnail.value = null
                                                        database.query {
                                                            update(playlist.playlist.copy(thumbnailUrl = null))
                                                        }
                                                    }
                                                    else -> {
                                                        scope.launch(Dispatchers.IO) {
                                                            YouTube.removeThumbnailPlaylist(playlist.playlist.browseId!!).onSuccess { newThumbnailUrl -> 
                                                                overrideThumbnail.value = newThumbnailUrl
                                                                database.query {
                                                                    update(playlist.playlist.copy(thumbnailUrl = newThumbnailUrl))
                                                                }
                                                            }.onFailure {
                                                                overrideThumbnail.value = null
                                                                database.query {
                                                                    update(playlist.playlist.copy(thumbnailUrl = null))
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                                isCustomThumbnail = false 
                                            },
                                            onDismiss = menuState::dismiss
                                        )
                                    }
                                } else {
                                    showEditNoteDialog = true
                                }
                            }
                        )
                    }
                }
                else -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        listOf(
                            Alignment.TopStart,
                            Alignment.TopEnd,
                            Alignment.BottomStart,
                            Alignment.BottomEnd,
                        ).fastForEachIndexed { index, alignment ->
                            AsyncImage(
                                model = playlist.thumbnails.getOrNull(index),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .align(alignment)
                                    .fillMaxSize(0.5f)
                            )
                        }
                    }
                    if (editable) {
                        OverlayEditButton(
                            visible = true,
                            alignment = Alignment.BottomEnd,
                            onClick = {
                                if (isCustomThumbnail) {
                                    menuState.show {
                                        CustomThumbnailMenu(
                                            onEdit = {
                                                pickLauncher.launch(
                                                    PickVisualMediaRequest(mediaType = ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            },
                                            onRemove = {
                                                PlaylistCovers.forget(context, playlist.id)
                                                playlist.playlist.browseId?.let(syncUtils::coverSent)
                                                when {
                                                    playlist.playlist.browseId == null -> {
                                                        overrideThumbnail.value = null
                                                        database.query {
                                                            update(playlist.playlist.copy(thumbnailUrl = null))
                                                        }
                                                    }
                                                    else -> {
                                                        scope.launch(Dispatchers.IO) {
                                                            YouTube.removeThumbnailPlaylist(playlist.playlist.browseId!!).onSuccess { newThumbnailUrl ->
                                                                overrideThumbnail.value = newThumbnailUrl
                                                                database.query {
                                                                    update(playlist.playlist.copy(thumbnailUrl = newThumbnailUrl))
                                                                }
                                                            }.onFailure {
                                                                overrideThumbnail.value = null
                                                                database.query {
                                                                    update(playlist.playlist.copy(thumbnailUrl = null))
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                                isCustomThumbnail = false 
                                            },
                                            onDismiss = menuState::dismiss
                                        )
                                    }
                                } else {
                                    showEditNoteDialog = true
                                }
                            }
                        )
                    }
                }
            }
    }
}

fun uriToByteArray(context: Context, uri: Uri): ByteArray? {
    return try {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    } catch (e: SecurityException) {
        hyro.music.bish4l.utils.ErrorReporter.record(e, hyro.music.bish4l.utils.ErrorReporter.Category.PERMISSION, "read picked file")
        null
    }
}


