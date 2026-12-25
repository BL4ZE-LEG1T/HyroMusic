package hyro.music.bish4l.app.updater

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.core.content.FileProvider
import hyro.music.bish4l.BuildConfig
import hyro.music.bish4l.R
import hyro.music.bish4l.utils.ErrorReporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

/** Downloads the update [UpdateManager] found and hands it to Android's installer. */
object ApkUpdater {
    sealed interface State {
        data object Idle : State
        data class Downloading(val versionCode: Int, val done: Long, val total: Long) : State
        data class Ready(val versionCode: Int, val file: File) : State
        data class Failed(val versionCode: Int, @StringRes val message: Int, val canRetry: Boolean) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    /** Not tied to a screen: closing the pop-up or turning the phone keeps the download going. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var work: Job? = null
    private var waitingForPermission = false

    private val http by lazy {
        OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()
    }

    /** Test builds can be pointed at a server on the phone itself, through a file with its port. */
    fun source(context: Context): UpdateSource {
        val port = if (BuildConfig.DEBUG) {
            runCatching { File(context.filesDir, "update-test-port.txt").readText().trim().toInt() }.getOrNull()
        } else {
            null
        }
        return if (port != null) UpdateSource.onThisPhone(port) else UpdateSource.GitHub
    }

    private fun download(context: Context) = UpdateDownload(source(context), File(context.cacheDir, "updates"), http)

    /** Only builds that ask for the install permission can; the others open the website. */
    fun possible(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty().contains(Manifest.permission.REQUEST_INSTALL_PACKAGES)
    }.getOrDefault(false)

    /** The file of a release for this phone; blank when this build can't install it and the website has to do. */
    fun apkFor(context: Context, universal: String, arm64: String): String {
        val source = source(context)
        // A test build is another app to Android than the released one.
        if (!possible(context) || (BuildConfig.DEBUG && source === UpdateSource.GitHub)) return ""
        return source.apkFor(Build.SUPPORTED_ABIS.toList(), universal, arm64).orEmpty()
    }

    /** After looking for updates: picks up a file downloaded before a restart and deletes old ones. */
    fun found(context: Context, versionCode: Int?) {
        if (_state.value is State.Downloading) return
        val download = download(context)
        download.tidy(versionCode)
        val file = versionCode?.let(download::finished)
        _state.value = if (file != null) State.Ready(versionCode, file) else State.Idle
    }

    fun start(context: Context, update: UpdateState.UpdateAvailable) {
        if (_state.value is State.Downloading) return
        val app = context.applicationContext
        val version = update.versionCode
        _state.value = State.Downloading(version, 0, 0)
        val before = work
        work = scope.launch {
            before?.join()
            var shown = 0L
            _state.value = try {
                val file = download(app).fetch(update.apkUrl, version) { done, total ->
                    // Drawing every few kilobytes would only cost battery.
                    if (done - shown >= total / 200 || done == total || done < shown) {
                        shown = done
                        _state.value = State.Downloading(version, done, total)
                    }
                }
                if (isOurs(app, file, version)) {
                    State.Ready(version, file)
                } else {
                    file.delete()
                    State.Failed(version, R.string.update_problem_unverified, canRetry = false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: UpdateProblem) {
                State.Failed(version, e.text, e.canRetry)
            } catch (e: Exception) {
                ErrorReporter.breadcrumb("update download failed: ${e.javaClass.simpleName}")
                State.Failed(version, R.string.update_problem_space, canRetry = true)
            }
            // Hidden while downloading: now there is something to ask.
            UpdateManager.resetSessionDismissal()
        }
    }

    /** What is already here is used when it is started again. */
    fun cancel() {
        val job = work ?: return
        scope.launch {
            job.cancel()
            job.join()
            if (_state.value is State.Downloading) _state.value = State.Idle
        }
    }

    /** Android asks the listener before it installs anything. */
    fun install(context: Context) {
        val ready = _state.value as? State.Ready ?: return
        if (!ready.file.exists()) {
            // Android may empty the cache of an app when the phone is full.
            _state.value = State.Idle
            return
        }
        try {
            if (!context.packageManager.canRequestPackageInstalls()) {
                waitingForPermission = true
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                Toast.makeText(context, R.string.update_allow_install, Toast.LENGTH_LONG).show()
                return
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.FileProvider", ready.file)
            context.startActivity(
                @Suppress("DEPRECATION")
                Intent(Intent.ACTION_INSTALL_PACKAGE)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (e: ActivityNotFoundException) {
            waitingForPermission = false
            _state.value = State.Failed(ready.versionCode, R.string.update_problem_installer, canRetry = false)
        }
    }

    /** Back from the settings page where installing is allowed. */
    fun onResume(context: Context) {
        if (!waitingForPermission) return
        waitingForPermission = false
        if (context.packageManager.canRequestPackageInstalls()) install(context)
    }

    /**
     * This app, not older than announced, signed with the same key. Android checks the key again
     * itself; this only says so before the listener gets as far as the installer.
     */
    private fun isOurs(context: Context, file: File, versionCode: Int): Boolean {
        val packages = context.packageManager
        val flag = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else @Suppress("DEPRECATION") PackageManager.GET_SIGNATURES
        val update = packages.getPackageArchiveInfo(file.path, flag) ?: return false
        @Suppress("DEPRECATION")
        if (update.packageName != context.packageName || update.versionCode < versionCode) return false
        val theirs = keys(update)
        // Some Android versions can't read the key of a file that isn't installed.
        return theirs.isEmpty() || theirs == keys(packages.getPackageInfo(context.packageName, flag))
    }

    private fun keys(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else @Suppress("DEPRECATION") info.signatures
        return signatures.orEmpty().map { it.toCharsString() }.toSet()
    }
}
