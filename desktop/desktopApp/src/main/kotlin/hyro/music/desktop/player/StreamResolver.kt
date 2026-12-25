package hyro.music.desktop.player

import com.music.innertube.NewPipeExtractor
import com.music.innertube.YouTube
import com.music.innertube.models.YouTubeClient
import com.music.innertube.models.response.PlayerResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ResolvedStream(
    val url: String,
    val headers: Map<String, String>,
    val itag: Int = 0,
    val mimeType: String = ""
)

object StreamResolver {

    /**
     * Resolves a playable audio stream URL and necessary HTTP headers for a YouTube videoId.
     * Uses clients from :innertube with signature and throttling handling via NewPipeExtractor.
     */
    suspend fun resolveStream(videoId: String): Result<ResolvedStream> = withContext(Dispatchers.IO) {
        runCatching {
            // Attempt 1: VISIONOS (serves complete files; the Android app tries it first as well)
            val visionOsRes = YouTube.player(
                videoId = videoId,
                client = YouTubeClient.VISIONOS
            ).getOrNull()

            if (visionOsRes?.playabilityStatus?.status == "OK") {
                val format = selectBestAudioFormat(visionOsRes)
                if (format != null) {
                    val url = resolveFormatUrl(format, videoId)
                    if (!url.isNullOrBlank()) {
                        return@runCatching ResolvedStream(
                            url = url,
                            headers = buildHeaders(YouTubeClient.VISIONOS.userAgent),
                            itag = format.itag,
                            mimeType = format.mimeType
                        )
                    }
                }
            }

            // Attempt 2: ANDROID_VR_1_65_10 (its URLs answer only ranged requests, so mpv gets a 403)
            val androidVrRes = YouTube.player(
                videoId = videoId,
                client = YouTubeClient.ANDROID_VR_1_65_10
            ).getOrNull()

            if (androidVrRes?.playabilityStatus?.status == "OK") {
                val format = selectBestAudioFormat(androidVrRes)
                if (format != null) {
                    val url = resolveFormatUrl(format, videoId)
                    if (!url.isNullOrBlank()) {
                        return@runCatching ResolvedStream(
                            url = url,
                            headers = buildHeaders(YouTubeClient.ANDROID_VR_1_65_10.userAgent),
                            itag = format.itag,
                            mimeType = format.mimeType
                        )
                    }
                }
            }

            // Attempt 3: WEB_REMIX with signature timestamp and NewPipe deciphering
            val sigTimestamp = runCatching {
                NewPipeExtractor.getSignatureTimestamp(videoId).getOrNull()
            }.getOrNull()

            val webRes = YouTube.player(
                videoId = videoId,
                client = YouTubeClient.WEB_REMIX,
                signatureTimestamp = sigTimestamp
            ).getOrNull()

            if (webRes?.playabilityStatus?.status == "OK") {
                val format = selectBestAudioFormat(webRes)
                if (format != null) {
                    val url = resolveFormatUrl(format, videoId)
                    if (!url.isNullOrBlank()) {
                        return@runCatching ResolvedStream(
                            url = url,
                            headers = buildHeaders(YouTubeClient.USER_AGENT_WEB, referer = "https://music.youtube.com/"),
                            itag = format.itag,
                            mimeType = format.mimeType
                        )
                    }
                }
            }

            // Attempt 4: Fallback to NewPipeExtractor standalone stream info
            val fallbackStreams = runCatching {
                NewPipeExtractor.newPipePlayer(videoId)
            }.getOrDefault(emptyList())

            if (fallbackStreams.isNotEmpty()) {
                // Prefer 251 (Opus), then 140 (M4A), then first available
                val chosen = fallbackStreams.find { it.first == 251 }
                    ?: fallbackStreams.find { it.first == 140 }
                    ?: fallbackStreams.first()

                return@runCatching ResolvedStream(
                    url = chosen.second,
                    headers = buildHeaders(YouTubeClient.USER_AGENT_WEB),
                    itag = chosen.first,
                    mimeType = if (chosen.first == 251) "audio/webm; codecs=\"opus\"" else "audio/mp4"
                )
            }

            throw IllegalStateException("Could not resolve playable audio stream for videoId: $videoId")
        }
    }

    private fun selectBestAudioFormat(playerResponse: PlayerResponse): PlayerResponse.StreamingData.Format? {
        val adaptiveFormats = playerResponse.streamingData?.adaptiveFormats
            ?.filter { it.isAudio }
            ?: return null

        // Priority 1: Opus itag 251 (~160kbps)
        adaptiveFormats.find { it.itag == 251 }?.let { return it }

        // Priority 2: M4A itag 140 (~128kbps)
        adaptiveFormats.find { it.itag == 140 }?.let { return it }

        // Priority 3: Opus itag 250 / 249 or highest audio bitrate
        return adaptiveFormats.maxByOrNull { it.bitrate }
    }

    private fun resolveFormatUrl(format: PlayerResponse.StreamingData.Format, videoId: String): String? {
        return try {
            NewPipeExtractor.getStreamUrl(format, videoId) ?: format.url
        } catch (_: Exception) {
            format.url
        }
    }

    private fun buildHeaders(
        userAgent: String,
        referer: String = "https://www.youtube.com/"
    ): Map<String, String> = mapOf(
        "User-Agent" to userAgent,
        "Referer" to referer,
        "Origin" to referer.removeSuffix("/")
    )
}
