package hyro.music.bish4l.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import hyro.music.bish4l.LocalPlayerConnection
import hyro.music.bish4l.db.entities.LyricsEntity
import kotlinx.coroutines.delay

/** Lets the change to a new song, or the closing of the lyrics, finish first. */
private const val PREPARE_LYRICS_AFTER_MS = 1200L

/** Whether [lyrics] are the ones of [songId] and have words to show. */
internal fun canPrepareLyrics(songId: String?, lyrics: LyricsEntity?): Boolean =
    songId != null && lyrics != null && lyrics.id == songId &&
        lyrics.lyrics.isNotBlank() && lyrics.lyrics != LyricsEntity.LYRICS_NOT_FOUND

/**
 * True when the lyrics page should be built out of sight. Building it takes several frames, so
 * doing that after the tap makes the opening stutter; built beforehand, it only has to appear.
 *
 * It turns false when the lyrics close, so that every opening gets a fresh page.
 */
@Composable
internal fun rememberLyricsPrepared(songId: String?, lyricsOpen: Boolean, playerOpen: Boolean): Boolean {
    val playerConnection = LocalPlayerConnection.current ?: return false
    val lyrics by playerConnection.currentLyrics.collectAsState()
    val possible = canPrepareLyrics(songId, lyrics)
    var prepared by remember { mutableStateOf(false) }
    LaunchedEffect(songId, lyricsOpen, playerOpen, possible) {
        if (lyricsOpen) return@LaunchedEffect
        prepared = false
        if (!playerOpen || !possible) return@LaunchedEffect
        delay(PREPARE_LYRICS_AFTER_MS)
        prepared = true
    }
    return prepared
}
