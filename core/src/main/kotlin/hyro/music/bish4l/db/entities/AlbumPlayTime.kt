package hyro.music.bish4l.db.entities

/** Listening time of an album, taken from its songs, so the album itself need not be stored. */
data class AlbumPlayTime(
    val id: String,
    val title: String,
    val thumbnailUrl: String?,
    val playTime: Long,
)
