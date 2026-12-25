package com.music.innertube.video

import com.music.innertube.YouTube
import com.music.innertube.models.SongItem
import com.music.innertube.pages.FoundVideo

private const val UPLOAD = "MUSIC_VIDEO_TYPE_UGC"

/** A label's video filed as a podcast still has its picture to show. */
private fun String?.withPicture() = if (canBeSongsVideo(this) && !isMusicVideoType(this)) UPLOAD else this

/** A video someone picked by hand, as what plays. */
fun FoundVideo.asVersion() = SongVersion(id, UPLOAD, seconds, channel)

/**
 * Asks YouTube for a song's other version. Null when there surely is none; throws when YouTube
 * couldn't be asked. The order, YouTube's own pair first and a search after, follows BitChord
 * (https://github.com/kushagrasinghx/BitChord, GPL-3.0).
 */
object SongVersionFinder {
    /** YouTube Music's own pair, the one behind its Song/Video switch. Only told to signed-in listeners. */
    private suspend fun pair(song: SongFacts, wantVideo: Boolean): SongVersion? {
        if (YouTube.cookie == null) return null
        // Asked twice: a search is a poor stand-in for a lost answer.
        val pair = YouTube.counterpart(song.id).recoverCatching { YouTube.counterpart(song.id).getOrThrow() }.getOrNull()
        return pair?.takeIf { canBeSongsVideo(it.song.musicVideoType) == wantVideo }
            ?.let { SongVersion(it.song.id, it.song.musicVideoType.withPicture(), it.song.duration ?: 0, segments = it.segments) }
    }

    /** The answer can be [song] itself, when it was saved without its kind and turns out to be a video. */
    suspend fun findVideo(song: SongFacts): SongVersion? {
        pair(song, wantVideo = true)?.let { return it }
        val videos = confidentVideos(song, YouTube.searchVideos(song.searchText).getOrThrow())
        val ids = videos.map { it.id } + listOfNotNull(song.id.takeIf { song.type == null })
        if (ids.isEmpty()) return null
        val types = YouTube.queue(ids.distinct()).getOrThrow().associate { it.id to it.musicVideoType }
        if (song.type == null && isMusicVideoType(types[song.id])) return SongVersion(song.id, types[song.id], song.seconds)
        return bestVideo(song, videos.filter { it.id != song.id }, types)?.let { SongVersion(it.id, types[it.id].withPicture(), it.seconds, it.channel) }
    }

    suspend fun findAudio(video: SongFacts): SongVersion? {
        pair(video, wantVideo = false)?.let { return it }
        val songs = YouTube.search(video.searchText, YouTube.SearchFilter.FILTER_SONG).getOrThrow().items.filterIsInstance<SongItem>()
        return bestAudio(video, songs)?.let { SongVersion(it.id, it.musicVideoType, it.duration ?: 0) }
    }
}
