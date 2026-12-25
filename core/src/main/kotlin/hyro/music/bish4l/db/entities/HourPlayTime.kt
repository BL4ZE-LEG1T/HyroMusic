package hyro.music.bish4l.db.entities

/** Listening time in one hour of the day, 0 to 23. */
data class HourPlayTime(
    val hour: Int,
    val playTime: Long,
)
