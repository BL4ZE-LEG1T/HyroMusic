

package hyro.music.bish4l.ui.menu

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import com.music.innertube.models.SongItem
import hyro.music.bish4l.LocalDatabase
import hyro.music.bish4l.LocalDownloadUtil
import hyro.music.bish4l.LocalPlayerConnection
import hyro.music.bish4l.LocalSyncUtils
import hyro.music.bish4l.R
import hyro.music.bish4l.extensions.toMediaItem
import hyro.music.bish4l.models.toMediaMetadata
import hyro.music.bish4l.playback.ExoDownloadService
import hyro.music.bish4l.playback.queues.ListQueue
import hyro.music.bish4l.ui.component.DefaultDialog
import hyro.music.bish4l.ui.component.Material3MenuGroup
import hyro.music.bish4l.ui.component.Material3MenuItemData
import kotlinx.coroutines.launch

@Composable
fun YouTubeSelectionSongMenu(
    songSelection: List<SongItem>,
    onDismiss: () -> Unit,
    clearAction: () -> Unit,
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val downloadUtil = LocalDownloadUtil.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val coroutineScope = rememberCoroutineScope()
    val syncUtils = LocalSyncUtils.current

    var showChoosePlaylistDialog by rememberSaveable {
        mutableStateOf(false)
    }

    val listenTogetherManager = hyro.music.bish4l.LocalListenTogetherManager.current
    val isGuest = listenTogetherManager?.isGuestPlaybackRestricted == true

    var downloadState by remember {
        mutableIntStateOf(Download.STATE_STOPPED)
    }

    var showRemoveDownloadDialog by remember {
        mutableStateOf(false)
    }

    
    val allLiked by remember(songSelection) {
        mutableStateOf(
            songSelection.isNotEmpty() && songSelection.all { song ->
                
                val metadata = song.toMediaMetadata()
                metadata.liked
            }
        )
    }

    LaunchedEffect(songSelection) {
        if (songSelection.isEmpty()) return@LaunchedEffect
        downloadUtil.downloads.collect { downloads ->
            downloadState =
                if (songSelection.all { downloads[it.id]?.state == Download.STATE_COMPLETED }) {
                    Download.STATE_COMPLETED
                } else if (songSelection.all {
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

    AddToPlaylistDialogOnline(
        isVisible = showChoosePlaylistDialog,
        songs = remember { 
            songSelection.map { song ->
                
                val metadata = song.toMediaMetadata()
                hyro.music.bish4l.db.entities.Song(
                    song = hyro.music.bish4l.db.entities.SongEntity(
                        id = metadata.id,
                        title = metadata.title,
                        duration = metadata.duration,
                        thumbnailUrl = metadata.thumbnailUrl,
                        albumId = metadata.album?.id,
                        albumName = metadata.album?.title,
                        liked = metadata.liked,
                        totalPlayTime = 0,
                        inLibrary = metadata.inLibrary,
                        isLocal = false,
                        libraryAddToken = metadata.libraryAddToken,
                        libraryRemoveToken = metadata.libraryRemoveToken
                    ),
                    artists = metadata.artists.map { artist ->
                        hyro.music.bish4l.db.entities.ArtistEntity(
                            id = artist.id ?: "",
                            name = artist.name
                        )
                    },
                    album = metadata.album?.let { album ->
                        hyro.music.bish4l.db.entities.AlbumEntity(
                            id = album.id,
                            title = album.title,
                            thumbnailUrl = metadata.thumbnailUrl, 
                            songCount = 0,
                            duration = 0
                        )
                    }
                )
            }.toMutableStateList()
        },
        onProgressStart = { },
        onPercentageChange = { },
        onDismiss = {
            showChoosePlaylistDialog = false
        },
    )

    if (showRemoveDownloadDialog) {
        DefaultDialog(
            onDismiss = { showRemoveDownloadDialog = false },
            content = {
                Text(
                    text = stringResource(R.string.remove_download_playlist_confirm, "selection"),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
            },
            buttons = {
                TextButton(
                    onClick = {
                        showRemoveDownloadDialog = false
                    },
                ) {
                    Text(text = stringResource(android.R.string.cancel))
                }

                TextButton(
                    onClick = {
                        showRemoveDownloadDialog = false
                        songSelection.forEach { song ->
                            DownloadService.sendRemoveDownload(
                                context,
                                ExoDownloadService::class.java,
                                song.id,
                                false,
                            )
                        }
                    },
                ) {
                    Text(text = stringResource(android.R.string.ok))
                }
            },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 6.dp),
    ) {
        Material3MenuGroup(
            listOfNotNull(
                if (!isGuest) Material3MenuItemData(
                    icon = { Icon(painterResource(R.drawable.play), null, modifier = Modifier.size(22.dp)) },
                    title = { Text(stringResource(R.string.play)) },
                    onClick = {
                        playerConnection.playQueue(
                            ListQueue(
                                title = context.getString(R.string.queue_all_songs),
                                items = songSelection.map { it.toMediaItem() },
                            ),
                        )
                        clearAction()
                        onDismiss()
                    },
                ) else null,
                if (!isGuest) Material3MenuItemData(
                    icon = { Icon(painterResource(R.drawable.shuffle), null, modifier = Modifier.size(22.dp)) },
                    title = { Text(stringResource(R.string.shuffle)) },
                    onClick = {
                        val startIndex = if (songSelection.isNotEmpty()) kotlin.random.Random.nextInt(songSelection.size) else 0
                        playerConnection.playQueue(
                            ListQueue(
                                title = context.getString(R.string.queue_all_songs),
                                items = songSelection.map { it.toMediaItem() },
                                startIndex = startIndex,
                            ),
                            startShuffled = true,
                        )
                        clearAction()
                        onDismiss()
                    },
                ) else null,
                if (!isGuest) Material3MenuItemData(
                    icon = { Icon(painterResource(R.drawable.playlist_play), null, modifier = Modifier.size(22.dp)) },
                    title = { Text(stringResource(R.string.play_next)) },
                    onClick = {
                        playerConnection.playNext(songSelection.map { it.toMediaItem() })
                        clearAction()
                        onDismiss()
                    },
                ) else null,
                if (!isGuest) Material3MenuItemData(
                    icon = { Icon(painterResource(R.drawable.queue_music), null, modifier = Modifier.size(22.dp)) },
                    title = { Text(stringResource(R.string.add_to_queue)) },
                    onClick = {
                        playerConnection.addToQueue(songSelection.map { it.toMediaItem() })
                        clearAction()
                        onDismiss()
                    },
                ) else null,
                Material3MenuItemData(
                    icon = { Icon(painterResource(R.drawable.playlist_add), null, modifier = Modifier.size(22.dp)) },
                    title = { Text(stringResource(R.string.add_to_playlist)) },
                    onClick = {
                        showChoosePlaylistDialog = true
                    },
                ),
                when (downloadState) {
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
                                showRemoveDownloadDialog = true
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
                                showRemoveDownloadDialog = true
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
                                songSelection.forEach { song ->
                                    val downloadRequest =
                                        DownloadRequest
                                            .Builder(song.id, song.id.toUri())
                                            .setCustomCacheKey(song.id)
                                            .setData(song.title.toByteArray())
                                            .build()
                                    DownloadService.sendAddDownload(
                                        context,
                                        ExoDownloadService::class.java,
                                        downloadRequest,
                                        false,
                                    )
                                }
                                clearAction()
                                onDismiss()
                            }
                        )
                    }
                },
                Material3MenuItemData(
                    title = {
                        Text(
                            text = stringResource(
                                if (allLiked) R.string.dislike_all else R.string.like_all
                            )
                        )
                    },
                    icon = {
                        Icon(
                            painter = painterResource(
                                if (allLiked) R.drawable.favorite else R.drawable.favorite_border
                            ),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                    },
                    onClick = {
                        database.transaction {
                            songSelection.forEach { song ->
                                val metadata = song.toMediaMetadata()
                                if ((!allLiked && !metadata.liked) || allLiked) {
                                    insert(metadata)
                                    val songEntity = hyro.music.bish4l.db.entities.SongEntity(
                                        id = metadata.id,
                                        title = metadata.title,
                                        duration = metadata.duration,
                                        thumbnailUrl = metadata.thumbnailUrl,
                                        albumId = metadata.album?.id,
                                        albumName = metadata.album?.title,
                                        liked = !metadata.liked,
                                        totalPlayTime = 0,
                                        inLibrary = metadata.inLibrary,
                                        isLocal = false,
                                        libraryAddToken = metadata.libraryAddToken,
                                        libraryRemoveToken = metadata.libraryRemoveToken
                                    )
                                    update(songEntity)
                                    syncUtils.likeSong(songEntity)
                                }
                            }
                        }
                        clearAction()
                        onDismiss()
                    }
                )
            ),
        )
    }
}
