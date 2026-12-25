package hyro.music.bish4l.playback

import android.net.Uri
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.ContentMetadataMutations

private val fileLength = Regex("[?&]clen=(\\d+)")

/** The size of the file behind a YouTube stream [link], which the link itself carries. */
fun streamFileLength(link: String): Long? =
    fileLength.find(link)?.groupValues?.get(1)?.toLongOrNull()?.takeIf { it > 0 }

/** True when [key] is saved from start to end, so it plays without a connection. */
fun hasWholeSong(cache: Cache, key: String): Boolean {
    val length = ContentMetadata.getContentLength(cache.getContentMetadata(key))
    return length > 0 && cache.isCached(key, 0, length)
}

/**
 * Call before a song is read from [link]. Songs are saved by song id only, so half a song saved at
 * one quality must not be continued with the file of another: it is removed, and the new file's
 * length is noted. A whole saved song is kept, because nothing more is added to it.
 */
fun prepareSavedSound(cache: Cache, key: String, link: String) {
    val length = streamFileLength(link) ?: return
    if (ContentMetadata.getContentLength(cache.getContentMetadata(key)) == length || hasWholeSong(cache, key)) return
    if (cache.getCachedSpans(key).isNotEmpty()) cache.removeResource(key)
    val note = ContentMetadataMutations()
    ContentMetadataMutations.setContentLength(note, length)
    try {
        cache.applyContentMetadataMutations(key, note)
    } catch (_: Cache.CacheException) {
        // Storage is full or unusable: the song still plays, it just isn't saved.
    }
}

/**
 * Reads songs through the store in [cache], and saves there what comes from [stream]. After saving
 * fails once, for example because storage is full, the song goes on without being saved.
 */
fun savedSoundFactory(cache: Cache, stream: DataSource.Factory): CacheDataSource.Factory =
    CacheDataSource.Factory()
        .setCache(cache)
        .setUpstreamDataSourceFactory(stream)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

/** Keeps each song's saved sound to one file while anything is reading or saving it. */
class SavedSoundGuard(private val cache: Cache) {
    /** The [length] of the file a song is being read from, and how many readers it has. */
    private class Use(val length: Long, var readers: Int = 0)

    private val uses = HashMap<String, Use>()

    /** Call before reading [key] from [link]. False: leave the saved sound alone. True: call [stop] afterwards. */
    @Synchronized
    fun start(key: String, link: String): Boolean {
        if (key !in uses) prepareSavedSound(cache, key, link)
        val use = uses[key] ?: Use(ContentMetadata.getContentLength(cache.getContentMetadata(key)))
        val length = streamFileLength(link)
        if (length != null && length != use.length && !hasWholeSong(cache, key)) return false
        use.readers++
        uses[key] = use
        return true
    }

    @Synchronized
    fun stop(key: String) {
        val use = uses[key] ?: return
        if (--use.readers == 0) uses.remove(key)
    }
}

/** Reads a song through [saved], or straight from [direct] while its saved sound belongs to another file. */
class SavedSoundDataSource(
    private val guard: SavedSoundGuard,
    private val saved: DataSource,
    private val direct: DataSource,
) : DataSource {
    private var current: DataSource? = null
    private var key: String? = null

    override fun open(dataSpec: DataSpec): Long {
        release()
        val key = dataSpec.key
        val useSaved = key == null || guard.start(key, dataSpec.uri.toString())
        if (useSaved) this.key = key
        return (if (useSaved) saved else direct).also { current = it }.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        checkNotNull(current).read(buffer, offset, length)

    override fun getUri(): Uri? = current?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = current?.responseHeaders ?: emptyMap()

    override fun addTransferListener(transferListener: TransferListener) {
        saved.addTransferListener(transferListener)
        direct.addTransferListener(transferListener)
    }

    override fun close() {
        try {
            current?.close()
        } finally {
            current = null
            release()
        }
    }

    private fun release() {
        key?.let(guard::stop)
        key = null
    }
}
