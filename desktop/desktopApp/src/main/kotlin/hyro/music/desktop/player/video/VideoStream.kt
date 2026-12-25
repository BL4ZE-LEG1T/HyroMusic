package hyro.music.desktop.player.video

import com.music.innertube.YouTube
import com.music.innertube.models.YouTubeClient
import com.music.innertube.models.response.PlayerResponse.StreamingData.Format
import com.music.innertube.video.offeredQualities
import com.music.innertube.video.pickVideoFormat
import com.music.innertube.video.quality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class VideoStream(
    val url: String,
    val userAgent: String,
    val width: Int,
    val height: Int,
    /** As YouTube names it, such as 1080. */
    val quality: Int,
    /** Every quality this video could play in, best first. */
    val offered: List<Int>,
    /** Who uploaded it. */
    val channel: String? = null,
)

/** What YouTube says of a video: its streams, and who uploaded it. */
class VideoReply(val formats: List<Format>, val channel: String? = null)

/** Finds a song's picture-only stream. Links are kept in memory for an hour, and never written down. */
class VideoStreams(
    private val now: () -> Long = { System.nanoTime() / 1_000_000 },
    private val ask: suspend (String) -> VideoReply = ::askYouTube,
) {
    private class Answer(val reply: VideoReply, val at: Long)

    private val answers = LinkedHashMap<String, Answer>()

    /** Null when the song has no picture to show. Throws when YouTube couldn't be asked. */
    suspend fun find(id: String, maxHeight: Int): VideoStream? {
        val reply = synchronized(answers) { answers[id]?.takeIf { now() - it.at < KEEP_MS } }?.reply ?: ask(id).also { found ->
            synchronized(answers) {
                answers.remove(id)
                answers[id] = Answer(found, now())
                while (answers.size > KEEP_COUNT) answers.remove(answers.keys.first())
            }
        }
        val format = pickVideoFormat(reply.formats, maxHeight, av1Hardware = false) ?: return null
        return VideoStream(format.url!!, Client.userAgent, format.width!!, format.height!!, format.quality(), offeredQualities(reply.formats, av1Hardware = false), reply.channel)
    }

    /** Forgets a link YouTube refused, so the next ask gets a new one. */
    fun forget(id: String) {
        synchronized(answers) { answers.remove(id) }
    }

    private companion object {
        const val KEEP_MS = 60 * 60 * 1000L
        const val KEEP_COUNT = 8

        /** The one client that serves whole picture files; others stop partway. */
        val Client = YouTubeClient.VISIONOS

        suspend fun askYouTube(id: String): VideoReply = withContext(Dispatchers.IO) {
            val reply = YouTube.player(id, null, Client).getOrThrow()
            VideoReply(reply.takeIf { it.playabilityStatus.status == "OK" }?.streamingData?.adaptiveFormats.orEmpty(), reply.videoDetails?.author)
        }
    }
}
