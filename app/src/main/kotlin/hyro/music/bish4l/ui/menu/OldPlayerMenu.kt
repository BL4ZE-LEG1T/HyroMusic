package hyro.music.bish4l.ui.menu

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.graphics.Color
import hyro.music.bish4l.ui.component.CompactQuickActionRow
import hyro.music.bish4l.ui.component.Material3MenuGroup
import hyro.music.bish4l.ui.component.QuickActionItem


import android.content.Intent
import com.music.innertube.utils.ShareHelper
import android.widget.Toast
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.media3.common.Player
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.navigation.NavController
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import dev.chrisbanes.haze.HazeState
import com.music.innertube.YouTube
import hyro.music.bish4l.LocalDatabase
import hyro.music.bish4l.LocalDownloadUtil
import hyro.music.bish4l.LocalPlayerConnection
import hyro.music.bish4l.R
import hyro.music.bish4l.playback.MixOutlook
import hyro.music.bish4l.constants.ListItemHeight
import hyro.music.bish4l.constants.PlayerBackgroundStyle
import hyro.music.bish4l.constants.PlayerBackgroundStyleKey
import hyro.music.bish4l.constants.ShowLyricsOnPlayerKey
import hyro.music.bish4l.ui.component.PlayerBackgroundStyleDialog
import hyro.music.bish4l.ui.component.getDisplayName
import hyro.music.bish4l.utils.rememberEnumPreference
import hyro.music.bish4l.utils.rememberPreference
import hyro.music.bish4l.extensions.toggleRepeatMode
import hyro.music.bish4l.models.MediaMetadata
import hyro.music.bish4l.models.toMediaMetadata
import hyro.music.bish4l.playback.ExoDownloadService
import hyro.music.bish4l.ui.component.BottomSheetState
import hyro.music.bish4l.ui.component.ListDialog
import hyro.music.bish4l.ui.component.LocalHazeState
import hyro.music.bish4l.ui.component.Material3MenuItemData
import hyro.music.bish4l.viewmodels.CachePlaylistViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
fun OldPlayerMenu(
    mediaMetadata: MediaMetadata?,
    navController: NavController,
    playerBottomSheetState: BottomSheetState,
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
    val (showLyricsOnPlayer, onShowLyricsOnPlayerChange) = rememberPreference(ShowLyricsOnPlayerKey, defaultValue = true)
    val effectiveHazeState = hazeState ?: LocalHazeState.current
    CompositionLocalProvider(LocalHazeState provides effectiveHazeState) {
    val coroutineScope = rememberCoroutineScope()
    val playerVolume = playerConnection.service.playerVolume.collectAsState()

    
    val castHandler = remember(playerConnection) {
        try {
            playerConnection.service.castConnectionHandler
        } catch (e: Exception) {
            null
        }
    }
    val isCasting by castHandler?.isCasting?.collectAsState() ?: remember { mutableStateOf(false) }
    val castDeviceName by castHandler?.castDeviceName?.collectAsState() ?: remember { mutableStateOf<String?>(null) }

    val download by LocalDownloadUtil.current.getDownload(mediaMetadata.id).collectAsState(initial = null)


    val currentSong by playerConnection.currentSong.collectAsState(initial = null)
    val librarySong by database.song(mediaMetadata.id).collectAsState(initial = null)
    val repeatMode by playerConnection.repeatMode.collectAsState()
    val shuffleModeEnabled by playerConnection.shuffleModeEnabled.collectAsState()

    val artists = remember(mediaMetadata.artists) {
        mediaMetadata.artists.filter { it.id != null }
    }



    var showChoosePlaylistDialog by rememberSaveable { mutableStateOf(false) }
    var showSelectArtistDialog by rememberSaveable { mutableStateOf(false) }
    var showPitchTempoDialog by rememberSaveable { mutableStateOf(false) }
    val (playerBackground, onPlayerBackgroundChange) = rememberEnumPreference(
        key = PlayerBackgroundStyleKey,
        defaultValue = PlayerBackgroundStyle.GLOW_ANIMATED
    )
    var showPlayerBackgroundDialog by rememberSaveable { mutableStateOf(false) }

    if (showPlayerBackgroundDialog) {
        PlayerBackgroundStyleDialog(
            current = playerBackground,
            onDismiss = { showPlayerBackgroundDialog = false },
            onSelect = {
                onPlayerBackgroundChange(it)
                showPlayerBackgroundDialog = false
            },
            hazeState = effectiveHazeState,
        )
    }
    var refetchIconDegree by remember { mutableFloatStateOf(0f) }
    val cacheViewModel = hiltViewModel<CachePlaylistViewModel>()
    val rotationAnimation by animateFloatAsState(
        targetValue = refetchIconDegree,
        animationSpec = tween(durationMillis = 800, easing = LinearEasing),
        label = ""
    )

    AddToPlaylistDialog(
        isVisible = showChoosePlaylistDialog,
        onGetSong = { playlist ->
            database.transaction { insert(mediaMetadata) }
            coroutineScope.launch(Dispatchers.IO) {
                playlist.playlist.browseId?.let { YouTube.addToPlaylist(it, mediaMetadata.id) }
            }
            onDismiss()
            listOf(mediaMetadata.id)
        },
        onDismiss = { showChoosePlaylistDialog = false },
        hazeState = effectiveHazeState,
    )


    if (showSelectArtistDialog) {
        ListDialog(
            onDismiss = { showSelectArtistDialog = false },
            hazeState = effectiveHazeState,
        ) {
            items(artists) { artist ->
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier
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

    if (showPitchTempoDialog) {
        TempoPitchDialog(onDismiss = { showPitchTempoDialog = false })
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 6.dp),
    ) {
        if (isCasting && castDeviceName != null) {
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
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
                    color = MaterialTheme.colorScheme.primary
                )
            }

            HorizontalDivider(
                color = Color.White.copy(alpha = 0.08f),
                thickness = 0.5.dp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
            )
        }
        val startingRadioText = stringResource(R.string.starting_radio)
        CompactQuickActionRow(
            actions = listOf(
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
                ),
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
                // 1. Cast
                val castItem = Material3MenuItemData(
                    customComposable = {
                        hyro.music.bish4l.ui.component.CastButton(
                            asMenuItem = true,
                            hazeState = effectiveHazeState,
                        )
                    }
                )
                // 2. Ambient Mode
                val ambientItem = Material3MenuItemData(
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
                // 3. Shuffle
                val shuffleItem = Material3MenuItemData(
                    title = { Text(stringResource(R.string.shuffle)) },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.shuffle),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                            tint = if (shuffleModeEnabled) MaterialTheme.colorScheme.primary else androidx.compose.material3.LocalContentColor.current
                        )
                    },
                    onClick = {
                        playerConnection.player.shuffleModeEnabled = !shuffleModeEnabled
                        onDismiss()
                    }
                )
                // 4. Download
                val downloadItem = when (download?.state) {
                    Download.STATE_COMPLETED -> {
                        Material3MenuItemData(
                            title = { Text(stringResource(R.string.remove_download)) },
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.offline),
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp)
                                )
                            },
                            onClick = {
                                DownloadService.sendRemoveDownload(context, ExoDownloadService::class.java, mediaMetadata.id, false)
                                onDismiss()
                            }
                        )
                    }
                    Download.STATE_QUEUED, Download.STATE_DOWNLOADING -> {
                        Material3MenuItemData(
                            title = { Text(stringResource(R.string.downloading)) },
                            icon = {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            },
                            onClick = {
                                DownloadService.sendRemoveDownload(context, ExoDownloadService::class.java, mediaMetadata.id, false)
                                onDismiss()
                            }
                        )
                    }
                    else -> {
                        Material3MenuItemData(
                            title = { Text(stringResource(R.string.action_download)) },
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.download),
                                    contentDescription = null,
                                    modifier = Modifier.size(22.dp)
                                )
                            },
                            onClick = {
                                database.transaction { insert(mediaMetadata) }
                                val downloadRequest = DownloadRequest.Builder(mediaMetadata.id, mediaMetadata.id.toUri())
                                    .setCustomCacheKey(mediaMetadata.id)
                                    .setData(mediaMetadata.title.toByteArray())
                                    .build()
                                DownloadService.sendAddDownload(context, ExoDownloadService::class.java, downloadRequest, false)
                                onDismiss()
                            }
                        )
                    }
                }
                // 5. Liked
                val isLiked = currentSong?.song?.liked == true
                val likedItem = Material3MenuItemData(
                    title = { Text(stringResource(if (isLiked) R.string.liked else R.string.like)) },
                    icon = {
                        Icon(
                            painter = painterResource(if (isLiked) R.drawable.favorite else R.drawable.favorite_border),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                            tint = if (isLiked) MaterialTheme.colorScheme.error else androidx.compose.material3.LocalContentColor.current
                        )
                    },
                    onClick = {
                        playerConnection.toggleLike()
                        onDismiss()
                    }
                )
                // 6. Repeat
                val repeatItem = Material3MenuItemData(
                    title = { Text(stringResource(R.string.repeat)) },
                    icon = {
                        Icon(
                            painter = painterResource(
                                when (repeatMode) {
                                    Player.REPEAT_MODE_OFF, Player.REPEAT_MODE_ALL -> R.drawable.repeat
                                    Player.REPEAT_MODE_ONE -> R.drawable.repeat_one
                                    else -> R.drawable.repeat
                                }
                            ),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                            tint = if (repeatMode != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary else androidx.compose.material3.LocalContentColor.current
                        )
                    },
                    onClick = {
                        playerConnection.player.toggleRepeatMode()
                    }
                )
                // 7. Refetch
                val refetchItem = Material3MenuItemData(
                    title = { Text(text = stringResource(R.string.refetch)) },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.sync),
                            contentDescription = null,
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer(rotationZ = rotationAnimation)
                        )
                    },
                    onClick = {
                        refetchIconDegree -= 360
                        // What plays is what is fetched again.
                        cacheViewModel.removeSongFromCache(playing.id)
                        androidx.media3.exoplayer.offline.DownloadService.sendRemoveDownload(context, hyro.music.bish4l.playback.ExoDownloadService::class.java, playing.id, false)
                        val intent = android.content.Intent(context, hyro.music.bish4l.playback.MusicService::class.java).apply {
                            action = "hyro.music.bish4l.ACTION_CLEAR_SONG_CACHE"
                            putExtra("songId", playing.id)
                        }
                        context.startService(intent)
                        coroutineScope.launch(Dispatchers.IO) {
                            database.query { deleteFormat(playing.id) }
                            if (playing.convertedFrom == null) YouTube.queue(listOf(mediaMetadata.id)).onSuccess {
                                val newSong = it.firstOrNull()
                                if (newSong != null) {
                                    database.transaction {
                                        val songToUpdate = librarySong
                                        if (songToUpdate != null) {
                                            update(songToUpdate, newSong.toMediaMetadata())
                                        } else {
                                            insert(newSong.toMediaMetadata())
                                        }
                                    }
                                }
                            }
                        }
                    }
                )
                // 8. Player background style
                val playerBackgroundItem = Material3MenuItemData(
                    title = { Text(text = stringResource(R.string.player_background_style)) },
                    description = { Text(text = playerBackground.getDisplayName()) },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.gradient),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                    },
                    onClick = {
                        showPlayerBackgroundDialog = true
                    }
                )
                // 9. View artist
                val viewArtistItem = if (artists.isNotEmpty()) {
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
                } else null
                // 10. Details
                val detailsItem = Material3MenuItemData(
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
                val lyricsPreviewItem = Material3MenuItemData(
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
                val automixItem = if (mixesSongs) Material3MenuItemData(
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
                ) else null
                // 11. Equalizer
                val equalizerItem = Material3MenuItemData(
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

                val menuList = songVersionMenuItems(playing, onDismiss) + listOfNotNull(
                    castItem,
                    ambientItem,
                    shuffleItem,
                    downloadItem,
                    likedItem,
                    repeatItem,
                    refetchItem,
                    playerBackgroundItem,
                    viewArtistItem,
                    lyricsPreviewItem,
                    automixItem,
                    detailsItem,
                    equalizerItem
                )

                Material3MenuGroup(
                    items = menuList,
                    modifier = Modifier.fillMaxWidth()
                )
    }
    }
}