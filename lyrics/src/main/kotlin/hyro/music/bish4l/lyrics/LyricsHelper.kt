

package hyro.music.bish4l.lyrics

import android.content.Context
import android.util.LruCache
import hyro.music.bish4l.constants.LyricsProviderOrderKey
import hyro.music.bish4l.constants.PreferredLyricsProvider
import hyro.music.bish4l.constants.PreferredLyricsProviderKey
import hyro.music.bish4l.constants.FetchFasterLyricsKey
import hyro.music.bish4l.db.entities.LyricsEntity.Companion.LYRICS_NOT_FOUND
import hyro.music.bish4l.extensions.toEnum
import hyro.music.bish4l.models.MediaMetadata
import hyro.music.bish4l.playback.LyricsWithProvider
import hyro.music.bish4l.utils.NetworkConnectivityObserver
import hyro.music.bish4l.utils.dataStore
import hyro.music.bish4l.utils.reportException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

class LyricsHelper
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val networkConnectivity: NetworkConnectivityObserver,
) {
    
    private suspend fun resolveLyricsProviders(): List<LyricsProvider> {
        val preferences = context.dataStore.data.first()
        val orderString = preferences[LyricsProviderOrderKey].orEmpty()

        if (orderString.isNotBlank()) {
            return LyricsProviderRegistry.getOrderedProviders(orderString)
        }

        
        val preferredEnum = preferences[PreferredLyricsProviderKey]
            .toEnum(PreferredLyricsProvider.YOULYPLUS)
        val preferredName = LyricsProviderRegistry.getProviderNameForEnum(preferredEnum)
        val defaultOrder = LyricsProviderRegistry.getDefaultProviderOrder()
        val migratedOrder = listOf(preferredName) + defaultOrder.filter { it != preferredName }
        return migratedOrder.mapNotNull { LyricsProviderRegistry.getProviderByName(it) }
    }



    private val cache = LruCache<String, List<LyricsResult>>(MAX_CACHE_SIZE)
    private var currentLyricsJob: Job? = null

    suspend fun getLyrics(mediaMetadata: MediaMetadata): LyricsWithProvider {
        currentLyricsJob?.cancel()

        val cached = cache.get(mediaMetadata.id)?.firstOrNull()
        if (cached != null) {
            return LyricsWithProvider(cached.lyrics, cached.providerName)
        }

        val isNetworkAvailable = try {
            networkConnectivity.isCurrentlyConnected()
        } catch (e: Exception) {
            true
        }
        
        if (!isNetworkAvailable) {
            return LyricsWithProvider(LYRICS_NOT_FOUND, "Unknown")
        }

        val providers = resolveLyricsProviders().filter { it.isEnabled(context) }
        if (providers.isEmpty()) return LyricsWithProvider(LYRICS_NOT_FOUND, "Unknown")

        val fetchFaster = context.dataStore.data.first()[FetchFasterLyricsKey] ?: false

        return coroutineScope {
            if (fetchFaster) {
                val channel = Channel<LyricsWithProvider?>(providers.size)
                providers.forEach { provider ->
                    launch {
                        try {
                            val result = provider.getLyrics(
                                mediaMetadata.id,
                                mediaMetadata.title,
                                mediaMetadata.artists.joinToString { it.name },
                                mediaMetadata.duration,
                                mediaMetadata.album?.title,
                            )
                            result.onSuccess { lyrics ->
                                if (lyrics != LYRICS_NOT_FOUND && lyrics.isNotBlank()) {
                                    channel.send(LyricsWithProvider(lyrics, provider.name))
                                } else {
                                    channel.send(null)
                                }
                            }.onFailure {
                                reportException(it)
                                channel.send(null)
                            }
                        } catch (e: Exception) {
                            reportException(e)
                            channel.send(null)
                        }
                    }
                }

                var responses = 0
                var bestLineSynced: LyricsWithProvider? = null
                var bestUnsynced: LyricsWithProvider? = null

                try {
                    while (responses < providers.size) {
                        val result = if (bestLineSynced != null) {
                            kotlinx.coroutines.withTimeout(1500L) { channel.receive() }
                        } else {
                            channel.receive()
                        }
                        
                        responses++
                        if (result != null) {
                            val lyrics = result.lyrics ?: ""
                            val isSynced = lyrics.trimStart().startsWith("[")
                            val hasWordSync = Regex("<\\d{1,2}:\\d{2}\\.\\d{2,3}>").containsMatchIn(lyrics)
                            
                            if (isSynced) {
                                if (hasWordSync) {
                                    coroutineContext.cancelChildren()
                                    return@coroutineScope result
                                } else if (bestLineSynced == null) {
                                    bestLineSynced = result
                                }
                            } else if (bestUnsynced == null) {
                                bestUnsynced = result
                            }
                        }
                    }
                } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                    // Grace period expired
                }
                
                coroutineContext.cancelChildren()
                return@coroutineScope bestLineSynced ?: bestUnsynced ?: LyricsWithProvider(LYRICS_NOT_FOUND, "Unknown")
            } else {
                val deferreds = providers.associateWith { provider ->
                    async {
                        try {
                            provider.getLyrics(
                                mediaMetadata.id,
                                mediaMetadata.title,
                                mediaMetadata.artists.joinToString { it.name },
                                mediaMetadata.duration,
                                mediaMetadata.album?.title,
                            ).getOrNull()
                        } catch (e: Exception) {
                            reportException(e)
                            null
                        }
                    }
                }
                
                var bestLineSynced: LyricsWithProvider? = null
                var bestUnsynced: LyricsWithProvider? = null
                var deadline = Long.MAX_VALUE

                for (provider in providers) {
                    if (System.currentTimeMillis() > deadline) {
                        break
                    }
                    
                    val remainingTime = if (deadline == Long.MAX_VALUE) Long.MAX_VALUE else deadline - System.currentTimeMillis()
                    if (remainingTime <= 0) break
                    
                    val result = try {
                        if (remainingTime == Long.MAX_VALUE) {
                            deferreds[provider]?.await()
                        } else {
                            kotlinx.coroutines.withTimeout(remainingTime) { deferreds[provider]?.await() }
                        }
                    } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                        break
                    }
                    
                    if (result != null && result != LYRICS_NOT_FOUND && result.isNotBlank()) {
                        val isSynced = result.trimStart().startsWith("[")
                        val hasWordSync = Regex("<\\d{1,2}:\\d{2}\\.\\d{2,3}>").containsMatchIn(result)
                        if (isSynced) {
                            if (hasWordSync) {
                                coroutineContext.cancelChildren()
                                return@coroutineScope LyricsWithProvider(result, provider.name)
                            } else if (bestLineSynced == null) {
                                bestLineSynced = LyricsWithProvider(result, provider.name)
                                deadline = System.currentTimeMillis() + 1500L
                            }
                        } else if (bestUnsynced == null) {
                            bestUnsynced = LyricsWithProvider(result, provider.name)
                        }
                    }
                }
                coroutineContext.cancelChildren()
                return@coroutineScope bestLineSynced ?: bestUnsynced ?: LyricsWithProvider(LYRICS_NOT_FOUND, "Unknown")
            }
        }
    }

    suspend fun getAllLyrics(
        mediaId: String,
        songTitle: String,
        songArtists: String,
        duration: Int,
        album: String? = null,
        callback: (LyricsResult) -> Unit,
    ) {
        currentLyricsJob?.cancel()

        val cacheKey = "$songArtists-$songTitle".replace(" ", "")
        cache.get(cacheKey)?.let { results ->
            results.forEach {
                callback(it)
            }
            return
        }

        val isNetworkAvailable = try {
            networkConnectivity.isCurrentlyConnected()
        } catch (e: Exception) {
            true
        }
        
        if (!isNetworkAvailable) {
            return
        }

        val allResult = java.util.concurrent.CopyOnWriteArrayList<LyricsResult>()
        val providers = resolveLyricsProviders()
        currentLyricsJob = CoroutineScope(SupervisorJob()).launch {
            val jobs = providers.mapNotNull { provider ->
                if (provider.isEnabled(context)) {
                    launch {
                        try {
                            provider.getAllLyrics(mediaId, songTitle, songArtists, duration, album) { lyrics ->
                                val result = LyricsResult(provider.name, lyrics)
                                allResult += result
                                callback(result)
                            }
                        } catch (e: Exception) {
                            reportException(e)
                        }
                    }
                } else null
            }
            jobs.forEach { it.join() }
            cache.put(cacheKey, allResult.toList())
        }

        currentLyricsJob?.join()
    }

    fun cancelCurrentLyricsJob() {
        currentLyricsJob?.cancel()
        currentLyricsJob = null
    }

    companion object {
        private const val MAX_CACHE_SIZE = 3
    }
}

data class LyricsResult(
    val providerName: String,
    val lyrics: String,
)

