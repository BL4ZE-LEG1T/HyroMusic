

package hyro.music.bish4l.models

import java.io.Serializable

data class PersistQueue(
    val title: String?,
    val items: List<MediaMetadata>,
    val mediaItemIndex: Int,
    val position: Long,
    val queueType: QueueType = QueueType.LIST,
    val queueData: QueueData? = null,
) : Serializable {
    private companion object {
        /** As in 1.1.0 and older, where it was never set: another value loses the saved queue at an update. */
        private const val serialVersionUID = 2044191304785153553L
    }
}

sealed class QueueType : Serializable {
    object LIST : QueueType()
    object YOUTUBE : QueueType()
    object YOUTUBE_ALBUM_RADIO : QueueType()
    object LOCAL_ALBUM_RADIO : QueueType()

    private companion object {
        private const val serialVersionUID = 3940224974704708308L
    }
}

sealed class QueueData : Serializable {
    data class YouTubeData(
        val endpoint: String,
        val continuation: String? = null
    ) : QueueData() {
        private companion object {
            private const val serialVersionUID = -8152628224123889272L
        }
    }
    
    data class YouTubeAlbumRadioData(
        val playlistId: String,
        val albumSongCount: Int = 0,
        val continuation: String? = null,
        val firstTimeLoaded: Boolean = false
    ) : QueueData() {
        private companion object {
            private const val serialVersionUID = -2506177221204874899L
        }
    }
    
    data class LocalAlbumRadioData(
        val albumId: String,
        val startIndex: Int = 0,
        val playlistId: String? = null,
        val continuation: String? = null,
        val firstTimeLoaded: Boolean = false
    ) : QueueData() {
        private companion object {
            private const val serialVersionUID = -6894579780776187344L
        }
    }

    private companion object {
        private const val serialVersionUID = 247704000303388042L
    }
}
