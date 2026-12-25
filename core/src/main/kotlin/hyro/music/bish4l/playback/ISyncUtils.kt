package hyro.music.bish4l.playback

import hyro.music.bish4l.db.entities.SongEntity

interface ISyncUtils {
    fun likeSong(song: SongEntity)
}
