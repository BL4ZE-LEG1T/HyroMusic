package hyro.music.desktop.data

import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import com.music.innertube.models.YTItem
import kotlinx.serialization.Serializable

/** Anything that can be shown as a card: a song, or a collection that opens its own page. */
sealed interface Media {
    val id: String
    val title: String
    val subtitle: String
    val thumb: String?
}

@Serializable
data class ArtistRef(val name: String, val id: String? = null)

@Serializable
data class Track(
    override val id: String,
    override val title: String,
    val artists: List<ArtistRef> = emptyList(),
    val album: String? = null,
    val albumId: String? = null,
    val durationSec: Int? = null,
    override val thumb: String? = null,
    val explicit: Boolean = false,
    /** What YouTube Music calls it, which tells a music video from a song. Null in libraries saved before this was kept. */
    val videoType: String? = null,
) : Media {
    override val subtitle: String
        get() = artists.joinToString(", ") { it.name }.ifEmpty { "Unknown artist" }
}

enum class Kind { ALBUM, ARTIST, PLAYLIST }

@Serializable
data class Collection(
    val kind: Kind,
    override val id: String,
    override val title: String,
    override val subtitle: String = "",
    override val thumb: String? = null,
) : Media

@Serializable
data class LocalPlaylist(
    val id: String,
    val name: String,
    val tracks: List<Track> = emptyList(),
    /** Its id in the signed-in account, once it is there. */
    val remoteId: String? = null,
    /** A picture of its own: a file in [LibraryStore.covers]. */
    val cover: String? = null,
)

data class Section(val title: String, val items: List<Media>)

private val Duration = Regex("""\d{1,2}(:\d{2}){1,2}""")

fun SongItem.toTrack(fallbackThumb: String? = null, fallbackAlbum: AlbumItem? = null) = Track(
    id = id,
    title = title,
    // Some results carry the length where the artist belongs.
    artists = artists.filterNot { it.id == null && Duration.matches(it.name) }.map { ArtistRef(it.name, it.id) }
        .ifEmpty { fallbackAlbum?.artists.orEmpty().map { ArtistRef(it.name, it.id) } },
    album = album?.name ?: fallbackAlbum?.title,
    albumId = album?.id ?: fallbackAlbum?.browseId,
    durationSec = duration,
    thumb = thumbnail.ifEmpty { fallbackThumb },
    explicit = explicit,
    videoType = musicVideoType,
)

fun AlbumItem.toCollection() = Collection(
    kind = Kind.ALBUM,
    id = browseId,
    title = title,
    subtitle = listOfNotNull(
        artists?.joinToString(", ") { it.name }?.ifEmpty { null } ?: "Album",
        year?.toString(),
    ).distinct().joinToString(" · "),
    thumb = thumbnail,
)

fun YTItem.toMedia(): Media = when (this) {
    is SongItem -> toTrack()
    is AlbumItem -> toCollection()
    is ArtistItem -> Collection(Kind.ARTIST, id, title, "Artist", thumbnail)
    is PlaylistItem -> Collection(
        Kind.PLAYLIST, id, title,
        listOfNotNull(author?.name, songCountText).joinToString(" · ").ifEmpty { "Playlist" },
        thumbnail,
    )
}

fun formatTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = total % 3600 / 60
    val s = (total % 60).toString().padStart(2, '0')
    return if (h > 0) "$h:${m.toString().padStart(2, '0')}:$s" else "$m:$s"
}

fun songCount(n: Int) = if (n == 1) "1 song" else "$n songs"

/** "12 songs · 48 min", leaving the time out when no song has a known length. */
fun List<Track>.summary(): String {
    val minutes = sumOf { it.durationSec ?: 0 } / 60
    val time = when {
        minutes <= 0 -> null
        minutes < 60 -> "$minutes min"
        else -> "${minutes / 60} hr ${minutes % 60} min"
    }
    return listOfNotNull(songCount(size), time).joinToString(" · ")
}
