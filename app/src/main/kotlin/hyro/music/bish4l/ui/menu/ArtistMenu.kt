

package hyro.music.bish4l.ui.menu

import android.content.Intent
import com.music.innertube.utils.ShareHelper
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import hyro.music.bish4l.LocalDatabase
import hyro.music.bish4l.LocalListenTogetherManager
import hyro.music.bish4l.LocalPlayerConnection
import hyro.music.bish4l.R
import hyro.music.bish4l.constants.ArtistSongSortType
import hyro.music.bish4l.db.entities.SpeedDialItem
import hyro.music.bish4l.db.entities.Artist
import hyro.music.bish4l.extensions.toMediaItem
import hyro.music.bish4l.playback.queues.ListQueue
import hyro.music.bish4l.ui.component.ArtistListItem
import hyro.music.bish4l.ui.component.Material3MenuGroup
import hyro.music.bish4l.ui.component.Material3MenuItemData
import hyro.music.bish4l.ui.component.CompactQuickActionRow
import hyro.music.bish4l.ui.component.QuickActionItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ArtistMenu(
    originalArtist: Artist,
    coroutineScope: CoroutineScope,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val listenTogetherManager = LocalListenTogetherManager.current
    val isGuest = listenTogetherManager?.isGuestPlaybackRestricted == true
    val artistState = database.artist(originalArtist.id).collectAsState(initial = originalArtist)
    val artist = artistState.value ?: originalArtist
    val isPinned by database.speedDialDao.isPinned(artist.id).collectAsState(initial = false)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 6.dp),
    ) {
        ArtistListItem(
            artist = artist,
            shape = MaterialTheme.shapes.large,
            color = Color.Transparent,
            badges = {},
            trailingContent = {},
        )

        HorizontalDivider(
            color = Color.White.copy(alpha = 0.08f),
            thickness = 0.5.dp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
        )

        CompactQuickActionRow(
            actions = buildList {
                if (!isGuest) {
                    if (artist.songCount > 0) {
                        add(
                            QuickActionItem(
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.play),
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp),
                                    )
                                },
                                text = stringResource(R.string.play),
                                onClick = {
                                    coroutineScope.launch {
                                        val songs = withContext(Dispatchers.IO) {
                                            database
                                                .artistSongs(artist.id, ArtistSongSortType.CREATE_DATE, true)
                                                .first()
                                                .map { it.toMediaItem() }
                                        }
                                        playerConnection.playQueue(
                                            ListQueue(
                                                title = artist.artist.name,
                                                items = songs,
                                            ),
                                        )
                                    }
                                    onDismiss()
                                }
                            )
                        )

                        add(
                            QuickActionItem(
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.shuffle),
                                        contentDescription = null,
                                        modifier = Modifier.size(22.dp),
                                    )
                                },
                                text = stringResource(R.string.shuffle),
                                onClick = {
                                    coroutineScope.launch {
                                        val songs = withContext(Dispatchers.IO) {
                                            database
                                                .artistSongs(artist.id, ArtistSongSortType.CREATE_DATE, true)
                                                .first()
                                                .map { it.toMediaItem() }
                                                .shuffled()
                                        }
                                        playerConnection.playQueue(
                                            ListQueue(
                                                title = artist.artist.name,
                                                items = songs,
                                            ),
                                        )
                                    }
                                    onDismiss()
                                }
                            )
                        )
                    }
                }

                add(
                    QuickActionItem(
                        icon = {
                            Icon(
                                painter = painterResource(if (isPinned) R.drawable.remove else R.drawable.add),
                                contentDescription = null,
                                modifier = Modifier.size(22.dp),
                            )
                        },
                        text = if (isPinned) "Unpin" else "Pin",
                        onClick = {
                            coroutineScope.launch(Dispatchers.IO) {
                                if (isPinned) {
                                    database.speedDialDao.delete(artist.id)
                                } else {
                                    database.speedDialDao.insert(
                                        SpeedDialItem(
                                            id = artist.id,
                                            title = artist.artist.name,
                                            subtitle = null,
                                            thumbnailUrl = artist.artist.thumbnailUrl,
                                            type = "ARTIST"
                                        )
                                    )
                                }
                            }
                            onDismiss()
                        }
                    )
                )

                if (artist.artist.isYouTubeArtist) {
                    add(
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
                                        ShareHelper.channel(artist.id)
                                    )
                                }
                                context.startActivity(Intent.createChooser(intent, null))
                            }
                        )
                    )
                }
            },
        )

        HorizontalDivider(
            color = Color.White.copy(alpha = 0.08f),
            thickness = 0.5.dp,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp)
        )

        Material3MenuGroup(
            items = listOf(
                Material3MenuItemData(
                    title = {
                        Text(text = if (artist.artist.bookmarkedAt != null) stringResource(R.string.subscribed) else stringResource(R.string.subscribe))
                    },
                    icon = {
                        Icon(
                            painter = painterResource(if (artist.artist.bookmarkedAt != null) R.drawable.subscribed else R.drawable.subscribe),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp),
                        )
                    },
                    onClick = {
                        database.transaction {
                            update(artist.artist.toggleLike())
                        }
                    }
                )
            )
        )
    }
}
