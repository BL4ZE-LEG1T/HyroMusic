

package hyro.music.bish4l.models

import androidx.compose.runtime.Immutable
import com.music.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_ATV
import com.music.innertube.pages.Counterpart
import java.io.Serializable
import java.time.LocalDateTime

enum class QueueItemSource { USER }

@Immutable
data class MediaMetadata(
    val id: String,
    val title: String,
    val artists: List<Artist>,
    val duration: Int,
    val thumbnailUrl: String? = null,
    val album: Album? = null,
    val setVideoId: String? = null,
    val musicVideoType: String? = null,
    val explicit: Boolean = false,
    val liked: Boolean = false,
    val likedDate: LocalDateTime? = null,
    val inLibrary: LocalDateTime? = null,
    val libraryAddToken: String? = null,
    val libraryRemoveToken: String? = null,
    val suggestedBy: String? = null,
    val source: QueueItemSource = QueueItemSource.USER,
    /** Set while another version of a song plays in its place. */
    val convertedFrom: ConvertedFrom? = null,
) : Serializable {
    /** What likes, lyrics and playlists go by: converting changes what plays, not which song it is. */
    val original: MediaMetadata
        get() = convertedFrom?.song ?: this

    val isVideoSong: Boolean
        get() = musicVideoType != null && musicVideoType != MUSIC_VIDEO_TYPE_ATV

    /** @param shared the parts [song] shares with the version playing, from the song's side. */
    data class ConvertedFrom(
        val song: MediaMetadata,
        val channel: String?,
        val shared: List<Counterpart.Segment>,
    ) : Serializable

    data class Artist(
        val id: String?,
        val name: String,
    ) : Serializable

    data class Album(
        val id: String,
        val title: String,
    ) : Serializable

    private companion object {
        /** As in 1.1.0 and older, where it was never set: another value loses the saved queue at an update. */
        private const val serialVersionUID = -5046335021082762335L
    }
}


