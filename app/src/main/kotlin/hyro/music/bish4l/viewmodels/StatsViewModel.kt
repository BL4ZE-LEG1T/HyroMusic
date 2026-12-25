package hyro.music.bish4l.viewmodels

import hyro.music.bish4l.db.entities.AlbumPlayTime
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.music.innertube.YouTube
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import hyro.music.bish4l.constants.HideVideoSongsKey
import hyro.music.bish4l.constants.localDateFlow
import hyro.music.bish4l.db.MusicDatabase
import hyro.music.bish4l.db.entities.Album
import hyro.music.bish4l.db.entities.Artist
import hyro.music.bish4l.db.entities.Song
import hyro.music.bish4l.utils.dataStore
import hyro.music.bish4l.utils.reportException
import java.time.Duration
import java.time.LocalDateTime
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class StatsChoice(
    val range: StatsRange = StatsRange.WEEK,
    /** How many periods ago; 0 is the current one. */
    val back: Int = 0,
    /** The bar the reader tapped: the page then shows only its time. */
    val bar: Int? = null,
)

data class StatsPage(val choice: StatsChoice, val chart: StatsChart) {
    val selected: StatsBar? get() = choice.bar?.let(chart.bars::getOrNull)
    val shown: StatsSpan get() = selected?.span ?: chart.span
    val playTime: Long get() = selected?.playTime ?: chart.total
}

data class TopSong(val song: Song, val playTime: Long)

/** [stored] is there only when the album itself is in the database; its menu needs that. */
data class TopAlbum(val album: AlbumPlayTime, val stored: Album?)

data class StatsLists(
    val songs: List<TopSong>,
    val artists: List<Artist>,
    val albums: List<TopAlbum>,
    val songCount: Int,
    val artistCount: Int,
    val albumCount: Int,
    /** Listening time in each of the 24 hours. */
    val hours: List<Long>,
)

private const val MOST_SONGS = 50
private const val MOST_OTHERS = 20

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class StatsViewModel
@Inject
constructor(
    @ApplicationContext context: Context,
    private val database: MusicDatabase,
) : ViewModel() {
    private val choice = MutableStateFlow(StatsChoice())

    val page: StateFlow<StatsPage?> =
        combine(choice, database.getPlayTimePerDay(0), localDateFlow(context)) { choice, perDay, today ->
            StatsPage(choice, statsChart(choice.range, choice.back, perDay, today))
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val hideVideoSongs = context.dataStore.data
        .map { (try { it[HideVideoSongsKey] } catch (e: Exception) { null }) ?: false }
        .distinctUntilChanged()

    val lists: StateFlow<StatsLists?> = page
        .filterNotNull()
        .map { it.shown }
        .distinctUntilChanged()
        .flatMapLatest(::listsOf)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private fun listsOf(span: StatsSpan): Flow<StatsLists> {
        val from = span.fromMillis
        val to = span.lastMillis
        // The top lists leave out their first moment, the counts do not.
        val after = from - 1
        val songs = combine(
            database.mostPlayedSongsStats(after, MOST_SONGS, toTimeStamp = to),
            database.mostPlayedSongs(after, MOST_SONGS, toTimeStamp = to),
            hideVideoSongs,
        ) { ranked, songs, hideVideos ->
            val byId = songs.associateBy { it.id }
            ranked
                .filterNot { hideVideos && it.isVideo }
                .mapNotNull { stats -> byId[stats.id]?.let { TopSong(it, stats.timeListened ?: 0L) } }
        }
        val counts = combine(
            database.getUniqueSongCountInRange(from, to),
            database.getUniqueArtistCountInRange(from, to),
            database.getUniqueAlbumCountInRange(from, to),
            ::Triple,
        )
        val albums = combine(
            database.albumPlayTimes(from, to, MOST_OTHERS),
            database.mostPlayedAlbums(after, MOST_OTHERS, toTimeStamp = to),
        ) { played, stored ->
            val byId = stored.associateBy { it.id }
            played.map { TopAlbum(it, byId[it.id]) }
        }
        return combine(
            songs,
            database.mostPlayedArtists(after, MOST_OTHERS, toTimeStamp = to),
            albums,
            counts,
            database.getPlayTimePerHour(from, to),
        ) { topSongs, artists, topAlbums, (songCount, artistCount, albumCount), perHour ->
            val byHour = perHour.associate { it.hour to it.playTime }
            StatsLists(
                songs = topSongs,
                artists = artists.filter { it.artist.isYouTubeArtist }.sortedByDescending { it.timeListened ?: 0 },
                albums = topAlbums,
                songCount = songCount,
                artistCount = artistCount,
                albumCount = albumCount,
                hours = List(24) { byHour[it] ?: 0L },
            )
        }
    }

    fun showRange(range: StatsRange) {
        if (range != choice.value.range) choice.value = StatsChoice(range)
    }

    /** Goes [steps] periods back, or forward when negative. */
    fun move(steps: Int) {
        val now = choice.value
        choice.value = now.copy(back = (now.back + steps).coerceAtLeast(0), bar = null)
    }

    /** Shows only one bar; tapping the same one again shows the whole period. */
    fun tapBar(index: Int) {
        val now = choice.value
        choice.value = now.copy(bar = index.takeIf { it != now.bar })
    }

    // Asked for once per visit, or every tap would ask YouTube again.
    private val asked = mutableSetOf<String>()

    init {
        viewModelScope.launch { lists.filterNotNull().collect(::fetchMissingPictures) }
    }

    private suspend fun fetchMissingPictures(lists: StatsLists) {
        lists.artists
            .map { it.artist }
            .filter {
                it.thumbnailUrl == null ||
                    Duration.between(it.lastUpdateTime, LocalDateTime.now()) > Duration.ofDays(10)
            }
            .filter { asked.add(it.id) }
            .forEach { artist ->
                YouTube.artist(artist.id).onSuccess { artistPage ->
                    database.query { update(artist, artistPage) }
                }
            }
        lists.albums
            .mapNotNull { it.stored }
            .filter { it.album.songCount == 0 && asked.add(it.id) }
            .forEach { album ->
                YouTube.album(album.id)
                    .onSuccess { albumPage -> database.query { update(album.album, albumPage, album.artists) } }
                    .onFailure {
                        reportException(it)
                        if (it.message?.contains("NOT_FOUND") == true) database.query { delete(album.album) }
                    }
            }
    }
}
