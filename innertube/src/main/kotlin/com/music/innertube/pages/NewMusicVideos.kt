package com.music.innertube.pages

import com.music.innertube.models.MusicTwoRowItemRenderer
import com.music.innertube.models.SectionListRenderer
import com.music.innertube.models.SongItem

/** The newest music videos: a row on YouTube Music's Explore page, and a page of its own. */
object NewMusicVideos {
    const val BROWSE_ID = "FEmusic_new_releases_videos"

    /** The videos of the row on Explore. Empty when YouTube leaves the row out. */
    fun fromExplore(sections: List<SectionListRenderer.Content>?): List<SongItem> =
        sections.orEmpty().mapNotNull { it.musicCarouselShelfRenderer }
            .find {
                it.header?.musicCarouselShelfBasicHeaderRenderer?.moreContentButton?.buttonRenderer
                    ?.navigationEndpoint?.browseEndpoint?.browseId == BROWSE_ID
            }
            ?.contents.orEmpty()
            .mapNotNull { it.musicTwoRowItemRenderer?.let(::video) }
            .distinctBy { it.id }

    /** Null when [renderer] is not a song or video. */
    fun video(renderer: MusicTwoRowItemRenderer): SongItem? =
        HomePage.Section.fromMusicTwoRowItemRenderer(renderer) as? SongItem
}
