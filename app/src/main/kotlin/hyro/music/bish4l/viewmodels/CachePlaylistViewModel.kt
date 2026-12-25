

package hyro.music.bish4l.viewmodels

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.datasource.cache.SimpleCache
import hyro.music.bish4l.constants.HideExplicitKey
import hyro.music.bish4l.constants.HideVideoSongsKey
import hyro.music.bish4l.db.MusicDatabase
import hyro.music.bish4l.db.entities.Song
import hyro.music.bish4l.di.DownloadCache
import hyro.music.bish4l.di.PlayerCache
import hyro.music.bish4l.extensions.filterExplicit
import hyro.music.bish4l.extensions.filterVideoSongs
import hyro.music.bish4l.utils.dataStore
import hyro.music.bish4l.utils.get
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDateTime
import javax.inject.Inject

@HiltViewModel
class CachePlaylistViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
    @PlayerCache private val playerCache: SimpleCache,
    @DownloadCache private val downloadCache: SimpleCache
) : ViewModel() {

    /** The song menus use this class too, so the scan runs only while the page itself is open. */
    val cachedSongs: StateFlow<List<Song>> = whileWatched(viewModelScope, everyMs = 1000) { completeSongs() }

    private suspend fun completeSongs(): List<Song> {
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val cachedIds = playerCache.keys.toSet()
        val downloadedIds = downloadCache.keys.toSet()
        val pureCacheIds = cachedIds.subtract(downloadedIds)

        val songs = if (pureCacheIds.isNotEmpty()) {
            database.getSongsByIds(pureCacheIds.toList())
        } else {
            emptyList()
        }

        val completeSongs = songs.filter {
            val contentLength = it.format?.contentLength
            contentLength != null && playerCache.isCached(it.song.id, 0, contentLength)
        }

        if (completeSongs.isNotEmpty()) {
            database.query {
                completeSongs.forEach {
                    if (it.song.dateDownload == null) {
                        update(it.song.copy(dateDownload = LocalDateTime.now()))
                    }
                }
            }
        }

        return completeSongs
            .filter { it.song.dateDownload != null }
            .sortedByDescending { it.song.dateDownload }
            .filterExplicit(hideExplicit)
            .filterVideoSongs(hideVideoSongs)
    }

    fun removeSongFromCache(songId: String) {
        playerCache.removeResource(songId)
    }
}
