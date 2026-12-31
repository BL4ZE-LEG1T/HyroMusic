package hyro.music.desktop.account

import com.music.innertube.YouTube
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import com.music.innertube.models.YTItem
import com.music.innertube.models.YouTubeClient
import hyro.music.desktop.data.ArtLoader
import hyro.music.desktop.data.Collection
import hyro.music.desktop.data.Kind
import hyro.music.desktop.data.Track
import hyro.music.desktop.data.toMedia
import hyro.music.desktop.data.toTrack
import io.ktor.client.plugins.ResponseException
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/**
 * The signed-in account's library on YouTube Music, through the requests the Android app uses.
 *
 * Lists are read to the last page or not at all. The shared `completed()` helper returns what it has
 * when a page fails, and a list cut short would look as if the rest had been removed.
 */
class YouTubeLibrary : RemoteLibrary {
    private suspend fun <T> request(work: suspend () -> Result<T>): T = withContext(Dispatchers.IO) {
        val result = withTimeoutOrNull(45_000) { work() }
        // innertube wraps cancellation in a Result.
        currentCoroutineContext().ensureActive()
        if (result == null) throw RemoteLibrary.Offline()
        result.getOrElse { error ->
            throw when {
                error is ResponseException && error.response.status.value in listOf(401, 403) -> RemoteLibrary.Refused()
                // Busy or asking to slow down: worth another try later, like a lost connection.
                error is ResponseException && (error.response.status.value == 429 || error.response.status.value >= 500) -> RemoteLibrary.Offline(error)
                error is IOException || error.cause is IOException -> RemoteLibrary.Offline(error)
                else -> error
            }
        }
    }

    /** Edits are answered with 200 even when they failed; the body tells. */
    private suspend fun edit(work: suspend () -> Result<HttpResponse>) {
        val answer = request { work().mapCatching { it.bodyAsText() } }
        check(!answer.contains("STATUS_FAILED")) { "YouTube did not accept the change" }
    }

    override suspend fun likes(): List<Track> = songs("LM").map { it.toTrack() }

    private suspend fun songs(playlistId: String): List<SongItem> {
        val first = request { YouTube.playlist(playlistId) }
        val songs = first.songs.toMutableList()
        var next = first.songsContinuation
        val pages = HashSet<String>()
        while (next != null && pages.add(next)) {
            val token = next
            val page = request { YouTube.playlistContinuation(token) }
            songs += page.songs
            next = page.continuation
        }
        return songs.distinctBy { it.id }
    }

    override suspend fun like(trackId: String, liked: Boolean) = edit { YouTube.likeVideo(trackId, liked) }

    override suspend fun saved(): RemoteLibrary.Saved {
        val playlists = library("FEmusic_liked_playlists")?.filterIsInstance<PlaylistItem>()
            // Liked songs and podcast episodes are lists of their own.
            ?.filter { it.id != "LM" && it.id != "SE" }
        return RemoteLibrary.Saved(
            albums = library("FEmusic_liked_albums")?.filterIsInstance<AlbumItem>()?.map { it.toMedia() as Collection },
            artists = library("FEmusic_library_corpus_artists")?.filterIsInstance<ArtistItem>()?.map { it.toMedia() as Collection },
            playlists = playlists?.filter { !it.isEditable }?.map { it.toMedia() as Collection },
            own = playlists?.filter { it.isEditable }?.map { RemoteLibrary.OwnPlaylist(it.id, it.title, it.thumbnail?.takeIf { url -> OwnPicture in url }, coverKnown = it.thumbnail != null) },
        )
    }

    /** Null when YouTube shows no list at all, which it also does for an empty one. */
    private suspend fun library(browseId: String): List<YTItem>? {
        val first = try {
            request { YouTube.library(browseId) }
        } catch (_: IllegalStateException) {
            return null
        }
        val items = first.items.toMutableList()
        var next = first.continuation
        val pages = HashSet<String>()
        while (next != null && pages.add(next)) {
            val token = next
            val page = request { YouTube.libraryContinuation(token) }
            items += page.items
            next = page.continuation
        }
        return items.distinctBy { it.id }.ifEmpty { null }
    }

    override suspend fun save(kind: Kind, id: String, saved: Boolean) = when (kind) {
        Kind.ALBUM -> {
            val playlistId = request { YouTube.album(id, withSongs = false) }.album.playlistId
            edit { YouTube.likePlaylist(playlistId, saved) }
        }
        Kind.PLAYLIST -> edit { YouTube.likePlaylist(id.removePrefix("VL"), saved) }
        Kind.ARTIST -> {
            val channel = request { YouTube.artist(id) }.artist.channelId?.takeIf { it.isNotEmpty() } ?: id
            edit { YouTube.subscribeChannel(channel, saved) }
        }
    }

    override suspend fun tracks(playlistId: String): List<Track> = songs(playlistId).map { it.toTrack() }

    override suspend fun createPlaylist(name: String): String = request { runCatching { YouTube.createPlaylist(name) } }

    override suspend fun renamePlaylist(playlistId: String, name: String) = edit { YouTube.renamePlaylist(playlistId, name) }

    override suspend fun setCover(playlistId: String, picture: ByteArray) {
        request {
            YouTube.uploadCustomThumbnailLink(playlistId, picture).recoverCatching { error ->
                // Says nothing about the session: YouTube only takes pictures from verified channels.
                throw if (error is ResponseException && error.response.status.value == 403) RemoteLibrary.PictureRefused() else error
            }
        }
    }

    override suspend fun removeCover(playlistId: String) {
        request { YouTube.removeThumbnailPlaylist(playlistId) }
    }

    override suspend fun picture(url: String): ByteArray? = withContext(Dispatchers.IO) { runCatching { ArtLoader.read(ArtLoader.sized(url, 800)) }.getOrNull() }

    override suspend fun deletePlaylist(playlistId: String) = edit { YouTube.deletePlaylist(playlistId) }

    override suspend fun addTrack(playlistId: String, trackId: String) = edit { YouTube.addToPlaylist(playlistId, trackId) }

    /** YouTube removes a place in the list, not a song, so the places are looked up first. */
    override suspend fun removeTracks(playlistId: String, trackIds: Set<String>) {
        songs(playlistId).filter { it.id in trackIds }.forEach { song ->
            val place = song.setVideoId ?: return@forEach
            edit { YouTube.removeFromPlaylist(playlistId, song.id, place) }
        }
    }

    override suspend fun history(): List<Track> =
        request { YouTube.musicHistory() }.sections.orEmpty().flatMap { it.songs }.map { it.toTrack() }.distinctBy { it.id }

    override suspend fun registerPlay(trackId: String) {
        val player = request { YouTube.player(trackId, client = YouTubeClient.WEB_REMIX) }
        val url = player.playbackTracking?.videostatsPlaybackUrl?.baseUrl ?: return
        request { YouTube.registerPlayback(null, url) }
    }

    private companion object {
        /** Part of the address of every picture a person gave a playlist. */
        const val OwnPicture = "studio_square_thumbnail"
    }
}
