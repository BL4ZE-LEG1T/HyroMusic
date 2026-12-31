package hyro.music.desktop.data

import hyro.music.desktop.account.Session
import com.music.innertube.YouTube
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint
import com.music.innertube.models.YouTubeLocale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.Locale

data class Mood(val title: String, val browseId: String, val params: String?, val color: Long)
data class HomeChip(val title: String, val params: String?)
data class HomeFeed(val chips: List<HomeChip>, val sections: List<Section>, val continuation: String?)
data class Explore(val newReleases: List<Media>, val moods: List<Mood>)
data class AlbumDetails(
    val item: Collection, val artists: List<ArtistRef>, val tracks: List<Track>, val more: List<Section>,
)
data class ArtistDetails(
    val item: Collection, val listeners: String?, val songs: List<Track>, val sections: List<Section>,
)
data class PlaylistDetails(
    val item: Collection, val tracks: List<Track>, val continuation: String?, val related: List<Media>,
)
data class ResultPage(val items: List<Media>, val continuation: String?)

enum class SearchTab(val label: String, internal val filter: YouTube.SearchFilter?) {
    ALL("All", null),
    SONGS("Songs", YouTube.SearchFilter.FILTER_SONG),
    ALBUMS("Albums", YouTube.SearchFilter.FILTER_ALBUM),
    ARTISTS("Artists", YouTube.SearchFilter.FILTER_ARTIST),
    PLAYLISTS("Playlists", YouTube.SearchFilter.FILTER_COMMUNITY_PLAYLIST),
}

/**
 * The only place that talks to the shared innertube and lrclib modules, which are used unchanged.
 * Pages are kept in memory for a while, so going back is instant.
 */
class MusicRepository {
    private companion object {
        /** After this a page offers "Try again" instead of loading forever. */
        const val RequestTimeout = 20_000L
    }

    private class Cached(val value: Any, val at: Long)

    private val cache = object : LinkedHashMap<String, Cached>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Cached>) = size > 80
    }
    private val sessionLock = Mutex()
    private var sessionReady = false
    private var account: Session? = null

    /** Same order as the Android app: region first, then visitor data, then requests. */
    private suspend fun ensureSession() = sessionLock.withLock {
        if (sessionReady) return@withLock
        val country = Locale.getDefault().country.takeIf { it.length == 2 } ?: "US"
        YouTube.locale = YouTubeLocale(gl = country, hl = "en")
        // An account brings its own visitor data; a guest's would not belong to it.
        account?.visitorData?.let {
            YouTube.visitorData = it
            sessionReady = true
            return@withLock
        }
        YouTube.visitorData().onSuccess {
            YouTube.visitorData = it
            sessionReady = true
        }
    }

    /** Answers requests as [session]'s account from now on, or as a guest. Nothing loaded before is kept. */
    suspend fun useAccount(session: Session?) = sessionLock.withLock {
        account = session
        YouTube.cookie = session?.cookie
        YouTube.dataSyncId = session?.dataSyncId
        YouTube.visitorData = session?.visitorData
        // Like the Android app's default: Home and search are personal.
        YouTube.useLoginForBrowse = session != null
        sessionReady = false
        synchronized(cache) { cache.clear() }
    }

    private suspend fun <T> call(block: suspend () -> Result<T>): Result<T> = withContext(Dispatchers.IO) {
        val result = withTimeoutOrNull(RequestTimeout) {
            ensureSession()
            block()
        } ?: Result.failure(IOException("No answer within ${RequestTimeout / 1000} seconds"))
        // innertube wraps cancellation in a Result; treat a cancelled request as cancelled.
        currentCoroutineContext().ensureActive()
        result
    }

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T : Any> cached(key: String, block: suspend () -> Result<T>): Result<T> {
        synchronized(cache) { cache[key] }
            ?.takeIf { System.currentTimeMillis() - it.at < 30 * 60_000 }
            ?.let { return Result.success(it.value as T) }
        return call(block).onSuccess { synchronized(cache) { cache[key] = Cached(it, System.currentTimeMillis()) } }
    }

    private fun <T : Any> keep(key: String, value: T): T {
        synchronized(cache) { cache[key] = Cached(value, System.currentTimeMillis()) }
        return value
    }

    /** Chips from an earlier visit, so they are there before the feed loads again. */
    fun peekHomeChips(): List<HomeChip> =
        (synchronized(cache) { cache["home/null"] }?.value as? HomeFeed)?.chips.orEmpty()

    // Each of these adds the next page and remembers the longer result, so going back keeps it.
    // When a page fails to load, the list simply ends there.

    suspend fun extendHome(params: String?, feed: HomeFeed): HomeFeed {
        val next = call { YouTube.home(continuation = feed.continuation) }.getOrNull()
            ?: return feed.copy(continuation = null)
        val sections = next.sections.map { s -> Section(s.title, s.items.map { it.toMedia() }) }
        return keep("home/$params", feed.copy(sections = feed.sections + sections, continuation = next.continuation))
    }

    suspend fun extendSearch(query: String, tab: SearchTab, page: ResultPage): ResultPage {
        val next = call { YouTube.searchContinuation(page.continuation!!) }.getOrNull()
            ?: return page.copy(continuation = null)
        val items = (page.items + next.items.map { it.toMedia() }).distinctBy { it.id }
        return keep("search/$query/$tab", ResultPage(items, next.continuation))
    }

    suspend fun extendPlaylist(id: String, details: PlaylistDetails): PlaylistDetails {
        val next = call { YouTube.playlistContinuation(details.continuation!!) }.getOrNull()
            ?: return details.copy(continuation = null)
        val tracks = (details.tracks + next.songs.map { it.toTrack() }).distinctBy { it.id }
        return keep("playlist/$id", details.copy(tracks = tracks, continuation = next.continuation))
    }

    suspend fun home(params: String?) = cached("home/$params") {
        YouTube.home(params = params).mapCatching { page ->
            HomeFeed(
                chips = page.chips.orEmpty().mapNotNull { c -> c.endpoint?.params?.let { HomeChip(c.title, it) } },
                sections = page.sections.map { s -> Section(s.title, s.items.map { it.toMedia() }) },
                continuation = page.continuation,
            )
        }
    }

    suspend fun explore() = cached("explore") {
        YouTube.explore().map { page ->
            Explore(
                page.newReleaseAlbums.map { it.toCollection() },
                page.moodAndGenres.map { Mood(it.title, it.endpoint.browseId, it.endpoint.params, it.stripeColor) },
            )
        }
    }

    suspend fun mood(browseId: String, params: String?) = cached("mood/$browseId/$params") {
        YouTube.browse(browseId, params).map { page ->
            page.items.map { s -> Section(s.title.orEmpty(), s.items.map { it.toMedia() }) }.filter { it.items.isNotEmpty() }
        }
    }

    suspend fun search(query: String): Result<List<Section>> = cached("search/$query") {
        YouTube.searchSummary(query).map { page ->
            // Songs listed under a best-match artist come without a name; they are that artist's songs.
            val artist = page.summaries.firstOrNull()?.items?.firstOrNull() as? ArtistItem
            page.summaries.mapIndexed { i, s ->
                val items = s.items.map { it.toMedia() }.distinctBy { it.id }
                Section(s.title, if (i > 0 || artist == null) items else items.map {
                    if (it is Track && it.artists.isEmpty()) it.copy(artists = listOf(ArtistRef(artist.title, artist.id))) else it
                })
            }
        }
    }

    suspend fun search(query: String, tab: SearchTab) = cached("search/$query/$tab") {
        YouTube.search(query, tab.filter!!).map { r -> ResultPage(r.items.map { it.toMedia() }.distinctBy { it.id }, r.continuation) }
    }

    suspend fun album(id: String) = cached("album/$id") {
        YouTube.album(id).map { page ->
            val item = page.album.toCollection()
            AlbumDetails(
                item,
                page.album.artists.orEmpty().map { ArtistRef(it.name, it.id) },
                page.songs.map { it.toTrack(page.album.thumbnail, page.album) },
                listOf(
                    Section("Other versions", page.otherVersions.map { it.toCollection() }),
                    Section("You might also like", page.releasesForYou.map { it.toCollection() }),
                ).filter { it.items.isNotEmpty() },
            )
        }
    }

    suspend fun artist(id: String) = cached("artist/$id") {
        YouTube.artist(id).map { page ->
            val songs = page.sections.firstOrNull { s -> s.items.isNotEmpty() && s.items.all { it is SongItem } }
            ArtistDetails(
                Collection(Kind.ARTIST, id, page.artist.title, "Artist", page.artist.thumbnail),
                page.monthlyListenerCount?.let { if ("listener" in it) it else "$it monthly listeners" }
                    ?: page.subscriberCountText?.let { if ("subscriber" in it) it else "$it subscribers" },
                songs?.items.orEmpty().filterIsInstance<SongItem>().map { it.toTrack() },
                page.sections.filter { it !== songs && it.items.isNotEmpty() }
                    .map { s -> Section(s.title, s.items.map { it.toMedia() }) },
            )
        }
    }

    suspend fun playlist(id: String) = cached("playlist/$id") {
        YouTube.playlist(id).map { page ->
            PlaylistDetails(
                page.playlist.toMedia() as Collection,
                page.songs.map { it.toTrack() }.distinctBy { it.id },
                page.songsContinuation ?: page.continuation,
                page.related.orEmpty().map { it.toMedia() },
            )
        }
    }

    suspend fun radio(trackId: String) = cached("radio/$trackId") {
        YouTube.next(WatchEndpoint(videoId = trackId, playlistId = "RDAMVM$trackId"))
            .map { r -> r.items.map { it.toTrack() }.filter { it.id != trackId }.distinctBy { it.id } }
    }

    /** What YouTube Music calls this song, which tells a music video from a song. Throws when it can't be asked. */
    suspend fun videoType(trackId: String): String? =
        YouTube.queue(listOf(trackId)).getOrThrow().firstOrNull { it.id == trackId }?.musicVideoType

    /** [prefer] names the source whose timing was set right for this song. */
    suspend fun lyrics(track: Track, prefer: String? = null): Result<Lyrics> = cached("lyrics/${track.id}") { findLyrics(track, prefer = prefer) }

    fun keepLyrics(track: Track, lyrics: Lyrics) {
        keep("lyrics/${track.id}", lyrics)
    }

    /** All songs behind a card, for its play button and menu. */
    suspend fun tracksOf(item: Collection): Result<List<Track>> = when (item.kind) {
        Kind.ALBUM -> album(item.id).map { it.tracks }
        Kind.PLAYLIST -> playlist(item.id).map { it.tracks }
        Kind.ARTIST -> artist(item.id).map { it.songs }
    }

    /** Also the songs of a long playlist that its page only loads while scrolling. Fails when the connection drops halfway. */
    suspend fun allTracksOf(item: Collection): Result<List<Track>> {
        if (item.kind != Kind.PLAYLIST) return tracksOf(item)
        var details = playlist(item.id).getOrElse { return Result.failure(it) }
        while (true) {
            val more = details.continuation ?: break
            val next = call { YouTube.playlistContinuation(more) }.getOrElse { if (it is IOException) return Result.failure(it) else null } ?: break
            val tracks = (details.tracks + next.songs.map { it.toTrack() }).distinctBy { it.id }
            val grew = tracks.size > details.tracks.size
            details = keep("playlist/${item.id}", details.copy(tracks = tracks, continuation = next.continuation.takeIf { grew }))
        }
        return Result.success(details.tracks)
    }
}
