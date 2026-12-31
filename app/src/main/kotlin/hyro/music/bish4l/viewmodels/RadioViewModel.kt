package hyro.music.bish4l.viewmodels

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.music.innertube.YouTube
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint
import com.music.innertube.utils.parseCookieString
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import hyro.music.bish4l.constants.HideExplicitKey
import hyro.music.bish4l.constants.InnerTubeCookieKey
import hyro.music.bish4l.constants.SelectedArtistsKey
import hyro.music.bish4l.db.MusicDatabase
import hyro.music.bish4l.utils.dataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class RadioViewModel @Inject constructor(
    @ApplicationContext context: Context,
    private val database: MusicDatabase,
) : ViewModel() {
    /** Null until read. Asks YouTube for nothing: it refuses guests who ask too often. */
    val lists: StateFlow<RadioLists?> = combine(
        database.mostPlayedSongs(0L, limit = 40, toTimeStamp = Long.MAX_VALUE),
        database.recentlyPlayedSongs(40),
        database.mostPlayedArtists(0L, limit = 30, toTimeStamp = Long.MAX_VALUE),
        database.artistsBookmarkedByCreateDateAsc(),
        context.dataStore.data.map { it[SelectedArtistsKey].orEmpty() to (it[HideExplicitKey] ?: false) }.distinctUntilChanged(),
    ) { mostPlayed, recent, topArtists, followed, (picked, hideExplicit) ->
        radioLists(mostPlayed, recent, topArtists, followed, picked, hideExplicit)
    }.flowOn(Dispatchers.IO).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** YouTube's own mixes, which only an account has. */
    val mixes: StateFlow<List<PlaylistItem>> = context.dataStore.data
        .map { it[InnerTubeCookieKey].orEmpty() }
        .distinctUntilChanged()
        .mapLatest { cookie ->
            if (cookie.isNotBlank() && "SAPISID" in parseCookieString(cookie)) YouTube.mixedForYou().getOrDefault(emptyList()).distinctBy { it.id } else emptyList()
        }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val picturesAsked = mutableSetOf<String>()

    /** An artist known only from played songs has no picture yet. Each is asked for once, then stays on the phone. */
    fun fetchMissingPictures(artists: List<RadioArtist>) {
        val ids = artists.filter { it.picture == null }.mapNotNull { it.id }.filter { picturesAsked.add(it) }
        if (ids.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            for (id in ids) {
                val page = YouTube.artist(id).getOrNull() ?: continue
                val known = database.artist(id).first()?.artist ?: continue
                database.query { update(known, page) }
            }
        }
    }

    /** The [RadioArtist.key] whose radio is being looked up. */
    val starting = MutableStateFlow<String?>(null)
    private var lookup: Job? = null

    /** Only the artist tapped last counts. */
    fun findRadio(artist: RadioArtist, onResult: (WatchEndpoint?) -> Unit) {
        lookup?.cancel()
        starting.value = artist.key
        lookup = viewModelScope.launch {
            val endpoint = withContext(Dispatchers.IO) { radioOf(artist) }
            starting.value = null
            onResult(endpoint)
        }
    }

    private suspend fun radioOf(artist: RadioArtist): WatchEndpoint? {
        val id = artist.id ?: run {
            val found = YouTube.search(artist.name, YouTube.SearchFilter.FILTER_ARTIST).getOrNull()
                ?.items?.filterIsInstance<ArtistItem>().orEmpty()
            val match = found.firstOrNull { artistKey(it.title) == artistKey(artist.name) } ?: found.firstOrNull()
            match?.radioEndpoint?.let { return it }
            match?.id ?: return null
        }
        val page = YouTube.artist(id).getOrNull() ?: return null
        return page.artist.radioEndpoint
            ?: page.sections.flatMap { it.items }.firstNotNullOfOrNull { it as? SongItem }?.let { WatchEndpoint(videoId = it.id) }
    }
}
