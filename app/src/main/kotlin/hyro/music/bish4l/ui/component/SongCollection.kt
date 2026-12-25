package hyro.music.bish4l.ui.component

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import coil3.compose.AsyncImage
import hyro.music.bish4l.LocalDownloadUtil
import hyro.music.bish4l.LocalPlayerConnection
import hyro.music.bish4l.R
import hyro.music.bish4l.db.entities.Song
import hyro.music.bish4l.extensions.toMediaItem
import hyro.music.bish4l.playback.ExoDownloadService
import hyro.music.bish4l.playback.queues.ListQueue
import hyro.music.bish4l.utils.formatListeningDuration
import hyro.music.bish4l.utils.joinByBullet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** How far the download of a list is, and what a tap on its download button does. */
class CollectionDownload(val state: Int, val toggle: () -> Unit)

/** Follows the downloads of [songs], and asks before it removes them all. */
@Composable
fun rememberCollectionDownload(name: String, songs: List<Song>?): CollectionDownload {
    val context = LocalContext.current
    val downloads = LocalDownloadUtil.current.downloads
    var state by remember { mutableIntStateOf(Download.STATE_STOPPED) }
    var askToRemove by remember { mutableStateOf(false) }

    LaunchedEffect(songs) {
        if (songs.isNullOrEmpty()) return@LaunchedEffect
        downloads.collect { all ->
            state = withContext(Dispatchers.Default) {
                val states = songs.map { all[it.id]?.state }
                when {
                    states.all { it == Download.STATE_COMPLETED } -> Download.STATE_COMPLETED
                    states.all {
                        it == Download.STATE_QUEUED || it == Download.STATE_DOWNLOADING || it == Download.STATE_COMPLETED
                    } -> Download.STATE_DOWNLOADING
                    else -> Download.STATE_STOPPED
                }
            }
        }
    }

    val remove = {
        songs.orEmpty().forEach {
            DownloadService.sendRemoveDownload(context, ExoDownloadService::class.java, it.id, false)
        }
    }
    if (askToRemove) {
        DefaultDialog(
            onDismiss = { askToRemove = false },
            buttons = {
                TextButton(onClick = { askToRemove = false }) { Text(stringResource(android.R.string.cancel)) }
                TextButton(
                    onClick = {
                        askToRemove = false
                        remove()
                    },
                ) { Text(stringResource(android.R.string.ok)) }
            },
        ) {
            Text(
                text = stringResource(R.string.remove_download_playlist_confirm, name),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = 18.dp),
            )
        }
    }

    return CollectionDownload(state) {
        when (state) {
            Download.STATE_COMPLETED -> askToRemove = true
            Download.STATE_DOWNLOADING -> remove()
            else -> songs.orEmpty().forEach { song ->
                DownloadService.sendAddDownload(
                    context,
                    ExoDownloadService::class.java,
                    DownloadRequest.Builder(song.id, song.id.toUri())
                        .setCustomCacheKey(song.id)
                        .setData(song.song.title.toByteArray())
                        .build(),
                    false,
                )
            }
        }
    }
}

/** The header of the lists the app makes itself: Liked, Offline, My Top and Cached. */
@Composable
fun SongCollectionHeader(
    name: String,
    songs: List<Song>,
    download: CollectionDownload,
    modifier: Modifier = Modifier,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val seconds = remember(songs) { songs.sumOf { it.song.duration.coerceAtLeast(0) } }
    CollectionHeader(
        title = name,
        details = joinByBullet(
            pluralStringResource(R.plurals.n_song, songs.size, songs.size),
            if (seconds > 0) formatListeningDuration(seconds * 1000L) else null,
        ),
        onPlay = {
            playerConnection.playQueue(ListQueue(title = name, items = songs.map { it.toMediaItem() }))
        },
        onShuffle = {
            if (songs.isNotEmpty()) {
                playerConnection.playQueue(
                    ListQueue(
                        title = name,
                        items = songs.map { it.toMediaItem() },
                        startIndex = kotlin.random.Random.nextInt(songs.size),
                    ),
                    startShuffled = true,
                )
            }
        },
        trailing = { DownloadRoundButton(download.state, download.toggle) },
        modifier = modifier,
    ) {
        AsyncImage(
            model = songs.firstOrNull()?.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
