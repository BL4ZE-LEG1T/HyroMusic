

package hyro.music.bish4l.models

import java.io.Serializable

data class PersistPlayerState(
    val playWhenReady: Boolean,
    val repeatMode: Int,
    val shuffleModeEnabled: Boolean,
    val volume: Float,
    val currentPosition: Long,
    val currentMediaItemIndex: Int,
    val playbackState: Int,
    val timestamp: Long = System.currentTimeMillis()
) : Serializable {
    private companion object {
        /** As in 1.1.0 and older, where it was never set: another value loses the saved queue at an update. */
        private const val serialVersionUID = 5448759154403050744L
    }
}
