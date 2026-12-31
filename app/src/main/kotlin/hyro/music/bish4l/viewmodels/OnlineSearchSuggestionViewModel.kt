

package hyro.music.bish4l.viewmodels

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.music.innertube.YouTube
import com.music.innertube.models.WatchEndpoint
import com.music.innertube.models.YTItem
import com.music.innertube.models.filterExplicit
import com.music.innertube.models.filterVideoSongs
import com.music.innertube.utils.YouTubeUrlParser
import hyro.music.bish4l.constants.HideExplicitKey
import hyro.music.bish4l.constants.HideVideoSongsKey
import hyro.music.bish4l.db.MusicDatabase
import hyro.music.bish4l.db.entities.SearchHistory
import hyro.music.bish4l.utils.dataStore
import hyro.music.bish4l.utils.get
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

import android.util.LruCache
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class OnlineSearchSuggestionViewModel
@Inject
constructor(
    @ApplicationContext val context: Context,
    database: MusicDatabase,
) : ViewModel() {
    val query = MutableStateFlow("")
    private val _viewState = MutableStateFlow(SearchSuggestionViewState())
    val viewState = _viewState.asStateFlow()

    private val suggestionCache = LruCache<String, CacheEntry>(50)

    private data class CacheEntry(
        val suggestions: List<String>,
        val items: List<YTItem>,
        val timestamp: Long
    )

    init {
        viewModelScope.launch {
            query
                .debounce { if (it.isEmpty() || YouTubeUrlParser.isYouTubeUrl(it)) 0L else 250L }
                .distinctUntilChanged()
                .flatMapLatest { query ->
                    if (query.isEmpty()) {
                        database.searchHistory().map { history ->
                            SearchSuggestionViewState(
                                history = history,
                            )
                        }
                    } else {
                        val parsedUrl = YouTubeUrlParser.parse(query)
                        val parsedItem = if (parsedUrl != null) fetchParsedUrlItem(parsedUrl) else null
                        
                        val cacheKey = query.trim().lowercase()
                        val now = System.currentTimeMillis()
                        val cached = suggestionCache.get(cacheKey)?.takeIf { now - it.timestamp < 10 * 60 * 1000 }
                        
                        var remoteSuggestions: List<String> = emptyList()
                        var remoteItems: List<YTItem> = emptyList()
                        
                        if (parsedUrl != null) {
                            // no-op for network fetching
                        } else if (cached != null) {
                            remoteSuggestions = cached.suggestions
                            remoteItems = cached.items
                        } else {
                            val result = YouTube.searchSuggestions(query)
                                .onFailure { e ->
                                    android.util.Log.e("SearchSuggest", "Failed to fetch suggestions for '$query': ${e.message}", e)
                                }
                                .getOrNull()
                            
                            if (result != null) {
                                android.util.Log.d("SearchSuggest", "Query '$query' returned ${result.queries.size} text suggestions and ${result.recommendedItems.size} recommended items")
                                if (result.queries.isNotEmpty() || result.recommendedItems.isNotEmpty()) {
                                    remoteSuggestions = result.queries
                                    remoteItems = result.recommendedItems.distinctBy { it.id }
                                    suggestionCache.put(cacheKey, CacheEntry(remoteSuggestions, remoteItems, now))
                                }
                            }
                        }

                        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
                        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)

                        database
                            .searchHistory(query)
                            .map { it.take(3) }
                            .map { history ->
                                SearchSuggestionViewState(
                                    history = history,
                                    suggestions =
                                    remoteSuggestions.distinct()
                                        .filter { suggestionQuery ->
                                            history.none { it.query.equals(suggestionQuery, ignoreCase = true) }
                                        },
                                    items = listOfNotNull(parsedItem) +
                                    remoteItems
                                        .filter { it.id != parsedItem?.id }
                                        .filterExplicit(hideExplicit)
                                        .filterVideoSongs(hideVideoSongs),
                                    isFromLink = parsedUrl != null
                                )
                            }
                    }
                }.collect {
                    _viewState.value = it
                }
        }
    }

    private suspend fun fetchParsedUrlItem(parsedUrl: YouTubeUrlParser.ParsedUrl): YTItem? {
        return try {
            when (parsedUrl) {
                is YouTubeUrlParser.ParsedUrl.Video -> {
                    YouTube.queue(listOf(parsedUrl.id)).getOrNull()?.firstOrNull()
                }

                is YouTubeUrlParser.ParsedUrl.Artist -> {
                    YouTube.artist(parsedUrl.id).getOrNull()?.artist
                }
            }
        } catch (e: Exception) {
            null
        }
    }
}

data class SearchSuggestionViewState(
    val history: List<SearchHistory> = emptyList(),
    val suggestions: List<String> = emptyList(),
    val items: List<YTItem> = emptyList(),
    val isFromLink: Boolean = false,
)
