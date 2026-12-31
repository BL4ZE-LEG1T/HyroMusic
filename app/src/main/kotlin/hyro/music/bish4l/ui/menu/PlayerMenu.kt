

package hyro.music.bish4l.ui.menu

import hyro.music.bish4l.ui.component.listenTogetherOffered
import hyro.music.bish4l.ui.component.BetaTitle
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.media3.common.PlaybackParameters
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.navigation.NavController
import com.music.innertube.YouTube
import com.music.innertube.utils.ShareHelper
import dev.chrisbanes.haze.HazeState
import hyro.music.bish4l.LocalDatabase
import hyro.music.bish4l.LocalDownloadUtil
import hyro.music.bish4l.LocalListenTogetherManager
import hyro.music.bish4l.LocalPlayerConnection
import hyro.music.bish4l.R
import hyro.music.bish4l.playback.MixOutlook
import hyro.music.bish4l.constants.EnableExportAsMp3Key
import hyro.music.bish4l.constants.ExportDirectoryUriKey
import hyro.music.bish4l.constants.ExportedSongIdsKey
import hyro.music.bish4l.constants.ExportingSongIdsKey
import hyro.music.bish4l.constants.ListItemHeight
import hyro.music.bish4l.constants.ShowLyricsOnPlayerKey
import hyro.music.bish4l.models.MediaMetadata
import hyro.music.bish4l.playback.ExoDownloadService
import hyro.music.bish4l.ui.component.BottomSheetState
import hyro.music.bish4l.ui.component.CompactQuickActionRow
import hyro.music.bish4l.ui.component.ListDialog
import hyro.music.bish4l.ui.component.LocalHazeState
import hyro.music.bish4l.ui.component.Material3MenuGroup
import hyro.music.bish4l.ui.component.Material3MenuItemData
import hyro.music.bish4l.ui.component.QuickActionItem
import hyro.music.bish4l.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.round

@Composable
fun PlayerMenu(
    mediaMetadata: MediaMetadata?,
    navController: NavController,
    playerBottomSheetState: BottomSheetState,
    isQueueTrigger: Boolean? = false,
    onShowDetailsDialog: () -> Unit,
    onShowAutomix: () -> Unit = {},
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
    val mixesSongs = playerConnection.mixOutlook.collectAsState().value.state != MixOutlook.State.OFF
    val effectiveHazeState = hazeState ?: LocalHazeState.current
    CompositionLocalProvider(LocalHazeState provides effectiveHazeState) {
    val castHandler = remember(playerConnection) {
        try {
            playerConnection.service.castConnectionHandler
        } catch (e: Exception) {
            null
        }
    }
    val isCasting by castHandler?.isCasting?.collectAsState() ?: remember { mutableStateOf(false) }
    val castDeviceName by castHandler?.castDeviceName?.collectAsState() ?: remember { mutableStateOf<String?>(null) }

    val coroutineScope = rememberCoroutineScope()

    val download by LocalDownloadUtil.current.getDownload(mediaMetadata.id)
        .collectAsState(initial = null)

    val artists =
        remember(mediaMetadata.artists) {
            mediaMetadata.artists.filter { it.id != null }
        }

    var showChoosePlaylistDialog by rememberSaveable {
        mutableStateOf(false)
    }

    val (enableExportAsMp3) = rememberPreference(key = EnableExportAsMp3Key, defaultValue = false)
    val (exportDirectoryUri) = rememberPreference(key = ExportDirectoryUriKey, defaultValue = "")
    val (exportingSongIds) = rememberPreference(key = ExportingSongIdsKey, defaultValue = "")
    val (exportedSongIds) = rememberPreference(key = ExportedSongIdsKey, defaultValue = "")
    val (showLyricsOnPlayer, onShowLyricsOnPlayerChange) = rememberPreference(key = ShowLyricsOnPlayerKey, defaultValue = true)

    val (exportProgressString) = rememberPreference(key = hyro.music.bish4l.constants.ExportProgressKey, defaultValue = "")
    val exportProgress = remember(exportProgressString, mediaMetadata.id) {
        exportProgressString.split(',').find { it.startsWith("${mediaMetadata.id}:") }?.split(':')?.getOrNull(1)?.toIntOrNull() ?: 0
    }

    val isExporting = remember(exportingSongIds, mediaMetadata.id) { exportingSongIds.split(",").contains(mediaMetadata.id) }
    val isExported = remember(exportedSongIds, mediaMetadata.id) { exportedSongIds.split(",").contains(mediaMetadata.id) }

    val listenTogetherManager = LocalListenTogetherManager.current
    val listenTogetherState by listenTogetherManager?.roomState?.collectAsState()
        ?: remember { mutableStateOf(hyro.music.link.together.RoomState()) }
    val isInListenTogetherRoom = listenTogetherState.phase == hyro.music.link.together.RoomPhase.IN_ROOM
    val listenTogetherOffered = listenTogetherOffered()
    val isListenTogetherGuest by listenTogetherManager?.guestPlaybackRestricted?.collectAsState(initial = false)
        ?: remember { mutableStateOf(false) }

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

    if (showSelectArtistDialog) {
        ListDialog(
            onDismiss = { showSelectArtistDialog = false },
            hazeState = effectiveHazeState,
        ) {
            items(artists) { artist ->
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier =
                    Modifier
                        .fillParentMaxWidth()
                        .height(ListItemHeight)
                        .clickable {
                            navController.navigate("artist/${artist.id}")
                            showSelectArtistDialog = false
                            playerBottomSheetState.collapseSoft()
                            onDismiss()
                        }
                        .padding(horizontal = 24.dp),
                ) {
                    Text(
                        text = artist.name,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    var showPitchTempoDialog by rememberSaveable {
        mutableStateOf(false)
    }

    if (showPitchTempoDialog) {
        TempoPitchDialog(
            onDismiss = { showPitchTempoDialog = false },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 6.dp),
    ) {
        if (isQueueTrigger != true && isCasting && castDeviceName != null) {
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.cast),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.casting_to, castDeviceName ?: ""),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        val startingRadioText = stringResource(R.string.starting_radio)
        CompactQuickActionRow(
            actions = listOfNotNull(
                if (!isListenTogetherGuest) {
                    QuickActionItem(
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.radio),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                        },
                        text = "Radio",
                        onClick = {
                            Toast.makeText(context, startingRadioText, Toast.LENGTH_SHORT).show()
                            playerConnection.startRadioSeamlessly()
                            onDismiss()
                        }
                    )
                } else null,
                QuickActionItem(
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.playlist_add),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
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
                            modifier = Modifier.size(22.dp)
                        )
                    },
                    text = "Share",
                    onClick = {
                        val intent = android.content.Intent().apply {
                            action = android.content.Intent.ACTION_SEND
                            type = "text/plain"
                            putExtra(
                                android.content.Intent.EXTRA_TEXT,
                                ShareHelper.song(mediaMetadata.id)
                            )
                        }
                        context.startActivity(android.content.Intent.createChooser(intent, null))
                        onDismiss()
                    }
                )
            ),
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
        )

        HorizontalDivider(
            color = Color.White.copy(alpha = 0.08f),
            thickness = 0.5.dp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
        )

        val songVersionItems = songVersionMenuItems(playing, onDismiss)
        Material3MenuGroup(
            items = buildList {
                addAll(songVersionItems)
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
                add(
                    Material3MenuItemData(
                        customComposable = {
                            hyro.music.bish4l.ui.component.CastButton(
                                asMenuItem = true,
                                hazeState = effectiveHazeState,
                            )
                        }
                    )
                )
                add(
                    Material3MenuItemData(
                        title = { Text(text = "Ambient Mode") },
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.fullscreen),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                        },
                        onClick = {
                            navController.navigate("ambient_mode")
                            playerBottomSheetState.collapseSoft()
                            onDismiss()
                        }
                    )
                )
                add(
                    Material3MenuItemData(
                        title = { Text(text = stringResource(if (showLyricsOnPlayer) R.string.hide_lyrics_preview else R.string.show_lyrics_preview)) },
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.lyrics),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                        },
                        onClick = {
                            onShowLyricsOnPlayerChange(!showLyricsOnPlayer)
                            onDismiss()
                        }
                    )
                )
                if (listenTogetherManager != null && listenTogetherOffered) {
                    if (isInListenTogetherRoom) {
                        add(
                            Material3MenuItemData(
                                title = { BetaTitle(stringResource(R.string.open_room)) },
                                description = listenTogetherState.code?.let { code ->
                                    { Text(text = stringResource(R.string.room_code_label, code)) }
                                },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.group_filled),
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp)
                                    )
                                },
                                onClick = {
                                    navController.navigate("listen_together?tab=0")
                                    playerBottomSheetState.collapseSoft()
                                    onDismiss()
                                }
                            )
                        )
                    } else {
                        add(
                            Material3MenuItemData(
                                title = { BetaTitle(stringResource(R.string.start_listen_together)) },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.group_filled),
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp)
                                    )
                                },
                                onClick = {
                                    navController.navigate("listen_together?tab=0")
                                    playerBottomSheetState.collapseSoft()
                                    onDismiss()
                                }
                            )
                        )
                        add(
                            Material3MenuItemData(
                                title = { BetaTitle(stringResource(R.string.join_listen_together)) },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.group_add),
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp)
                                    )
                                },
                                onClick = {
                                    navController.navigate("listen_together?tab=1")
                                    playerBottomSheetState.collapseSoft()
                                    onDismiss()
                                }
                            )
                        )
                    }
                }
            }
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
                                Text(
                                    text = stringResource(R.string.remove_download)
                                )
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

        if (enableExportAsMp3) {
            HorizontalDivider(
                color = Color.White.copy(alpha = 0.08f),
                thickness = 0.5.dp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
            )
            Material3MenuGroup(
                items = listOf(
                    when {
                        isExported -> Material3MenuItemData(
                            title = { Text(text = stringResource(R.string.action_exported)) },
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.folder_managed),
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp)
                                )
                            },
                            onClick = {}
                        )
                        isExporting -> Material3MenuItemData(
                            title = { Text(text = "${stringResource(R.string.exporting)} $exportProgress%") },
                            icon = {
                                CircularProgressIndicator(
                                    progress = { exportProgress / 100f },
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    trackColor = Color.White.copy(alpha = 0.2f),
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
                                    modifier = Modifier.size(22.dp)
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
                                        songId = mediaMetadata.id,
                                        songTitle = mediaMetadata.title,
                                        songArtist = artists.joinToString(", ") { it.name },
                                        songAlbum = mediaMetadata.album?.title ?: "",
                                        artworkUrl = mediaMetadata.thumbnailUrl ?: "",
                                        targetDirectoryUri = exportDirectoryUri
                                    )
                                }
                            }
                        )
                    }
                )
            )
        }

        if (isListenTogetherGuest) {
            HorizontalDivider(
                color = Color.White.copy(alpha = 0.08f),
                thickness = 0.5.dp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
            )
            Material3MenuGroup(
                items = listOf(
                    Material3MenuItemData(
                        title = { Text(text = stringResource(R.string.resync)) },
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.replay),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                        },
                        onClick = {
                            listenTogetherManager?.requestSync()
                            onDismiss()
                        }
                    )
                )
            )
        }

        HorizontalDivider(
            color = Color.White.copy(alpha = 0.08f),
            thickness = 0.5.dp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
        )

        Material3MenuGroup(
            items = buildList {
                if (mixesSongs) add(
                    Material3MenuItemData(
                        title = { Text(text = stringResource(R.string.automix_overview)) },
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.mix),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                        },
                        onClick = {
                            onShowAutomix()
                            onDismiss()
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

                if (isQueueTrigger != true) {
                    add(
                        Material3MenuItemData(
                            title = { Text(text = stringResource(R.string.equalizer)) },
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.equalizer),
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp)
                                )
                            },
                            onClick = {
                                navController.navigate("equalizer")
                                onDismiss()
                            }
                        )
                    )
                }
            }
        )
    }
    }
}

@Composable
fun TempoPitchDialog(onDismiss: () -> Unit) {
    val playerConnection = LocalPlayerConnection.current ?: return
    var tempo by remember {
        mutableFloatStateOf(playerConnection.player.playbackParameters.speed)
    }
    var transposeValue by remember {
        mutableIntStateOf(round(12 * log2(playerConnection.player.playbackParameters.pitch)).toInt())
    }
    val updatePlaybackParameters = {
        playerConnection.player.playbackParameters =
            PlaybackParameters(tempo, 2f.pow(transposeValue.toFloat() / 12))
    }
    val listenTogetherManager = hyro.music.bish4l.LocalListenTogetherManager.current
    val isInRoom = listenTogetherManager?.isInRoom ?: false

    AlertDialog(
        properties = DialogProperties(usePlatformDefaultWidth = false),
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(R.string.tempo_and_pitch))
        },
        dismissButton = {
            TextButton(
                onClick = {
                    tempo = 1f
                    transposeValue = 0
                    updatePlaybackParameters()
                },
            ) {
                Text(stringResource(R.string.reset))
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
            ) {
                Text(stringResource(android.R.string.ok))
            }
        },
        text = {
            Column {
                if (!isInRoom) {
                    ValueAdjuster(
                        icon = R.drawable.speed,
                        currentValue = tempo,
                        values = (0..35).map { round((0.25f + it * 0.05f) * 100) / 100 },
                        onValueUpdate = {
                            tempo = it
                            updatePlaybackParameters()
                        },
                        valueText = { "x$it" },
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                }
                ValueAdjuster(
                    icon = R.drawable.discover_tune,
                    currentValue = transposeValue,
                    values = (-12..12).toList(),
                    onValueUpdate = {
                        transposeValue = it
                        updatePlaybackParameters()
                    },
                    valueText = { "${if (it > 0) "+" else ""}$it" },
                )
            }
        },
    )
}

@Composable
fun <T> ValueAdjuster(
    @DrawableRes icon: Int,
    currentValue: T,
    values: List<T>,
    onValueUpdate: (T) -> Unit,
    valueText: (T) -> String,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(28.dp),
        )

        IconButton(
            enabled = currentValue != values.first(),
            onClick = {
                onValueUpdate(values[values.indexOf(currentValue) - 1])
            },
        ) {
            Icon(
                painter = painterResource(R.drawable.remove),
                contentDescription = null,
            )
        }

        Text(
            text = valueText(currentValue),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(80.dp),
        )

        IconButton(
            enabled = currentValue != values.last(),
            onClick = {
                onValueUpdate(values[values.indexOf(currentValue) + 1])
            },
        ) {
            Icon(
                painter = painterResource(R.drawable.add),
                contentDescription = null,
            )
        }
    }
}

