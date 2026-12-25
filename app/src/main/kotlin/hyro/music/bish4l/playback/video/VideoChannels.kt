package hyro.music.bish4l.playback.video

import com.music.innertube.YouTube
import com.music.innertube.models.YouTubeClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/** Who really uploaded a video, for those YouTube Music paired itself: it only names the artist. */
object VideoChannels {
    private val _names = MutableStateFlow<Map<String, String>>(emptyMap())
    val names: StateFlow<Map<String, String>> = _names.asStateFlow()

    fun put(videoId: String, channel: String?) {
        if (!channel.isNullOrBlank()) _names.update { it + (videoId to channel) }
    }

    suspend fun find(videoId: String) {
        if (videoId in names.value) return
        withContext(Dispatchers.IO) { YouTube.player(videoId, null, YouTubeClient.VISIONOS) }
            .onSuccess { put(videoId, it.videoDetails?.author) }
    }
}
