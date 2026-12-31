package com.music.innertube.pages

import com.music.innertube.models.AlbumItem
import com.music.innertube.models.SectionListRenderer
import com.music.innertube.models.SongItem

data class ExplorePage(
    val newReleaseAlbums: List<AlbumItem>,
    val moodAndGenres: List<MoodAndGenres.Item>,
    val newMusicVideos: List<SongItem> = emptyList(),
    val trending: List<SongItem> = emptyList(),
)

/** The row of trending songs, the only one on Explore that is a list. Its name depends on the language. */
internal fun trendingFromExplore(sections: List<SectionListRenderer.Content>?): List<SongItem> =
    sections.orEmpty().firstNotNullOfOrNull { section ->
        section.musicCarouselShelfRenderer?.contents.orEmpty()
            .mapNotNull { it.musicResponsiveListItemRenderer?.let(RelatedPage::fromMusicResponsiveListItemRenderer) }
            .distinctBy { it.id }
            .ifEmpty { null }
    }.orEmpty()
