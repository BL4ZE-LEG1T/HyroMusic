package hyro.music.desktop.player.mpv

import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import hyro.music.desktop.player.PlayerEngine
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.RandomAccessFile
import kotlin.concurrent.thread

class MpvPlayerEngine : PlayerEngine {
    private val _isPlaying = MutableStateFlow(false)
    override val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    override val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    override val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _isBuffering = MutableStateFlow(false)
    override val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    override val error: StateFlow<String?> = _error.asStateFlow()

    private val _trackEnded = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val trackEnded: SharedFlow<Unit> = _trackEnded.asSharedFlow()

    val isDllAvailable: Boolean
        get() = mpvLib != null

    private var mpvLib: MpvLibrary? = null
    private var mpvHandle: Pointer? = null
    @Volatile private var isRunning = false

    /** The file being opened stays paused; mpv says nothing about a pause that was already on. */
    @Volatile private var startsPaused = false
    private var eventThread: Thread? = null

    init {
        initializeMpv()
    }

    private fun initializeMpv() {
        val (lib, err) = loadMpvLibrary()
        if (lib == null) {
            _error.value = err ?: "libmpv-2.dll not found."
            return
        }
        mpvLib = lib

        try {
            val handle = lib.mpv_create() ?: run {
                _error.value = "Failed to create mpv handle."
                return
            }
            mpvHandle = handle

            // Audio-only configuration
            lib.mpv_set_option_string(handle, "vid", "no")
            lib.mpv_set_option_string(handle, "ytdl", "no")
            lib.mpv_set_option_string(handle, "terminal", "no")
            lib.mpv_set_option_string(handle, "msg-level", "all=warn")
            lib.mpv_set_option_string(handle, "demuxer-max-bytes", "8388608")
            lib.mpv_set_property_string(handle, "volume", "80")

            val initResult = lib.mpv_initialize(handle)
            if (initResult < 0) {
                _error.value = "Failed to initialize mpv (code $initResult)."
                return
            }

            // Observe properties
            lib.mpv_observe_property(handle, 1L, "pause", MpvLibrary.MPV_FORMAT_FLAG)
            lib.mpv_observe_property(handle, 2L, "time-pos", MpvLibrary.MPV_FORMAT_DOUBLE)
            lib.mpv_observe_property(handle, 3L, "duration", MpvLibrary.MPV_FORMAT_DOUBLE)
            lib.mpv_observe_property(handle, 4L, "idle-active", MpvLibrary.MPV_FORMAT_FLAG)
            lib.mpv_observe_property(handle, 5L, "paused-for-cache", MpvLibrary.MPV_FORMAT_FLAG)

            isRunning = true
            eventThread = thread(isDaemon = true, name = "MpvEventLoop") {
                eventLoop()
            }
        } catch (e: Throwable) {
            _error.value = "Error initializing mpv: ${e.message}"
        }
    }

    private fun resolveCandidateDirs(): List<File> {
        val dirs = LinkedHashSet<File>()

        // 1. Packaged Compose Desktop application resources
        System.getProperty("compose.application.resources.dir")?.let { resDir ->
            dirs.add(File(resDir))
            dirs.add(File(resDir, "mpv"))
        }

        // 2. Working directory & upward scan for repository root / desktop directory
        val userDir = File(System.getProperty("user.dir") ?: ".")
        var curr: File? = userDir
        for (i in 0..5) {
            if (curr == null) break
            dirs.add(File(curr, "desktop/desktopApp/mpv"))
            dirs.add(File(curr, "desktopApp/mpv"))
            dirs.add(File(curr, "mpv"))
            dirs.add(curr)
            curr = curr.parentFile
        }

        // 3. Code source location (JAR or classes directory)
        try {
            val codeSourceLoc = MpvPlayerEngine::class.java.protectionDomain.codeSource.location
            val codeFile = File(codeSourceLoc.toURI())
            var codeParent: File? = if (codeFile.isDirectory) codeFile else codeFile.parentFile
            for (i in 0..5) {
                if (codeParent == null) break
                dirs.add(File(codeParent, "desktop/desktopApp/mpv"))
                dirs.add(File(codeParent, "desktopApp/mpv"))
                dirs.add(File(codeParent, "mpv"))
                dirs.add(File(codeParent, "app/resources"))
                dirs.add(File(codeParent, "resources"))
                dirs.add(codeParent)
                codeParent = codeParent.parentFile
            }
        } catch (_: Throwable) {
        }

        return dirs.filter { it.exists() && it.isDirectory }
    }

    private fun is64BitDll(file: File): Boolean? {
        return try {
            RandomAccessFile(file, "r").use { raf ->
                if (raf.length() < 0x40) return null
                val magic = ByteArray(2)
                raf.readFully(magic)
                if (magic[0] != 'M'.code.toByte() || magic[1] != 'Z'.code.toByte()) return null

                raf.seek(0x3C)
                val peOffset = Integer.reverseBytes(raf.readInt()).toLong() and 0xFFFFFFFFL
                if (raf.length() < peOffset + 6) return null

                raf.seek(peOffset)
                val peSig = ByteArray(4)
                raf.readFully(peSig)
                if (peSig[0] != 'P'.code.toByte() || peSig[1] != 'E'.code.toByte() || peSig[2] != 0.toByte() || peSig[3] != 0.toByte()) {
                    return null
                }

                // 2-byte machine architecture (little-endian)
                val machine = java.lang.Short.reverseBytes(raf.readShort()).toInt() and 0xFFFF
                // 0x8664 = IMAGE_FILE_MACHINE_AMD64 (x86_64)
                // 0xAA64 = IMAGE_FILE_MACHINE_ARM64
                // 0x014c = IMAGE_FILE_MACHINE_I386 (32-bit x86)
                machine == 0x8664 || machine == 0xAA64
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun loadMpvLibrary(): Pair<MpvLibrary?, String?> {
        val candidateNames = listOf("libmpv-2.dll", "mpv-2.dll", "libmpv.dll", "mpv.dll")
        val candidateDirs = resolveCandidateDirs()

        var archMismatchFile: File? = null
        var lastLoadException: Throwable? = null

        for (dir in candidateDirs) {
            for (name in candidateNames) {
                val dll = File(dir, name)
                if (dll.exists() && dll.isFile) {
                    val is64Bit = is64BitDll(dll)
                    if (is64Bit == false) {
                        archMismatchFile = dll
                        continue
                    }

                    try {
                        NativeLibrary.addSearchPath("libmpv-2", dir.absolutePath)
                        NativeLibrary.addSearchPath("mpv-2", dir.absolutePath)
                        val loaded = Native.load(dll.absolutePath, MpvLibrary::class.java)
                        return Pair(loaded, null)
                    } catch (t: Throwable) {
                        lastLoadException = t
                    }
                }
            }
        }

        if (archMismatchFile != null) {
            return Pair(
                null,
                "The libmpv DLL at '${archMismatchFile.absolutePath}' is 32-bit, but the running JVM is 64-bit (${System.getProperty("os.arch")}). Please install a 64-bit (x86_64) libmpv build."
            )
        }

        // Fallback to system PATH
        for (name in listOf("libmpv-2", "mpv-2", "libmpv", "mpv")) {
            try {
                val loaded = Native.load(name, MpvLibrary::class.java)
                return Pair(loaded, null)
            } catch (t: Throwable) {
                lastLoadException = t
            }
        }

        val checkedSummary = candidateDirs.map { File(it, "libmpv-2.dll").path }
            .take(4)
            .joinToString("\n  - ")

        val errorDetails = if (lastLoadException != null) {
            " (Load error: ${lastLoadException.message})"
        } else ""

        return Pair(
            null,
            "libmpv-2.dll not found$errorDetails.\nChecked locations:\n  - $checkedSummary\n  - System PATH\n\nRun 'powershell -ExecutionPolicy Bypass -File scripts/setup-mpv.ps1' or './gradlew setupMpv' to install it."
        )
    }

    private fun eventLoop() {
        val lib = mpvLib ?: return
        val handle = mpvHandle ?: return

        while (isRunning) {
            val eventPtr = lib.mpv_wait_event(handle, 0.05) ?: continue
            val event = MpvLibrary.mpv_event(eventPtr)

            when (event.event_id) {
                MpvLibrary.MPV_EVENT_NONE -> {}
                MpvLibrary.MPV_EVENT_SHUTDOWN -> break
                MpvLibrary.MPV_EVENT_START_FILE -> {
                    _isBuffering.value = true
                    _error.value = null
                }
                MpvLibrary.MPV_EVENT_FILE_LOADED -> {
                    _isBuffering.value = false
                    _isPlaying.value = !startsPaused
                }
                MpvLibrary.MPV_EVENT_IDLE -> {
                    _isPlaying.value = false
                    _isBuffering.value = false
                }
                MpvLibrary.MPV_EVENT_END_FILE -> {
                    _isBuffering.value = false
                    val endFileData = event.data?.let { MpvLibrary.mpv_event_end_file(it) }
                    val reason = endFileData?.reason ?: -1
                    val errCode = endFileData?.error ?: event.error

                    if (reason == MpvLibrary.MPV_END_FILE_REASON_EOF) {
                        _isPlaying.value = false
                        _isBuffering.value = false
                        _trackEnded.tryEmit(Unit)
                    } else if (reason == MpvLibrary.MPV_END_FILE_REASON_ERROR || errCode < 0) {
                        _error.value = "Playback stopped (code $errCode)"
                        _isPlaying.value = false
                    }
                }
                MpvLibrary.MPV_EVENT_PROPERTY_CHANGE -> {
                    val dataPtr = event.data
                    if (dataPtr != null && dataPtr != Pointer.NULL) {
                        val prop = MpvLibrary.mpv_event_property(dataPtr)
                        when (prop.name) {
                            "pause" -> {
                                if (prop.data != null && prop.format == MpvLibrary.MPV_FORMAT_FLAG) {
                                    val isPaused = prop.data!!.getInt(0) == 1
                                    _isPlaying.value = !isPaused
                                }
                            }
                            "time-pos" -> {
                                if (prop.data != null && prop.format == MpvLibrary.MPV_FORMAT_DOUBLE) {
                                    val posSec = prop.data!!.getDouble(0)
                                    _positionMs.value = (posSec * 1000).toLong()
                                }
                            }
                            "duration" -> {
                                if (prop.data != null && prop.format == MpvLibrary.MPV_FORMAT_DOUBLE) {
                                    val durSec = prop.data!!.getDouble(0)
                                    _durationMs.value = (durSec * 1000).toLong()
                                }
                            }
                            "idle-active" -> {
                                if (prop.data != null && prop.format == MpvLibrary.MPV_FORMAT_FLAG) {
                                    val isIdle = prop.data!!.getInt(0) == 1
                                    if (isIdle) {
                                        _isPlaying.value = false
                                        _isBuffering.value = false
                                    }
                                }
                            }
                            "paused-for-cache" -> {
                                if (prop.data != null && prop.format == MpvLibrary.MPV_FORMAT_FLAG) {
                                    _isBuffering.value = prop.data!!.getInt(0) == 1
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun play(url: String, headers: Map<String, String>, startMs: Long, paused: Boolean) {
        val lib = mpvLib
        val handle = mpvHandle
        if (lib == null || handle == null) {
            if (_error.value == null) {
                _error.value = "Player not initialized (missing libmpv-2.dll)."
            }
            return
        }

        _error.value = null
        _isBuffering.value = true
        _positionMs.value = startMs
        startsPaused = paused

        // Set User-Agent
        headers["User-Agent"]?.let { ua ->
            lib.mpv_set_property_string(handle, "user-agent", ua)
        }

        // Set http-header-fields
        val otherHeaders = headers.filterKeys { it != "User-Agent" }
        if (otherHeaders.isNotEmpty()) {
            val fields = otherHeaders.entries.joinToString(",") { "${it.key}: ${it.value}" }
            lib.mpv_set_property_string(handle, "http-header-fields", fields)
        }

        lib.mpv_set_property_string(handle, "start", if (startMs > 0) (startMs / 1000.0).toString() else "none")
        lib.mpv_command(handle, arrayOf("loadfile", url, "replace", null))
        lib.mpv_set_property_string(handle, "pause", if (paused) "yes" else "no")
    }

    override fun pause() {
        val lib = mpvLib ?: return
        val handle = mpvHandle ?: return
        lib.mpv_set_property_string(handle, "pause", "yes")
    }

    override fun resume() {
        val lib = mpvLib ?: return
        val handle = mpvHandle ?: return
        startsPaused = false
        lib.mpv_set_property_string(handle, "pause", "no")
    }

    override fun stop() {
        val lib = mpvLib ?: return
        val handle = mpvHandle ?: return
        lib.mpv_command(handle, arrayOf("stop", null))
        _isPlaying.value = false
        _isBuffering.value = false
        _positionMs.value = 0L
    }

    override fun seekTo(ms: Long) {
        val lib = mpvLib ?: return
        val handle = mpvHandle ?: return
        _positionMs.value = ms
        val sec = (ms.coerceAtLeast(0L)) / 1000.0
        lib.mpv_command(handle, arrayOf("seek", sec.toString(), "absolute", null))
    }

    override fun setVolume(volume: Int) {
        val lib = mpvLib ?: return
        val handle = mpvHandle ?: return
        val vol = volume.coerceIn(0, 100)
        lib.mpv_set_property_string(handle, "volume", vol.toString())
    }

    override fun release() {
        isRunning = false
        val lib = mpvLib
        val handle = mpvHandle
        if (lib != null && handle != null) {
            lib.mpv_command(handle, arrayOf("quit", null))
            lib.mpv_terminate_destroy(handle)
        }
        mpvHandle = null
        mpvLib = null
    }
}
