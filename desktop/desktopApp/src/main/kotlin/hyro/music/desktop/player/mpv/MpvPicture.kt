package hyro.music.desktop.player.mpv

import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.PointerByReference
import hyro.music.desktop.player.video.Frames
import hyro.music.desktop.player.video.PicturePlayer
import hyro.music.desktop.player.video.PicturePlayer.Failure
import hyro.music.desktop.player.video.PicturePlayer.Progress
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.ImageInfo
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.math.roundToInt

/**
 * A second, silent mpv that only makes pictures. mpv draws each one into memory, so Compose can
 * show it like any other picture, under menus and with round corners.
 *
 * Three threads: [commands] talks to mpv, so a slow answer never holds up the window; one hears its
 * events; one draws. mpv asks that the drawing thread does nothing else.
 */
class MpvPicture private constructor(private val mpv: MpvLibrary, private val handle: Pointer, private val context: Pointer) : PicturePlayer {
    @Volatile override var listener: PicturePlayer.Listener? = null
    override val frames = Frames()

    private val commands = Executors.newSingleThreadExecutor { Thread(it, "MpvPictureCommands").apply { isDaemon = true } }
    @Volatile private var running = true

    /** Counts what was asked for; news about an earlier picture is dropped. */
    private val wanted = AtomicInteger()

    /** The file mpv is on, by [wanted]'s count, or 0 for none. */
    @Volatile private var opened = 0
    @Volatile private var firstFrameDue = 0

    /** The file mpv has begun with, though it may not be open yet. */
    @Volatile private var started = 0

    @Volatile private var positionMs = 0L
    @Volatile private var durationMs = 0L
    @Volatile private var bufferedMs = 0L
    @Volatile private var seeking = false
    @Volatile private var starved = false
    @Volatile private var ended = false
    @Volatile private var videoWidth = 0
    @Volatile private var videoHeight = 0

    private val events = thread(isDaemon = true, name = "MpvPictureEvents") { listen() }
    private val drawing = thread(isDaemon = true, name = "MpvPictureFrames") { draw() }

    override fun progress() = Progress(
        positionMs, durationMs, bufferedMs,
        ready = opened != 0 && opened == wanted.get() && firstFrameDue == 0 && !seeking && !starved,
        ended = ended,
    )

    override fun load(url: String, userAgent: String, startMs: Long, playing: Boolean) {
        val ticket = wanted.incrementAndGet()
        frames.clear()
        ended = false
        starved = false
        positionMs = startMs
        bufferedMs = 0
        command {
            if (ticket != wanted.get()) return@command
            set("user-agent", userAgent)
            set("start", (startMs.coerceAtLeast(0) / 1000.0).toString())
            set("speed", "1")
            set("pause", if (playing) "no" else "yes")
            mpv.mpv_command(handle, arrayOf("loadfile", url, "replace", null))
        }
    }

    override fun setPlaying(playing: Boolean) = command { set("pause", if (playing) "no" else "yes") }

    override fun setSpeed(speed: Float) = command { set("speed", speed.toString()) }

    override fun seekTo(ms: Long) {
        // Until mpv says otherwise: it hears about the jump a moment later.
        seeking = true
        ended = false
        command {
            if (mpv.mpv_command(handle, arrayOf("seek", (ms.coerceAtLeast(0) / 1000.0).toString(), "absolute", "exact", null)) < 0) seeking = false
        }
    }

    override fun stop() {
        wanted.incrementAndGet()
        frames.clear()
        command { mpv.mpv_command(handle, arrayOf("stop", null)) }
    }

    override fun release() {
        if (!running) return
        wanted.incrementAndGet()
        listener = null
        commands.shutdownNow()
        commands.awaitTermination(1, TimeUnit.SECONDS)
        // The picture has to be let go of before mpv itself is, and by nobody still using it.
        running = false
        mpv.mpv_wakeup(handle)
        drawing.join(2_000)
        events.join(2_000)
        if (drawing.isAlive || events.isAlive) return
        mpv.mpv_render_context_free(context)
        mpv.mpv_terminate_destroy(handle)
        frames.clear()
    }

    private fun command(work: () -> Unit) {
        if (running && !commands.isShutdown) commands.execute { if (running) work() }
    }

    private fun set(name: String, value: String) = mpv.mpv_set_property_string(handle, name, value)

    private fun listen() {
        while (running) {
            val event = MpvLibrary.mpv_event(mpv.mpv_wait_event(handle, 0.25) ?: continue)
            when (event.event_id) {
                MpvLibrary.MPV_EVENT_SHUTDOWN -> return
                MpvLibrary.MPV_EVENT_START_FILE -> {
                    started = wanted.get()
                    firstFrameDue = started
                    seeking = false
                }
                MpvLibrary.MPV_EVENT_FILE_LOADED -> opened = started
                MpvLibrary.MPV_EVENT_PLAYBACK_RESTART -> seeking = false
                MpvLibrary.MPV_EVENT_END_FILE -> {
                    val end = event.data?.let { MpvLibrary.mpv_event_end_file(it) }
                    opened = 0
                    if (end?.reason == MpvLibrary.MPV_END_FILE_REASON_ERROR && started == wanted.get()) {
                        listener?.onFailed(if (end.error == MpvLibrary.MPV_ERROR_LOADING_FAILED) Failure.UNREACHABLE else Failure.UNPLAYABLE)
                    }
                }
                MpvLibrary.MPV_EVENT_PROPERTY_CHANGE -> event.data?.let { hear(MpvLibrary.mpv_event_property(it)) }
            }
        }
    }

    private fun hear(property: MpvLibrary.mpv_event_property) {
        val data = property.data
        if (data == null) {
            // No longer known. mpv only tells what changed, so a next video of the same size says nothing.
            if (property.name == "dwidth") videoWidth = 0
            return
        }
        when (property.name) {
            "time-pos" -> positionMs = (data.getDouble(0) * 1000).toLong()
            "duration" -> durationMs = (data.getDouble(0) * 1000).toLong()
            "demuxer-cache-time" -> bufferedMs = (data.getDouble(0) * 1000).toLong()
            "seeking" -> seeking = data.getInt(0) == 1
            "paused-for-cache" -> starved = data.getInt(0) == 1
            "eof-reached" -> ended = data.getInt(0) == 1
            "dwidth" -> videoWidth = data.getLong(0).toInt()
            "dheight" -> videoHeight = data.getLong(0).toInt()
        }
    }

    private fun draw() {
        var bitmap: Bitmap? = null
        val params = Memory(16L * 5).apply { clear() }
        val size = Memory(8)
        val format = Memory(8).apply { setString(0, "bgr0") }
        val stride = Memory(8)
        params.param(0, MpvLibrary.MPV_RENDER_PARAM_SW_SIZE, size)
        params.param(1, MpvLibrary.MPV_RENDER_PARAM_SW_FORMAT, format)
        params.param(2, MpvLibrary.MPV_RENDER_PARAM_SW_STRIDE, stride)
        // Drawn before the news arrived that its file is open. A paused video sends no other, so it is drawn again.
        var early = 0
        while (running) {
            val isNew = mpv.mpv_render_context_update(context) and MpvLibrary.MPV_RENDER_UPDATE_FRAME != 0L
            if (!isNew && !(early != 0 && early == opened && early == wanted.get() && videoWidth > 0)) {
                Thread.sleep(if (opened == 0) 25 else 4)
                continue
            }
            val ticket = wanted.get()
            val (width, height) = frameSize(videoWidth, videoHeight, frames.wantedWidth)
            if (bitmap == null || bitmap.width != width || bitmap.height != height) {
                bitmap?.close()
                bitmap = Bitmap().apply { allocPixels(ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.OPAQUE)) }
                size.setInt(0, width)
                size.setInt(4, height)
                stride.setLong(0, bitmap.rowBytes.toLong())
            }
            val pixels = bitmap.peekPixels()?.addr ?: continue
            params.param(3, MpvLibrary.MPV_RENDER_PARAM_SW_POINTER, Pointer(pixels))
            // Waits for the frame's moment, then draws it.
            val drawn = mpv.mpv_render_context_render(context, params) >= 0
            // A frame of the file before, or the empty one between two files.
            val isEarly = opened == 0 || videoWidth <= 0
            early = if (isEarly && started == ticket) ticket else 0
            if (!drawn || isEarly || opened != ticket || ticket != wanted.get()) continue
            bitmap.notifyPixelsChanged()
            frames.publish(bitmap)
            if (firstFrameDue == ticket) {
                firstFrameDue = 0
                listener?.onFirstFrame()
            }
        }
        bitmap?.close()
    }

    companion object {
        /** Asks for files in pieces: YouTube slows some down to a crawl when asked for them whole. */
        private const val PIECE = 1 shl 20

        /** Makes the player, or null when mpv or its picture part can't be had. */
        fun create(library: MpvLibrary? = findLibrary()): MpvPicture? {
            val mpv = library ?: return null
            val handle = mpv.mpv_create() ?: return null
            val options = mapOf(
                "vo" to "libmpv", "ao" to "null", "aid" to "no", "sid" to "no",
                "config" to "no", "terminal" to "no", "ytdl" to "no", "load-scripts" to "no", "osd-level" to "0",
                "hwdec" to "auto-copy",
                // The last picture stays, so the sound going back can start it again.
                "keep-open" to "yes",
                // About 20 seconds ahead at most, so a skipped song wastes little data.
                "cache" to "yes", "cache-secs" to "20", "demuxer-readahead-secs" to "20",
                "demuxer-max-bytes" to "${32 shl 20}", "demuxer-max-back-bytes" to "${16 shl 20}",
                "stream-lavf-o" to "request_size=$PIECE",
            )
            val ready = options.all { (name, value) -> mpv.mpv_set_option_string(handle, name, value) >= 0 } && mpv.mpv_initialize(handle) >= 0
            val context = if (ready) makeContext(mpv, handle) else null
            if (context == null) {
                mpv.mpv_terminate_destroy(handle)
                return null
            }
            listOf("time-pos", "duration", "demuxer-cache-time").forEach { mpv.mpv_observe_property(handle, 0, it, MpvLibrary.MPV_FORMAT_DOUBLE) }
            listOf("seeking", "paused-for-cache", "eof-reached").forEach { mpv.mpv_observe_property(handle, 0, it, MpvLibrary.MPV_FORMAT_FLAG) }
            listOf("dwidth", "dheight").forEach { mpv.mpv_observe_property(handle, 0, it, MpvLibrary.MPV_FORMAT_INT64) }
            return MpvPicture(mpv, handle, context)
        }

        private fun makeContext(mpv: MpvLibrary, handle: Pointer): Pointer? {
            val api = Memory(8).apply { setString(0, "sw") }
            val params = Memory(32).apply { clear(); param(0, MpvLibrary.MPV_RENDER_PARAM_API_TYPE, api) }
            val made = PointerByReference()
            return if (mpv.mpv_render_context_create(made, handle, params) >= 0) made.value else null
        }

        /** The sound's player has already found the library, and told JNA where it is. */
        private fun findLibrary() = listOf("libmpv-2", "mpv-2").firstNotNullOfOrNull { runCatching { Native.load(it, MpvLibrary::class.java) }.getOrNull() }
    }
}

/** An entry of mpv's (int type, void *data) lists on a 64-bit PC. */
private fun Memory.param(index: Int, type: Int, data: Pointer) {
    setInt(index * 16L, type)
    setPointer(index * 16L + 8, data)
}

/** Never larger than the video or than where it shows. Widths in steps of 16, which mpv draws fastest. */
internal fun frameSize(videoWidth: Int, videoHeight: Int, wantedWidth: Int): Pair<Int, Int> {
    if (videoWidth <= 0 || videoHeight <= 0) return 16 to 16
    val width = if (wantedWidth in 1 until videoWidth) minOf((wantedWidth + 15) / 16 * 16, videoWidth) else videoWidth
    val stepped = (width / 16 * 16).coerceAtLeast(16)
    return stepped to (stepped.toFloat() * videoHeight / videoWidth).roundToInt().coerceAtLeast(2)
}
