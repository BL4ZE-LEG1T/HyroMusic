package hyro.music.desktop.player.mpv

import com.sun.jna.Library
import com.sun.jna.Pointer
import com.sun.jna.Structure

@Suppress("ClassName")
interface MpvLibrary : Library {
    companion object {
        const val MPV_EVENT_NONE = 0
        const val MPV_EVENT_SHUTDOWN = 1
        const val MPV_EVENT_LOG_MESSAGE = 2
        const val MPV_EVENT_GET_PROPERTY_REPLY = 3
        const val MPV_EVENT_SET_PROPERTY_REPLY = 4
        const val MPV_EVENT_COMMAND_REPLY = 5
        const val MPV_EVENT_START_FILE = 6
        const val MPV_EVENT_END_FILE = 7
        const val MPV_EVENT_FILE_LOADED = 8
        const val MPV_EVENT_IDLE = 11
        const val MPV_EVENT_PAUSE = 12
        const val MPV_EVENT_UNPAUSE = 13
        const val MPV_EVENT_TICK = 14
        const val MPV_EVENT_PLAYBACK_RESTART = 21
        const val MPV_EVENT_PROPERTY_CHANGE = 22

        const val MPV_FORMAT_NONE = 0
        const val MPV_FORMAT_STRING = 1
        const val MPV_FORMAT_OSD_STRING = 2
        const val MPV_FORMAT_FLAG = 3
        const val MPV_FORMAT_INT64 = 4
        const val MPV_FORMAT_DOUBLE = 5
        const val MPV_FORMAT_NODE = 6

        const val MPV_END_FILE_REASON_EOF = 0
        const val MPV_END_FILE_REASON_STOP = 2
        const val MPV_END_FILE_REASON_QUIT = 3
        const val MPV_END_FILE_REASON_ERROR = 4
        const val MPV_END_FILE_REASON_REDIRECT = 5

        const val MPV_ERROR_LOADING_FAILED = -13

        const val MPV_RENDER_PARAM_API_TYPE = 1
        const val MPV_RENDER_PARAM_SW_SIZE = 17
        const val MPV_RENDER_PARAM_SW_FORMAT = 18
        const val MPV_RENDER_PARAM_SW_STRIDE = 19
        const val MPV_RENDER_PARAM_SW_POINTER = 20
        const val MPV_RENDER_UPDATE_FRAME = 1L
    }

    class mpv_event : Structure {
        @JvmField var event_id: Int = 0
        @JvmField var error: Int = 0
        @JvmField var reply_userdata: Long = 0L
        @JvmField var data: Pointer? = null

        constructor() : super()
        constructor(p: Pointer?) : super(p) {
            if (p != null) read()
        }

        override fun getFieldOrder(): List<String> =
            listOf("event_id", "error", "reply_userdata", "data")
    }

    class mpv_event_property : Structure {
        @JvmField var name: String? = null
        @JvmField var format: Int = 0
        @JvmField var data: Pointer? = null

        constructor() : super()
        constructor(p: Pointer?) : super(p) {
            if (p != null) read()
        }

        override fun getFieldOrder(): List<String> =
            listOf("name", "format", "data")
    }

    class mpv_event_end_file : Structure {
        @JvmField var reason: Int = 0
        @JvmField var error: Int = 0
        @JvmField var playlist_entry_id: Long = 0L
        @JvmField var playlist_insert_id: Long = 0L
        @JvmField var playlist_insert_num_entries: Int = 0

        constructor() : super()
        constructor(p: Pointer?) : super(p) {
            if (p != null) read()
        }

        override fun getFieldOrder(): List<String> =
            listOf("reason", "error", "playlist_entry_id", "playlist_insert_id", "playlist_insert_num_entries")
    }

    fun mpv_create(): Pointer?
    fun mpv_initialize(ctx: Pointer): Int
    fun mpv_command(ctx: Pointer, args: Array<String?>): Int
    fun mpv_command_string(ctx: Pointer, args: String): Int
    fun mpv_set_option_string(ctx: Pointer, name: String, data: String): Int
    fun mpv_set_property_string(ctx: Pointer, name: String, data: String): Int
    fun mpv_get_property_string(ctx: Pointer, name: String): Pointer?
    fun mpv_observe_property(ctx: Pointer, reply_userdata: Long, name: String, format: Int): Int
    fun mpv_wait_event(ctx: Pointer, timeout: Double): Pointer?
    fun mpv_wakeup(ctx: Pointer)

    /** [params] is a zero-ended list of (int type, pointer data). */
    fun mpv_render_context_create(res: com.sun.jna.ptr.PointerByReference, ctx: Pointer, params: Pointer): Int
    fun mpv_render_context_update(ctx: Pointer): Long
    fun mpv_render_context_render(ctx: Pointer, params: Pointer): Int
    fun mpv_render_context_free(ctx: Pointer)

    fun mpv_free(data: Pointer)
    fun mpv_terminate_destroy(ctx: Pointer)
    fun mpv_destroy(ctx: Pointer)
}
