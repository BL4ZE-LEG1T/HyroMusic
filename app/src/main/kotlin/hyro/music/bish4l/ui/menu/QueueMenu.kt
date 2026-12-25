

package hyro.music.bish4l.ui.menu

import android.content.Intent
import com.music.innertube.utils.ShareHelper
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.navigation.NavController
import dev.chrisbanes.haze.HazeState
import coil3.compose.AsyncImage
import com.music.innertube.YouTube
import hyro.music.bish4l.LocalDatabase
import hyro.music.bish4l.LocalDownloadUtil
import hyro.music.bish4l.LocalPlayerConnection
import hyro.music.bish4l.LocalSyncUtils
import hyro.music.bish4l.R
import hyro.music.bish4l.constants.ListItemHeight
import hyro.music.bish4l.constants.ListThumbnailSize
import hyro.music.bish4l.extensions.toMediaItem
import hyro.music.bish4l.models.MediaMetadata
import hyro.music.bish4l.models.toMediaMetadata
import hyro.music.bish4l.playback.ExoDownloadService
import hyro.music.bish4l.playback.queues.YouTubeQueue
import hyro.music.bish4l.ui.component.BottomSheetState
import hyro.music.bish4l.ui.component.ListDialog
import hyro.music.bish4l.ui.component.LocalHazeState
import hyro.music.bish4l.ui.component.Material3MenuGroup
import hyro.music.bish4l.ui.component.Material3MenuItemData
import hyro.music.bish4l.ui.component.MediaMetadataListItem
import hyro.music.bish4l.ui.component.CompactQuickActionRow
import hyro.music.bish4l.ui.component.QuickActionItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

@Composable
fun QueueMenu(
    mediaMetadata: MediaMetadata?,
    navController: NavController,
    playerBottomSheetState: BottomSheetState,
    onShowDetailsDialog: () -> Unit,
    onDismiss: () -> Unit,
    hazeState: HazeState? = null,
) {
    val playing = mediaMetadata ?: return
    // While its video plays, everything here still acts on the song.
    @Suppress("NAME_SHADOWING")
    val mediaMetadata = playing.original
    val context = LocalContext.current
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val effectiveHazeState = hazeState ?: LocalHazeState.current
    CompositionLocalProvider(LocalHazeState provides effectiveHazeState) {
    val coroutineScope = rememberCoroutineScope()
    val syncUtils = LocalSyncUtils.current

    val librarySong by database.song(mediaMetadata.id).collectAsState(initial = null)
    val download by LocalDownloadUtil.current.getDownload(mediaMetadata.id)
        .collectAsState(initial = null)

    var refetchIconDegree by remember { mutableFloatStateOf(0f) }
    val rotationAnimation by animateFloatAsState(
        targetValue = refetchIconDegree,
        animationSpec = tween(durationMillis = 800),
        label = "",
    )

    val artists = remember(mediaMetadata.artists) {
        mediaMetadata.artists.filter { it.id != null }
    }

    var showChoosePlaylistDialog by rememberSaveable {
        mutableStateOf(false)
    }

    AddToPlaylistDialog(
        isVisible = showChoosePlaylistDialog,
        onGetSong = { playlist ->
            database.transaction {
                insert(mediaMetadata)
            }
            coroutineScope.launch(Dispatchers.IO) {
                playlist.playlist.browseId?.let { YouTube.addToPlaylist(it, mediaMetadata.id) }
            }
            listOf(mediaMetadata.id)
        },
        onDismiss = {
            showChoosePlaylistDialog = false
        },
        hazeState = effectiveHazeState,
    )

    var showSelectArtistDialog by rememberSaveable {
        mutableStateOf(false)
    }

    var showWhyDialog by rememberSaveable {
        mutableStateOf(false)
    }

    if (showWhyDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showWhyDialog = false },
            title = { androidx.compose.material3.Text(text = "Echo Brain Recommendation") },
            text = { androidx.compose.material3.Text(text = "This song was dynamically added by Echo Brain based on your listening patterns, the current song's genre, and your library's vibes.") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { showWhyDialog = false }) {
                    androidx.compose.material3.Text("Got it")
                }
            }
        )
    }

    if (showSelectArtistDialog) {
        ListDialog(
            onDismiss = { showSelectArtistDialog = false },
            hazeState = effectiveHazeState,
        ) {
            items(artists) { artist ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .height(ListItemHeight)
                        .clickable {
                            navController.navigate("artist/${artist.id}")
                            showSelectArtistDialog = false
                            playerBottomSheetState.collapseSoft()
                            onDismiss()
                        }
                        .padding(horizontal = 12.dp),
                ) {
                    Box(
                        modifier = Modifier.padding(8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        AsyncImage(
                            model = null,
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

    
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 6.dp),
    ) {
        MediaMetadataListItem(
            mediaMetadata = mediaMetadata,
            shape = MaterialTheme.shapes.large,
            color = Color.Transparent,
            trailingContent = {
                IconButton(
                    onClick = {
                        coroutineScope.launch(Dispatchers.IO) {
                            database.transaction {
                                if (librarySong == null) {
                                    insert(mediaMetadata)
                                }
                            }
                            val song = database.song(mediaMetadata.id).firstOrNull()
                            song?.let {
                                val s = it.song.toggleLike()
                                database.query {
                                    update(s)
                                }
                                syncUtils.likeSong(s)
                            }
                        }
                    },
                ) {
                    Icon(
                        painter = painterResource(
                            if (librarySong?.song?.liked == true) R.drawable.favorite
                            else R.drawable.favorite_border
                        ),
                        tint = if (librarySong?.song?.liked == true) MaterialTheme.colorScheme.error
                        else LocalContentColor.current,
                        contentDescription = null,
                    )
                }
            },
        )

        HorizontalDivider(
            color = Color.White.copy(alpha = 0.08f),
            thickness = 0.5.dp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
        )

        CompactQuickActionRow(
            actions = listOf(
                QuickActionItem(
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.radio),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                    },
                    text = "Radio",
                    onClick = {
                        onDismiss()
                        playerConnection.playQueue(
                            YouTubeQueue.radio(mediaMetadata)
                        )
                    }
                ),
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
                    text = stringResource(R.string.share),
                    onClick = {
                        onDismiss()
                        val intent = Intent().apply {
                            action = Intent.ACTION_SEND
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                ShareHelper.song(mediaMetadata.id)
                            )
                        }
                        context.startActivity(Intent.createChooser(intent, null))
                    }
                )
            ),
        )

        HorizontalDivider(
            color = Color.White.copy(alpha = 0.08f),
            thickness = 0.5.dp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
        )

        Material3MenuGroup(
            items = listOf(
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
                        librarySong?.let {
                            playerConnection.playNext(it.toMediaItem())
                        } ?: run {
                            playerConnection.playNext(mediaMetadata.toMediaItem())
                        }
                    }
                ),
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
                        librarySong?.let {
                            playerConnection.addToQueue(it.toMediaItem())
                        } ?: run {
                            playerConnection.addToQueue(mediaMetadata.toMediaItem())
                        }
                    }
                )
            )
        )

        HorizontalDivider(
            color = Color.White.copy(alpha = 0.08f),
            thickness = 0.5.dp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
        )

        Material3MenuGroup(
            items = listOf(
                when (download?.state) {
                    Download.STATE_COMPLETED -> {
                        Material3MenuItemData(
                            title = {
                                Text(text = stringResource(R.string.remove_download))
                            },
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.offline),
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp)
                                )
                            },
                            onClick = {
                                DownloadService.sendRemoveDownload(
                                    context,
                                    ExoDownloadService::class.java,
                                    mediaMetadata.id,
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
                                    mediaMetadata.id,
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
                                    modifier = Modifier.size(22.dp)
                                )
                            },
                            onClick = {
                                database.transaction {
                                    insert(mediaMetadata)
                                }
                                val downloadRequest =
                                    DownloadRequest
                                        .Builder(mediaMetadata.id, mediaMetadata.id.toUri())
                                        .setCustomCacheKey(mediaMetadata.id)
                                        .setData(mediaMetadata.title.toByteArray())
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
        )

        if (artists.isNotEmpty() || mediaMetadata.album != null) {
            HorizontalDivider(
            color = Color.White.copy(alpha = 0.08f),
            thickness = 0.5.dp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
        )

            Material3MenuGroup(
                items = buildList {
                    if (artists.isNotEmpty()) {
                        add(
                            Material3MenuItemData(
                                title = { Text(text = stringResource(R.string.view_artist)) },
                                description = {
                                    Text(
                                        text = mediaMetadata.artists.joinToString { it.name },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.artist),
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp)
                                    )
                                },
                                onClick = {
                                    if (mediaMetadata.artists.size == 1) {
                                        navController.navigate("artist/${mediaMetadata.artists[0].id}")
                                        playerBottomSheetState.collapseSoft()
                                        onDismiss()
                                    } else {
                                        showSelectArtistDialog = true
                                    }
                                }
                            )
                        )
                    }
                    if (mediaMetadata.album != null) {
                        add(
                            Material3MenuItemData(
                                title = { Text(text = stringResource(R.string.view_album)) },
                                description = {
                                    Text(
                                        text = mediaMetadata.album!!.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.album),
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp)
                                    )
                                },
                                onClick = {
                                    navController.navigate("album/${mediaMetadata.album!!.id}")
                                    playerBottomSheetState.collapseSoft()
                                    onDismiss()
                                }
                            )
                        )
                    }
                }
            )
        }

        HorizontalDivider(
            color = Color.White.copy(alpha = 0.08f),
            thickness = 0.5.dp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
        )

        Material3MenuGroup(
            items = buildList {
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
                            androidx.media3.exoplayer.offline.DownloadService.sendRemoveDownload(context, hyro.music.bish4l.playback.ExoDownloadService::class.java, playing.id, false)
                            val intent = android.content.Intent(context, hyro.music.bish4l.playback.MusicService::class.java).apply {
                                action = "hyro.music.bish4l.ACTION_CLEAR_SONG_CACHE"
                                putExtra("songId", playing.id)
                            }
                            context.startService(intent)
                            coroutineScope.launch(Dispatchers.IO) {
                                database.query { deleteFormat(playing.id) }
                                YouTube.queue(listOf(mediaMetadata.id)).onSuccess {
                                    val newSong = it.firstOrNull()
                                    if (newSong != null && librarySong != null) {
                                        database.transaction {
                                            update(librarySong!!, newSong.toMediaMetadata())
                                        }
                                    }
                                }
                            }
                        }
                    )
                )
                add(
                    Material3MenuItemData(
                        title = { Text(text = stringResource(R.string.details)) },
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.info),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                        },
                        onClick = {
                            onShowDetailsDialog()
                            onDismiss()
                        }
                    )
                )
            }
        )
    }
    }
}
