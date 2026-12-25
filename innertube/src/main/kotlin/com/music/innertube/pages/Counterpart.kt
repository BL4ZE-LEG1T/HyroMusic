package com.music.innertube.pages

import com.music.innertube.models.PlaylistPanelRenderer
import com.music.innertube.models.SongItem

/**
 * The other version of a song as YouTube Music pairs them: the music video of a song, or the song
 * of a video, with the parts the two share.
 */
data class Counterpart(val song: SongItem, val segments: List<Segment>) {
    /** A shared part: where it starts in the version asked about, and in the other one. */
    data class Segment(val fromMs: Long, val toMs: Long, val lengthMs: Long) : java.io.Serializable {
        fun reversed() = Segment(toMs, fromMs, lengthMs)
    }

    companion object {
        /** The pair can come either way round, whichever version was asked about. */
        fun of(panel: PlaylistPanelRenderer, videoId: String): Counterpart? {
            panel.contents.mapNotNull { it.playlistPanelVideoWrapperRenderer }.forEach { row ->
                val primary = row.primaryRenderer?.playlistPanelVideoRenderer ?: return@forEach
                row.counterpart.orEmpty().forEach inner@{ pair ->
                    val other = pair.counterpartRenderer?.playlistPanelVideoRenderer ?: return@inner
                    val segments = pair.segmentMap?.segment.orEmpty().mapNotNull {
                        Segment(
                            fromMs = it.primaryVideoStartTimeMilliseconds?.toLongOrNull() ?: return@mapNotNull null,
                            toMs = it.counterpartVideoStartTimeMilliseconds?.toLongOrNull() ?: return@mapNotNull null,
                            lengthMs = it.durationMilliseconds?.toLongOrNull() ?: return@mapNotNull null,
                        )
                    }
                    when (videoId) {
                        primary.videoId -> NextPage.fromPlaylistPanelVideoRenderer(other)?.let { return Counterpart(it, segments) }
                        other.videoId -> NextPage.fromPlaylistPanelVideoRenderer(primary)?.let { return Counterpart(it, segments.map(Segment::reversed)) }
                    }
                }
            }
            return null
        }
    }
}
