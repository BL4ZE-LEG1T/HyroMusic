package hyro.music.bish4l.playback.video

import com.music.innertube.models.Artist
import com.music.innertube.video.SongFacts
import com.music.innertube.video.isMusicVideoType
import hyro.music.bish4l.models.MediaMetadata

/** @param playerMs the length the player gives for this song, as some lists leave it out. */
fun MediaMetadata.facts(playerMs: Long = 0) = SongFacts(
    id, title, artists.map { Artist(it.name, it.id) }, duration.takeIf { it > 0 } ?: (playerMs.coerceAtLeast(0) / 1000).toInt(), musicVideoType,
)

/**
 * This song with the kind that [others], as YouTube lists them, give for it. Null when nothing is
 * missing or it is no video: songs saved without their kind would otherwise play without a picture.
 */
fun MediaMetadata.withVideoKindFrom(others: List<MediaMetadata>): MediaMetadata? {
    if (musicVideoType != null) return null
    val kind = others.firstOrNull { it.id == id && isMusicVideoType(it.musicVideoType) }?.musicVideoType
    return kind?.let { copy(musicVideoType = it) }
}

/** The moment in the original song, which its lyrics are timed to, when the player is at [playingMs]. */
fun MediaMetadata.songTime(playingMs: Long): Long =
    com.music.innertube.video.songTime(playingMs, convertedFrom?.shared.orEmpty())

/** The other way round: where the player finds the original song's [songMs]. */
fun MediaMetadata.playingTime(songMs: Long): Long =
    com.music.innertube.video.playingTime(songMs, convertedFrom?.shared.orEmpty())
