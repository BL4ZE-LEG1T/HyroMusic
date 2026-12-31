package hyro.music.bish4l.playback

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import timber.log.Timber
import java.io.File
import java.util.concurrent.ConcurrentHashMap

data class StreamCacheEntry(
    val url: String,
    val expiryTimestampMs: Long
)

object StreamUrlCache {
    private const val TAG = "StreamUrlCache"
    private const val SAFETY_MARGIN_MS = 10 * 60 * 1000L // 10 minutes safety margin
    private const val CACHE_FILE_NAME = "stream_url_cache.json"

    private const val REFUSED_AGAIN_MS = 60 * 1000L

    private val memoryCache = ConcurrentHashMap<String, StreamCacheEntry>()
    private val refusedAt = ConcurrentHashMap<String, Long>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var cacheDir: File? = null
    private var isDiskLoaded = false

    fun initialize(context: Context) {
        if (cacheDir != null) return
        cacheDir = context.applicationContext.filesDir
        loadFromDisk()
    }

    private fun loadFromDisk() {
        if (isDiskLoaded) return
        scope.launch {
            try {
                val file = File(cacheDir ?: return@launch, CACHE_FILE_NAME)
                if (!file.exists()) return@launch
                val jsonStr = file.readText()
                val json = JSONObject(jsonStr)
                val now = System.currentTimeMillis()
                val keys = json.keys()
                var loaded = 0
                while (keys.hasNext()) {
                    val key = keys.next()
                    val obj = json.getJSONObject(key)
                    val url = obj.getString("url")
                    val expiry = obj.getLong("expiry")
                    if (isValid(url, expiry, now)) {
                        memoryCache[key] = StreamCacheEntry(url, expiry)
                        loaded++
                    }
                }
                isDiskLoaded = true
                Timber.tag(TAG).d("Loaded $loaded valid stream URLs from disk cache")
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "Failed to load stream url cache from disk")
            }
        }
    }

    private fun persistToDisk() {
        scope.launch {
            try {
                val dir = cacheDir ?: return@launch
                val file = File(dir, CACHE_FILE_NAME)
                val json = JSONObject()
                val now = System.currentTimeMillis()
                for ((key, entry) in memoryCache) {
                    if (isValid(entry.url, entry.expiryTimestampMs, now)) {
                        val obj = JSONObject()
                        obj.put("url", entry.url)
                        obj.put("expiry", entry.expiryTimestampMs)
                        json.put(key, obj)
                    }
                }
                file.writeText(json.toString())
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "Failed to persist stream url cache to disk")
            }
        }
    }

    private fun extractExpiryMs(url: String, fallbackExpiryMs: Long): Long {
        val expireParam = runCatching {
            Uri.parse(url).getQueryParameter("expire")?.toLongOrNull()
        }.getOrNull()
        return if (expireParam != null) {
            expireParam * 1000L
        } else {
            fallbackExpiryMs
        }
    }

    fun isValid(url: String, expiryTimestampMs: Long, now: Long = System.currentTimeMillis()): Boolean {
        if (expiryTimestampMs - now <= SAFETY_MARGIN_MS) {
            return false
        }
        val urlExpireMs = extractExpiryMs(url, expiryTimestampMs)
        return urlExpireMs - now > SAFETY_MARGIN_MS
    }

    fun get(videoId: String, qualityName: String? = null): String? {
        val now = System.currentTimeMillis()
        val key = if (qualityName != null) "${videoId}_$qualityName" else videoId
        val entry = memoryCache[key] ?: memoryCache.entries.firstOrNull { it.key.startsWith("${videoId}_") }?.value

        if (entry != null) {
            if (isValid(entry.url, entry.expiryTimestampMs, now)) {
                Timber.tag(TAG).d("Valid cached stream URL found for $key")
                return entry.url
            } else {
                memoryCache.remove(key)
            }
        }
        return null
    }

    fun hasValid(videoId: String, qualityName: String? = null): Boolean {
        return get(videoId, qualityName) != null
    }

    fun put(videoId: String, qualityName: String, url: String, expiresInSeconds: Long) {
        val now = System.currentTimeMillis()
        val expiryMs = if (expiresInSeconds > 0) {
            now + (expiresInSeconds * 1000L)
        } else {
            now + 6 * 3600 * 1000L
        }
        val effectiveExpiryMs = minOf(expiryMs, extractExpiryMs(url, expiryMs))
        val key = "${videoId}_$qualityName"
        memoryCache[key] = StreamCacheEntry(url, effectiveExpiryMs)
        Timber.tag(TAG).d("Cached stream URL for $key, expires in ${(effectiveExpiryMs - now) / 1000}s")
        persistToDisk()
    }

    fun remove(videoId: String, qualityName: String? = null) {
        if (qualityName != null) {
            memoryCache.remove("${videoId}_$qualityName")
        } else {
            memoryCache.keys.filter { it.startsWith("${videoId}_") || it == videoId }.forEach {
                memoryCache.remove(it)
            }
        }
        persistToDisk()
    }

    /**
     * YouTube doesn't accept the link of [videoId] any more, so it is dropped. False when that happened
     * just before, too: the new link was refused as well, and another one won't help, unless it comes
     * from an [otherSource].
     */
    @Synchronized
    fun refused(videoId: String, now: Long = System.currentTimeMillis(), otherSource: Boolean = false): Boolean {
        val before = refusedAt[videoId]
        if (!otherSource && before != null && now - before < REFUSED_AGAIN_MS) return false
        refusedAt[videoId] = now
        remove(videoId)
        return true
    }

    fun clear() {
        memoryCache.clear()
        persistToDisk()
    }
}
