

package hyro.music.bish4l.viewmodels

import hyro.music.bish4l.ui.screens.onboarding.ArtistPickerCache
import hyro.music.bish4l.ui.screens.onboarding.OnboardingProgress
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.music.innertube.YouTube
import com.music.innertube.isRefusedByYouTube
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.Artist
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import com.music.innertube.models.WatchEndpoint
import java.util.concurrent.ConcurrentHashMap
import com.music.innertube.models.BrowseEndpoint
import com.music.innertube.models.YTItem
import com.music.innertube.models.filterExplicit
import com.music.innertube.models.filterVideoSongs
import com.music.innertube.models.filterYoutubeShorts
import com.music.innertube.pages.ExplorePage
import com.music.innertube.pages.HomePage
import com.music.innertube.pages.SearchResult
import com.music.innertube.utils.completed
import com.music.innertube.utils.parseCookieString
import hyro.music.bish4l.ui.utils.nextTopList
import hyro.music.bish4l.ui.utils.hasTopList
import hyro.music.bish4l.ui.utils.topLists
import hyro.music.bish4l.constants.DataSyncIdKey
import hyro.music.bish4l.ui.utils.hasAllTopLists
import hyro.music.bish4l.constants.SelectedArtistsKey
import hyro.music.bish4l.constants.SelectedLanguagesKey
import hyro.music.bish4l.constants.OnboardingCompletedKey
import hyro.music.bish4l.constants.HideExplicitKey
import hyro.music.bish4l.constants.HideVideoSongsKey
import hyro.music.bish4l.constants.HideYoutubeShortsKey
import hyro.music.bish4l.constants.AccountNameKey
import hyro.music.bish4l.constants.AccountThumbnailUrlKey
import hyro.music.bish4l.constants.SavedAccountsKey
import hyro.music.bish4l.models.musicVideoType
import hyro.music.bish4l.models.AccountData
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import hyro.music.bish4l.constants.InnerTubeCookieKey
import hyro.music.bish4l.constants.QuickPicks
import hyro.music.bish4l.constants.QuickPicksKey
import hyro.music.bish4l.db.MusicDatabase
import hyro.music.bish4l.db.entities.Album
import hyro.music.bish4l.db.entities.LocalItem
import hyro.music.bish4l.db.entities.Song
import hyro.music.bish4l.db.entities.SpeedDialItem
import hyro.music.bish4l.db.entities.isChosenCover
import hyro.music.bish4l.extensions.filterVideoSongs
import hyro.music.bish4l.extensions.toEnum
import hyro.music.bish4l.models.SimilarRecommendation
import hyro.music.bish4l.utils.HomeSectionsCache
import hyro.music.bish4l.utils.SyncUtils
import hyro.music.bish4l.utils.dataStore
import hyro.music.bish4l.utils.get
import hyro.music.bish4l.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import java.time.LocalDate
import timber.log.Timber
import javax.inject.Inject
import kotlin.random.Random

data class DailyDiscoverItem(
    val seed: Song,
    val recommendation: YTItem,
    val relatedEndpoint: BrowseEndpoint?
)

data class CommunityPlaylistItem(
    val playlist: PlaylistItem,
    val songs: List<SongItem>
)


private val heroResolutionCache = ConcurrentHashMap<String, SongItem>()
private val heroNegativeCache = java.util.Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())

fun isValidAlbumArtUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    if (url.contains("i.ytimg.com")) return false

    val sizeRegex = Regex("""=w(\d+)-h(\d+)""")
    val match = sizeRegex.find(url)
    if (match != null) {
        val w = match.groupValues[1].toIntOrNull() ?: 0
        val h = match.groupValues[2].toIntOrNull() ?: 0
        if (w > 0 && h > 0) {
            val ratioDiff = kotlin.math.abs(w - h).toFloat() / maxOf(w, h)
            if (ratioDiff > 0.10f) return false
        }
    }

    val isGoogleUserContent = url.contains("googleusercontent.com") || url.contains("ggpht.com")
    val isLocal = url.startsWith("content://") || url.startsWith("file://")
    return isGoogleUserContent || isLocal
}

fun isValidHeroSong(song: SongItem): Boolean {
    if (song.title.isBlank()) return false
    if (song.isVideoSong) return false
    val mvt = song.musicVideoType
    if (mvt != null && mvt != "MUSIC_VIDEO_TYPE_ATV") return false
    return isValidAlbumArtUrl(song.thumbnail)
}

val HIDDEN_HOME_SECTION_TITLES = listOf(
    "trending community playlists",
    "dancing on your own",
    "featured playlists for you",
    "featured playlist for you"
)

fun isLivePerformanceSectionTitle(title: String): Boolean {
    val normalized = title.trim().lowercase().replace('\u00A0', ' ')
    return normalized.contains("live performance")
}

fun isHiddenHomeSection(title: String, browseId: String? = null): Boolean {
    if (isLivePerformanceSectionTitle(title)) return false
    val clean = title.trim().lowercase()
    if (HIDDEN_HOME_SECTION_TITLES.any { clean == it || clean.contains(it) || it.contains(clean) }) return true
    if (browseId != null) {
        val bLower = browseId.lowercase()
        if (bLower.contains("community_playlists") || bLower.contains("featured_playlists")) return true
    }
    return false
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    @ApplicationContext val context: Context,
    val database: MusicDatabase,
    val syncUtils: SyncUtils,
) : ViewModel() {
    companion object {
        private const val COLD_START_THRESHOLD = 5
        private val searchPause = SearchPause { android.os.SystemClock.elapsedRealtime() }
    }

    private val homeInnerTubeSemaphore = Semaphore(3)

    private suspend fun throttledSearch(
        query: String,
        filter: YouTube.SearchFilter,
    ): SearchResult? {
        return homeInnerTubeSemaphore.withPermit {
            if (searchPause.isOn) return@withPermit null
            var result = YouTube.search(query, filter)
            if (result.exceptionOrNull()?.isRefusedByYouTube() == true) {
                searchPause.start()
                return@withPermit null
            }
            var searchResult = result.getOrNull()
            if (result.isFailure || searchResult == null || searchResult.items.isEmpty()) {
                delay(800)
                result = YouTube.search(query, filter)
                searchResult = result.getOrNull()
            }
            searchResult
        }
    }

    private suspend fun throttledPlaylist(playlistId: String): com.music.innertube.pages.PlaylistPage? {
        return homeInnerTubeSemaphore.withPermit {
            var result = YouTube.playlist(playlistId)
            var page = result.getOrNull()
            if (result.isFailure || page == null || page.songs.isEmpty()) {
                delay(800)
                result = YouTube.playlist(playlistId)
                page = result.getOrNull()
            }
            page
        }
    }

    val isRefreshing = MutableStateFlow(false)
    val isLoading = MutableStateFlow(false)
    val isRandomizing = MutableStateFlow(false)

    @Volatile
    private var isRefreshInProgress = false

    @Volatile
    private var lastRefreshEndTime = 0L

    private val refreshLock = Any()

    private val quickPicksEnum = context.dataStore.data.map {
        (try { it[QuickPicksKey] } catch(e: Exception) { null }).toEnum(QuickPicks.QUICK_PICKS)
    }.distinctUntilChanged()

    val quickPicks = MutableStateFlow<List<Song>?>(null)
    val dailyDiscover = MutableStateFlow<List<DailyDiscoverItem>?>(null)
    // forgottenFavorites removed and merged into keepListening
    val keepListening = MutableStateFlow<List<hyro.music.bish4l.db.entities.Song>?>(null)
    val heavyRotation = MutableStateFlow<List<LocalItem>?>(null)
    val suggestedForYou = MutableStateFlow<List<com.music.innertube.models.YTItem>?>(null)
    val topArtists = MutableStateFlow<List<com.music.innertube.models.ArtistItem>?>(null)
    val similarRecommendations = MutableStateFlow<List<SimilarRecommendation>?>(null)
    val homePage = MutableStateFlow<HomePage?>(null)

    /** [homePage] as it is drawn. */
    val shownHomePage = combine(
        homePage,
        database.playlistsByNameAsc().map { lists ->
            lists.map { it.playlist }.filter { it.browseId != null && isChosenCover(it.thumbnailUrl) }.associate { it.browseId!! to it.thumbnailUrl!! }
        }.onStart { emit(emptyMap()) }.distinctUntilChanged(),
    ) { page, covers -> page?.withOwnCovers(covers) }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Hyro's own rows ("For Fans of ...") of a signed-in listener. A guest's are part of [homePage]. */
    val ownSections = MutableStateFlow<List<HomePage.Section>>(emptyList())

    /** The one list of songs under the big card of a signed-in listener, and whether it is still being chosen. */
    val topList = MutableStateFlow<HomePage.Section?>(null)
    val topListPending = MutableStateFlow(true)
    private var topListJob: Job? = null

    /** [topList] is one from last time, shown at once. It stays until the listener refreshes. */
    @Volatile
    private var topListIsSaved = false
    val explorePage = MutableStateFlow<ExplorePage?>(null)
    val selectedChip = MutableStateFlow<HomePage.Chip?>(null)
    private val previousHomePage = MutableStateFlow<HomePage?>(null)

    val aiRecommendedPlaylist = database.playlistsByNameAsc()
        .map { playlists -> playlists.find { it.playlist.name == "Recommended by AI" } }
        .flatMapLatest { playlist -> 
            if (playlist != null && playlist.songCount > 0) {
                database.playlistSongs(playlist.playlist.id).map { playlistSongs -> 
                    playlist to playlistSongs.map { it.song }
                }
            } else {
                flowOf(null)
            }
        }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    val allLocalItems = MutableStateFlow<List<LocalItem>>(emptyList())
    val allYtItems = MutableStateFlow<List<YTItem>>(emptyList())
    val livePerformances = MutableStateFlow<List<SongItem>?>(null)
    val isLiveFallbackAllowed = MutableStateFlow(false)
    private var livePerformancesJob: Job? = null
    val coversAndRemixes = MutableStateFlow<List<SongItem>?>(null)
    val heroSongs = MutableStateFlow<List<SongItem>>(emptyList())
    private var lastCoversSeedsHash: Int = 0

    val accountName = MutableStateFlow("Guest")
    val accountImageUrl = MutableStateFlow<String?>(null)

    val isLoggedIn: StateFlow<Boolean> = context.dataStore.data
        .map { prefs ->
            val cookie = try { prefs[InnerTubeCookieKey] } catch (e: Exception) { null }
            !cookie.isNullOrBlank() && "SAPISID" in parseCookieString(cookie)
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val speedDialItems: StateFlow<List<YTItem>> =
        combine(
            database.speedDialDao.getAll(),
            keepListening,
            quickPicks
        ) { pinned, keepListening, quick ->
            val pinnedItems = pinned.map { it.toYTItem() }
            val filled = pinnedItems.toMutableList()
            val targetSize = 27

            if (filled.size < targetSize) {
                
                keepListening?.let { k ->
                    val needed = targetSize - filled.size
                    val available = k.filter { item ->
                        filled.none { p -> p.id == item.id }
                    }.mapNotNull { item ->
                        when (item) {
                            is Song -> SongItem(
                                id = item.id,
                                title = item.title,
                                artists = item.artists.map { Artist(name = it.name, id = it.id) },
                                thumbnail = item.thumbnailUrl ?: "",
                                explicit = false,
                                musicVideoType = item.musicVideoType
                            )
                            is Album -> AlbumItem(
                                browseId = item.id,
                                playlistId = item.album.playlistId ?: "",
                                title = item.title,
                                artists = item.artists.map { Artist(name = it.name, id = it.id) },
                                year = item.album.year,
                                thumbnail = item.thumbnailUrl ?: ""
                            )
                            else -> null
                        }
                    }
                    filled.addAll(available.take(needed))
                }
            }

            if (filled.size < targetSize) {
                
                quick?.let { q ->
                    val needed = targetSize - filled.size
                    val available = q.filter { song ->
                        filled.none { p -> p.id == song.id }
                    }.map { song ->
                        SongItem(
                            id = song.id,
                            title = song.title,
                            artists = song.artists.map { Artist(name = it.name, id = it.id) },
                            thumbnail = song.thumbnailUrl ?: "",
                            explicit = false,
                            musicVideoType = song.musicVideoType
                        )
                    }
                    filled.addAll(available.take(needed))
                }
            }

            filled.take(targetSize)
        }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    suspend fun getRandomItem(): YTItem? {
        try {
            isRandomizing.value = true
            
            kotlinx.coroutines.delay(1000)

            val userSongs = mutableListOf<YTItem>()
            val otherSources = mutableListOf<YTItem>()

            quickPicks.value?.let { songs ->
                userSongs.addAll(songs.map { song ->
                    SongItem(
                        id = song.id,
                        title = song.title,
                        artists = song.artists.map { Artist(name = it.name, id = it.id) },
                        thumbnail = song.thumbnailUrl ?: "",
                        explicit = false,
                        musicVideoType = song.musicVideoType
                    )
                })
            }

            keepListening.value?.let { items ->
                items.forEach { item ->
                    when (item) {
                        is Song -> userSongs.add(SongItem(
                            id = item.id,
                            title = item.title,
                            artists = item.artists.map { Artist(name = it.name, id = it.id) },
                            thumbnail = item.thumbnailUrl ?: "",
                            explicit = false,
                            musicVideoType = item.musicVideoType
                        ))
                        is Album -> otherSources.add(AlbumItem(
                            browseId = item.id,
                            playlistId = item.album.playlistId ?: "",
                            title = item.title,
                            artists = item.artists.map { Artist(name = it.name, id = it.id) },
                            year = item.album.year,
                            thumbnail = item.thumbnailUrl ?: ""
                        ))
                        else -> {}
                    }
                }
            }

            otherSources.addAll(allYtItems.value)

            
            val item = if (userSongs.isNotEmpty() && (otherSources.isEmpty() || Random.nextFloat() < 0.8f)) {
                userSongs.distinctBy { it.id }.shuffled().firstOrNull()
            } else {
                otherSources.distinctBy { it.id }.shuffled().firstOrNull()
            } ?: userSongs.firstOrNull() ?: otherSources.firstOrNull()

            return item
        } finally {
            isRandomizing.value = false
        }
    }

    fun togglePin(item: YTItem) {
        viewModelScope.launch(Dispatchers.IO) {
            val speedDialItem = SpeedDialItem.fromYTItem(item)
            val isPinned = database.speedDialDao.isPinned(speedDialItem.id).first()
            if (isPinned) {
                database.speedDialDao.delete(speedDialItem.id)
            } else {
                database.speedDialDao.insert(speedDialItem)
            }
        }
    }
    

    private suspend fun getDailyDiscover() {
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val likedSongs = database.likedSongsByCreateDateAsc().first()
        if (likedSongs.isEmpty()) return

        val seeds = likedSongs.shuffled().distinctBy { it.id }.take(5)

        
        val items = java.util.Collections.synchronizedList(mutableListOf<DailyDiscoverItem>())

        kotlinx.coroutines.coroutineScope {
            seeds.map { seed ->
                launch(Dispatchers.IO) {
                    val endpoint = homeInnerTubeSemaphore.withPermit {
                        YouTube.next(WatchEndpoint(videoId = seed.id)).getOrNull()?.relatedEndpoint
                    }
                    if (endpoint != null) {
                        homeInnerTubeSemaphore.withPermit {
                            YouTube.related(endpoint)
                        }.onSuccess { page ->
                            val recommendations = page.songs
                                .filter { item ->
                                    if (hideVideoSongs && item.isVideoSong) return@filter false
                                    if (item.explicit) return@filter false
                                    true
                                }
                                .shuffled()

                            
                            val recommendation = recommendations.firstOrNull { rec ->
                                rec.id != seed.id
                            }

                            if (recommendation != null) {
                                items.add(
                                    DailyDiscoverItem(
                                        seed = seed,
                                        recommendation = recommendation,
                                        relatedEndpoint = endpoint
                                    )
                                )
                            }
                        }
                    }
                }
            }.forEach { it.join() }
        }

        
        dailyDiscover.value = items.toList().distinctBy { it.recommendation.id }.shuffled()
    }

    private suspend fun getQuickPicks() {
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        when (quickPicksEnum.first()) {
            QuickPicks.QUICK_PICKS -> {
                val relatedSongs = database.quickPicks().first().filterVideoSongs(hideVideoSongs)
                val forgotten = database.forgottenFavorites().first().filterVideoSongs(hideVideoSongs).take(8)

                
                val recentSong = database.events().first().firstOrNull()?.song
                val ytSimilarSongs = mutableListOf<Song>()

                if (recentSong != null) {
                    val endpoint = homeInnerTubeSemaphore.withPermit {
                        YouTube.next(WatchEndpoint(videoId = recentSong.id)).getOrNull()?.relatedEndpoint
                    }
                    if (endpoint != null) {
                        homeInnerTubeSemaphore.withPermit {
                            YouTube.related(endpoint)
                        }.onSuccess { page ->
                            
                            page.songs.take(10).forEach { ytSong ->
                                database.song(ytSong.id).first()?.let { localSong ->
                                    if (!hideVideoSongs || !localSong.song.isVideo) {
                                        ytSimilarSongs.add(localSong)
                                    }
                                }
                            }
                        }
                    }
                }

                
                val combined = (relatedSongs + forgotten + ytSimilarSongs)
                    .distinctBy { it.id }
                    .shuffled()
                    .take(20)

                quickPicks.value = combined.ifEmpty { relatedSongs.shuffled().take(20) }
            }
            QuickPicks.LAST_LISTEN -> {
                val song = database.events().first().firstOrNull()?.song
                if (song != null && database.hasRelatedSongs(song.id)) {
                    quickPicks.value = database.getRelatedSongs(song.id).first().filterVideoSongs(hideVideoSongs).shuffled().take(20)
                }
            }
        }
    }


    private suspend fun getEffectivePersonalization(): Pair<Set<String>, Set<String>> {
        var selectedArtists = context.dataStore.get(SelectedArtistsKey, emptySet())
        val selectedLanguages = context.dataStore.get(SelectedLanguagesKey, emptySet())

        // If saved preferences are missing but listening history exists, rebuild personalization from history
        if (selectedArtists.isEmpty()) {
            val historyArtists = try {
                database.mostPlayedArtists(0L).first()
                    .map { it.artist.name.trim() }
                    .filter { it.isNotBlank() }
            } catch (e: Exception) {
                emptyList()
            }

            val eventArtists = try {
                database.events().first()
                    .mapNotNull { it.song }
                    .flatMap { it.artists }
                    .map { it.name.trim() }
                    .filter { it.isNotBlank() }
            } catch (e: Exception) {
                emptyList()
            }

            val bookmarkedArtists = try {
                database.artistsBookmarkedByCreateDateAsc().first()
                    .map { it.artist.name.trim() }
                    .filter { it.isNotBlank() }
            } catch (e: Exception) {
                emptyList()
            }

            val recoveredArtists = (historyArtists + eventArtists + bookmarkedArtists).distinct().take(10).toSet()
            if (recoveredArtists.isNotEmpty()) {
                selectedArtists = recoveredArtists
                try {
                    context.dataStore.edit { prefs ->
                        prefs[SelectedArtistsKey] = recoveredArtists
                        // Signing in during onboarding brings in artists too; that must not end it halfway.
                        if (!OnboardingProgress.started) prefs[OnboardingCompletedKey] = true
                    }
                } catch (e: Exception) {
                    reportException(e)
                }
            }
        }

        return Pair(selectedArtists, selectedLanguages)
    }

    private suspend fun loadTopArtists() {
        val fromTimeStamp = System.currentTimeMillis() - 86400000L * 7 * 2
        val recentArtists = database.mostPlayedArtists(fromTimeStamp).first().filter { it.artist.isYouTubeArtist && it.artist.thumbnailUrl != null }
        val allTimeArtists = if (recentArtists.isEmpty()) {
            database.mostPlayedArtists(0L).first().filter { it.artist.isYouTubeArtist && it.artist.thumbnailUrl != null }
        } else recentArtists

        val (effectiveArtists, _) = getEffectivePersonalization()
        val names = if (allTimeArtists.isNotEmpty()) {
            allTimeArtists.map { it.artist.name }
        } else if (effectiveArtists.isNotEmpty()) {
            effectiveArtists.toList()
        } else {
            emptyList()
        }

        val artists = mutableListOf<com.music.innertube.models.ArtistItem>()
        coroutineScope {
            names.take(10).map { name ->
                async(Dispatchers.IO) {
                    homeInnerTubeSemaphore.withPermit { ArtistPickerCache.resolveSeed(name) }
                }
            }.awaitAll().filterNotNull().forEach { artists.add(it) }
        }
        if (artists.isNotEmpty()) {
            topArtists.value = artists
            HomeSectionsCache.saveTopArtists(context, artists)
        } else {
            val cached = HomeSectionsCache.load(context)?.topArtists
            if (!cached.isNullOrEmpty()) {
                topArtists.value = cached
            }
        }
    }

    
    private suspend fun loadLocalDataPhase() {
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)

        getQuickPicks()

        keepListening.value = database.forgottenFavorites().first()
            .filterVideoSongs(hideVideoSongs).shuffled().take(20)

        val fromTimeStamp = System.currentTimeMillis() - 86400000L * 7 * 2
        val keepListeningSongs = database.mostPlayedSongs(fromTimeStamp, limit = 15, offset = 5).first()
            .filterVideoSongs(hideVideoSongs).shuffled().take(10)
        val keepListeningAlbums = database.mostPlayedAlbums(fromTimeStamp, limit = 8, offset = 2).first()
            .filter { it.album.thumbnailUrl != null }.shuffled().take(5)
        val keepListeningArtists = database.mostPlayedArtists(fromTimeStamp).first()
            .filter { it.artist.isYouTubeArtist && it.artist.thumbnailUrl != null }.shuffled().take(5)
        heavyRotation.value = (keepListeningSongs + keepListeningAlbums + keepListeningArtists).shuffled()

        allLocalItems.value = (quickPicks.value.orEmpty() + keepListening.value.orEmpty() + heavyRotation.value.orEmpty())
            .filter { it is Song || it is Album }
    }

    
    private suspend fun loadSimilarRecommendations() {
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val fromTimeStamp = System.currentTimeMillis() - 86400000L * 7 * 2

        coroutineScope {
            val artistDeferreds = database.mostPlayedArtists(fromTimeStamp, limit = 15).first()
                .filter { it.artist.isYouTubeArtist }
                .shuffled().take(4)
                .map { artist ->
                    async(Dispatchers.IO) {
                        val items = mutableListOf<YTItem>()
                        homeInnerTubeSemaphore.withPermit {
                            YouTube.artist(artist.id)
                        }.onSuccess { page ->
                            page.sections.takeLast(3).forEach { section -> items += section.items.filterNot { it is PlaylistItem } }
                        }
                        SimilarRecommendation(
                            title = artist,
                            items = items
                                .distinctBy { item -> item.id }
                                .filterExplicit(hideExplicit)
                                .filterVideoSongs(hideVideoSongs)
                                .shuffled()
                                .take(12)
                                .ifEmpty { return@async null }
                        )
                    }
                }

            val songDeferreds = database.mostPlayedSongs(fromTimeStamp, limit = 15).first()
                .filter { it.album != null }
                .shuffled().take(3)
                .map { song ->
                    async(Dispatchers.IO) {
                        val endpoint = homeInnerTubeSemaphore.withPermit {
                            YouTube.next(WatchEndpoint(videoId = song.id)).getOrNull()?.relatedEndpoint
                        } ?: return@async null
                        val page = homeInnerTubeSemaphore.withPermit {
                            YouTube.related(endpoint).getOrNull()
                        } ?: return@async null
                        SimilarRecommendation(
                            title = song,
                            items = (page.songs.shuffled().take(10) +
                                    page.albums.shuffled().take(5) +
                                    page.artists.shuffled().take(3))
                                .distinctBy { it.id }
                                .filterExplicit(hideExplicit)
                                .filterVideoSongs(hideVideoSongs)
                                .shuffled()
                                .ifEmpty { return@async null }
                        )
                    }
                }

            val albumDeferreds = database.mostPlayedAlbums(fromTimeStamp, limit = 10).first()
                .filter { it.album.thumbnailUrl != null }
                .shuffled().take(2)
                .map { album ->
                    async(Dispatchers.IO) {
                        val items = mutableListOf<YTItem>()
                        homeInnerTubeSemaphore.withPermit {
                            YouTube.album(album.id)
                        }.onSuccess { page ->
                            page.otherVersions.let { items += it }
                        }
                        album.artists.firstOrNull()?.id?.let { artistId ->
                            homeInnerTubeSemaphore.withPermit {
                                YouTube.artist(artistId)
                            }.onSuccess { page ->
                                page.sections.lastOrNull()?.items?.let { items += it.filterNot { item -> item is PlaylistItem } }
                            }
                        }
                        SimilarRecommendation(
                            title = album,
                            items = items
                                .distinctBy { it.id }
                                .filterExplicit(hideExplicit)
                                .filterVideoSongs(hideVideoSongs)
                                .shuffled()
                                .take(10)
                                .ifEmpty { return@async null }
                        )
                    }
                }

            val results = (artistDeferreds + songDeferreds + albumDeferreds).awaitAll()
            similarRecommendations.value = results.filterNotNull().shuffled()
        }
    }

    
    /** YouTube still shows an artist's page when it refuses searches. */
    private suspend fun songsFromArtistPage(name: String): List<SongItem> = homeInnerTubeSemaphore.withPermit {
        val artist = ArtistPickerCache.resolveSeed(name) ?: return@withPermit emptyList()
        YouTube.artist(artist.id).getOrNull()?.sections.orEmpty()
            .map { it.items.filterIsInstance<SongItem>() }
            .firstOrNull { it.isNotEmpty() }.orEmpty()
    }

    private suspend fun loadPersonalizedSections(): List<HomePage.Section> {
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val (selectedArtists, selectedLanguages) = getEffectivePersonalization()

        return coroutineScope {
            val sections = mutableListOf<HomePage.Section>()
            
            val artistSections = selectedArtists.map { artistName ->
                async(Dispatchers.IO) {
                    val result = throttledSearch(artistName, YouTube.SearchFilter.FILTER_SONG)
                    val songs: List<SongItem> = (result?.items?.filterIsInstance<SongItem>() ?: songsFromArtistPage(artistName))
                        .filterExplicit(hideExplicit).filterVideoSongs(hideVideoSongs)
                        .take(10)
                    if (songs.isNotEmpty()) {
                        HomePage.Section(
                            title = "For Fans of $artistName",
                            label = null,
                            thumbnail = null,
                            endpoint = null,
                            items = songs,
                            layoutType = com.music.innertube.models.SectionLayoutType.HORIZONTAL_SQUARE_CARDS
                        )
                    } else null
                }
            }.awaitAll().filterNotNull()
            
            sections.addAll(artistSections)

            if (selectedLanguages.isNotEmpty() && artistSections.isEmpty()) {
                val languageSections = selectedLanguages.map { language ->
                    async(Dispatchers.IO) {
                        val result = throttledSearch(language, YouTube.SearchFilter.FILTER_FEATURED_PLAYLIST)
                        val playlistId = result?.items?.filterIsInstance<PlaylistItem>()?.firstOrNull()?.id
                        val songs: List<SongItem> = if (playlistId != null) {
                            throttledPlaylist(playlistId)?.songs
                                ?.filterExplicit(hideExplicit)?.filterVideoSongs(hideVideoSongs)
                                ?.take(10) ?: emptyList()
                        } else emptyList()
                        
                        if (songs.isNotEmpty()) {
                            HomePage.Section(
                                title = "Top $language Tracks",
                                label = null,
                                thumbnail = null,
                                endpoint = null,
                                items = songs,
                                layoutType = com.music.innertube.models.SectionLayoutType.HORIZONTAL_SQUARE_CARDS
                            )
                        } else null
                    }
                }.awaitAll().filterNotNull()
                sections.addAll(languageSections)
            }

            sections
        }
    }

    private suspend fun loadNetworkDataPhase(personalizedSections: List<HomePage.Section>) {
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, false)

        coroutineScope {
            launch(Dispatchers.IO) { getDailyDiscover() }
            launch(Dispatchers.IO) { loadSimilarRecommendations() }
            launch(Dispatchers.IO) {
                if (signedIn()) {
                    // The account's page came with the first page; another try if that failed.
                    if (homePage.value == null) loadAccountHome()
                    livePerformancesJob?.cancel()
                    if (homePage.value?.sections.orEmpty().any { isLivePerformanceSectionTitle(it.title) }) {
                        livePerformances.value = null
                        isLiveFallbackAllowed.value = false
                    } else {
                        livePerformancesJob = launch(Dispatchers.IO) {
                            loadLivePerformances()
                            isLiveFallbackAllowed.value = true
                        }
                    }
                    return@launch
                }
                homeInnerTubeSemaphore.withPermit {
                    YouTube.home()
                }.onSuccess { page ->
                    val filteredSections = page.sections.mapNotNull { section ->
                        val isLiveSec = isLivePerformanceSectionTitle(section.title)
                        if (!isLiveSec && isHiddenHomeSection(section.title, section.endpoint?.browseId)) return@mapNotNull null
                        val filteredItems = section.items
                            .filterExplicit(hideExplicit)
                            .let { items -> if (isLiveSec) items else items.filterVideoSongs(hideVideoSongs) }
                            .filterYoutubeShorts(hideYoutubeShorts)
                        if (filteredItems.isEmpty()) null else {
                            if (isLiveSec) section.copy(layoutType = com.music.innertube.models.SectionLayoutType.COMPACT_LIST, items = filteredItems)
                            else section.copy(items = filteredItems)
                        }
                    }
                    val cachedSections = HomeSectionsCache.load(context)?.personalizedSections.orEmpty()
                    val effectivePersonalized = if (personalizedSections.isNotEmpty()) {
                        personalizedSections
                    } else {
                        cachedSections
                    }
                    val combinedSections = if (effectivePersonalized.isNotEmpty()) {
                        effectivePersonalized + filteredSections
                    } else {
                        filteredSections
                    }
                    homePage.value = page.copy(
                        sections = combinedSections
                    )
                }.onFailure { 
                    reportException(it)
                    val cachedSections = HomeSectionsCache.load(context)?.personalizedSections.orEmpty()
                    val effectivePersonalized = if (personalizedSections.isNotEmpty()) {
                        personalizedSections
                    } else {
                        cachedSections
                    }
                    if (effectivePersonalized.isNotEmpty() && homePage.value == null) {
                        homePage.value = HomePage(
                            chips = null,
                            sections = effectivePersonalized,
                            continuation = null
                        )
                    }
                }
            }
            launch(Dispatchers.IO) {
                homeInnerTubeSemaphore.withPermit {
                    YouTube.explore()
                }.onSuccess { page ->
                    explorePage.value = page.copy(
                        newReleaseAlbums = page.newReleaseAlbums.filterExplicit(hideExplicit),
                        newMusicVideos = page.newMusicVideos.filterExplicit(hideExplicit)
                            .filterVideoSongs(context.dataStore.get(HideVideoSongsKey, false))
                    )
                }.onFailure { reportException(it) }
            }
        }

        allYtItems.value = similarRecommendations.value?.flatMap { it.items }.orEmpty() +
                homePage.value?.sections?.flatMap { it.items }.orEmpty()
    }

    private suspend fun loadColdStartPhase(personalizedSections: List<HomePage.Section>) {
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
        coroutineScope {
            launch(Dispatchers.IO) {
                homeInnerTubeSemaphore.withPermit {
                    YouTube.explore()
                }.onSuccess { page ->
                    explorePage.value = page.copy(
                        newReleaseAlbums = page.newReleaseAlbums.filterExplicit(hideExplicit),
                        newMusicVideos = page.newMusicVideos.filterExplicit(hideExplicit)
                            .filterVideoSongs(context.dataStore.get(HideVideoSongsKey, false))
                    )
                }.onFailure { reportException(it) }
            }
        }
        if (personalizedSections.isNotEmpty()) {
            val existing = homePage.value?.sections.orEmpty()
            homePage.value = (homePage.value ?: HomePage(null, emptyList(), null)).copy(
                sections = personalizedSections + existing
            )
        }
        
        allYtItems.value = similarRecommendations.value?.flatMap { it.items }.orEmpty() +
                homePage.value?.sections?.flatMap { it.items }.orEmpty()
    }

    /** Read from the settings, as [isLoggedIn] may not have caught up yet when the page starts to load. */
    private fun signedIn(): Boolean {
        val cookie = context.dataStore.get(InnerTubeCookieKey, "")
        return cookie.isNotBlank() && "SAPISID" in parseCookieString(cookie)
    }

    /** Whether [homePage] is an account's page or a guest's; one must not stay up as the other. */
    private var homeIsAccounts = false

    /** The account [homePage] was last asked for: its cookie and channel. */
    @Volatile
    private var homeAskedFor: Pair<String?, String?>? = null

    private fun homeBelongsTo(account: Boolean) {
        if (homeIsAccounts != account) {
            homePage.value = null
            val saved = if (account) savedTopLists() else emptyList()
            topList.value = nextTopList(saved, last = null)
            topListIsSaved = topList.value != null
            topListPending.value = topList.value == null
        }
        homeIsAccounts = account
    }

    /** Tells accounts apart without keeping anything of them. */
    private fun accountMark(): String =
        listOf(context.dataStore.get(InnerTubeCookieKey, ""), context.dataStore.get(DataSyncIdKey, "")).hashCode().toString()

    private fun savedTopLists(): List<HomePage.Section> =
        HomeSectionsCache.load(context)?.takeIf { it.topListsOwner == accountMark() }?.topLists.orEmpty()

    /** The account's own YouTube home page. */
    private suspend fun loadAccountHome() {
        homeAskedFor = YouTube.cookie to YouTube.dataSyncId
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, false)
        homeInnerTubeSemaphore.withPermit { YouTube.home(songRows = true) }
            .onSuccess { page ->
                homePage.value = page.copy(
                    sections = page.sections.mapNotNull { section ->
                        val live = isLivePerformanceSectionTitle(section.title)
                        if (isHiddenHomeSection(section.title, section.endpoint?.browseId)) return@mapNotNull null
                        val items = section.items.filterExplicit(hideExplicit)
                            .let { if (live) it else it.filterVideoSongs(hideVideoSongs) }
                            .filterYoutubeShorts(hideYoutubeShorts)
                        when {
                            items.isEmpty() -> null
                            live -> section.copy(items = items, layoutType = com.music.innertube.models.SectionLayoutType.COMPACT_LIST)
                            else -> section.copy(items = items)
                        }
                    }
                )
            }
            .onFailure {
                homeAskedFor = null
                reportException(it)
            }
        chooseTopList()
    }

    /** [loadPersonalizedSections], or the ones from last time when they can't be loaded. */
    private suspend fun personalizedOrCached(): List<HomePage.Section> {
        val fresh = loadPersonalizedSections()
        if (fresh.isEmpty()) return HomeSectionsCache.load(context)?.personalizedSections.orEmpty()
        HomeSectionsCache.savePersonalizedSections(context, fresh)
        return fresh
    }

    private suspend fun loadFirstPage(): List<HomePage.Section> {
        topListJob?.cancelAndJoin()
        _extraPagesLoaded.value = 0
        _hasReachedEnd.value = false
        _loadMoreFailed.value = false
        isLiveFallbackAllowed.value = !isLoggedIn.value
        livePerformancesJob?.cancel()

        homeBelongsTo(account = signedIn())
        if (homeIsAccounts) {
            // YouTube's page is what a signed-in listener came for, so it goes first.
            return coroutineScope {
                launch { loadAccountHome() }
                launch { loadLocalDataPhase() }
                // At the bottom of the page, so nothing waits for them; see loadRemainingSections.
                emptyList()
            }
        }
        ownSections.value = emptyList()

        // Stage 0: Local Room data (fast, no network)
        loadLocalDataPhase()

        // Stage 1: Personalized sections first (guarded by semaphore, retried on error)
        val effectivePersonalized = personalizedOrCached()

        if (effectivePersonalized.isNotEmpty()) {
            homePage.value = HomePage(
                chips = null,
                sections = effectivePersonalized,
                continuation = null
            )
        } else {
            val hideExplicit = context.dataStore.get(HideExplicitKey, false)
            val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
            val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, false)
            homeInnerTubeSemaphore.withPermit {
                YouTube.home()
            }.onSuccess { page ->
                val filteredSections = page.sections.mapNotNull { section ->
                    val isLiveSec = section.title.trim().lowercase().let { it == "live performances" || it == "live performance" }
                    if (!isLiveSec && isHiddenHomeSection(section.title, section.endpoint?.browseId)) return@mapNotNull null
                    val filteredItems = section.items
                        .filterExplicit(hideExplicit)
                        .let { items -> if (isLiveSec) items else items.filterVideoSongs(hideVideoSongs) }
                        .filterYoutubeShorts(hideYoutubeShorts)
                    if (filteredItems.isEmpty()) null else {
                        if (isLiveSec) section.copy(layoutType = com.music.innertube.models.SectionLayoutType.COMPACT_LIST, items = filteredItems)
                        else section.copy(items = filteredItems)
                    }
                }
                homePage.value = page.copy(sections = filteredSections)
            }
        }
        return effectivePersonalized
    }

    private suspend fun loadRemainingSections(firstSections: List<HomePage.Section>) {
        val effectivePersonalized = if (homeIsAccounts) {
            personalizedOrCached().also { ownSections.value = it }
        } else {
            firstSections
        }

        // Stage 3: Top artists
        loadTopArtists()

        // Stage 4: Live performances & Covers/remixes
        if (!isLoggedIn.value) {
            loadLivePerformances()
        }
        loadCoversAndRemixes()

        // Stage 5: Network Data Phase (YouTube.home, explore, similar recommendations)
        val historyCount = database.eventCount().first()
        val hasPersonalized = effectivePersonalized.isNotEmpty()

        if (historyCount < COLD_START_THRESHOLD && !hasPersonalized) {
            loadColdStartPhase(effectivePersonalized)
        } else {
            loadNetworkDataPhase(effectivePersonalized)
        }

        // Stage 6: Suggested for you. A refresh has already picked them, while its spinner was showing.
        if (!isRefreshInProgress || suggestedForYou.value == null) pickSuggestedForYou(effectivePersonalized)
    }

    /** Built ONLY from similar recommendations and personalized songs. */
    private fun pickSuggestedForYou(effectivePersonalized: List<HomePage.Section>) {
        val candidateSongs = (similarRecommendations.value?.flatMap { it.items }.orEmpty() +
                effectivePersonalized.flatMap { it.items } +
                homePage.value?.sections?.flatMap { it.items }.orEmpty())
                .filterIsInstance<SongItem>()
                .distinctBy { it.id }
                .shuffled()
                .take(20)

        suggestedForYou.value = if (candidateSongs.isNotEmpty()) candidateSongs else null
    }

    private suspend fun buildHeroSongsList(): List<SongItem> {
        val list = mutableListOf<SongItem>()

        keepListening.value?.forEach { item ->
            list.add(
                SongItem(
                    id = item.id,
                    title = item.title,
                    artists = item.artists.map { com.music.innertube.models.Artist(it.name, it.id) },
                    album = item.song.albumId?.let { com.music.innertube.models.Album(item.album?.title ?: "", it) },
                    duration = item.song.duration,
                    thumbnail = item.thumbnailUrl ?: ""
                )
            )
        }

        heavyRotation.value?.forEach { item ->
            if (item is hyro.music.bish4l.db.entities.Song) {
                list.add(
                    SongItem(
                        id = item.id,
                        title = item.title,
                        artists = item.artists.map { com.music.innertube.models.Artist(it.name, it.id) },
                        album = item.song.albumId?.let { com.music.innertube.models.Album(item.album?.title ?: "", it) },
                        duration = item.song.duration,
                        thumbnail = item.thumbnailUrl ?: ""
                    )
                )
            }
        }

        quickPicks.value?.forEach { item ->
            list.add(
                SongItem(
                    id = item.id,
                    title = item.title,
                    artists = item.artists.map { com.music.innertube.models.Artist(it.name, it.id) },
                    album = item.song.albumId?.let { com.music.innertube.models.Album(item.album?.title ?: "", it) },
                    duration = item.song.duration,
                    thumbnail = item.thumbnailUrl ?: ""
                )
            )
        }

        similarRecommendations.value?.forEach { rec ->
            rec.items.filterIsInstance<SongItem>().forEach { list.add(it) }
        }

        suggestedForYou.value?.filterIsInstance<SongItem>()?.forEach { list.add(it) }

        homePage.value?.sections?.forEach { sec ->
            if (!isHiddenHomeSection(sec.title, sec.endpoint?.browseId)) {
                sec.items.filterIsInstance<SongItem>().forEach { list.add(it) }
            }
        }

        livePerformances.value?.forEach { list.add(it) }
        coversAndRemixes.value?.forEach { list.add(it) }

        if (list.isEmpty()) {
            try {
                val recentEvents = database.events().first()
                val recentSongs = recentEvents.map { it.song }.distinctBy { it.id }.take(10)
                recentSongs.forEach { item ->
                    list.add(
                        SongItem(
                            id = item.id,
                            title = item.title,
                            artists = item.artists.map { com.music.innertube.models.Artist(it.name, it.id) },
                            album = item.song.albumId?.let { com.music.innertube.models.Album(item.album?.title ?: "", it) },
                            duration = item.song.duration,
                            thumbnail = item.thumbnailUrl ?: ""
                        )
                    )
                }
            } catch (e: Exception) {
                // ignore
            }
        }

        val candidateSongs = list
            .filter { it.title.isNotBlank() }
            .distinctBy { it.id }
            .groupBy { "${it.title.lowercase().trim()} - ${it.artists.joinToString { a -> a.name.lowercase().trim() }}" }
            .map { (_, songsGroup) -> songsGroup.find { !it.isVideoSong } ?: songsGroup.first() }

        val directValid = candidateSongs.filter { isValidHeroSong(it) }

        val resolved = if (directValid.size >= 8) {
            directValid.take(8)
        } else {
            val toResolve = candidateSongs.take(12)
            val resolvedList = coroutineScope {
                toResolve.map { item ->
                    async(Dispatchers.IO) {
                        if (!item.isVideoSong && isValidHeroSong(item)) return@async item

                        val cacheKey = "${item.title.lowercase().trim()} - ${item.artists.firstOrNull()?.name?.lowercase()?.trim()}"
                        heroResolutionCache[cacheKey]?.let { cached ->
                            if (isValidHeroSong(cached)) return@async cached
                        }
                        if (heroNegativeCache.contains(cacheKey)) {
                            return@async if (isValidHeroSong(item)) item else null
                        }

                        val searchResult = throttledSearch(
                            "${item.title} ${item.artists.firstOrNull()?.name.orEmpty()}",
                            YouTube.SearchFilter.FILTER_SONG
                        )
                        val audioMatch = searchResult?.items?.filterIsInstance<SongItem>()?.find {
                            isValidHeroSong(it) &&
                            it.title.equals(item.title, ignoreCase = true) &&
                            it.artists.firstOrNull()?.name.equals(item.artists.firstOrNull()?.name, ignoreCase = true)
                        }

                        if (audioMatch != null) {
                            heroResolutionCache[cacheKey] = audioMatch
                        } else if (searchResult != null) {
                            heroNegativeCache.add(cacheKey)
                        }
                        audioMatch ?: if (isValidHeroSong(item)) item else null
                    }
                }.awaitAll().filterNotNull()
            }
            val combined = (directValid + resolvedList).distinctBy { it.id }
            combined.filter { isValidHeroSong(it) }.take(8)
        }

        return if (resolved.isNotEmpty()) resolved else directValid.take(8)
    }

    private suspend fun computeHeroSongs() {
        val newHero = buildHeroSongsList()
        if (newHero.isNotEmpty()) {
            heroSongs.value = newHero
        }
    }

    /** For the big card when nothing else on the page is a song, as for a guest whose searches were refused. */
    private suspend fun computeHeroSongsFromPlaylist() {
        val playlist = homePage.value?.sections.orEmpty().flatMap { it.items }.filterIsInstance<PlaylistItem>().firstOrNull() ?: return
        val songs = throttledPlaylist(playlist.id)?.songs.orEmpty()
            .filterExplicit(context.dataStore.get(HideExplicitKey, false))
            .filter { isValidHeroSong(it) }
            .distinctBy { it.id }
            .take(8)
        if (songs.isNotEmpty()) heroSongs.value = songs
    }

    private suspend fun load() {
        isLoading.value = true
        try {
            val effectivePersonalized = loadFirstPage()
            computeHeroSongs()
            if (heroSongs.value.isEmpty()) computeHeroSongsFromPlaylist()
            loadRemainingSections(effectivePersonalized)
            if (heroSongs.value.isEmpty()) computeHeroSongs()
        } finally {
            isLoading.value = false
        }
    }

    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore: StateFlow<Boolean> = _isLoadingMore.asStateFlow()

    private val _extraPagesLoaded = MutableStateFlow(0)
    val extraPagesLoaded: StateFlow<Int> = _extraPagesLoaded.asStateFlow()

    private val _hasReachedEnd = MutableStateFlow(false)
    val hasReachedEnd: StateFlow<Boolean> = _hasReachedEnd.asStateFlow()

    private val _loadMoreFailed = MutableStateFlow(false)
    val loadMoreFailed: StateFlow<Boolean> = _loadMoreFailed.asStateFlow()

    fun loadMoreYouTubeItems(continuation: String?) {
        val currentContinuation = continuation ?: homePage.value?.continuation
        if (currentContinuation == null) {
            _hasReachedEnd.value = true
            return
        }
        if (_isLoadingMore.value || isRefreshing.value || isRefreshInProgress || _hasReachedEnd.value || _extraPagesLoaded.value >= 3) {
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            _isLoadingMore.value = true
            _loadMoreFailed.value = false
            try {
                loadNextPage(currentContinuation)
            } finally {
                _isLoadingMore.value = false
            }
        }
    }

    /** Adds YouTube's next page of rows to [homePage]. */
    private suspend fun CoroutineScope.loadNextPage(currentContinuation: String) {
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, false)
        try {
            val nextSections = withTimeout(10_000L) {
                homeInnerTubeSemaphore.withPermit {
                    YouTube.home(currentContinuation, songRows = signedIn()).getOrNull()
                }
            }

            ensureActive()
            if (nextSections == null) {
                _loadMoreFailed.value = true
                return
            }

            val existingSections = homePage.value?.sections.orEmpty()
            val existingTitles = existingSections.map { it.title.trim().lowercase() }.toSet()

            val newSections = nextSections.sections.mapNotNull { section ->
                val isLiveSec = isLivePerformanceSectionTitle(section.title)
                if (!isLiveSec && isHiddenHomeSection(section.title, section.endpoint?.browseId)) return@mapNotNull null
                val filteredItems = section.items
                    .filterExplicit(hideExplicit)
                    .let { items -> if (isLiveSec) items else items.filterVideoSongs(hideVideoSongs) }
                    .filterYoutubeShorts(hideYoutubeShorts)
                if (filteredItems.isEmpty()) null else {
                    if (isLiveSec) section.copy(layoutType = com.music.innertube.models.SectionLayoutType.COMPACT_LIST, items = filteredItems)
                    else section.copy(items = filteredItems)
                }
            }.filter { section ->
                section.title.trim().lowercase() !in existingTitles
            }

            if (newSections.isEmpty()) {
                val nextCont = nextSections.continuation
                val newPagesCount = _extraPagesLoaded.value + 1
                _extraPagesLoaded.value = newPagesCount
                val reachedEnd = nextCont == null || newPagesCount >= 3
                if (reachedEnd) {
                    _hasReachedEnd.value = true
                    homePage.value = homePage.value?.copy(continuation = null)
                    if (isLoggedIn.value) {
                        val hasLive = existingSections.any { isLivePerformanceSectionTitle(it.title) }
                        if (hasLive) {
                            livePerformancesJob?.cancel()
                            livePerformances.value = null
                            isLiveFallbackAllowed.value = false
                        } else {
                            isLiveFallbackAllowed.value = true
                            if (livePerformances.value.isNullOrEmpty()) {
                                launch(Dispatchers.IO) {
                                    loadLivePerformances()
                                }
                            }
                        }
                    }
                } else {
                    homePage.value = homePage.value?.copy(continuation = nextCont)
                }
                return
            }

            val newPagesCount = _extraPagesLoaded.value + 1
            _extraPagesLoaded.value = newPagesCount
            val nextCont = nextSections.continuation

            val reachedEnd = nextCont == null || newPagesCount >= 3
            if (reachedEnd) {
                _hasReachedEnd.value = true
            }

            val updatedSections = existingSections + newSections
            homePage.value = nextSections.copy(
                chips = homePage.value?.chips,
                continuation = if (reachedEnd) null else nextCont,
                sections = updatedSections
            )

            if (isLoggedIn.value) {
                val hasLive = updatedSections.any { isLivePerformanceSectionTitle(it.title) }
                if (hasLive) {
                    livePerformancesJob?.cancel()
                    livePerformances.value = null
                    isLiveFallbackAllowed.value = false
                } else if (reachedEnd) {
                    isLiveFallbackAllowed.value = true
                    if (livePerformances.value.isNullOrEmpty()) {
                        launch(Dispatchers.IO) {
                            loadLivePerformances()
                        }
                    }
                }
            }
        } catch (e: Exception) {
            // Stopped because the page starts over: nothing went wrong.
            ensureActive()
            reportException(e)
            _loadMoreFailed.value = true
        }
    }

    /**
     * Looks through YouTube's rows for the song list under the big card: another one each time.
     * While that place is empty, the first list that arrives takes it; the others can be pages away.
     */
    private fun chooseTopList() {
        val owner = accountMark()
        topListJob = viewModelScope.launch(Dispatchers.IO) {
            val last = topList.value?.title
            fun rows() = homePage.value?.sections.orEmpty()
            _isLoadingMore.value = true
            try {
                while (true) {
                    if (topList.value == null && hasTopList(rows())) topList.value = nextTopList(rows(), last = null)
                    if (hasAllTopLists(rows()) || _hasReachedEnd.value || _loadMoreFailed.value) break
                    loadNextPage(homePage.value?.continuation ?: break)
                }
            } finally {
                _isLoadingMore.value = false
            }
            if (topList.value == null || last != null && !topListIsSaved) topList.value = nextTopList(rows(), last)
            topListIsSaved = false
            topListPending.value = false
            if (rows().isNotEmpty() && !_loadMoreFailed.value) HomeSectionsCache.saveTopLists(context, owner, topLists(rows()))
        }
    }

    fun retryLoadMore() {
        _loadMoreFailed.value = false
        loadMoreYouTubeItems(homePage.value?.continuation)
    }

    fun toggleChip(chip: HomePage.Chip?) {
        if (chip == null || chip == selectedChip.value && previousHomePage.value != null) {
            homePage.value = previousHomePage.value
            previousHomePage.value = null
            selectedChip.value = null
            return
        }

        if (selectedChip.value == null) {
            previousHomePage.value = homePage.value
        }

        viewModelScope.launch(Dispatchers.IO) {
            val hideExplicit = context.dataStore.get(HideExplicitKey, false)
            val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
            val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, false)
            val nextSections = homeInnerTubeSemaphore.withPermit {
                YouTube.home(params = chip.endpoint?.params).getOrNull()
            } ?: return@launch

            homePage.value = nextSections.copy(
                chips = homePage.value?.chips,
                sections = nextSections.sections.mapNotNull { section ->
                    val filteredItems = section.items.filterExplicit(hideExplicit).filterVideoSongs(hideVideoSongs).filterYoutubeShorts(hideYoutubeShorts)
                    if (filteredItems.isEmpty()) null else section.copy(items = filteredItems)
                }
            )
            selectedChip.value = chip
        }
    }

    private val livePerformanceRegex = Regex(
        """(?i)(\(\s*live\b|\[\s*live\b|[-–—:]\s*live\b|\blive\s+(at|from|in|session|performance|version)\b|\bunplugged\b|\bconcert\b|\btiny desk\b|\blive\b)"""
    )

    private fun hyro.music.bish4l.db.entities.Song.toSongItem(): SongItem = SongItem(
        id = id,
        title = title,
        artists = artists.map { com.music.innertube.models.Artist(it.name, it.id) },
        album = album?.let { com.music.innertube.models.Album(it.title, it.id) },
        thumbnail = thumbnailUrl ?: "",
        duration = song.duration,
        explicit = false,
        musicVideoType = musicVideoType
    )

    private suspend fun loadLivePerformances(forceRefresh: Boolean = false) {
        val userIsLoggedIn = isLoggedIn.value
        val hasYouTubeLive = homePage.value?.sections?.any { sec ->
            isLivePerformanceSectionTitle(sec.title)
        } == true

        // LOGGED IN: show only (A) from YouTube. Never compute (B) if (A) exists.
        if (userIsLoggedIn && hasYouTubeLive) {
            livePerformances.value = null
            return
        }

        if (livePerformances.value != null && !isRefreshInProgress && !forceRefresh) return
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)

        val topArtistsList = mutableListOf<String>()

        try {
            val mostPlayed = database.mostPlayedArtists(0L).first().map { it.artist.name.trim() }
            topArtistsList.addAll(mostPlayed)
        } catch (e: Exception) {
            // ignore
        }

        try {
            val recent = database.events().first().mapNotNull { it.song.artists.firstOrNull()?.name?.trim() }
            topArtistsList.addAll(recent)
        } catch (e: Exception) {
            // ignore
        }

        keepListening.value?.mapNotNull { it.artists.firstOrNull()?.name?.trim() }?.let {
            topArtistsList.addAll(it)
        }

        quickPicks.value?.mapNotNull { it.artists.firstOrNull()?.name?.trim() }?.let {
            topArtistsList.addAll(it)
        }

        topArtists.value?.mapNotNull { it.title.trim() }?.let {
            topArtistsList.addAll(it)
        }

        val userTopArtists = topArtistsList.distinct().filter { it.isNotBlank() }

        // If user has no listening history/artists at all, hide the section
        if (userTopArtists.isEmpty()) {
            livePerformances.value = emptyList()
            return
        }

        val similarArtistNames = similarRecommendations.value.orEmpty()
            .mapNotNull { rec ->
                when (val t = rec.title) {
                    is hyro.music.bish4l.db.entities.Artist -> t.artist.name.trim()
                    is hyro.music.bish4l.db.entities.Song -> t.artists.firstOrNull()?.name?.trim()
                    else -> null
                }
            }
            .filter { it.isNotBlank() && it !in userTopArtists }
            .take(3)

        val allUserArtists = userTopArtists + similarArtistNames

        // 1. Gather candidate songs from user's listening history
        val listeningCandidates = mutableListOf<SongItem>()
        try {
            val recentSongs = database.events().first().take(100).map { it.song.toSongItem() }
            listeningCandidates.addAll(recentSongs)
        } catch (e: Exception) {
            // ignore
        }
        try {
            val playedSongs = database.mostPlayedSongs(0L, limit = 50).first().map { it.toSongItem() }
            listeningCandidates.addAll(playedSongs)
        } catch (e: Exception) {
            // ignore
        }
        keepListening.value?.map { it.toSongItem() }?.let { listeningCandidates.addAll(it) }
        quickPicks.value?.map { it.toSongItem() }?.let { listeningCandidates.addAll(it) }
        similarRecommendations.value?.flatMap { it.items }?.filterIsInstance<SongItem>()?.let {
            listeningCandidates.addAll(it)
        }

        val relevantListening = listeningCandidates.distinctBy { it.id }.filter { song ->
            val matchesArtist = allUserArtists.any { artist ->
                song.artists.any { sa -> sa.name.contains(artist, ignoreCase = true) }
            }
            matchesArtist && (!hideExplicit || !song.explicit)
        }

        val isLiveMatch = { title: String -> livePerformanceRegex.containsMatchIn(title) }
        val listeningLiveSongs = relevantListening.filter { isLiveMatch(it.title) }
        val listeningOtherSongs = relevantListening.filterNot { isLiveMatch(it.title) }

        val searchedLiveSongs = java.util.Collections.synchronizedList(mutableListOf<SongItem>())

        // 2. If fewer than 4 live songs found, search live versions for user's top 3 artists ("<artist> live")
        if (listeningLiveSongs.size < 4) {
            val top3Artists = userTopArtists.take(3)
            coroutineScope {
                top3Artists.map { artist ->
                    launch(Dispatchers.IO) {
                        try {
                            val query = "$artist live"
                            val videoResult = throttledSearch(query, YouTube.SearchFilter.FILTER_VIDEO)
                            val videoSongs = videoResult?.items?.filterIsInstance<SongItem>()
                                ?.filter { !hideExplicit || !it.explicit }
                                ?.filter { song -> song.artists.any { it.name.contains(artist, ignoreCase = true) } || isLiveMatch(song.title) }
                            if (!videoSongs.isNullOrEmpty()) {
                                searchedLiveSongs.addAll(videoSongs.take(4))
                            }

                            val songResult = throttledSearch(query, YouTube.SearchFilter.FILTER_SONG)
                            val songs = songResult?.items?.filterIsInstance<SongItem>()
                                ?.filter { !hideExplicit || !it.explicit }
                                ?.filter { song -> song.artists.any { it.name.contains(artist, ignoreCase = true) } || isLiveMatch(song.title) }
                            if (!songs.isNullOrEmpty()) {
                                searchedLiveSongs.addAll(songs.take(4))
                            }
                        } catch (e: Exception) {
                            // ignore search failure
                        }
                    }
                }.forEach { it.join() }
            }
        }

        val liveSearched = searchedLiveSongs.filter { isLiveMatch(it.title) }
        val otherSearched = searchedLiveSongs.filterNot { isLiveMatch(it.title) }

        // Live-titled versions first, pages of 4, up to 16 songs
        val allLive = (listeningLiveSongs + liveSearched).distinctBy { it.id }
        val allRemaining = (otherSearched + listeningOtherSongs).distinctBy { it.id }

        val finalList = (allLive + allRemaining).take(16)

        if (finalList.isNotEmpty()) {
            livePerformances.value = finalList
            HomeSectionsCache.saveLivePerformances(context, finalList)
        } else {
            val cached = HomeSectionsCache.load(context)?.livePerformances
            if (!cached.isNullOrEmpty()) {
                livePerformances.value = cached
            } else {
                livePerformances.value = emptyList()
            }
        }
    }

    private suspend fun loadCoversAndRemixes() {
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)

        // 1. Gather listening seeds from local listening data (recent events + play history)
        val recentEvents = try {
            database.events().first().take(60)
        } catch (e: Exception) {
            emptyList()
        }

        val heavilyPlayedSongIds = recentEvents.groupingBy { it.song.id }
            .eachCount()
            .filter { it.value >= 3 }
            .keys

        val songWeights = mutableMapOf<String, Double>()
        val songMap = mutableMapOf<String, Song>()
        val artistWeights = mutableMapOf<String, Double>()

        recentEvents.forEachIndexed { index, eventWithSong ->
            val song = eventWithSong.song
            val recencyMultiplier = 1.0 + (60 - index) * 0.1
            songWeights[song.id] = (songWeights[song.id] ?: 0.0) + recencyMultiplier
            songMap[song.id] = song
            song.artists.forEach { artist ->
                val name = artist.name.trim()
                if (name.isNotBlank()) {
                    artistWeights[name] = (artistWeights[name] ?: 0.0) + recencyMultiplier
                }
            }
        }

        if (songWeights.size < 3) {
            try {
                database.mostPlayedSongs(0L, limit = 10).first().forEach { song ->
                    if (!songWeights.containsKey(song.id)) {
                        songWeights[song.id] = 1.0
                        songMap[song.id] = song
                    }
                }
                database.mostPlayedArtists(0L).first().forEach { artistItem ->
                    val name = artistItem.artist.name.trim()
                    if (name.isNotBlank() && !artistWeights.containsKey(name)) {
                        artistWeights[name] = 1.0
                    }
                }
            } catch (e: Exception) {
                Timber.w(e, "Error loading most played fallback seeds")
            }
        }

        val topSeedSongs = songWeights.entries.sortedByDescending { it.value }
            .take(5)
            .mapNotNull { songMap[it.key] }

        val topSeedArtists = artistWeights.entries.sortedByDescending { it.value }
            .take(3)
            .map { it.key }

        val currentSeedsHash = (topSeedSongs.map { it.id } + topSeedArtists).hashCode()
        if (coversAndRemixes.value != null && !isRefreshInProgress && currentSeedsHash == lastCoversSeedsHash) {
            return
        }
        lastCoversSeedsHash = currentSeedsHash

        data class QuerySeed(
            val seedKey: String,
            val seedTitle: String?,
            val seedArtist: String?,
            val query: String,
            val isVideo: Boolean
        )
        val querySeeds = mutableListOf<QuerySeed>()

        if (topSeedSongs.isEmpty() && topSeedArtists.isEmpty()) {
            val genericQueries = listOf(
                "trending remix",
                "popular acoustic cover",
                "viral songs remix",
                "chill lofi remix",
                "slowed reverb songs"
            )
            genericQueries.forEachIndexed { idx, q ->
                querySeeds.add(QuerySeed("generic_$idx", null, null, q, idx % 2 == 1))
            }
        } else {
            topSeedSongs.forEach { seedSong ->
                val songTitle = seedSong.song.title.trim()
                val artistName = seedSong.artists.firstOrNull()?.name?.trim().orEmpty()
                querySeeds.add(QuerySeed("song_${seedSong.id}", songTitle, artistName, "$songTitle $artistName remix".trim(), false))
                querySeeds.add(QuerySeed("song_${seedSong.id}", songTitle, artistName, "$songTitle cover".trim(), true))
            }
            topSeedArtists.forEach { artistName ->
                querySeeds.add(QuerySeed("artist_$artistName", null, artistName, "$artistName remix".trim(), false))
            }
        }

        val allCandidates = java.util.Collections.synchronizedList(mutableListOf<Pair<QuerySeed, SongItem>>())
        coroutineScope {
            querySeeds.take(8).map { qSeed ->
                launch(Dispatchers.IO) {
                    try {
                        val filter = if (qSeed.isVideo) YouTube.SearchFilter.FILTER_VIDEO else YouTube.SearchFilter.FILTER_SONG
                        val result = throttledSearch(qSeed.query, filter)
                        val songs = result?.items?.filterIsInstance<SongItem>()
                            ?.filter { !hideExplicit || !it.explicit }
                        if (!songs.isNullOrEmpty()) {
                            songs.take(6).forEach { song ->
                                allCandidates.add(qSeed to song)
                            }
                        }
                    } catch (e: Exception) {
                        Timber.w(e, "Query failed for: %s", qSeed.query)
                    }
                }
            }.forEach { it.join() }
        }

        val remixCoverRegex = Regex("""(?i)\b(remix|cover|slowed|reverb|lofi|lo-fi|acoustic|mashup|flip|bootleg|edit|rework|rendition|stripped)\b""")
        val liveRegex = Regex("""(?i)\b(live\s+at|live\s+from|in\s+concert|live\s+performance|live\s+version|unplugged|tiny desk)\b""")

        fun isRelevant(seedTitle: String?, seedArtist: String?, song: SongItem): Boolean {
            if (seedTitle == null && seedArtist == null) return true
            val titleLower = song.title.lowercase()
            val artistNamesLower = song.artists.map { it.name.lowercase() }

            if (!seedArtist.isNullOrBlank() && (titleLower.contains(seedArtist.lowercase()) || artistNamesLower.any { it.contains(seedArtist.lowercase()) })) {
                return true
            }
            if (!seedTitle.isNullOrBlank()) {
                val words = seedTitle.lowercase().split(Regex("""\s+""")).filter { it.length >= 3 && it !in setOf("the", "and", "feat", "with") }
                if (words.isNotEmpty() && words.any { titleLower.contains(it) }) {
                    return true
                }
            }
            return false
        }

        val filteredCandidates = allCandidates.filter { (qSeed, song) ->
            val title = song.title
            if (!remixCoverRegex.containsMatchIn(title)) return@filter false
            if (liveRegex.containsMatchIn(title) && !Regex("""(?i)\b(remix|mashup|flip|lofi)\b""").containsMatchIn(title)) return@filter false

            val dur = song.duration
            if (dur != null && (dur > 600 || dur < 45)) return@filter false

            if (heavilyPlayedSongIds.contains(song.id)) return@filter false
            if (qSeed.seedTitle != null && title.equals(qSeed.seedTitle, ignoreCase = true)) return@filter false

            isRelevant(qSeed.seedTitle, qSeed.seedArtist, song)
        }

        fun scoreCandidate(qSeed: QuerySeed, song: SongItem): Double {
            var score = 100.0
            val titleLower = song.title.lowercase()
            if (qSeed.seedTitle != null && titleLower.contains(qSeed.seedTitle.lowercase())) {
                score += 35.0
            }
            if (qSeed.seedArtist != null && (titleLower.contains(qSeed.seedArtist.lowercase()) || song.artists.any { it.name.lowercase().contains(qSeed.seedArtist.lowercase()) })) {
                score += 25.0
            }
            if (Regex("""(?i)\b(remix|cover|acoustic|mashup)\b""").containsMatchIn(song.title)) {
                score += 20.0
            }
            val dur = song.duration
            if (dur != null && dur in 120..360) {
                score += 15.0
            }
            return score
        }

        val groupedBySeed = filteredCandidates
            .groupBy { it.first.seedKey }
            .mapValues { (_, pairs) ->
                pairs.distinctBy { it.second.id }
                    .sortedByDescending { scoreCandidate(it.first, it.second) }
                    .map { it.second }
            }

        val rankedList = mutableListOf<SongItem>()
        groupedBySeed.values.forEach { songsForSeed ->
            rankedList.addAll(songsForSeed.take(2))
        }
        if (rankedList.size < 16) {
            groupedBySeed.values.forEach { songsForSeed ->
                if (songsForSeed.size > 2) {
                    rankedList.add(songsForSeed[2])
                }
            }
        }

        val finalItems = rankedList.distinctBy { it.id }.take(16)

        if (finalItems.isNotEmpty()) {
            coversAndRemixes.value = finalItems
            HomeSectionsCache.saveCoversAndRemixes(context, finalItems)
        } else {
            val cached = HomeSectionsCache.load(context)?.coversAndRemixes
            if (!cached.isNullOrEmpty()) {
                coversAndRemixes.value = cached
            } else {
                coversAndRemixes.value = emptyList()
            }
        }
    }

    private var refreshJob: Job? = null

    /** Home loads once the welcome steps are past the artists, and what it started with is no change. */
    @Volatile
    private var loadStarted = false
    @Volatile
    private var loadedWith: HomeInputs? = null

    fun refresh() = startRefresh(pulled = false)

    /** Not skipped when a refresh is running: that one may have read the old settings. */
    private suspend fun refreshForChange() {
        if (!loadStarted) return // It reads the settings when it starts.
        isRefreshing.first { !it }
        pullToRefresh()
    }

    /** The listener asked for it, so it starts over even if the last refresh is still loading the far rows. */
    fun pullToRefresh() {
        topListIsSaved = false
        startRefresh(pulled = true)
    }

    private fun startRefresh(pulled: Boolean) {
        val now = System.currentTimeMillis()
        synchronized(refreshLock) {
            if (isRefreshing.value) return
            if (!pulled && (isRefreshInProgress || (now - lastRefreshEndTime) < 2000L)) return
            isRefreshInProgress = true
            isRefreshing.value = true
            val previous = refreshJob
            refreshJob = viewModelScope.launch(Dispatchers.IO) {
                previous?.cancelAndJoin()
                // The previous one cleared these as it stopped.
                isRefreshInProgress = true
                isRefreshing.value = true
                runRefresh()
            }
        }

        viewModelScope.launch(Dispatchers.IO) {
            syncUtils.tryAutoSync()
        }
    }

    private suspend fun runRefresh() {
        coroutineScope {
            // Hard limit: force isRefreshing = false after at most 8 seconds
            val watchdogJob = launch {
                delay(8000L)
                isRefreshing.value = false
            }

            var effectivePersonalized = emptyList<HomePage.Section>()
            try {
                effectivePersonalized = loadFirstPage()
                // The top of the page changes while the spinner shows, not after it.
                topListJob?.join()
                pickSuggestedForYou(effectivePersonalized)
                computeHeroSongs()
                if (heroSongs.value.isEmpty()) computeHeroSongsFromPlaylist()
            } catch (e: Exception) {
                ensureActive()
                reportException(e)
            } finally {
                watchdogJob.cancel()
                isRefreshing.value = false
            }

            // Load further sections after the spinner is gone, without bringing it back
            isLoading.value = true
            try {
                loadRemainingSections(effectivePersonalized)
                if (heroSongs.value.isEmpty()) computeHeroSongs()
            } catch (e: Exception) {
                ensureActive()
                reportException(e)
            } finally {
                synchronized(refreshLock) {
                    lastRefreshEndTime = System.currentTimeMillis()
                    isRefreshInProgress = false
                }
                // Last, because the page asks for more once this is false.
                isLoading.value = false
            }
        }
    }

    init {
        // Show cached sections immediately on launch
        val initialCached = HomeSectionsCache.load(context)
        if (initialCached != null) {
            if (signedIn()) {
                homeBelongsTo(account = true)
                ownSections.value = initialCached.personalizedSections
            } else if (initialCached.personalizedSections.isNotEmpty()) {
                homePage.value = HomePage(
                    chips = null,
                    sections = initialCached.personalizedSections,
                    continuation = null
                )
            }
            if (initialCached.topArtists.isNotEmpty()) {
                topArtists.value = initialCached.topArtists
            }
            val cookie = context.dataStore.get(InnerTubeCookieKey, "")
            val isUserLoggedIn = !cookie.isNullOrBlank() && "SAPISID" in parseCookieString(cookie)
            isLiveFallbackAllowed.value = !isUserLoggedIn
            if (initialCached.livePerformances.isNotEmpty()) {
                livePerformances.value = initialCached.livePerformances
            }
            if (initialCached.coversAndRemixes.isNotEmpty()) {
                coversAndRemixes.value = initialCached.coversAndRemixes
            }
        }

        viewModelScope.launch(Dispatchers.IO) {
            computeHeroSongs()
        }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val prefs = context.dataStore.data.first()
                val savedName = prefs[AccountNameKey]
                val savedThumb = prefs[AccountThumbnailUrlKey]
                if (!savedName.isNullOrBlank()) {
                    accountName.value = savedName
                }
                if (!savedThumb.isNullOrBlank()) {
                    accountImageUrl.value = savedThumb
                } else {
                    val savedAccountsJson = prefs[SavedAccountsKey]
                    if (!savedAccountsJson.isNullOrBlank()) {
                        val accounts = try { Json.decodeFromString<List<AccountData>>(savedAccountsJson) } catch (e: Exception) { emptyList() }
                        val currentCookie = prefs[InnerTubeCookieKey]
                        val match = accounts.firstOrNull { it.cookie == currentCookie } ?: accounts.firstOrNull()
                        if (match != null && match.avatarUrl.isNotBlank()) {
                            accountImageUrl.value = match.avatarUrl
                        }
                    }
                }
            } catch (e: Exception) {
                // ignore
            }
        }

        viewModelScope.launch(Dispatchers.IO) {
            context.dataStore.data
                .map { (try { it[InnerTubeCookieKey] } catch(e: Exception) { null }) }
                .distinctUntilChanged()
                .first()
                // Without it YouTube would answer with a guest's page.
                ?.let { cookie -> runCatching { YouTube.cookie = cookie } }

            // Someone who already listened here gets past the welcome steps through this, so it can't wait for them.
            getEffectivePersonalization()
            loadedWith = context.dataStore.data.first { it.isReadyForHome() }.homeInputs()
            loadStarted = true
            load()
        }

        
        viewModelScope.launch(Dispatchers.IO) {
            syncUtils.tryAutoSync()
        }

        
        viewModelScope.launch(Dispatchers.IO) {
            var known: HomeInputs? = null
            context.dataStore.data
                .map { it.homeInputs() }
                .distinctUntilChanged()
                .collect { inputs ->
                    val before = known
                    known = inputs

                    if (before != null && before.sameAccount(inputs)) {
                        // App passes a new country or language on to YouTube by itself; let it go first.
                        delay(500)
                        if (inputs != loadedWith) refreshForChange()
                        loadedWith = null
                        return@collect
                    }

                    val cookie = inputs.cookie
                    if (!cookie.isNullOrEmpty()) {
                        YouTube.cookie = cookie

                        YouTube.accountInfo().onSuccess { info ->
                            accountName.value = info.name
                            accountImageUrl.value = info.thumbnailUrl
                            context.dataStore.edit { settings ->
                                settings[AccountNameKey] = info.name
                                val thumb = info.thumbnailUrl
                                if (thumb != null) {
                                    settings[AccountThumbnailUrlKey] = thumb
                                } else {
                                    settings.remove(AccountThumbnailUrlKey)
                                }
                            }
                        }.onFailure {
                            reportException(it)
                        }

                        // At startup load() has just asked for this account's page.
                        val alreadyAsked = before == null && homeAskedFor == (YouTube.cookie to YouTube.dataSyncId)
                        if (!alreadyAsked) {
                            livePerformances.value = null
                            refreshForChange()
                        }
                    } else {
                        accountName.value = "Guest"
                        accountImageUrl.value = null
                        context.dataStore.edit { settings ->
                            settings.remove(AccountThumbnailUrlKey)
                        }
                        // At startup load() is already getting a guest's page.
                        if (before != null) refreshForChange()
                    }
                }
        }

        
    }
}
