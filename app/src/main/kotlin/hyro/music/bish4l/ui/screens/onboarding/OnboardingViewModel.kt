package hyro.music.bish4l.ui.screens.onboarding

import android.content.Context
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.ImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.music.innertube.YouTube
import com.music.innertube.isRefusedByYouTube
import com.music.innertube.models.ArtistItem
import com.music.innertube.utils.parseCookieString
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import hyro.music.bish4l.constants.AccountNameKey
import hyro.music.bish4l.constants.InnerTubeCookieKey
import hyro.music.bish4l.constants.OnboardingAskedNotificationsKey
import hyro.music.bish4l.constants.OnboardingCompletedKey
import hyro.music.bish4l.constants.SelectedArtistsKey
import hyro.music.bish4l.constants.SelectedLanguagesKey
import hyro.music.bish4l.ui.utils.resize
import hyro.music.bish4l.utils.dataStore
import hyro.music.bish4l.utils.onPictureLane
import hyro.music.bish4l.utils.reportException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

val genreItems = listOf(
    "Hindi" to "Bollywood, Indie & more",
    "International" to "Pop, Rock, Hip-Hop",
    "Tamil" to "Kollywood & more",
    "Punjabi" to "Bhangra & Pop",
    "Malayalam" to "Mollywood & more",
    "Telugu" to "Tollywood & more",
    "Marathi" to "Marathi Pop & Film",
    "Kannada" to "Sandalwood & more",
    "Bengali" to "Tollywood & Folk",
    "English Pop" to "Global Hits"
)

val genreMapping = mapOf(
    "Hindi" to "Arijit Singh",
    "International" to "The Weeknd",
    "Tamil" to "Anirudh Ravichander",
    "Punjabi" to "Diljit Dosanjh",
    "Malayalam" to "K. S. Chithra",
    "Telugu" to "Sid Sriram",
    "Marathi" to "Ajay-Atul",
    "Kannada" to "Vijay Prakash",
    "Bengali" to "Shreya Ghoshal",
    "English Pop" to "Taylor Swift"
)

@Immutable
data class ArtistPickerSeed(val name: String, val language: String)

@Immutable
data class ArtistPickerEntry(
    val seedName: String? = null,
    val artist: ArtistItem? = null,
    val photoUrl: String? = artist?.thumbnail,
    val isResolving: Boolean = false,
) {
    val key: String
        get() = seedName?.let { "seed_${normalizeArtistName(it)}" }
            ?: "artist_${artist?.id ?: normalizeArtistName(name)}"

    val name: String
        get() = artist?.title ?: seedName.orEmpty()
}

val ArtistPickerSeedsByLanguage = linkedMapOf(
    "Hindi" to listOf(
        "Arijit Singh", "A. R. Rahman", "Shreya Ghoshal", "Sonu Nigam",
        "Sunidhi Chauhan", "Kishore Kumar", "Lata Mangeshkar", "Mohit Chauhan",
        "Badshah", "Neha Kakkar", "Vishal-Shekhar", "Pritam",
    ),
    "International" to listOf(
        "The Weeknd", "Ed Sheeran", "Billie Eilish", "Bruno Mars",
        "Adele", "Justin Bieber", "Dua Lipa", "Coldplay",
        "Beyonce", "Rihanna", "Post Malone", "Imagine Dragons",
    ),
    "Tamil" to listOf(
        "Anirudh Ravichander", "A. R. Rahman", "Yuvan Shankar Raja", "Harris Jayaraj",
        "Sid Sriram", "D. Imman", "Santhosh Narayanan", "G. V. Prakash Kumar",
        "Shweta Mohan", "Chinmayi", "S. P. Balasubrahmanyam", "Ilaiyaraaja",
    ),
    "Punjabi" to listOf(
        "Diljit Dosanjh", "Karan Aujla", "AP Dhillon", "Shubh",
        "Sidhu Moose Wala", "Jasmine Sandlas", "Gurdas Maan", "Amrinder Gill",
        "B Praak", "Jaani", "Guru Randhawa", "Babbu Maan",
    ),
    "Malayalam" to listOf(
        "K. S. Chithra", "Vidyasagar", "M. Jayachandran", "Sushin Shyam",
        "Vineeth Sreenivasan", "Shaan Rahman", "Sithara Krishnakumar", "Sujatha Mohan",
        "Rex Vijayan", "Job Kurian", "Bijibal", "Gopi Sundar",
    ),
    "Telugu" to listOf(
        "Sid Sriram", "Devi Sri Prasad", "S. Thaman", "Anurag Kulkarni",
        "Shreya Ghoshal", "M. M. Keeravani", "Chinmayi", "Karthik",
        "Ram Miriyala", "Mickey J. Meyer", "Mani Sharma", "S. P. Charan",
    ),
    "Marathi" to listOf(
        "Ajay-Atul", "Avadhoot Gupte", "Shreya Ghoshal", "Rahul Deshpande",
        "Bela Shende", "Sandeep Khare", "Saleel Kulkarni", "Vaishali Samant",
        "Nilesh Moharir", "Swapnil Bandodkar", "Adarsh Shinde", "Ketaki Mategaonkar",
    ),
    "Kannada" to listOf(
        "Vijay Prakash", "Arjun Janya", "V. Harikrishna", "Charan Raj",
        "Raghu Dixit", "Sonu Nigam", "Rajesh Krishnan", "Sanjith Hegde",
        "Vasuki Vaibhav", "Shreya Ghoshal", "C. Ashwath", "Hamsalekha",
    ),
    "Bengali" to listOf(
        "Shreya Ghoshal", "Arijit Singh", "Anupam Roy", "Nachiketa Chakraborty",
        "Rupam Islam", "Jeet Gannguli", "Shaan", "Srikanto Acharya",
        "Lopamudra Mitra", "Anjan Dutt", "Iman Chakraborty", "Raghab Chatterjee",
    ),
    "English Pop" to listOf(
        "Taylor Swift", "Ariana Grande", "Olivia Rodrigo", "Harry Styles",
        "Katy Perry", "Lady Gaga", "Sabrina Carpenter", "Shawn Mendes",
        "Miley Cyrus", "Sam Smith", "Lana Del Rey", "Charlie Puth",
    ),
)

fun normalizeArtistName(name: String): String =
    Normalizer.normalize(name, Normalizer.Form.NFD)
        .replace("\\p{Mn}+".toRegex(), "")
        .lowercase(Locale.ROOT)
        .replace("[^a-z0-9]+".toRegex(), "")

fun normalizeArtistNameToSlug(name: String): String =
    Normalizer.normalize(name, Normalizer.Form.NFD)
        .replace("\\p{Mn}+".toRegex(), "")
        .lowercase(Locale.ROOT)
        .replace("[^a-z0-9]+".toRegex(), "_")
        .trim('_')

fun getLocalArtistDrawableId(context: Context, artistName: String): Int {
    val slug = "artist_" + normalizeArtistNameToSlug(artistName)
    return context.resources.getIdentifier(slug, "drawable", context.packageName)
}

fun Set<String>.containsArtistName(name: String): Boolean {
    val normalized = normalizeArtistName(name)
    return any { normalizeArtistName(it) == normalized }
}

fun interleaveArtistSeeds(languages: List<String>): List<ArtistPickerSeed> {
    val maxArtists = languages.maxOfOrNull { ArtistPickerSeedsByLanguage[it]?.size ?: 0 } ?: 0
    return buildList {
        for (index in 0 until maxArtists) {
            languages.forEach { language ->
                ArtistPickerSeedsByLanguage[language]?.getOrNull(index)?.let {
                    add(ArtistPickerSeed(it, language))
                }
            }
        }
    }
}

fun prefetchArtistPhoto(context: Context, photoUrl: String?) {
    if (photoUrl.isNullOrBlank()) return
    try {
        val request = ImageRequest.Builder(context)
            .data(photoUrl.resize(264, 264))
            .size(264, 264)
            .crossfade(false)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .build()
        ArtistImageLoader.get(context).enqueue(request)
    } catch (e: Exception) {
        // ignore
    }
}

object ArtistImageLoader {
    @Volatile
    private var instance: ImageLoader? = null

    fun get(context: Context): ImageLoader {
        return instance ?: synchronized(this) {
            instance ?: buildImageLoader(context.applicationContext).also { instance = it }
        }
    }

    private fun buildImageLoader(context: Context): ImageLoader {
        val dispatcher = Dispatcher().apply {
            maxRequests = 16
            maxRequestsPerHost = 8
        }
        val okHttpClient = OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36 HyroMusic/1.0"
                    )
                    .header("Accept", "image/avif,image/webp,image/apng,image/svg+xml,image/*,*/*;q=0.8")
                    .build()
                chain.proceed(request)
            }
            .build()

        return ImageLoader.Builder(context)
            .onPictureLane()
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = okHttpClient))
            }
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .crossfade(false)
            .build()
    }
}

object ArtistPickerCache {
    private val seedArtists = ConcurrentHashMap<String, ArtistItem>()
    private val relatedByArtist = ConcurrentHashMap<String, List<ArtistItem>>()
    private val seedSemaphore = Semaphore(8)
    private val relatedSemaphore = Semaphore(8)

    fun cachedSeed(name: String): ArtistItem? = seedArtists[normalizeArtistName(name)]

    fun getCachedRelated(artistId: String): List<ArtistItem>? = relatedByArtist[artistId]

    fun cacheArtist(artist: ArtistItem) {
        val key = normalizeArtistName(artist.title)
        seedArtists.putIfAbsent(key, artist)
    }

    suspend fun resolveSeed(name: String): ArtistItem? {
        val key = normalizeArtistName(name)
        seedArtists[key]?.let { return it }

        return seedSemaphore.withPermit {
            seedArtists[key]?.let { return@withPermit it }

            // Suggestions know the artists too. YouTube refuses searches for a while after a few dozen,
            // and the picker alone would use those up before Home and the listener get to search.
            val suggested = YouTube.searchSuggestions(name).getOrNull()?.recommendedItems?.filterIsInstance<ArtistItem>().orEmpty()
            (suggested.firstOrNull { normalizeArtistName(it.title) == key })?.let { artist ->
                seedArtists[key] = artist
                return@withPermit artist
            }

            for (attempt in 0 until 3) {
                val result = YouTube.search(name, YouTube.SearchFilter.FILTER_ARTIST)
                result.onFailure(::reportException)
                if (result.exceptionOrNull()?.isRefusedByYouTube() == true) {
                    return@withPermit suggested.firstOrNull()?.also { seedArtists[key] = it }
                }
                val items = result.getOrNull()?.items?.filterIsInstance<ArtistItem>().orEmpty()
                if (items.isNotEmpty()) {
                    items.forEach { item ->
                        seedArtists.putIfAbsent(normalizeArtistName(item.title), item)
                    }

                    val matchedArtist = items.firstOrNull { normalizeArtistName(it.title) == key }
                        ?: items.firstOrNull {
                            val itemKey = normalizeArtistName(it.title)
                            itemKey.contains(key) || key.contains(itemKey)
                        }
                        ?: items.firstOrNull()

                    if (matchedArtist != null) {
                        seedArtists[key] = matchedArtist
                        return@withPermit matchedArtist
                    }
                }

                if (attempt < 2) {
                    val backoff = when (attempt) {
                        0 -> 300L
                        1 -> 1000L
                        else -> 2000L
                    }
                    delay(backoff)
                }
            }
            null
        }
    }

    suspend fun relatedArtists(artistId: String): List<ArtistItem> {
        relatedByArtist[artistId]?.let { return it }
        return relatedSemaphore.withPermit {
            relatedByArtist[artistId]?.let { return@withPermit it }

            val result = YouTube.artist(artistId)
            result.onFailure(::reportException)
            val related = result.getOrNull()
                ?.sections
                ?.firstOrNull { it.title.equals("Fans might also like", ignoreCase = true) }
                ?.items
                ?.filterIsInstance<ArtistItem>()
                .orEmpty()
            if (related.isNotEmpty()) {
                relatedByArtist[artistId] = related
                related.forEach { item ->
                    seedArtists.putIfAbsent(normalizeArtistName(item.title), item)
                }
            }
            related
        }
    }

    suspend fun prefetch(context: Context) {
        withContext(Dispatchers.IO) {
            val topSeeds = buildList {
                addAll(interleaveArtistSeeds(ArtistPickerSeedsByLanguage.keys.toList()).take(24).map { it.name })
            }.distinctBy { normalizeArtistName(it) }

            topSeeds.map { seedName ->
                async {
                    try {
                        if (getLocalArtistDrawableId(context, seedName) != 0) {
                            return@async
                        }
                        val artist = resolveSeed(seedName)
                        val photoUrl = artist?.thumbnail?.takeIf(String::isNotBlank)
                        if (photoUrl != null) {
                            prefetchArtistPhoto(context, photoUrl)
                        }
                    } catch (e: Exception) {
                        // Graceful fallback
                    }
                }
            }.awaitAll()

            // Pre-warm related artists for the top 3 artists in the background
            val topArtists = topSeeds.mapNotNull { cachedSeed(it) }.take(3)
            topArtists.forEach { artist ->
                launch {
                    try {
                        relatedArtists(artist.id)
                    } catch (e: Exception) {
                        // ignore
                    }
                }
            }
        }
    }
}

/** Set once someone starts onboarding, so nothing else marks it as finished while they are in it. */
object OnboardingProgress {
    @Volatile
    var started = false
}

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    @ApplicationContext private val context: Context
) : ViewModel() {

    // --- Account ---
    /** True once a sign-in was confirmed. */
    val signedIn: StateFlow<Boolean> = context.dataStore.data.map { prefs ->
        "SAPISID" in parseCookieString(prefs[InnerTubeCookieKey].orEmpty()) && !prefs[AccountNameKey].isNullOrBlank()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // --- Genre Selection State ---
    private val _selectedGenres = MutableStateFlow<Set<String>>(emptySet())
    val selectedGenres: StateFlow<Set<String>> = _selectedGenres.asStateFlow()

    private val _genreImages = MutableStateFlow<Map<String, String>>(emptyMap())
    val genreImages: StateFlow<Map<String, String>> = _genreImages.asStateFlow()

    val isGenreNextEnabled: StateFlow<Boolean> = _selectedGenres.map { it.size >= 2 }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // --- Artist Selection State ---
    private val _selectedArtists = MutableStateFlow<Set<String>>(emptySet())
    val selectedArtists: StateFlow<Set<String>> = _selectedArtists.asStateFlow()

    val isArtistFinishEnabled: StateFlow<Boolean> = _selectedArtists.map { it.size >= 3 }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // --- Search State ---
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchResults = MutableStateFlow<List<ArtistItem>>(emptyList())
    val searchResults: StateFlow<List<ArtistItem>> = _searchResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private var searchJob: Job? = null

    // --- Chips & Languages ---
    private val _selectedChip = MutableStateFlow("For You")
    val selectedChip: StateFlow<String> = _selectedChip.asStateFlow()

    val canonicalLanguages: StateFlow<List<String>> = combine(
        context.dataStore.data.map { it[SelectedLanguagesKey].orEmpty() },
        _selectedGenres
    ) { stored, inMemory ->
        val langs = stored.ifEmpty { inMemory }
        ArtistPickerSeedsByLanguage.keys.filter { language ->
            langs.any { it.equals(language, ignoreCase = true) }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val chips: StateFlow<List<String>> = canonicalLanguages.map { canonical ->
        if (canonical.isEmpty()) listOf("For You")
        else listOf("For You") + canonical
    }.stateIn(viewModelScope, SharingStarted.Eagerly, listOf("For You"))

    // --- Feed and Queue ---
    private val _feed = MutableStateFlow<List<ArtistPickerEntry>>(emptyList())
    val feed: StateFlow<List<ArtistPickerEntry>> = _feed.asStateFlow()

    private val _resolvedArtists = MutableStateFlow<Map<String, ArtistItem>>(emptyMap())
    val resolvedArtists: StateFlow<Map<String, ArtistItem>> = _resolvedArtists.asStateFlow()

    private data class ChipFeedState(
        val feed: List<ArtistPickerEntry>,
        val shownNames: Set<String>,
        val relatedQueue: List<ArtistItem>,
        val nextSeedIndex: Int,
    )

    private val chipFeedCache = ConcurrentHashMap<String, ChipFeedState>()
    private val relatedQueue = mutableListOf<ArtistItem>()
    private val shownNames = mutableSetOf<String>()
    private var nextSeedIndex = 0
    private var activeSeeds: List<ArtistPickerSeed> = emptyList()
    private var activeFallbackSeeds: List<ArtistPickerSeed> = emptyList()
    private val isAppending = AtomicBoolean(false)

    // Debounce navigation
    private val isNavigating = AtomicBoolean(false)

    val visibleEntries: StateFlow<List<ArtistPickerEntry>> = combine(
        _feed,
        _searchResults,
        _searchQuery
    ) { currentFeed, searchItems, query ->
        if (query.trim().length >= 2) {
            searchItems.map {
                ArtistPickerEntry(
                    artist = it,
                    photoUrl = it.thumbnail,
                    isResolving = false,
                )
            }
        } else {
            currentFeed
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        // Android can close the app halfway through. What was saved by then is still picked afterwards.
        viewModelScope.launch {
            val saved = context.dataStore.data.first()
            _selectedGenres.compareAndSet(emptySet(), saved[SelectedLanguagesKey].orEmpty())
            _selectedArtists.compareAndSet(emptySet(), saved[SelectedArtistsKey].orEmpty())
        }
        viewModelScope.launch(Dispatchers.IO) {
            // 1. Preload genre thumbnails
            loadGenreImages()
            // 2. Prefetch top artist seeds & images for immediate display
            ArtistPickerCache.prefetch(context)
        }

        // Initialize feed when canonicalLanguages change
        viewModelScope.launch {
            canonicalLanguages.collect { langs ->
                val currentChip = _selectedChip.value
                if (chipFeedCache.isEmpty() || !chipFeedCache.containsKey(currentChip)) {
                    refreshFeedForChip(currentChip, langs)
                }
            }
        }
    }

    fun getLocalGenreDrawableId(genre: String): Int {
        return genreMapping[genre]?.let { getLocalArtistDrawableId(context, it) } ?: 0
    }

    private suspend fun loadGenreImages() {
        val results = withContext(Dispatchers.IO) {
            genreMapping.map { (genre, artistName) ->
                async {
                    val localId = getLocalGenreDrawableId(genre)
                    if (localId != 0) {
                        return@async genre to ""
                    }
                    val artist = ArtistPickerCache.resolveSeed(artistName)
                    val thumbnail = artist?.thumbnail?.takeIf(String::isNotBlank)
                    if (thumbnail != null) {
                        // Prefetch into Coil cache
                        val request = ImageRequest.Builder(context)
                            .data(thumbnail.resize(400, 240))
                            .size(400, 240)
                            .crossfade(false)
                            .memoryCachePolicy(CachePolicy.ENABLED)
                            .diskCachePolicy(CachePolicy.ENABLED)
                            .build()
                        ArtistImageLoader.get(context).enqueue(request)
                        genre to thumbnail
                    } else null
                }
            }.awaitAll()
        }

        val map = results.filterNotNull().toMap()
        _genreImages.value = map
    }

    private var artistPrefetchJob: Job? = null

    fun toggleGenre(genre: String) {
        val current = _selectedGenres.value
        val updated = if (current.contains(genre)) current - genre else current + genre
        _selectedGenres.value = updated

        if (updated.isNotEmpty()) {
            artistPrefetchJob?.cancel()
            artistPrefetchJob = viewModelScope.launch(Dispatchers.IO) {
                delay(150)
                val langs = ArtistPickerSeedsByLanguage.keys.filter { language ->
                    updated.any { it.equals(language, ignoreCase = true) }
                }
                val targetSeeds = interleaveArtistSeeds(langs).take(24)
                targetSeeds.map { seed ->
                    async {
                        if (getLocalArtistDrawableId(context, seed.name) != 0) return@async
                        try {
                            val artist = ArtistPickerCache.resolveSeed(seed.name)
                            val photoUrl = artist?.thumbnail?.takeIf(String::isNotBlank)
                            if (photoUrl != null) {
                                prefetchArtistPhoto(context, photoUrl)
                            }
                        } catch (e: Exception) {
                            // ignore
                        }
                    }
                }.awaitAll()
            }
        }
    }

    fun saveGenres(onSuccess: () -> Unit) {
        if (!isGenreNextEnabled.value) return
        if (!isNavigating.compareAndSet(false, true)) return
        onSuccess()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                context.dataStore.edit {
                    it[SelectedLanguagesKey] = _selectedGenres.value
                }
            } catch (e: Exception) {
                reportException(e)
            } finally {
                delay(500)
                isNavigating.set(false)
            }
        }
    }

    fun selectChip(chip: String) {
        if (_selectedChip.value == chip) return
        val oldChip = _selectedChip.value
        _selectedChip.value = chip

        // Cache previous chip state
        synchronized(this) {
            chipFeedCache[oldChip] = ChipFeedState(
                feed = _feed.value,
                shownNames = shownNames.toSet(),
                relatedQueue = relatedQueue.toList(),
                nextSeedIndex = nextSeedIndex,
            )
        }

        val cached = chipFeedCache[chip]
        if (cached != null) {
            synchronized(this) {
                shownNames.clear()
                shownNames.addAll(cached.shownNames)
                relatedQueue.clear()
                relatedQueue.addAll(cached.relatedQueue)
                nextSeedIndex = cached.nextSeedIndex

                // Update any newly resolved entries in cached feed
                val updatedFeed = cached.feed.map { entry ->
                    if (entry.artist == null) {
                        val resolved = entry.seedName?.let { ArtistPickerCache.cachedSeed(it) }
                        if (resolved != null) {
                            entry.copy(artist = resolved, photoUrl = resolved.thumbnail, isResolving = false)
                        } else entry
                    } else entry
                }
                _feed.value = updatedFeed
            }
        } else {
            viewModelScope.launch(Dispatchers.IO) {
                refreshFeedForChip(chip, canonicalLanguages.value)
            }
        }
    }

    private fun refreshFeedForChip(chip: String, langs: List<String>) {
        val selected = langs.ifEmpty { ArtistPickerSeedsByLanguage.keys.toList() }
        activeSeeds = if (chip == "For You") {
            interleaveArtistSeeds(selected).distinctBy { normalizeArtistName(it.name) }
        } else {
            ArtistPickerSeedsByLanguage[chip].orEmpty().map { ArtistPickerSeed(it, chip) }
        }
        activeFallbackSeeds = if (chip == "For You") {
            emptyList()
        } else {
            interleaveArtistSeeds(ArtistPickerSeedsByLanguage.keys.filterNot { it == chip })
                .distinctBy { normalizeArtistName(it.name) }
        }

        val initialCount = minOf(24, activeSeeds.size)
        val initialEntries: List<ArtistPickerEntry>
        synchronized(this) {
            shownNames.clear()
            relatedQueue.clear()
            nextSeedIndex = initialCount

            initialEntries = activeSeeds.take(initialCount).map { seed ->
                val norm = normalizeArtistName(seed.name)
                shownNames.add(norm)
                val cached = ArtistPickerCache.cachedSeed(seed.name)
                val hasLocalDrawable = getLocalArtistDrawableId(context, seed.name) != 0
                ArtistPickerEntry(
                    seedName = seed.name,
                    artist = cached,
                    photoUrl = cached?.thumbnail,
                    isResolving = cached == null && !hasLocalDrawable,
                )
            }
            _feed.value = initialEntries
        }

        // Prefetch photos for already-cached entries
        initialEntries.forEach { entry ->
            prefetchArtistPhoto(context, entry.photoUrl)
        }

        // Pre-resolve initial batch in parallel off main thread
        viewModelScope.launch(Dispatchers.IO) {
            val unresolved = initialEntries.filter { it.artist == null }
            unresolved.map { entry ->
                async {
                    val seedName = entry.seedName ?: return@async
                    val artist = ArtistPickerCache.resolveSeed(seedName)
                    if (artist != null) {
                        onArtistResolved(seedName, artist)
                    }
                }
            }.awaitAll()

            // Pre-warm relatedQueue using top resolved artists
            val seedArtistsList = _feed.value.mapNotNull { it.artist }.take(3)
            seedArtistsList.forEach { artist ->
                launch {
                    try {
                        val related = ArtistPickerCache.relatedArtists(artist.id)
                        synchronized(this@OnboardingViewModel) {
                            val currentSelected = _selectedArtists.value
                            related.forEach { candidate ->
                                val key = normalizeArtistName(candidate.title)
                                if (!currentSelected.containsArtistName(candidate.title) &&
                                    key !in shownNames &&
                                    relatedQueue.none { normalizeArtistName(it.title) == key }
                                ) {
                                    relatedQueue.add(candidate)
                                }
                            }
                        }
                    } catch (e: Exception) {
                        // ignore
                    }
                }
            }
        }
    }

    private fun onArtistResolved(seedName: String, artist: ArtistItem) {
        val norm = normalizeArtistName(seedName)
        val updatedMap = _resolvedArtists.value.toMutableMap()
        updatedMap[norm] = artist
        _resolvedArtists.value = updatedMap

        prefetchArtistPhoto(context, artist.thumbnail)

        val currentFeed = _feed.value
        val index = currentFeed.indexOfFirst { normalizeArtistName(it.name) == norm }
        if (index >= 0) {
            val updated = currentFeed.toMutableList()
            val oldEntry = updated[index]
            updated[index] = oldEntry.copy(
                artist = artist,
                photoUrl = artist.thumbnail,
                isResolving = false,
            )
            _feed.value = updated
        }

        if (_selectedArtists.value.containsArtistName(seedName) ||
            _selectedArtists.value.containsArtistName(artist.title)
        ) {
            appendRelatedArtistsFor(artist)
        }
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _isSearching.value = false
            _searchResults.value = emptyList()
            return
        }
        _isSearching.value = true
        searchJob = viewModelScope.launch(Dispatchers.IO) {
            delay(250)
            val result = YouTube.search(trimmed, YouTube.SearchFilter.FILTER_ARTIST)
            // The next letter cancels this search. It must not report "nothing found" for the one still running.
            ensureActive()
            result.onFailure(::reportException)
            val items = result.getOrNull()?.items
                ?.filterIsInstance<ArtistItem>()
                ?.distinctBy { it.id }
                .orEmpty()

            items.forEach { item ->
                ArtistPickerCache.cacheArtist(item)
                prefetchArtistPhoto(context, item.thumbnail)
            }

            _searchResults.value = items
            _isSearching.value = false
        }
    }

    fun toggleArtist(displayName: String) {
        val norm = normalizeArtistName(displayName)
        val current = _selectedArtists.value
        val isSelected = current.any { normalizeArtistName(it) == norm }
        if (isSelected) {
            _selectedArtists.value = current.filterNot { normalizeArtistName(it) == norm }.toSet()
        } else {
            _selectedArtists.value = current + displayName

            // Trigger immediate append of similar/related artists
            viewModelScope.launch(Dispatchers.IO) {
                val cached = _resolvedArtists.value[norm]
                    ?: ArtistPickerCache.cachedSeed(displayName)
                    ?: _feed.value.firstOrNull { normalizeArtistName(it.name) == norm }?.artist

                if (cached != null) {
                    appendRelatedArtistsFor(cached)
                } else {
                    val resolved = ArtistPickerCache.resolveSeed(displayName)
                    if (resolved != null) {
                        onArtistResolved(displayName, resolved)
                        appendRelatedArtistsFor(resolved)
                    }
                }
            }
        }
    }

    private fun appendRelatedArtistsFor(artist: ArtistItem) {
        viewModelScope.launch(Dispatchers.IO) {
            val cachedRelated = ArtistPickerCache.getCachedRelated(artist.id)
            if (!cachedRelated.isNullOrEmpty()) {
                appendRelatedToFeed(cachedRelated)
            } else {
                val fetched = ArtistPickerCache.relatedArtists(artist.id)
                if (fetched.isNotEmpty()) {
                    appendRelatedToFeed(fetched)
                }
            }
        }
    }

    private fun appendRelatedToFeed(candidates: List<ArtistItem>) {
        val toAppend = mutableListOf<ArtistPickerEntry>()
        val toQueue = mutableListOf<ArtistItem>()

        synchronized(this) {
            val selected = _selectedArtists.value
            candidates.forEach { candidate ->
                val key = normalizeArtistName(candidate.title)
                val isAlreadySelected = selected.containsArtistName(candidate.title)
                val isAlreadyShown = key in shownNames || _feed.value.any { normalizeArtistName(it.name) == key }

                if (!isAlreadySelected && !isAlreadyShown) {
                    if (toAppend.size < 6) {
                        shownNames.add(key)
                        toAppend.add(
                            ArtistPickerEntry(
                                artist = candidate,
                                photoUrl = candidate.thumbnail,
                                isResolving = false,
                            )
                        )
                    } else if (relatedQueue.none { normalizeArtistName(it.title) == key }) {
                        toQueue.add(candidate)
                    }
                }
            }

            if (toQueue.isNotEmpty()) {
                relatedQueue.addAll(toQueue)
            }

            if (toAppend.isNotEmpty()) {
                _feed.value = _feed.value + toAppend
            }
        }

        toAppend.forEach { prefetchArtistPhoto(context, it.photoUrl) }
        toQueue.take(6).forEach { prefetchArtistPhoto(context, it.thumbnail) }
    }

    fun resolveSeedIfNeeded(seedName: String) {
        val norm = normalizeArtistName(seedName)
        if (_resolvedArtists.value.containsKey(norm)) return

        viewModelScope.launch(Dispatchers.IO) {
            val artist = ArtistPickerCache.resolveSeed(seedName)
            if (artist != null) {
                onArtistResolved(seedName, artist)
            }
        }
    }

    fun loadMoreArtists() {
        if (!isAppending.compareAndSet(false, true)) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val batch = mutableListOf<ArtistPickerEntry>()
                val unresolvedToResolve = mutableListOf<String>()

                synchronized(this@OnboardingViewModel) {
                    val selected = _selectedArtists.value
                    var appended = 0
                    val targetBatchSize = 18

                    // 1. Prioritize pre-buffered relatedQueue items
                    while (appended < targetBatchSize && relatedQueue.isNotEmpty()) {
                        val candidate = relatedQueue.removeAt(0)
                        val key = normalizeArtistName(candidate.title)
                        if (!selected.containsArtistName(candidate.title) &&
                            key !in shownNames &&
                            _feed.value.none { normalizeArtistName(it.name) == key }
                        ) {
                            shownNames.add(key)
                            batch.add(
                                ArtistPickerEntry(
                                    artist = candidate,
                                    photoUrl = candidate.thumbnail,
                                    isResolving = false,
                                )
                            )
                            appended++
                        }
                    }

                    // 2. Next pull from active seeds + fallback seeds
                    val seedSource = activeSeeds + activeFallbackSeeds
                    while (appended < targetBatchSize && nextSeedIndex < seedSource.size) {
                        val seed = seedSource[nextSeedIndex++]
                        val key = normalizeArtistName(seed.name)
                        if (!selected.containsArtistName(seed.name) &&
                            key !in shownNames &&
                            _feed.value.none { normalizeArtistName(it.name) == key }
                        ) {
                            shownNames.add(key)
                            val cached = ArtistPickerCache.cachedSeed(seed.name)
                            val hasLocalDrawable = getLocalArtistDrawableId(context, seed.name) != 0
                            val isResolving = cached == null && !hasLocalDrawable
                            batch.add(
                                ArtistPickerEntry(
                                    seedName = seed.name,
                                    artist = cached,
                                    photoUrl = cached?.thumbnail,
                                    isResolving = isResolving,
                                )
                            )
                            if (isResolving) {
                                unresolvedToResolve.add(seed.name)
                            }
                            appended++
                        }
                    }

                    if (batch.isNotEmpty()) {
                        _feed.value = _feed.value + batch
                    }
                }

                batch.forEach { entry ->
                    prefetchArtistPhoto(context, entry.photoUrl)
                }

                if (unresolvedToResolve.isNotEmpty()) {
                    unresolvedToResolve.map { seedName ->
                        async {
                            val artist = ArtistPickerCache.resolveSeed(seedName)
                            if (artist != null) {
                                onArtistResolved(seedName, artist)
                            }
                        }
                    }.awaitAll()
                }

                if (relatedQueue.size < 12) {
                    val seedSource = activeSeeds + activeFallbackSeeds
                    val lookaheadSeeds = seedSource.drop(nextSeedIndex).take(6)
                    lookaheadSeeds.forEach { seed ->
                        launch {
                            ArtistPickerCache.resolveSeed(seed.name)?.let { artist ->
                                prefetchArtistPhoto(context, artist.thumbnail)
                            }
                        }
                    }
                }
            } finally {
                isAppending.set(false)
            }
        }
    }

    fun saveArtists(onSuccess: () -> Unit) {
        if (!isArtistFinishEnabled.value) return
        if (!isNavigating.compareAndSet(false, true)) return
        onSuccess()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                context.dataStore.edit { it[SelectedArtistsKey] = _selectedArtists.value }
            } catch (e: Exception) {
                reportException(e)
            } finally {
                delay(500)
                isNavigating.set(false)
            }
        }
    }

    fun completeOnboarding(onFinish: () -> Unit) {
        if (!isNavigating.compareAndSet(false, true)) return
        onFinish()
        // Outlives this screen, which is on its way out.
        CoroutineScope(Dispatchers.IO).launch {
            try {
                context.dataStore.edit {
                    it[OnboardingCompletedKey] = true
                    it[OnboardingAskedNotificationsKey] = true
                }
            } catch (e: Exception) {
                reportException(e)
            } finally {
                delay(500)
                isNavigating.set(false)
            }
        }
    }
}
