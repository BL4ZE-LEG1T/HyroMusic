package com.music.innertube.pages

import kotlinx.serialization.Serializable
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

/**
 * A video as YouTube's own search shows it, with the channel that really uploaded it. YouTube
 * Music's search names the artist instead, also on fan channels.
 */
@Serializable
data class FoundVideo(
    val id: String,
    val title: String,
    val channel: String,
    val channelId: String? = null,
    /** YouTube's tick or music note beside the channel's name. */
    val verified: Boolean = false,
    val seconds: Int = 0,
) {
    val thumbnail: String get() = "https://i.ytimg.com/vi/$id/mqdefault.jpg"

    companion object {
        /** Blocks on the network. Live streams, which have no length, are left out. */
        internal fun search(query: String): List<FoundVideo> {
            com.music.innertube.NewPipeExtractor.init()
            val search = NewPipe.getService(0).getSearchExtractor(query, listOf("videos"), "")
            search.fetchPage()
            return search.initialPage.items.filterIsInstance<StreamInfoItem>()
                .filter { it.streamType == StreamType.VIDEO_STREAM && it.duration > 0 }
                .map {
                    FoundVideo(
                        id = it.url.substringAfter("v=").substringBefore('&'),
                        title = it.name,
                        channel = it.uploaderName.orEmpty(),
                        channelId = it.uploaderUrl?.substringAfterLast('/'),
                        verified = it.isUploaderVerified,
                        seconds = it.duration.toInt(),
                    )
                }
        }
    }
}
