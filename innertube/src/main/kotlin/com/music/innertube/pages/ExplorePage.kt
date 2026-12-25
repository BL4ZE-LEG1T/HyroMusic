package com.music.innertube.pages

import com.music.innertube.models.AlbumItem
import com.music.innertube.models.SongItem

data class ExplorePage(
    val newReleaseAlbums: List<AlbumItem>,
    val moodAndGenres: List<MoodAndGenres.Item>,
    val newMusicVideos: List<SongItem> = emptyList(),
)
