package hyro.music.bish4l.app.updater

import android.app.Activity
import android.content.Context
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import hyro.music.bish4l.utils.ErrorReporter
import hyro.music.bish4l.utils.RemoteFlags
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Google Play in-app updates (flexible flow). Active only when Google Play installed the
 * app; GitHub/website installs keep using [UpdateManager]. Create it as an activity
 * property (the result launcher must be registered before the activity starts).
 */
class PlayInAppUpdates(private val activity: ComponentActivity) {

    private val manager: AppUpdateManager? =
        if (isInstalledFromPlay(activity)) AppUpdateManagerFactory.create(activity) else null

    private val _updateReady = MutableStateFlow(false)

    /** True when a flexible update has downloaded and needs a restart to install. */
    val updateReady: StateFlow<Boolean> = _updateReady.asStateFlow()

    private val launcher: ActivityResultLauncher<IntentSenderRequest> =
        activity.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            if (result.resultCode != Activity.RESULT_OK) {
                ErrorReporter.breadcrumb("play update: prompt dismissed (${result.resultCode})")
            }
        }

    private val installListener = InstallStateUpdatedListener { state ->
        when (state.installStatus()) {
            InstallStatus.DOWNLOADED -> _updateReady.value = true
            InstallStatus.FAILED -> ErrorReporter.problem(
                ErrorReporter.Category.OTHER,
                "play update install failed (code ${state.installErrorCode()})",
            )
            else -> Unit
        }
    }

    private var listening = false

    /** Asks Play for an update and shows the flexible prompt when one is available. */
    fun checkForUpdate() {
        val manager = manager ?: return
        if (RemoteFlags.flags.value.disablePlayInAppUpdates) return
        if (!listening) {
            manager.registerListener(installListener)
            listening = true
        }
        manager.appUpdateInfo
            .addOnSuccessListener { info ->
                when {
                    info.installStatus() == InstallStatus.DOWNLOADED -> _updateReady.value = true
                    info.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
                        info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) -> {
                        ErrorReporter.breadcrumb("play update: prompting for ${info.availableVersionCode()}")
                        manager.startUpdateFlowForResult(
                            info,
                            launcher,
                            AppUpdateOptions.newBuilder(AppUpdateType.FLEXIBLE).build(),
                        )
                    }
                }
            }
            .addOnFailureListener { e ->
                // Expected on devices without the Play Store or when offline.
                ErrorReporter.breadcrumb("play update check failed: ${e.javaClass.simpleName}")
            }
    }

    /** Re-checks a download that finished while the app was in the background. */
    fun onResume() {
        val manager = manager ?: return
        manager.appUpdateInfo.addOnSuccessListener { info ->
            if (info.installStatus() == InstallStatus.DOWNLOADED) _updateReady.value = true
        }
    }

    /** Restarts the app into the downloaded version. */
    fun completeUpdate() {
        _updateReady.value = false
        manager?.completeUpdate()
    }

    /** Hides the restart prompt until the next resume. */
    fun postpone() {
        _updateReady.value = false
    }

    fun dispose() {
        if (listening) {
            manager?.unregisterListener(installListener)
            listening = false
        }
    }

    companion object {
        private const val PLAY_STORE = "com.android.vending"

        /** True when Google Play installed this app (Play's update API only works then). */
        fun isInstalledFromPlay(context: Context): Boolean = try {
            val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getInstallerPackageName(context.packageName)
            }
            installer == PLAY_STORE
        } catch (_: Exception) {
            false
        }
    }
}
