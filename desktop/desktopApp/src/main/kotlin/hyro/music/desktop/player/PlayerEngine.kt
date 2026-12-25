package hyro.music.desktop.player

import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

interface PlayerEngine {
    val isPlaying: StateFlow<Boolean>
    val positionMs: StateFlow<Long>
    val durationMs: StateFlow<Long>
    val isBuffering: StateFlow<Boolean>
    val error: StateFlow<String?>
    val trackEnded: SharedFlow<Unit>

    /** Plays from [startMs]. When [paused], it is only made ready there. */
    fun play(url: String, headers: Map<String, String> = emptyMap(), startMs: Long = 0, paused: Boolean = false)
    fun pause()
    fun resume()
    fun stop()
    fun seekTo(ms: Long)
    fun setVolume(volume: Int)
    fun release()
}
