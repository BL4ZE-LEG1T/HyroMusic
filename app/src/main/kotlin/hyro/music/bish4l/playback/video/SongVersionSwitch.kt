package hyro.music.bish4l.playback.video

import androidx.annotation.OptIn
import androidx.datastore.preferences.core.edit
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import com.music.innertube.pages.Counterpart.Segment
import com.music.innertube.pages.FoundVideo
import com.music.innertube.video.FoundVersions
import com.music.innertube.video.SongVersion
import com.music.innertube.video.SongVersionFinder
import com.music.innertube.video.VideoChoices
import com.music.innertube.video.asVersion
import com.music.innertube.video.isMusicVideoType
import com.music.innertube.video.matchingPosition
import hyro.music.bish4l.constants.ChosenMusicVideosKey
import hyro.music.bish4l.extensions.currentMetadata
import hyro.music.bish4l.extensions.toMediaItem
import hyro.music.bish4l.models.MediaMetadata
import hyro.music.bish4l.playback.PlayerConnection
import hyro.music.bish4l.utils.dataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/**
 * Switches the playing song between its music video and its audio release, at the same moment. Only
 * what plays changes: the title, likes, lyrics and place in the queue stay the original song's.
 */
object SongVersionSwitch {
    enum class Result { SWITCHED, NONE_FOUND, FAILED, SONG_CHANGED }

    private val found = FoundVersions()

    private val _noVideo = MutableStateFlow<Set<String>>(emptySet())

    /** Songs that surely have no video to find, so the menu can say so. */
    val noVideo: StateFlow<Set<String>> = _noVideo.asStateFlow()

    /** Main thread only, as are the others. */
    suspend fun switch(connection: PlayerConnection, song: MediaMetadata): Result {
        song.convertedFrom?.let { from ->
            val position = matchingPosition(connection.player.currentPosition, from.shared.map(Segment::reversed), from.song.duration * 1000L)
            return result(connection.replaceCurrentSong(song.id, from.song, position))
        }
        val wantVideo = !isMusicVideoType(song.musicVideoType)
        val facts = song.facts(connection.player.duration)
        val version = try {
            chosen(connection, song.id)?.takeIf { wantVideo } ?: found.get(song.id, wantVideo)
                ?: withContext(Dispatchers.IO) { if (wantVideo) SongVersionFinder.findVideo(facts) else SongVersionFinder.findAudio(facts) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return Result.FAILED
        }
        if (version == null) {
            // Without its length no video is ever sure to be the right one: look again next time.
            if (wantVideo && facts.seconds > 0) _noVideo.update { it + song.id }
            return Result.NONE_FOUND
        }
        found.keep(song.id, wantVideo, version)
        return place(connection, song, version)
    }

    /** Plays [video] for [song] now, and whenever it is converted from here on. */
    suspend fun choose(connection: PlayerConnection, song: MediaMetadata, video: FoundVideo): Result {
        connection.service.dataStore.edit {
            it[ChosenMusicVideosKey] = VideoChoices.with(it[ChosenMusicVideosKey], song.original.id, video)
        }
        return place(connection, song, video.asVersion())
    }

    /** Forgets the video chosen for [song], and stops playing it. */
    suspend fun reset(connection: PlayerConnection, song: MediaMetadata) {
        val id = song.original.id
        val chosen = chosen(connection, id)
        connection.service.dataStore.edit { it[ChosenMusicVideosKey] = VideoChoices.without(it[ChosenMusicVideosKey], id) }
        found.forget(id)
        _noVideo.update { it - id }
        if (song.convertedFrom != null && song.id == chosen?.id) switch(connection, song)
    }

    private suspend fun chosen(connection: PlayerConnection, songId: String): SongVersion? =
        VideoChoices.read(connection.service.dataStore.data.first()[ChosenMusicVideosKey])[songId]?.asVersion()

    private fun place(connection: PlayerConnection, song: MediaMetadata, version: SongVersion): Result {
        val original = song.original
        val changed = original.copy(id = version.id, musicVideoType = version.type)
        // A song saved without its kind can turn out to be the video itself: nothing to convert.
        if (version.id == original.id) return result(connection.replaceCurrentSong(song.id, changed, 0))
        // Likes and lyrics belong to a saved song, and this one may be converted before it was saved.
        connection.service.database.query { insert(original) }
        val position = matchingPosition(song.songTime(connection.player.currentPosition), version.segments, version.seconds * 1000L)
        return result(
            connection.replaceCurrentSong(
                song.id,
                changed.copy(
                    duration = version.seconds.takeIf { it > 0 } ?: original.duration,
                    convertedFrom = MediaMetadata.ConvertedFrom(original, version.channel, version.segments),
                ),
                position,
            ),
        )
    }

    private fun result(replaced: Boolean) = if (replaced) Result.SWITCHED else Result.SONG_CHANGED
}

/**
 * Puts [song] in the playing song's place in the queue and plays it from [positionMs].
 *
 * @return false, with nothing changed, when [expectedId] is no longer the song playing or the
 * queue isn't this phone's to change.
 */
@OptIn(UnstableApi::class)
private fun PlayerConnection.replaceCurrentSong(expectedId: String, song: MediaMetadata, positionMs: Long): Boolean {
    val player = player
    if (player.currentMediaItem?.mediaId != expectedId || !canSwitchVersion()) return false
    val index = player.currentMediaItemIndex
    val order = player.shuffledIndices()
    player.replaceMediaItem(index, song.toMediaItem())
    // The new song gets a random place in a shuffled queue: give it the old one's.
    if (order.size == player.mediaItemCount) player.setShuffleOrder(DefaultShuffleOrder(order, System.currentTimeMillis()))
    // The jump comes last. Media3's statistics read "queue changed" before "position changed", and
    // crash when the queue changed later than the position in the same turn.
    if (song.id != expectedId) player.seekTo(index, positionMs)
    // The same song with its kind filled in is no change of song, so nothing else would tell the screen.
    mediaMetadata.value = player.currentMetadata
    return true
}

/** Not while another device plays it, others listen along, or two songs are blending. */
fun PlayerConnection.canSwitchVersion(): Boolean =
    roomController?.isInRoom != true && service.castConnectionHandler?.isCasting?.value != true && !isCrossfading.value

private fun Player.shuffledIndices(): IntArray {
    val timeline = currentTimeline
    val order = ArrayList<Int>(timeline.windowCount)
    var index = timeline.getFirstWindowIndex(true)
    while (index != C.INDEX_UNSET && order.size < timeline.windowCount) {
        order += index
        index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, true)
    }
    return order.toIntArray()
}
