package hyro.music.desktop.player.video

import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue

/** Plays a video's picture and never makes a sound. A test puts a stand-in here. */
interface PicturePlayer {
    /** What happened to the picture that was asked for last. May come from any thread. */
    interface Listener {
        fun onFirstFrame()
        fun onFailed(failure: Failure)
    }

    enum class Failure { UNREACHABLE, UNPLAYABLE }

    /** Where the picture is, as last heard. */
    data class Progress(
        val positionMs: Long = 0,
        val durationMs: Long = 0,
        val bufferedMs: Long = 0,
        /** False while it is opening, jumping or waiting for more of the file. */
        val ready: Boolean = false,
        val ended: Boolean = false,
    )

    var listener: Listener?
    val frames: Frames

    fun progress(): Progress
    fun load(url: String, userAgent: String, startMs: Long, playing: Boolean)
    fun setPlaying(playing: Boolean)
    fun setSpeed(speed: Float)
    fun seekTo(ms: Long)

    /** Lets go of the file, so nothing more is downloaded. */
    fun stop()
    fun release()
}

/** The newest frame. Written by the player's own thread and drawn by the window's. */
class Frames {
    private val lock = Any()
    private var image: Image? = null

    /** Counts frames. Reading it while drawing draws again for every new one. */
    var count by mutableLongStateOf(0L)
        private set

    private val shownAt = HashMap<Any, Int>()

    /** The widest place showing the frames, in pixels, which is as large as they are worth drawing; 0 for none. */
    @Volatile var wantedWidth = 0
        private set

    /** [place] shows the frames [width] pixels wide, or no longer with 0. */
    fun showAt(place: Any, width: Int) = synchronized(shownAt) {
        if (width > 0) shownAt[place] = width else shownAt -= place
        wantedWidth = shownAt.values.maxOrNull() ?: 0
    }

    /** Takes a copy of [bitmap]. */
    fun publish(bitmap: Bitmap) = replace(Image.makeFromBitmap(bitmap))

    fun clear() = replace(null)

    private fun replace(next: Image?) {
        // Frames are large and outside the Java heap, so each is freed as soon as it is replaced.
        synchronized(lock) {
            image?.close()
            image = next
        }
        count++
    }

    /** Draws the frame into [to]. Returns false when there is none. */
    fun draw(canvas: Canvas, to: Rect, paint: Paint? = null): Boolean = synchronized(lock) {
        val frame = image ?: return false
        canvas.drawImageRect(frame, Rect.makeWH(frame.width.toFloat(), frame.height.toFloat()), to, SamplingMode.LINEAR, paint, true)
        true
    }
}
