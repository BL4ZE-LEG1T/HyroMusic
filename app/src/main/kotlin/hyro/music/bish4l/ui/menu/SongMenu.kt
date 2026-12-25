

package hyro.music.bish4l.ui.menu
import androidx.compose.foundation.layout.fillMaxWidth
import android.content.Intent
import com.music.innertube.utils.ShareHelper
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.music.innertube.YouTube
import hyro.music.bish4l.LocalDatabase
import hyro.music.bish4l.LocalDownloadUtil
import hyro.music.bish4l.LocalListenTogetherManager
import hyro.music.bish4l.LocalPlayerConnection
import hyro.music.bish4l.LocalSyncUtils
import hyro.music.bish4l.R
import hyro.music.bish4l.ui.component.CompactQuickActionRow
import hyro.music.bish4l.ui.component.HeartBurstIcon
import hyro.music.bish4l.ui.component.QuickActionItem
import hyro.music.bish4l.constants.EnableExportAsMp3Key
import hyro.music.bish4l.constants.ExportDirectoryUriKey
import hyro.music.bish4l.constants.ExportedSongIdsKey
import hyro.music.bish4l.constants.ExportingSongIdsKey
import hyro.music.bish4l.constants.ListItemHeight
import hyro.music.bish4l.constants.ListThumbnailSize
import hyro.music.bish4l.db.entities.ArtistEntity
import hyro.music.bish4l.db.entities.Event
import hyro.music.bish4l.db.entities.SpeedDialItem
import hyro.music.bish4l.db.entities.PlaylistSong
import hyro.music.bish4l.db.entities.Song
import hyro.music.bish4l.extensions.toMediaItem
import hyro.music.bish4l.models.toMediaMetadata
import hyro.music.bish4l.playback.ExoDownloadService
import hyro.music.bish4l.playback.queues.YouTubeQueue
import hyro.music.bish4l.ui.component.ListDialog
import hyro.music.bish4l.ui.component.LocalBottomSheetPageState
import hyro.music.bish4l.ui.component.Material3MenuGroup
import hyro.music.bish4l.ui.component.Material3MenuItemData
import hyro.music.bish4l.ui.component.SongListItem
import hyro.music.bish4l.ui.component.TextFieldDialog
import hyro.music.bish4l.ui.utils.ShowMediaInfo
import hyro.music.bish4l.utils.rememberPreference
import hyro.music.bish4l.viewmodels.CachePlaylistViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SongMenu(
    originalSong: Song,
    event: Event? = null,
    navController: NavController,
    playlistSong: PlaylistSong? = null,
    playlistBrowseId: String? = null,
    onDismiss: () -> Unit,
    isFromCache: Boolean = false,
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val songState = database.song(originalSong.id).collectAsState(initial = originalSong)
    val song = songState.value ?: originalSong
    val download by LocalDownloadUtil.current.getDownload(originalSong.id)
        .collectAsState(initial = null)
    val coroutineScope = rememberCoroutineScope()
    val syncUtils = LocalSyncUtils.current
    val listenTogetherManager = LocalListenTogetherManager.current
    val scope = rememberCoroutineScope()

    val (enableExportAsMp3) = rememberPreference(key = EnableExportAsMp3Key, defaultValue = false)
    val (exportDirectoryUri) = rememberPreference(key = ExportDirectoryUriKey, defaultValue = "")
    val (exportingSongIds) = rememberPreference(key = ExportingSongIdsKey, defaultValue = "")
    val (exportedSongIds) = rememberPreference(key = ExportedSongIdsKey, defaultValue = "")
    val (exportProgressRaw) = rememberPreference(key = hyro.music.bish4l.constants.ExportProgressKey, defaultValue = "")

    val isExporting = remember(exportingSongIds, song.id) { exportingSongIds.split(",").contains(song.id) }
    val isExported = remember(exportedSongIds, song.id) { exportedSongIds.split(",").contains(song.id) }
    val exportProgress = remember(exportProgressRaw, song.id) {
        exportProgressRaw.split(",").find { it.startsWith("${song.id}:") }?.substringAfter(":")?.toIntOrNull()
    }

    var refetchIconDegree by remember { mutableFloatStateOf(0f) }

    val cacheViewModel = hiltViewModel<CachePlaylistViewModel>()

    val rotationAnimation by animateFloatAsState(
        targetValue = refetchIconDegree,
        animationSpec = tween(durationMillis = 800),
        label = "",
    )

    val isPinned by database.speedDialDao.isPinned(song.id).collectAsState(initial = false)

    val orderedArtists by produceState(initialValue = emptyList<ArtistEntity>(), song) {
        withContext(Dispatchers.IO) {
            val artistMaps = database.songArtistMap(song.id).sortedBy { it.position }
            val sorted = artistMaps.mapNotNull { map ->
                song.artists.firstOrNull { it.id == map.artistId }
            }
            value = sorted
        }
    }

    var showEditDialog by rememberSaveable {
        mutableStateOf(false)
    }

    val TextFieldValueSaver: Saver<TextFieldValue, *> = Saver(
        save = { it.text },
        restore = { text -> TextFieldValue(text, TextRange(text.length)) }
    )

    var titleField by rememberSaveable(stateSaver = TextFieldValueSaver) {
        mutableStateOf(TextFieldValue(song.song.title))
    }

    var artistField by rememberSaveable(stateSaver = TextFieldValueSaver) {
        mutableStateOf(TextFieldValue(song.artists.firstOrNull()?.name.orEmpty()))
    }

    if (showEditDialog) {
        TextFieldDialog(
            icon = {
                Icon(
                    painter = painterResource(R.drawable.edit),
                    contentDescription = null
                )
            },
            title = {
                Text(text = stringResource(R.string.edit_song))
            },
            textFields = listOf(
                stringResource(R.string.song_title) to titleField,
                stringResource(R.string.artist_name) to artistField
            ),
            onTextFieldsChange = { index, newValue ->
                if (index == 0) titleField = newValue
                else artistField = newValue
            },
            onDoneMultiple = { values ->
                val newTitle = values[0]
                val newArtist = values[1]

                coroutineScope.launch {
                    database.query {
                        update(song.song.copy(title = newTitle))
                        val artist = song.artists.firstOrNull()
                        if (artist != null) {
                            update(artist.copy(name = newArtist))
                        }
                    }

                    showEditDialog = false
                    onDismiss()
                }
            },
            onDismiss = { showEditDialog = false }
        )
    }

    var showChoosePlaylistDialog by rememberSaveable {
        mutableStateOf(false)
    }

    var showErrorPlaylistAddDialog by rememberSaveable {
        mutableStateOf(false)
    }

    AddToPlaylistDialog(
        isVisible = showChoosePlaylistDialog,
        onGetSong = { playlist ->
            coroutineScope.launch(Dispatchers.IO) {
                playlist.playlist.browseId?.let { browseId ->
                    YouTube.addToPlaylist(browseId, song.id)
                }
            }
            listOf(song.id)
        },
        onDismiss = {
            showChoosePlaylistDialog = false
        },
    )

    if (showErrorPlaylistAddDialog) {
        ListDialog(
            onDismiss = {
                showErrorPlaylistAddDialog = false
                onDismiss()
            },
        ) {
            item {
                ListItem(
                    headlineContent = { Text(text = stringResource(R.string.already_in_playlist)) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = {
                        Image(
                            painter = painterResource(R.drawable.close),
                            contentDescription = null,
                            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onBackground),
                            modifier = Modifier.size(ListThumbnailSize),
                        )
                    },
                    modifier = Modifier.clickable { showErrorPlaylistAddDialog = false },
                )
            }

            items(listOf(song)) { song ->
                SongListItem(song = song, color = Color.Transparent)
            }
        }
    }

    var showSelectArtistDialog by rememberSaveable {
        mutableStateOf(false)
    }


    if (showSelectArtistDialog) {
        ListDialog(
            onDismiss = { showSelectArtistDialog = false },
        ) {
            items(
                items = song.artists.distinctBy { it.id },
                key = { it.id },
            ) { artist ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .height(ListItemHeight)
                        .clickable {
                            navController.navigate("artist/${artist.id}")
                            showSelectArtistDialog = false
                            onDismiss()
                        }
                        .padding(horizontal = 12.dp),
                ) {
                    Box(
                        modifier = Modifier.padding(8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AsyncImage(
                            model = artist.thumbnailUrl,
                            contentDescription = null,
                            modifier = Modifier
                                .size(ListThumbnailSize)
                                .clip(CircleShape),
                        )
                    }
                    Text(
                        text = artist.name,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp),
                    )
                }
            }
        }
    }


    val bottomSheetPageState = LocalBottomSheetPageState.current
    val isGuest = listenTogetherManager?.isGuestPlaybackRestricted == true

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 4.dp),
    ) {
        CompactQuickActionRow(
            actions = listOfNotNull(
                QuickActionItem(
                    icon = {
                        HeartBurstIcon(
                            isLiked = song.song.liked,
                            iconSize = 22.dp
                        )
                    },
                    text = "Like",
                    onClick = {
                        val s = song.song.toggleLike()
                        database.query {
                            update(s)
                        }
                        syncUtils.likeSong(s)
                    }
                ),
                if (!isGuest) {
                    QuickActionItem(
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.radio),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                        },
                        text = "Start radio",
                        onClick = {
                            onDismiss()
                            playerConnection.playQueue(YouTubeQueue.radio(song.toMediaMetadata()))
                        }
                    )
                } else null,
                QuickActionItem(
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.playlist_add),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                    },
                    text = "Add",
                    onClick = { showChoosePlaylistDialog = true }
                ),
                QuickActionItem(
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.share),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                    },
                    text = "Share",
                    onClick = {
                        onDismiss()
                        val intent = Intent().apply {
                            action = Intent.ACTION_SEND
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, ShareHelper.song(song.id))
                        }
                        context.startActivity(Intent.createChooser(intent, null))
                    }
                )
            )
        )

        HorizontalDivider(
            color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.08f),
            thickness = 0.5.dp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
        )

        Material3MenuGroup(
            items = buildList {
                if (listenTogetherManager != null && listenTogetherManager.isGuestPlaybackRestricted) {
                    add(
                        Material3MenuItemData(
                            title = { Text(text = stringResource(R.string.suggest_to_host)) },
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.queue_music),
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp),
                                )
                            },
                            onClick = {
                                val durationMs = if (song.song.duration > 0) song.song.duration.toLong() * 1000L else null
                                val track = hyro.music.link.together.RoomTrack(
                                    videoId = song.id,
                                    title = song.song.title,
                                    artist = orderedArtists.joinToString(", ") { it.name },
                                    thumbnailUrl = song.thumbnailUrl,
                                    durationMs = durationMs,
                                )
                                listenTogetherManager.suggestTrack(track)
                                onDismiss()
                            }
                        )
                    )
                }
                if (!isGuest) {
                    add(
                        Material3MenuItemData(
                            title = { Text(text = stringResource(R.string.play_next)) },
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.playlist_play),
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp),
                                )
                            },
                            onClick = {
                                onDismiss()
                                playerConnection.playNext(song.toMediaItem())
                            }
                        )
                    )
                    add(
                        Material3MenuItemData(
                            title = { Text(text = stringResource(R.string.add_to_queue)) },
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.queue_music),
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp),
                                )
                            },
                            onClick = {
                                onDismiss()
                                playerConnection.addToQueue(song.toMediaItem())
                            }
                        )
                    )
                }
                add(
                    when (download?.state) {
                        Download.STATE_COMPLETED -> {
                            Material3MenuItemData(
                                title = {
                                    Text(
                                        text = stringResource(R.string.remove_download)
                                    )
                                },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.offline),
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp),
                                    )
                                },
                                onClick = {
                                    DownloadService.sendRemoveDownload(
                                        context,
                                        ExoDownloadService::class.java,
                                        song.id,
                                        false,
                                    )
                                }
                            )
                        }
                        Download.STATE_QUEUED, Download.STATE_DOWNLOADING -> {
                            Material3MenuItemData(
                                title = { Text(text = stringResource(R.string.downloading)) },
                                icon = {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp
                                    )
                                },
                                onClick = {
                                    DownloadService.sendRemoveDownload(
                                        context,
                                        ExoDownloadService::class.java,
                                        song.id,
                                        false,
                                    )
                                }
                            )
                        }
                        else -> {
                            Material3MenuItemData(
                                title = { Text(text = stringResource(R.string.action_download)) },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.download),
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp),
                                    )
                                },
                                onClick = {
                                    val downloadRequest =
                                        DownloadRequest
                                            .Builder(song.id, song.id.toUri())
                                            .setCustomCacheKey(song.id)
                                            .setData(song.song.title.toByteArray())
                                            .build()
                                    DownloadService.sendAddDownload(
                                        context,
                                        ExoDownloadService::class.java,
                                        downloadRequest,
                                        false,
                                    )
                                }
                            )
                        }
                    }
                )
                add(
                    Material3MenuItemData(
                        title = {
                            Text(
                                text = if (isPinned) "Unpin from Speed dial" else "Pin to Speed dial"
                            )
                        },
                        icon = {
                            Icon(
                                painter = painterResource(if (isPinned) R.drawable.remove else R.drawable.add),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                        },
                        onClick = {
                            coroutineScope.launch(Dispatchers.IO) {
                                if (isPinned) {
                                    database.speedDialDao.delete(song.id)
                                } else {
                                    database.speedDialDao.insert(
                                        SpeedDialItem(
                                            id = song.id,
                                            title = song.song.title,
                                            subtitle = song.artists.joinToString(", ") { it.name },
                                            thumbnailUrl = song.thumbnailUrl,
                                            type = "SONG",
                                            explicit = song.song.explicit
                                        )
                                    )
                                }
                            }
                            onDismiss()
                        }
                    )
                )
                if (enableExportAsMp3) {
                    add(
                        when {
                            isExporting -> Material3MenuItemData(
                                title = {
                                    val text = stringResource(R.string.exporting)
                                    Text(text = if (exportProgress != null) "$text • $exportProgress%" else text)
                                },
                                icon = {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        progress = { if (exportProgress != null) exportProgress / 100f else 0f }
                                    )
                                },
                                onClick = {}
                            )
                            isExported -> Material3MenuItemData(
                                title = { Text(text = stringResource(R.string.action_exported)) },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.folder_managed),
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp),
                                    )
                                },
                                onClick = {}
                            )
                            else -> Material3MenuItemData(
                                title = { Text(text = stringResource(R.string.action_export)) },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.file_export),
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp),
                                    )
                                },
                                onClick = {
                                    if (exportDirectoryUri.isBlank()) {
                                        android.widget.Toast.makeText(context, context.getString(R.string.export_directory_not_set), android.widget.Toast.LENGTH_SHORT).show()
                                        onDismiss()
                                    } else {
                                        onDismiss()
                                        hyro.music.bish4l.playback.AudioExportService.start(
                                            context = context,
                                            songId = song.id,
                                            songTitle = song.song.title,
                                            songArtist = song.artists.joinToString(", ") { it.name },
                                            songAlbum = song.song.albumName ?: "",
                                            artworkUrl = song.thumbnailUrl ?: "",
                                            targetDirectoryUri = exportDirectoryUri
                                        )
                                    }
                                }
                            )
                        }
                    )
                }
                add(
                    Material3MenuItemData(
                        title = { Text(text = stringResource(R.string.edit)) },
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.edit),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                        },
                        onClick = {
                            showEditDialog = true
                        }
                    )
                )
                if (event != null) {
                    add(
                        Material3MenuItemData(
                            title = { Text(text = stringResource(R.string.remove_from_history)) },
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.delete),
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp),
                                )
                            },
                            onClick = {
                                onDismiss()
                                database.query {
                                    delete(event)
                                }
                            }
                        )
                    )
                }
                if (playlistSong != null) {
                    add(
                        Material3MenuItemData(
                            title = { Text(text = stringResource(R.string.remove_from_playlist)) },
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.delete),
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp),
                                )
                            },
                            onClick = {
                                database.transaction {
                                    playlistBrowseId?.let { syncUtils.removeFromAccount(it, playlistSong.map.songId, playlistSong.map.setVideoId) }
                                    move(
                                        playlistSong.map.playlistId,
                                        playlistSong.map.position,
                                        Int.MAX_VALUE
                                    )
                                    delete(playlistSong.map.copy(position = Int.MAX_VALUE))
                                }
                                onDismiss()
                            }
                        )
                    )
                }
                if (isFromCache) {
                    add(
                        Material3MenuItemData(
                            title = { Text(text = stringResource(R.string.remove_from_cache)) },
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.delete),
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp),
                                )
                            },
                            onClick = {
                                onDismiss()
                                cacheViewModel.removeSongFromCache(song.id)
                            }
                        )
                    )
                }
            }
        )

        HorizontalDivider(
            color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.08f),
            thickness = 0.5.dp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
        )

        Material3MenuGroup(
            items = buildList {
                add(
                    Material3MenuItemData(
                        title = { Text(text = stringResource(R.string.view_artist)) },
                        description = { Text(text = song.artists.joinToString { it.name }) },
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.artist),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                        },
                        onClick = {
                            if (song.artists.size == 1) {
                                navController.navigate("artist/${song.artists[0].id}")
                                onDismiss()
                            } else {
                                showSelectArtistDialog = true
                            }
                        }
                    )
                )
                if (song.song.albumId != null) {
                    add(
                        Material3MenuItemData(
                            title = { Text(text = stringResource(R.string.view_album)) },
                            description = {
                                song.song.albumName?.let {
                                    Text(text = it)
                                }
                            },
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.album),
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp),
                                )
                            },
                            onClick = {
                                onDismiss()
                                navController.navigate("album/${song.song.albumId}")
                            }
                        )
                    )
                }
                add(
                    Material3MenuItemData(
                        title = { Text(text = stringResource(R.string.details)) },
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.info),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                        },
                        onClick = {
                            onDismiss()
                            bottomSheetPageState.show {
                                ShowMediaInfo(song.id)
                            }
                        }
                    )
                )
                add(
                    Material3MenuItemData(
                        title = { Text(text = stringResource(R.string.refetch)) },
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.sync),
                                contentDescription = null,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer(rotationZ = rotationAnimation),
                            )
                        },
                        onClick = {
                            refetchIconDegree -= 360
                            cacheViewModel.removeSongFromCache(song.id)
                            androidx.media3.exoplayer.offline.DownloadService.sendRemoveDownload(context, hyro.music.bish4l.playback.ExoDownloadService::class.java, song.id, false)
                            val intent = android.content.Intent(context, hyro.music.bish4l.playback.MusicService::class.java).apply {
                                action = "hyro.music.bish4l.ACTION_CLEAR_SONG_CACHE"
                                putExtra("songId", song.id)
                            }
                            context.startService(intent)
                            scope.launch(Dispatchers.IO) {
                                database.query { deleteFormat(song.id) }
                                YouTube.queue(listOf(song.id)).onSuccess {
                                    val newSong = it.firstOrNull()
                                    if (newSong != null) {
                                        database.transaction {
                                            update(song, newSong.toMediaMetadata())
                                        }
                                    }
                                }
                            }
                        }
                    )
                )
            }
        )
    }
}
