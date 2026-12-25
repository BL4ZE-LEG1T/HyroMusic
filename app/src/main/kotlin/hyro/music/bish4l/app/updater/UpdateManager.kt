package hyro.music.bish4l.app.updater

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import hyro.music.bish4l.BuildConfig
import hyro.music.bish4l.MainActivity
import hyro.music.bish4l.R
import hyro.music.bish4l.utils.AppContextHolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

const val DOWNLOAD_PAGE_URL = "https://www.hyromusic.xyz/"

private const val PREFS_UPDATES = "echo_updates"
private const val KEY_LAST_NOTIFIED_VERSION = "last_notified_version"
private const val KEY_CACHED_VERSION_CODE = "cached_update_version_code"
private const val KEY_CACHED_VERSION_NAME = "cached_update_version_name"
private const val KEY_CACHED_CHANGELOG = "cached_update_changelog"
private const val KEY_CACHED_DOWNLOAD_URL = "cached_update_download_url"
private const val KEY_CACHED_APK_URL = "cached_update_apk_url"
private const val KEY_CACHED_CHANGELOG_URL = "cached_update_changelog_url"
private const val KEY_CACHED_RELEASE_DATE = "cached_update_release_date"

sealed class UpdateState {
    object Idle : UpdateState()
    object Checking : UpdateState()
    object UpToDate : UpdateState()
    data class UpdateAvailable(
        val versionCode: Int,
        val versionName: String,
        val changelog: String,
        val downloadUrl: String,
        val changelogUrl: String = "",
        val releaseDate: String = "",
        /** The file to install; blank when only [downloadUrl], the website, can be offered. */
        val apkUrl: String = "",
    ) : UpdateState()
    data class Error(val message: String) : UpdateState()
}

object UpdateManager {
    private val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    // In-memory only: hiding with "Later" lasts only for the current app session
    // and automatically resets when a fresh MainActivity session starts.
    private val _dismissedVersionCodeInSession = MutableStateFlow(0)
    val dismissedVersionCodeInSession: StateFlow<Int> = _dismissedVersionCodeInSession.asStateFlow()

    private val notificationLock = Any()

    private val httpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    fun dismissForSession(versionCode: Int) {
        if (versionCode > 0) {
            _dismissedVersionCodeInSession.value = versionCode
        }
    }

    fun resetSessionDismissal() {
        _dismissedVersionCodeInSession.value = 0
    }

    private fun appContextOrNull(): Context? = try {
        AppContextHolder.appContext
    } catch (_: Exception) {
        null
    }

    private fun cacheAvailableUpdate(context: Context, state: UpdateState.UpdateAvailable) {
        context.getSharedPreferences(PREFS_UPDATES, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_CACHED_VERSION_CODE, state.versionCode)
            .putString(KEY_CACHED_VERSION_NAME, state.versionName)
            .putString(KEY_CACHED_CHANGELOG, state.changelog)
            .putString(KEY_CACHED_DOWNLOAD_URL, state.downloadUrl)
            .putString(KEY_CACHED_APK_URL, state.apkUrl)
            .putString(KEY_CACHED_CHANGELOG_URL, state.changelogUrl)
            .putString(KEY_CACHED_RELEASE_DATE, state.releaseDate)
            .apply()
    }

    private fun clearCachedAvailableUpdate(context: Context) {
        context.getSharedPreferences(PREFS_UPDATES, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_CACHED_VERSION_CODE)
            .remove(KEY_CACHED_VERSION_NAME)
            .remove(KEY_CACHED_CHANGELOG)
            .remove(KEY_CACHED_DOWNLOAD_URL)
            .remove(KEY_CACHED_APK_URL)
            .remove(KEY_CACHED_CHANGELOG_URL)
            .remove(KEY_CACHED_RELEASE_DATE)
            .apply()
    }

    private fun readCachedAvailableUpdate(context: Context): UpdateState.UpdateAvailable? {
        val prefs = context.getSharedPreferences(PREFS_UPDATES, Context.MODE_PRIVATE)
        val cachedCode = prefs.getInt(KEY_CACHED_VERSION_CODE, 0)
        if (cachedCode <= BuildConfig.VERSION_CODE) {
            if (cachedCode > 0) {
                clearCachedAvailableUpdate(context)
            }
            return null
        }
        val versionName = prefs.getString(KEY_CACHED_VERSION_NAME, "").orEmpty()
        if (versionName.isBlank()) return null
        return UpdateState.UpdateAvailable(
            versionCode = cachedCode,
            versionName = versionName,
            changelog = prefs.getString(KEY_CACHED_CHANGELOG, "").orEmpty(),
            downloadUrl = prefs.getString(KEY_CACHED_DOWNLOAD_URL, DOWNLOAD_PAGE_URL).orEmpty()
                .ifBlank { DOWNLOAD_PAGE_URL },
            changelogUrl = prefs.getString(KEY_CACHED_CHANGELOG_URL, "").orEmpty(),
            releaseDate = prefs.getString(KEY_CACHED_RELEASE_DATE, "").orEmpty(),
            apkUrl = prefs.getString(KEY_CACHED_APK_URL, "").orEmpty(),
        )
    }

    suspend fun checkForUpdate(manual: Boolean = false) = withContext(Dispatchers.IO) {
        // Google Play installs update through Play (PlayInAppUpdates); Play policy does not
        // allow a Play-installed app to offer updates from another source.
        if (appContextOrNull()?.let(PlayInAppUpdates::isInstalledFromPlay) == true) return@withContext
        if (_updateState.value is UpdateState.Checking) return@withContext
        // The pop-up shows the update that is being downloaded.
        if (ApkUpdater.state.value is ApkUpdater.State.Downloading) return@withContext
        val source = appContextOrNull()?.let(ApkUpdater::source) ?: UpdateSource.GitHub
        _updateState.value = UpdateState.Checking
        try {
            val request = Request.Builder()
                .url(source.updateFile)
                .header("User-Agent", "HyroMusic")
                .header("Cache-Control", "no-cache, no-store, must-revalidate")
                .header("Pragma", "no-cache")
                .build()
            val jsonStr = httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw java.io.IOException("HTTP error code ${response.code}")
                }
                response.body.string()
            }
            if (jsonStr.isBlank()) {
                throw java.io.IOException("Empty response body")
            }
            val json = JSONObject(jsonStr)
            val versionCode = json.getInt("versionCode")
            val versionName = json.optString("versionName", "").trim()
                .ifBlank { json.optString("version", "").trim() }
                .ifBlank { versionCode.toString() }
            val changelog = json.optString("changelog", "").trim()
            val rawDownloadUrl = json.optString("downloadUrl", "").trim()
            val downloadUrl = if (rawDownloadUrl.isNotBlank()) rawDownloadUrl else DOWNLOAD_PAGE_URL
            val changelogUrl = json.optString("changelogUrl", "").trim()
            val releaseDate = json.optString("releaseDate", "").trim()

            if (versionCode > BuildConfig.VERSION_CODE) {
                val availableState = UpdateState.UpdateAvailable(
                    versionCode = versionCode,
                    versionName = versionName,
                    changelog = changelog,
                    downloadUrl = downloadUrl,
                    changelogUrl = changelogUrl,
                    releaseDate = releaseDate,
                    apkUrl = appContextOrNull()?.let {
                        ApkUpdater.apkFor(it, json.optString("apkUrl", "").trim(), json.optString("arm64ApkUrl", "").trim())
                    }.orEmpty(),
                )
                appContextOrNull()?.let { ctx ->
                    ApkUpdater.found(ctx, versionCode)
                    saveUpdateAvailableState(ctx, true)
                    cacheAvailableUpdate(ctx, availableState)
                }
                _updateState.value = availableState
            } else {
                appContextOrNull()?.let { ctx ->
                    ApkUpdater.found(ctx, null)
                    saveUpdateAvailableState(ctx, false)
                    clearCachedAvailableUpdate(ctx)
                }
                _updateState.value = UpdateState.UpToDate
            }
        } catch (e: Exception) {
            if (manual) {
                val reason = when (e) {
                    is java.net.UnknownHostException -> "No network"
                    is java.net.ConnectException, is java.net.SocketTimeoutException -> "Connection failed"
                    is java.io.IOException -> e.message ?: "Network error"
                    is org.json.JSONException -> "Invalid format: ${e.message}"
                    else -> e.message ?: "Unknown error"
                }
                val errorMsg = if (reason.startsWith("HTTP error code") || reason == "No network") {
                    "Couldn't read update info: $reason"
                } else if (reason.startsWith("Couldn't read update info")) {
                    reason
                } else {
                    "Couldn't read update info: $reason"
                }
                _updateState.value = UpdateState.Error(errorMsg)
            } else {
                val cached = appContextOrNull()?.let(::readCachedAvailableUpdate)
                if (cached != null) {
                    appContextOrNull()?.let { ApkUpdater.found(it, cached.versionCode) }
                    _updateState.value = cached
                } else {
                    _updateState.value = UpdateState.Idle
                }
            }
        }
    }

    fun openDownloadPage(context: Context, url: String = DOWNLOAD_PAGE_URL) {
        try {
            val rawUrl = url.trim().ifBlank { DOWNLOAD_PAGE_URL }
            val targetUrl = if (
                rawUrl.startsWith("http://", ignoreCase = true) ||
                rawUrl.startsWith("https://", ignoreCase = true)
            ) {
                rawUrl
            } else {
                "https://$rawUrl"
            }
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            // Silently ignore if no browser is available
        }
    }

    private fun formatNotificationChangelog(rawChangelog: String): Pair<String, String> {
        val cleanedLines = rawChangelog
            .replace("\r\n", "\n")
            .replace("\r", "\n")
            .split("\n")
            .mapNotNull { rawLine ->
                var line = rawLine.trim()
                if (line.isEmpty()) return@mapNotNull null
                val isBullet = line.startsWith("- ") || line.startsWith("* ") || line.startsWith("+ ")
                if (line.startsWith("#")) {
                    line = line.trimStart('#').trim()
                } else if (isBullet) {
                    line = "• " + line.drop(2).trim()
                }
                line = line
                    .replace(Regex("\\*\\*(.*?)\\*\\*"), "$1")
                    .replace(Regex("`([^`]+)`"), "$1")
                    .replace(Regex("\\[([^\\]]+)\\]\\([^)]+\\)"), "$1")
                    .trim()
                line.takeIf { it.isNotEmpty() }
            }

        if (cleanedLines.isEmpty()) {
            val fallback = "Tap to view release notes and download the update."
            return fallback to fallback
        }

        val firstLineLower = cleanedLines.first().lowercase()
        val preview = if (cleanedLines.size > 1 && (firstLineLower.startsWith("what's new") || firstLineLower.startsWith("whats new"))) {
            cleanedLines[1]
        } else {
            cleanedLines.first()
        }
        return preview to cleanedLines.joinToString("\n")
    }

    fun showNotificationIfAllowed(
        context: Context,
        versionCode: Int,
        versionName: String,
        changelog: String
    ): Boolean {
        if (versionCode <= BuildConfig.VERSION_CODE) return false
        if (!getUpdateNotificationsSetting(context)) return false

        synchronized(notificationLock) {
            val prefs = context.getSharedPreferences(PREFS_UPDATES, Context.MODE_PRIVATE)
            val lastNotified = prefs.getInt(KEY_LAST_NOTIFIED_VERSION, 0)
            if (versionCode <= lastNotified) return false

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    return false
                }
            }

            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && !notificationManager.areNotificationsEnabled()) {
                return false
            }

            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val channel = NotificationChannel(
                        "updates_channel",
                        context.getString(R.string.update_channel_name),
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = context.getString(R.string.update_channel_desc)
                    }
                    notificationManager.createNotificationChannel(channel)
                }

                val intent = Intent(context, MainActivity::class.java).apply {
                    action = MainActivity.ACTION_UPDATE
                    putExtra("open_update", true)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
                val pendingIntent = PendingIntent.getActivity(
                    context, 1001, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val displayVersion = versionName.trim().let {
                    if (it.startsWith("v", ignoreCase = true) || it.isEmpty()) it else "v$it"
                }
                val (previewText, fullText) = formatNotificationChangelog(changelog)

                val notification = NotificationCompat.Builder(context, "updates_channel")
                    .setSmallIcon(R.drawable.ic_stat_hyro)
                    .setContentTitle("Update available: $displayVersion")
                    .setContentText(previewText)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(fullText))
                    .setContentIntent(pendingIntent)
                    .setAutoCancel(true)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .build()

                notificationManager.notify(1001, notification)
                prefs.edit().putInt(KEY_LAST_NOTIFIED_VERSION, versionCode).apply()
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    fun scheduleBackgroundChecks(context: Context) {
        if (PlayInAppUpdates.isInstalledFromPlay(context)) return
        val autoCheck = getAutoUpdateCheckSetting(context)
        val workManager = androidx.work.WorkManager.getInstance(context)
        if (autoCheck) {
            val constraints = androidx.work.Constraints.Builder()
                .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
                .build()

            val request = androidx.work.PeriodicWorkRequestBuilder<UpdateCheckWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()

            workManager.enqueueUniquePeriodicWork("update_check", androidx.work.ExistingPeriodicWorkPolicy.UPDATE, request)
        } else {
            workManager.cancelUniqueWork("update_check")
        }
    }

    suspend fun checkOnLaunch(context: Context, forceRefresh: Boolean = true) {
        if (PlayInAppUpdates.isInstalledFromPlay(context)) return
        if (!getAutoUpdateCheckSetting(context)) return

        val currentState = _updateState.value
        if (forceRefresh || currentState is UpdateState.Idle || currentState is UpdateState.Error) {
            checkForUpdate(manual = false)
        }

        val state = _updateState.value
        if (state is UpdateState.UpdateAvailable) {
            showNotificationIfAllowed(context, state.versionCode, state.versionName, state.changelog)
        }
    }
}
