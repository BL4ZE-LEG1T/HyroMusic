package hyro.music.bish4l.playback.video

import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import com.music.innertube.YouTube
import com.music.innertube.models.IpVersion
import com.music.innertube.models.YouTubeClient
import com.music.innertube.models.response.PlayerResponse.StreamingData.Format
import com.music.innertube.video.offeredQualities
import com.music.innertube.video.pickVideoFormat
import com.music.innertube.video.quality
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.OkHttpClient

data class ResolvedVideo(
    val videoId: String,
    val url: String,
    val width: Int,
    val height: Int,
    val contentLength: Long,
    /** As YouTube names it, such as 1080. */
    val quality: Int,
    /** Every quality this video could play in, best first. */
    val offered: List<Int>,
)

/**
 * Finds a song's picture-only stream. It keeps its own answers and never touches the sound's
 * caches or saved formats: those are keyed by song, so a picture there would break the sound.
 */
@OptIn(UnstableApi::class)
object MusicVideoResolver {
    /** The one client that serves whole picture files; others stop partway. */
    private val client = YouTubeClient.VISIONOS

    private const val KEEP_MS = 60 * 60 * 1000L
    private const val KEEP_COUNT = 8

    private class Answer(val formats: List<Format>, val at: Long)

    private val answers = LinkedHashMap<String, Answer>()

    private val av1Hardware: Boolean by lazy {
        runCatching {
            MediaCodecUtil.getDecoderInfos(MimeTypes.VIDEO_AV1, false, false).any { it.hardwareAccelerated }
        }.getOrDefault(false)
    }

    /** @return null when the song has no picture to show. Throws when YouTube couldn't be asked. */
    suspend fun resolve(videoId: String, maxHeight: Int, h264Only: Boolean): ResolvedVideo? = withContext(Dispatchers.IO) {
        val all = formatsFor(videoId)
        val formats = all.filter { !h264Only || "avc1" in it.mimeType }
        val format = pickVideoFormat(formats, maxHeight, av1Hardware) ?: return@withContext null
        ResolvedVideo(videoId, format.url!!, format.width!!, format.height!!, format.contentLength!!, format.quality(), offeredQualities(all, av1Hardware))
    }

    private suspend fun formatsFor(videoId: String): List<Format> {
        val now = SystemClock.elapsedRealtime()
        synchronized(answers) { answers[videoId]?.takeIf { now - it.at < KEEP_MS } }?.let { return it.formats }
        val response = YouTube.player(videoId, null, client).getOrThrow()
        VideoChannels.put(videoId, response.videoDetails?.author)
        val formats = response.takeIf { it.playabilityStatus.status == "OK" }?.streamingData?.adaptiveFormats.orEmpty()
        synchronized(answers) {
            answers.remove(videoId)
            answers[videoId] = Answer(formats, now)
            while (answers.size > KEEP_COUNT) answers.remove(answers.keys.first())
        }
        return formats
    }

    /** Forgets a link YouTube refused, so the next ask gets a new one. */
    fun forget(videoId: String) {
        synchronized(answers) { answers.remove(videoId) }
    }

    /** Links only work from the address and identity they were made for, so both match [client]'s request. */
    fun dataSourceFactory(video: ResolvedVideo): DataSource.Factory {
        val http = OkHttpClient.Builder()
            .connectionPool(YouTube.sharedConnectionPool)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .dns(object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    val all = Dns.SYSTEM.lookup(hostname)
                    return when (YouTube.ipVersion) {
                        IpVersion.IPV4 -> all.filterIsInstance<Inet4Address>().ifEmpty { all }
                        IpVersion.IPV6 -> all.filterIsInstance<Inet6Address>().ifEmpty { all }
                        IpVersion.AUTO -> all
                    }
                }
            })
            .proxy(YouTube.proxy)
            .proxyAuthenticator { _, response ->
                YouTube.proxyAuth?.let { response.request.newBuilder().header("Proxy-Authorization", it).build() }
            }
            .build()
        val upstream = OkHttpDataSource.Factory(http).setUserAgent(client.userAgent)
        return DataSource.Factory { PieceDataSource(upstream.createDataSource(), video.contentLength) }
    }
}
