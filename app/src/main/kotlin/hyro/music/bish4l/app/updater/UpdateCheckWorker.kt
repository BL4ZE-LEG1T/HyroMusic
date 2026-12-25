package hyro.music.bish4l.app.updater

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class UpdateCheckWorker(
    private val context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        if (!getAutoUpdateCheckSetting(context)) {
            return Result.success()
        }

        UpdateManager.checkForUpdate(manual = false)

        val state = UpdateManager.updateState.value
        if (state is UpdateState.UpdateAvailable) {
            UpdateManager.showNotificationIfAllowed(context, state.versionCode, state.versionName, state.changelog)
        }

        return Result.success()
    }
}
