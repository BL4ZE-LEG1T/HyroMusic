package hyro.music.bish4l.recognition

import com.music.innertube.YouTube
import com.music.innertube.models.SongItem
import com.music.innertube.video.namedSong
import hyro.music.bish4l.utils.reportException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The recognized song on YouTube Music, or null when no result surely is that song. */
suspend fun findRecognizedSong(title: String, artist: String): SongItem? = withContext(Dispatchers.IO) {
    // The other way round finds songs that the first search buries under similar ones.
    listOf("$title $artist", "$artist $title").map { it.trim() }.distinct().firstNotNullOfOrNull { query ->
        val found = YouTube.search(query, YouTube.SearchFilter.FILTER_SONG).onFailure { reportException(it) }.getOrNull()
        namedSong(title, artist, found?.items.orEmpty().filterIsInstance<SongItem>())
    }
}
