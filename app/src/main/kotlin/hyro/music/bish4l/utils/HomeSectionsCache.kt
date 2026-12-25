package hyro.music.bish4l.utils

import android.content.Context
import com.music.innertube.models.Album
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.Artist
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SectionLayoutType
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint
import com.music.innertube.models.YTItem
import com.music.innertube.pages.HomePage
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.File

data class CachedHomeData(
    val timestamp: Long,
    val personalizedSections: List<HomePage.Section> = emptyList(),
    val topArtists: List<ArtistItem> = emptyList(),
    val livePerformances: List<SongItem> = emptyList(),
    val coversAndRemixes: List<SongItem> = emptyList(),
    /** The song lists that can stand under the big card, and whose account they came from. */
    val topLists: List<HomePage.Section> = emptyList(),
    val topListsOwner: String = "",
)

object HomeSectionsCache {
    private const val CACHE_FILE_NAME = "home_sections_cache_v1.json"
    private const val CURRENT_VERSION = 1

    @Volatile
    private var inMemoryCache: CachedHomeData? = null
    private val lock = Any()

    fun load(context: Context): CachedHomeData? {
        inMemoryCache?.let { return it }
        synchronized(lock) {
            inMemoryCache?.let { return it }
            val file = File(context.filesDir, CACHE_FILE_NAME)
            if (!file.exists()) return null

            return try {
                val jsonString = file.readText(Charsets.UTF_8)
                val root = JSONObject(jsonString)
                val version = root.optInt("version", CURRENT_VERSION)
                if (version > CURRENT_VERSION) {
                    Timber.w("Cache file version %d newer than supported %d", version, CURRENT_VERSION)
                }
                val timestamp = root.optLong("timestamp", System.currentTimeMillis())

                val personalizedSections = parseSections(root.optJSONArray("personalizedSections"))
                val topArtists = parseArtists(root.optJSONArray("topArtists"))
                val livePerformances = parseLivePerformances(root.optJSONArray("livePerformances"))
                val coversAndRemixes = parseLivePerformances(root.optJSONArray("coversAndRemixes"))

                val data = CachedHomeData(
                    timestamp = timestamp,
                    personalizedSections = personalizedSections,
                    topArtists = topArtists,
                    livePerformances = livePerformances,
                    coversAndRemixes = coversAndRemixes,
                    topLists = parseSections(root.optJSONArray("topLists")),
                    topListsOwner = root.optString("topListsOwner"),
                )
                inMemoryCache = data
                data
            } catch (e: Exception) {
                Timber.e(e, "Failed to load HomeSectionsCache from disk")
                null
            }
        }
    }

    fun savePersonalizedSections(context: Context, sections: List<HomePage.Section>) {
        if (sections.isEmpty()) return
        synchronized(lock) {
            val current = load(context) ?: CachedHomeData(System.currentTimeMillis())
            val updated = current.copy(
                timestamp = System.currentTimeMillis(),
                personalizedSections = sections,
            )
            inMemoryCache = updated
            writeToDisk(context, updated)
        }
    }

    fun saveTopArtists(context: Context, artists: List<ArtistItem>) {
        if (artists.isEmpty()) return
        synchronized(lock) {
            val current = load(context) ?: CachedHomeData(System.currentTimeMillis())
            val updated = current.copy(
                timestamp = System.currentTimeMillis(),
                topArtists = artists,
            )
            inMemoryCache = updated
            writeToDisk(context, updated)
        }
    }

    fun saveLivePerformances(context: Context, songs: List<SongItem>) {
        if (songs.isEmpty()) return
        synchronized(lock) {
            val current = load(context) ?: CachedHomeData(System.currentTimeMillis())
            val updated = current.copy(
                timestamp = System.currentTimeMillis(),
                livePerformances = songs,
            )
            inMemoryCache = updated
            writeToDisk(context, updated)
        }
    }

    fun saveCoversAndRemixes(context: Context, songs: List<SongItem>) {
        if (songs.isEmpty()) return
        synchronized(lock) {
            val current = load(context) ?: CachedHomeData(System.currentTimeMillis())
            val updated = current.copy(
                timestamp = System.currentTimeMillis(),
                coversAndRemixes = songs,
            )
            inMemoryCache = updated
            writeToDisk(context, updated)
        }
    }

    fun saveTopLists(context: Context, owner: String, lists: List<HomePage.Section>) {
        synchronized(lock) {
            val current = load(context) ?: CachedHomeData(System.currentTimeMillis())
            val updated = current.copy(topLists = lists, topListsOwner = owner)
            inMemoryCache = updated
            writeToDisk(context, updated)
        }
    }

    private fun writeToDisk(context: Context, data: CachedHomeData) {
        try {
            val root = JSONObject()
            root.put("version", CURRENT_VERSION)
            root.put("timestamp", data.timestamp)

            val secArr = JSONArray()
            data.personalizedSections.forEach { sec ->
                try {
                    secArr.put(serializeSection(sec))
                } catch (e: Exception) {
                    Timber.w(e, "Failed to serialize section: %s", sec.title)
                }
            }
            root.put("personalizedSections", secArr)

            val artArr = JSONArray()
            data.topArtists.forEach { art ->
                try {
                    artArr.put(serializeArtist(art))
                } catch (e: Exception) {
                    Timber.w(e, "Failed to serialize top artist: %s", art.title)
                }
            }
            root.put("topArtists", artArr)

            val liveArr = JSONArray()
            data.livePerformances.forEach { song ->
                try {
                    liveArr.put(serializeSong(song))
                } catch (e: Exception) {
                    Timber.w(e, "Failed to serialize live performance: %s", song.title)
                }
            }
            root.put("livePerformances", liveArr)

            val coversArr = JSONArray()
            data.coversAndRemixes.forEach { song ->
                try {
                    coversArr.put(serializeSong(song))
                } catch (e: Exception) {
                    Timber.w(e, "Failed to serialize cover/remix: %s", song.title)
                }
            }
            root.put("coversAndRemixes", coversArr)

            val topArr = JSONArray()
            data.topLists.forEach { topArr.put(serializeSection(it)) }
            root.put("topLists", topArr)
            root.put("topListsOwner", data.topListsOwner)

            val file = File(context.filesDir, CACHE_FILE_NAME)
            val tempFile = File(context.filesDir, "$CACHE_FILE_NAME.tmp")
            tempFile.writeText(root.toString(), Charsets.UTF_8)
            if (!tempFile.renameTo(file)) {
                file.writeText(root.toString(), Charsets.UTF_8)
                tempFile.delete()
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to write HomeSectionsCache to disk")
        }
    }

    private fun parseSections(arr: JSONArray?): List<HomePage.Section> {
        if (arr == null) return emptyList()
        val list = mutableListOf<HomePage.Section>()
        for (i in 0 until arr.length()) {
            try {
                val obj = arr.getJSONObject(i)
                val title = obj.getString("title")
                val label = obj.optString("label").takeIf { it.isNotBlank() }
                val thumbnail = obj.optString("thumbnail").takeIf { it.isNotBlank() }
                val layoutTypeName = obj.optString("layoutType", SectionLayoutType.HORIZONTAL_SQUARE_CARDS.name)
                val layoutType = try {
                    SectionLayoutType.valueOf(layoutTypeName)
                } catch (_: Exception) {
                    SectionLayoutType.HORIZONTAL_SQUARE_CARDS
                }
                val items = parseYTItems(obj.optJSONArray("items"))
                if (items.isNotEmpty()) {
                    list.add(
                        HomePage.Section(
                            title = title,
                            label = label,
                            thumbnail = thumbnail,
                            endpoint = null,
                            items = items,
                            layoutType = layoutType,
                        )
                    )
                }
            } catch (e: Exception) {
                Timber.w(e, "Dropping unparseable cached section at index %d", i)
            }
        }
        return list
    }

    private fun serializeSection(sec: HomePage.Section): JSONObject {
        val obj = JSONObject()
        obj.put("title", sec.title)
        sec.label?.let { obj.put("label", it) }
        sec.thumbnail?.let { obj.put("thumbnail", it) }
        obj.put("layoutType", sec.layoutType.name)
        val itemsArr = JSONArray()
        sec.items.forEach { item ->
            serializeYTItem(item)?.let { itemsArr.put(it) }
        }
        obj.put("items", itemsArr)
        return obj
    }

    private fun parseYTItems(arr: JSONArray?): List<YTItem> {
        if (arr == null) return emptyList()
        val list = mutableListOf<YTItem>()
        for (i in 0 until arr.length()) {
            try {
                val itemObj = arr.getJSONObject(i)
                val item = when (itemObj.optString("type")) {
                    "song" -> parseSongItem(itemObj)
                    "playlist" -> parsePlaylistItem(itemObj)
                    "artist" -> parseArtistItem(itemObj)
                    "album" -> parseAlbumItem(itemObj)
                    else -> parseSongItem(itemObj)
                }
                if (item != null) list.add(item)
            } catch (e: Exception) {
                Timber.w(e, "Dropping unparseable cached YTItem at index %d", i)
            }
        }
        return list
    }

    private fun serializeYTItem(item: YTItem): JSONObject? {
        return when (item) {
            is SongItem -> serializeSong(item)
            is PlaylistItem -> serializePlaylist(item)
            is ArtistItem -> serializeArtist(item)
            is AlbumItem -> serializeAlbum(item)
            else -> null
        }
    }

    private fun parseSongItem(obj: JSONObject): SongItem? {
        return try {
            val id = obj.getString("id")
            val title = obj.getString("title")
            val thumbnail = obj.optString("thumbnail", "")
            val explicit = obj.optBoolean("explicit", false)
            val duration = if (obj.has("duration")) obj.optInt("duration") else null

            val artists = mutableListOf<Artist>()
            val artArr = obj.optJSONArray("artists")
            if (artArr != null) {
                for (j in 0 until artArr.length()) {
                    val artObj = artArr.optJSONObject(j) ?: continue
                    val name = artObj.optString("name", "")
                    val artId = artObj.optString("id").takeIf { it.isNotBlank() }
                    if (name.isNotBlank()) artists.add(Artist(name, artId))
                }
            }

            val album = obj.optJSONObject("album")?.let {
                val aName = it.optString("name", "")
                val aId = it.optString("id", "")
                if (aName.isNotBlank() && aId.isNotBlank()) Album(aName, aId) else null
            }

            val endpoint = obj.optJSONObject("endpoint")?.let {
                WatchEndpoint(
                    videoId = it.optString("videoId").takeIf { s -> s.isNotBlank() } ?: id,
                    playlistId = it.optString("playlistId").takeIf { s -> s.isNotBlank() },
                    params = it.optString("params").takeIf { s -> s.isNotBlank() },
                )
            } ?: WatchEndpoint(videoId = id)

            SongItem(
                id = id,
                title = title,
                artists = artists,
                album = album,
                duration = duration,
                musicVideoType = obj.optString("musicVideoType").takeIf { it.isNotBlank() },
                thumbnail = thumbnail,
                explicit = explicit,
                endpoint = endpoint,
            )
        } catch (e: Exception) {
            Timber.w(e, "Failed to parse SongItem from cache")
            null
        }
    }

    private fun serializeSong(song: SongItem): JSONObject {
        val obj = JSONObject()
        obj.put("type", "song")
        obj.put("id", song.id)
        obj.put("title", song.title)
        obj.put("thumbnail", song.thumbnail)
        obj.put("explicit", song.explicit)
        song.duration?.let { obj.put("duration", it) }
        song.musicVideoType?.let { obj.put("musicVideoType", it) }

        val artArr = JSONArray()
        song.artists.forEach {
            val aObj = JSONObject()
            aObj.put("name", it.name)
            it.id?.let { id -> aObj.put("id", id) }
            artArr.put(aObj)
        }
        obj.put("artists", artArr)

        song.album?.let {
            val albObj = JSONObject()
            albObj.put("name", it.name)
            albObj.put("id", it.id)
            obj.put("album", albObj)
        }

        song.endpoint?.let {
            val epObj = JSONObject()
            it.videoId?.let { vId -> epObj.put("videoId", vId) }
            it.playlistId?.let { pId -> epObj.put("playlistId", pId) }
            it.params?.let { p -> epObj.put("params", p) }
            obj.put("endpoint", epObj)
        }

        return obj
    }

    private fun parsePlaylistItem(obj: JSONObject): PlaylistItem? {
        return try {
            val id = obj.getString("id")
            val title = obj.getString("title")
            val thumbnail = obj.optString("thumbnail").takeIf { it.isNotBlank() }
            val songCountText = obj.optString("songCountText").takeIf { it.isNotBlank() }

            val author = obj.optJSONObject("author")?.let {
                val name = it.optString("name", "")
                val aId = it.optString("id").takeIf { s -> s.isNotBlank() }
                if (name.isNotBlank()) Artist(name, aId) else null
            }

            PlaylistItem(
                id = id,
                title = title,
                author = author,
                songCountText = songCountText,
                thumbnail = thumbnail,
                playEndpoint = WatchEndpoint(playlistId = id),
                shuffleEndpoint = WatchEndpoint(playlistId = id),
                radioEndpoint = WatchEndpoint(playlistId = id),
            )
        } catch (e: Exception) {
            Timber.w(e, "Failed to parse PlaylistItem from cache")
            null
        }
    }

    private fun serializePlaylist(playlist: PlaylistItem): JSONObject {
        val obj = JSONObject()
        obj.put("type", "playlist")
        obj.put("id", playlist.id)
        obj.put("title", playlist.title)
        playlist.thumbnail?.let { obj.put("thumbnail", it) }
        playlist.songCountText?.let { obj.put("songCountText", it) }
        playlist.author?.let {
            val aObj = JSONObject()
            aObj.put("name", it.name)
            it.id?.let { id -> aObj.put("id", id) }
            obj.put("author", aObj)
        }
        return obj
    }

    private fun parseAlbumItem(obj: JSONObject): AlbumItem? {
        return try {
            val browseId = obj.getString("browseId")
            val playlistId = obj.optString("playlistId", browseId)
            val title = obj.getString("title")
            val thumbnail = obj.optString("thumbnail", "")
            val explicit = obj.optBoolean("explicit", false)
            val year = if (obj.has("year")) obj.optInt("year") else null

            AlbumItem(
                browseId = browseId,
                playlistId = playlistId,
                title = title,
                artists = null,
                year = year,
                thumbnail = thumbnail,
                explicit = explicit,
            )
        } catch (e: Exception) {
            Timber.w(e, "Failed to parse AlbumItem from cache")
            null
        }
    }

    private fun serializeAlbum(album: AlbumItem): JSONObject {
        val obj = JSONObject()
        obj.put("type", "album")
        obj.put("browseId", album.browseId)
        obj.put("playlistId", album.playlistId)
        obj.put("title", album.title)
        obj.put("thumbnail", album.thumbnail)
        obj.put("explicit", album.explicit)
        album.year?.let { obj.put("year", it) }
        return obj
    }

    private fun parseArtistItem(obj: JSONObject): ArtistItem? {
        return try {
            val id = obj.getString("id")
            val title = obj.getString("title")
            val thumbnail = obj.optString("thumbnail").takeIf { it.isNotBlank() }
            val channelId = obj.optString("channelId").takeIf { it.isNotBlank() }

            ArtistItem(
                id = id,
                title = title,
                thumbnail = thumbnail,
                channelId = channelId,
                playEndpoint = null,
                shuffleEndpoint = null,
                radioEndpoint = null,
            )
        } catch (e: Exception) {
            Timber.w(e, "Failed to parse ArtistItem from cache")
            null
        }
    }

    private fun serializeArtist(artist: ArtistItem): JSONObject {
        val obj = JSONObject()
        obj.put("type", "artist")
        obj.put("id", artist.id)
        obj.put("title", artist.title)
        artist.thumbnail?.let { obj.put("thumbnail", it) }
        artist.channelId?.let { obj.put("channelId", it) }
        return obj
    }

    private fun parseArtists(arr: JSONArray?): List<ArtistItem> {
        if (arr == null) return emptyList()
        val list = mutableListOf<ArtistItem>()
        for (i in 0 until arr.length()) {
            try {
                val obj = arr.getJSONObject(i)
                val artist = parseArtistItem(obj)
                if (artist != null) list.add(artist)
            } catch (e: Exception) {
                Timber.w(e, "Dropping unparseable cached artist at index %d", i)
            }
        }
        return list
    }

    private fun parseLivePerformances(arr: JSONArray?): List<SongItem> {
        if (arr == null) return emptyList()
        val list = mutableListOf<SongItem>()
        for (i in 0 until arr.length()) {
            try {
                val obj = arr.getJSONObject(i)
                val song = parseSongItem(obj)
                if (song != null) list.add(song)
            } catch (e: Exception) {
                Timber.w(e, "Dropping unparseable cached live performance at index %d", i)
            }
        }
        return list
    }
}
