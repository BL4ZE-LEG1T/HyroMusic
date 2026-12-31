package hyro.music.bish4l.playback.queues

import androidx.media3.common.MediaItem
import hyro.music.bish4l.extensions.toMediaItem
import hyro.music.bish4l.models.MediaMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext

/** One endless queue out of the radios of several songs. It starts with the first of [seeds]. */
class BlendedRadio(private val title: String, private val seeds: List<MediaMetadata>) : Queue {
    override val preloadItem: MediaMetadata = seeds.first()
    private val radios = seeds.map { YouTubeQueue.radio(it) }
    private val heard = mutableSetOf<String>()

    override suspend fun getInitialStatus(): Queue.Status {
        val lists = radios.load { it.getInitialStatus().items }
        val first = lists.flatten().find { it.mediaId == preloadItem.id } ?: preloadItem.toMediaItem()
        return Queue.Status(title, takeTurns(listOf(listOf(first)) + lists, heard) { it.mediaId }, 0)
    }

    override fun hasNextPage() = radios.any { it.hasNextPage() }

    override suspend fun nextPage(): List<MediaItem> =
        takeTurns(radios.filter { it.hasNextPage() }.load { it.nextPage() }, heard) { it.mediaId }

    /** One radio that fails doesn't stop the others. Only when none came is there nothing to play. */
    private suspend fun List<YouTubeQueue>.load(songs: suspend (YouTubeQueue) -> List<MediaItem>) =
        withContext(Dispatchers.IO) {
            val results = map { radio ->
                async {
                    try {
                        Result.success(songs(radio))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Result.failure(e)
                    }
                }
            }.awaitAll()
            if (results.isNotEmpty() && results.all { it.isFailure }) results.first().getOrThrow()
            results.mapNotNull { it.getOrNull() }
        }
}

/** The first of every list, then the second of every list, and so on, without anything already in [heard]. */
fun <T> takeTurns(lists: List<List<T>>, heard: MutableSet<String>, id: (T) -> String): List<T> = buildList {
    for (row in 0 until (lists.maxOfOrNull { it.size } ?: 0)) {
        for (list in lists) list.getOrNull(row)?.let { if (heard.add(id(it))) add(it) }
    }
}
