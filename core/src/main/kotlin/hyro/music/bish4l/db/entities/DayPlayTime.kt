package hyro.music.bish4l.db.entities

/** Listening time of one day; [day] is counted from 1 January 1970. */
data class DayPlayTime(
    val day: Long,
    val playTime: Long,
)
