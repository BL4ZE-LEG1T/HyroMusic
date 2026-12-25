package hyro.music.desktop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.nio.channels.FileLock
import java.nio.file.StandardWatchEventKinds.ENTRY_CREATE
import java.nio.file.StandardWatchEventKinds.ENTRY_MODIFY

/** Lets one copy of the app run per data folder. A second one brings the first to the front and stops. */
class OnlyCopy(private val dir: File) {
    private val signal = File(dir, "show-window")

    // Held until the app ends; Windows lets go of it by itself, also after a crash.
    private var lock: FileLock? = null
    val isFirst: Boolean

    init {
        dir.mkdirs()
        // When locking doesn't work at all, the app still has to start.
        isFirst = runCatching {
            val channel = RandomAccessFile(File(dir, "running.lock"), "rw").channel
            lock = try { channel.tryLock() } catch (_: java.nio.channels.OverlappingFileLockException) { null }
            (lock != null).also { if (!it) channel.close() }
        }.getOrDefault(true)
    }

    fun showFirst() {
        runCatching { signal.writeText("show") }
    }

    /** Runs [show] whenever another copy was started. */
    suspend fun onShow(show: () -> Unit) {
        signal.delete()
        val watcher = runCatching { dir.toPath().fileSystem.newWatchService().also { dir.toPath().register(it, ENTRY_CREATE, ENTRY_MODIFY) } }.getOrNull() ?: return
        watcher.use {
            while (true) {
                val asked = withContext(Dispatchers.IO) {
                    runInterruptible { val key = watcher.take(); key.pollEvents(); key.reset() }
                    signal.exists() && signal.delete()
                }
                if (asked) show()
            }
        }
    }
}
