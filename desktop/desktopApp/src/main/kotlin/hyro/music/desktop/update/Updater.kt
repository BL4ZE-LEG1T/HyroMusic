package hyro.music.desktop.update

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import hyro.music.desktop.data.LibraryStore
import hyro.music.desktop.data.Track
import hyro.music.desktop.player.PlayerController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** What was playing when the app closed for an update. */
@Serializable
data class SavedQueue(val tracks: List<Track>, val index: Int, val positionMs: Long)

/** Looks for new versions, downloads them while music plays, and hands them to [UpdateInstaller]. */
class Updater(
    dir: File,
    /** The installed version; null in a development run, which can look for updates but not install them. */
    val current: Version?,
    private val store: LibraryStore,
    private val player: PlayerController,
    private val scope: CoroutineScope,
    val source: UpdateSource = UpdateSource.choose(dir),
    private val folder: File = File(dir, "updates"),
    private val download: UpdateDownload = UpdateDownload(source, folder),
    private val installer: UpdateInstaller = UpdateInstaller(folder, UpdateInstaller.installedApp()),
    private val note: (String) -> Unit = {},
) {
    sealed interface State {
        data object Idle : State
        data object Checking : State
        data object UpToDate : State
        data class Available(val update: Update) : State
        data class Downloading(val update: Update) : State
        data class Ready(val update: Update) : State
        data class Installing(val update: Update) : State
        /** [update] is null when even looking for one failed. */
        data class Failed(val message: String, val update: Update?, val canRetry: Boolean) : State
    }

    var state by mutableStateOf<State>(State.Idle)
        private set

    /** 0 to 1 while downloading. */
    var progress by mutableFloatStateOf(0f)
        private set

    /** Opens the update window. */
    var onShow: () -> Unit = {}
    var say: (String) -> Unit = {}

    /** Saves everything and closes the app. */
    var onRestart: () -> Unit = {}

    private var work: Job? = null
    private var ready: Pair<File, String>? = null
    private val queueFile = File(dir, "queue-after-update.json")

    val busy: Boolean get() = state is State.Checking || state is State.Downloading || state is State.Installing

    /** Whether the update window has something to say or ask. */
    val hasNews: Boolean get() = state is State.Available || state is State.Ready || state is State.Failed

    /** Reports how an update went, then looks for new versions now and once a day. */
    fun start() {
        restoreQueue()
        scope.launch {
            when (val outcome = withContext(Dispatchers.IO) { installer.finish(current) }) {
                is UpdateOutcome.Done -> { note("updated to ${outcome.version}"); say("Hyro Music is now version ${outcome.version}") }
                is UpdateOutcome.Failed -> {
                    note("update to ${outcome.version} failed, ${outcome.detail}")
                    // Kept on screen; the next look for updates comes with the next start or tomorrow.
                    state = State.Failed("${outcome.message} Version $current is still installed and works as before.", null, canRetry = true)
                    onShow()
                    delay(Day)
                }
                null -> if (current != null) withContext(Dispatchers.IO) { installer.tidy(current) }
            }
            // Out of the way of the first page loading.
            delay(5_000)
            while (isActive) {
                if (current != null && store.settings.checkUpdates && !busy && state !is State.Ready) look(asked = false)
                delay(Day)
            }
        }
    }

    /** "Check for updates": says something whatever the answer is. */
    fun check() {
        if (busy) return
        work = scope.launch { look(asked = true) }
    }

    private suspend fun look(asked: Boolean) {
        val before = state
        state = State.Checking
        try {
            val update = download.latest()
            val installed = current ?: Version(0, 0, 0)
            state = when {
                update == null || update.version <= installed -> State.UpToDate
                !asked && store.settings.skippedUpdate == update.version.toString() -> State.Idle
                else -> State.Available(update)
            }
            if (state is State.Available) onShow()
        } catch (e: UpdateProblem) {
            note("check failed: ${e.detail}")
            // Nobody asked, so a missing connection at startup stays quiet.
            state = if (asked) State.Failed(e.message.orEmpty(), null, e.canRetry) else before
        } catch (e: CancellationException) {
            state = State.Idle
            throw e
        } catch (e: Exception) {
            note("check failed: ${e.javaClass.simpleName}")
            state = if (asked) State.Failed("Couldn't check for updates. Try again later.", null, true) else before
        }
    }

    fun downloadNow() {
        val update = when (val s = state) {
            is State.Available -> s.update
            is State.Failed -> s.update
            else -> null
        } ?: return
        if (!installer.possible) {
            state = State.Failed("This copy of Hyro Music can't update itself.", update, canRetry = false)
            return
        }
        progress = 0f
        state = State.Downloading(update)
        work = scope.launch {
            try {
                val sum = download.checksum(update)
                val file = download.fetch(update, sum) { done -> progress = (done.toFloat() / update.size).coerceIn(0f, 1f) }
                ready = file to sum
                state = State.Ready(update)
                onShow()
            } catch (e: UpdateProblem) {
                fail(update, e.message.orEmpty(), e.detail, e.canRetry)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(update, "The update couldn't be saved on this PC. Check that there is enough free space.", e.javaClass.simpleName, true)
            }
        }
    }

    private fun fail(update: Update, message: String, detail: String, canRetry: Boolean) {
        note("download of ${update.version} failed: $detail")
        state = State.Failed(message, update, canRetry)
        onShow()
    }

    /** Stops the download. What is already here is used when it is started again. */
    fun cancel() {
        val update = (state as? State.Downloading)?.update ?: return
        work?.cancel()
        state = State.Available(update)
    }

    fun retry() {
        val failed = state as? State.Failed ?: return
        if (failed.update != null) downloadNow() else check()
    }

    fun skip() {
        val update = (state as? State.Available)?.update ?: return
        store.updateSettings { it.copy(skippedUpdate = update.version.toString()) }
        state = State.Idle
        say("Version ${update.version} skipped")
    }

    /** Closes the app, installs and opens it again. */
    fun restartAndUpdate() {
        val update = (state as? State.Ready)?.update ?: return
        val (file, sum) = ready ?: return
        val from = current ?: return
        state = State.Installing(update)
        scope.launch {
            try {
                saveQueue()
                installer.start(from, update, file, sum)
                note("installing ${update.version} over $from")
                onRestart()
            } catch (e: UpdateProblem) {
                queueFile.delete()
                fail(update, e.message.orEmpty(), e.detail, e.canRetry)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                queueFile.delete()
                fail(update, "The update couldn't be started.", e.javaClass.simpleName, true)
            }
        }
    }

    private suspend fun saveQueue() {
        val queue = player.queue
        if (queue.index < 0) return
        // A song that was never started again keeps the place it was restored to.
        val saved = SavedQueue(queue.entries.map { it.track }, queue.index, player.toSongTime(player.resumeAt ?: player.engine.positionMs.value))
        withContext(Dispatchers.IO) { queueFile.writeText(json.encodeToString(SavedQueue.serializer(), saved)) }
    }

    private fun restoreQueue() {
        if (!queueFile.exists()) return
        val saved = runCatching { json.decodeFromString(SavedQueue.serializer(), queueFile.readText()) }.getOrNull()
        queueFile.delete()
        if (saved != null) player.restore(saved.tracks, saved.index, saved.positionMs)
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        const val Day = 24L * 60 * 60 * 1000
    }
}
