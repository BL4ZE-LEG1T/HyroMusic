package hyro.music.desktop.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** Written before the app closes, so the next start knows an update was under way. */
@Serializable
data class PendingUpdate(val from: String, val to: String, val file: String)

/** How the last update went, found at the next start. */
sealed interface UpdateOutcome {
    data class Done(val version: String) : UpdateOutcome
    data class Failed(val version: String, val message: String, val detail: String) : UpdateOutcome
}

/**
 * Installs an update after the app has closed. The app can't replace itself while it runs, so a small
 * PowerShell script outside the install folder waits for it, checks the file once more, runs the
 * Windows installer and opens the app again, whether that worked or not.
 */
class UpdateInstaller(private val folder: File, private val exe: File?) {
    private val pendingFile = File(folder, "pending.json")
    private val resultFile = File(folder, "result.txt")
    private val startedFile = File(folder, "started.txt")
    private val script = File(folder, "install-update.ps1")
    val installerLog = File(folder, "installer.log")

    /** False in a development run and off Windows, where there is no installed app to replace. */
    val possible: Boolean get() = exe?.isFile == true

    /** Starts the script and returns once it is really running; the app must close right after. */
    suspend fun start(from: Version, update: Update, msi: File, sha256: String) = withContext(Dispatchers.IO) {
        val exe = exe ?: throw UpdateProblem("This copy of Hyro Music can't update itself.", "no installed app", canRetry = false)
        resultFile.delete()
        startedFile.delete()
        val code = UpdateInstaller::class.java.getResourceAsStream("/install-update.ps1")?.use { it.readBytes() }
            ?: throw UpdateProblem("The update couldn't be started.", "install-update.ps1 is missing")
        script.writeBytes(code)
        pendingFile.writeText(Json.encodeToString(PendingUpdate.serializer(), PendingUpdate(from.toString(), update.version.toString(), msi.name)))
        val builder = ProcessBuilder(
            powershell(), "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-File", script.path,
            "-Msi", msi.path, "-Sha256", sha256, "-Exe", exe.path, "-Folder", folder.path, "-Website", UpdateSource.Website,
        )
        // The launcher marks its own processes with this; the reopened app must not inherit it.
        builder.environment().keys.removeAll { it.startsWith("_JPACKAGE") }
        val process = try {
            builder.directory(folder).redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectErrorStream(true).start()
        } catch (e: java.io.IOException) {
            pendingFile.delete()
            throw UpdateProblem("Windows didn't let the updater start.", "script: ${e.javaClass.simpleName}")
        }
        val running = withTimeoutOrNull(20_000) {
            while (!startedFile.exists() && process.isAlive) delay(50)
            startedFile.exists()
        }
        if (running != true) {
            process.destroy()
            pendingFile.delete()
            throw UpdateProblem("Windows didn't let the updater start.", "script did not start")
        }
    }

    /** Called at every start. Says how an update went, and clears away what it left behind. */
    fun finish(current: Version?): UpdateOutcome? {
        val pending = runCatching { Json.decodeFromString(PendingUpdate.serializer(), pendingFile.readText()) }.getOrNull()
        val result = runCatching { resultFile.readText().trim() }.getOrDefault("")
        listOf(pendingFile, resultFile, startedFile, script).forEach { it.delete() }
        if (pending == null) return null
        if (current != null && current == Version.of(pending.to)) {
            folder.listFiles { f -> f.extension in setOf("msi", "part", "log") }?.forEach { it.delete() }
            return UpdateOutcome.Done(pending.to)
        }
        if (result == "checksum") File(folder, File(pending.file).name).delete()
        return UpdateOutcome.Failed(pending.to, explain(result), "result: ${result.ifEmpty { "none" }}")
    }

    /** Removes downloads for versions that are already installed or older. */
    fun tidy(current: Version) {
        folder.listFiles { f -> f.extension in setOf("msi", "part") }?.forEach { file ->
            val version = Version.of(file.name.removePrefix("HyroMusic-").substringBefore('-'))
            if (version == null || version <= current) file.delete()
        }
    }

    private fun powershell(): String =
        File(System.getenv("SystemRoot") ?: "C:\\Windows", "System32\\WindowsPowerShell\\v1.0\\powershell.exe").path

    companion object {
        /** The installed launcher; null when the app runs from Gradle. */
        fun installedApp(): File? = System.getProperty("jpackage.app-path")?.let(::File)?.takeIf { it.extension.equals("exe", true) }

        internal fun explain(result: String): String = when (result) {
            "checksum" -> "The installer had changed since it was downloaded, so it wasn't used."
            "running" -> "Hyro Music was still open, so the update didn't start."
            "1602" -> "The update was cancelled."
            "1618" -> "Windows was busy installing something else."
            "1625", "1643" -> "This PC's settings don't allow installing apps."
            "1601", "1612", "1619", "1620" -> "Windows couldn't open the installer."
            else -> "Windows couldn't finish the update."
        }
    }
}
