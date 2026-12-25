package hyro.music.bish4l.utils

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import hyro.music.bish4l.extensions.metadata
import hyro.music.bish4l.playback.video.songTime
import hyro.music.link.PlayingState
import hyro.music.link.QueueMax
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Tells this phone's linked devices what it plays ("Continue on desktop"): when the song or
 * play/pause changes, and once a minute while it plays. It only reads the player, so playback
 * itself is never affected, and does nothing until this phone has linked a computer.
 */
class HandoffPublisher(private val context: Context, private val player: Player) : Player.Listener {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var pending: Job? = null

    init {
        scope.launch {
            while (isActive) {
                delay(60_000)
                if (player.isPlaying) publish()
            }
        }
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) = soon()

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = soon()

    /** Waits a moment, so skipping through songs sends only where it stops. */
    private fun soon() {
        pending?.cancel()
        pending = scope.launch {
            delay(3_000)
            publish()
        }
    }

    private suspend fun publish() {
        if (DesktopLink.group(context) == null) return
        val state = runCatching { read() }.getOrNull() ?: return
        withContext(Dispatchers.IO) { runCatching { DesktopLink.publish(context, state) } }
    }

    /** The player is read on the main thread, as it requires. A converted song is told as the song itself. */
    private fun read(): PlayingState? {
        val item = player.currentMediaItem ?: return null
        val count = player.mediaItemCount
        val index = player.currentMediaItemIndex.coerceIn(0, (count - 1).coerceAtLeast(0))
        val from = (index - 10).coerceIn(0, (count - QueueMax).coerceAtLeast(0))
        val ids = (from until minOf(count, from + QueueMax)).map { player.getMediaItemAt(it).songId }
        val metadata = item.mediaMetadata
        val song = item.metadata
        val songMs = song?.convertedFrom?.let { it.song.duration * 1000L } ?: player.duration
        return PlayingState(
            trackId = item.songId,
            title = metadata.title?.toString().orEmpty(),
            artist = metadata.artist?.toString().orEmpty(),
            thumb = metadata.artworkUri?.toString(),
            durationMs = songMs.takeIf { it != C.TIME_UNSET && it > 0 },
            positionMs = song?.songTime(player.currentPosition) ?: player.currentPosition,
            playing = player.isPlaying,
            queue = ids.ifEmpty { listOf(item.songId) },
            index = index - from,
        )
    }

    private val MediaItem.songId: String get() = metadata?.original?.id ?: mediaId

    fun release() = scope.cancel()
}
