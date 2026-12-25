package hyro.music.bish4l.recognition

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import timber.log.Timber
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import hyro.music.bish4l.MainActivity
import hyro.music.bish4l.R
import com.music.shazamkit.models.RecognitionResult
import com.music.shazamkit.models.RecognitionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.HttpURLConnection
import java.net.URL

class RecognitionForegroundService : Service() {
    private val serviceScope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private var recognitionJob: Job? = null
    private var statusJob: Job? = null
    private var terminalStateHandled = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            createNotificationChannel()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Timber.tag(TAG).d("onStartCommand: flags=%d, startId=%d", flags, startId)
        if (!startInForeground()) return START_NOT_STICKY
        startRecognitionIfNeeded()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        Timber.tag(TAG).d("Service destroyed")
        recognitionJob?.cancel()
        statusJob?.cancel()
        serviceScope.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun startInForeground(): Boolean {
        val notification =
            buildNotification(
                title = getString(R.string.recognize_music),
                contentText = getString(R.string.recognition_notification_listening),
                isTerminal = false,
                contentIntent = null,
                largeIcon = null,
                actionIntent = null,
                actionTitle = null,
            )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            return true
        } catch (foregroundTypeException: SecurityException) {
            Timber.w(foregroundTypeException, "Unable to start microphone foreground service")
            stopSelf()
            return false
        } catch (runtimeException: RuntimeException) {
            if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    runtimeException::class.java.name ==
                    "android.app.ForegroundServiceStartNotAllowedException"
            ) {
                Timber.w(runtimeException, "Unable to start microphone foreground service")
                stopSelf()
                return false
            }
            throw runtimeException
        }
    }

    private fun startRecognitionIfNeeded() {
        if (recognitionJob?.isActive == true) return
        Timber.tag(TAG).d("Starting recognition flow")

        terminalStateHandled = false
        // The last answer has to go first: a new one in its place would be shown without popping up.
        NotificationManagerCompat.from(this).cancel(RESULT_NOTIFICATION_ID)
        MusicRecognitionService.reset()
        Timber.tag(TAG).d("MusicRecognitionService reset")

        statusJob?.cancel()
        statusJob =
            serviceScope.launch {
                MusicRecognitionService.recognitionStatus.collect { status ->
                    when (status) {
                        is RecognitionStatus.Ready -> Unit
                        else -> renderStatus(status)
                    }
                }
            }

        recognitionJob =
            serviceScope.launch {
                val result = MusicRecognitionService.recognize(this@RecognitionForegroundService)
                if (result is RecognitionStatus.Error &&
                    MusicRecognitionService.recognitionStatus.value !is RecognitionStatus.Error
                ) {
                    renderStatus(result)
                }
            }
    }

    private fun renderStatus(status: RecognitionStatus) {
        when (status) {
            is RecognitionStatus.Listening -> {
                Timber.tag(TAG).d("Status: Listening")
                updateNotification(
                    title = getString(R.string.recognize_music),
                    contentText = getString(R.string.recognition_notification_listening),
                    isTerminal = false,
                    contentIntent = null,
                    largeIcon = null,
                    actionIntent = null,
                    actionTitle = null,
                )
            }

            is RecognitionStatus.Processing -> {
                Timber.tag(TAG).d("Status: Processing")
                updateNotification(
                    title = getString(R.string.recognize_music),
                    contentText = getString(R.string.recognition_notification_processing),
                    isTerminal = false,
                    contentIntent = null,
                    largeIcon = null,
                    actionIntent = null,
                    actionTitle = null,
                )
            }

            is RecognitionStatus.Success -> {
                Timber.tag(TAG).i("Status: Success — '%s' by %s", status.result.title, status.result.artist)
                handleSuccess(status.result)
            }

            is RecognitionStatus.NoMatch -> {
                if (terminalStateHandled) return
                terminalStateHandled = true
                Timber.tag(TAG).i("Status: No match")
                updateNotification(
                    title = getString(R.string.recognize_music),
                    contentText = getString(R.string.recognition_notification_no_match),
                    isTerminal = true,
                    contentIntent = null,
                    largeIcon = null,
                    actionIntent = null,
                    actionTitle = null,
                )
                finish()
            }

            is RecognitionStatus.Error -> {
                if (terminalStateHandled) return
                terminalStateHandled = true
                Timber.tag(TAG).w("Status: Error — %s", status.message)
                updateNotification(
                    title = getString(R.string.recognize_music),
                    contentText = getString(R.string.recognition_notification_failed),
                    isTerminal = true,
                    contentIntent = null,
                    largeIcon = null,
                    actionIntent = null,
                    actionTitle = null,
                )
                finish()
            }

            is RecognitionStatus.Ready -> Unit
        }
    }

    private fun updateNotification(
        title: String,
        contentText: String,
        isTerminal: Boolean,
        contentIntent: PendingIntent?,
        largeIcon: Bitmap?,
        actionIntent: PendingIntent?,
        actionTitle: String?,
    ) {
        NotificationManagerCompat.from(this).notify(
            if (isTerminal) RESULT_NOTIFICATION_ID else NOTIFICATION_ID,
            buildNotification(
                title = title,
                contentText = contentText,
                isTerminal = isTerminal,
                contentIntent = contentIntent,
                largeIcon = largeIcon,
                actionIntent = actionIntent,
                actionTitle = actionTitle,
            ),
        )
    }

    private fun buildNotification(
        title: String,
        contentText: String,
        isTerminal: Boolean,
        contentIntent: PendingIntent?,
        largeIcon: Bitmap?,
        actionIntent: PendingIntent?,
        actionTitle: String?,
    ) =
        NotificationCompat.Builder(this, if (isTerminal) RESULT_CHANNEL_ID else CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_hyro)
            .setContentTitle(title)
            .setContentText(contentText)
            .setPriority(if (isTerminal) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
            .setOngoing(!isTerminal)
            .setAutoCancel(isTerminal)
            .setContentIntent(contentIntent)
            .setLargeIcon(largeIcon)
            .apply {
                if (actionIntent != null && actionTitle != null) {
                    addAction(0, actionTitle, actionIntent)
                }
            }
            .build()

    private fun handleSuccess(result: RecognitionResult) {
        if (terminalStateHandled) return
        terminalStateHandled = true

        val pendingIntent = createResultPendingIntent(result)
        updateNotification(
            title = result.title,
            contentText = result.artist,
            isTerminal = true,
            contentIntent = pendingIntent,
            largeIcon = null,
            actionIntent = pendingIntent,
            actionTitle = getString(R.string.listen_on_echo_music),
        )

        serviceScope.launch {
            val coverUrl = result.coverArtHqUrl ?: result.coverArtUrl
            val coverBitmap =
                if (coverUrl == null) {
                    null
                } else {
                    withTimeoutOrNull(1_500L) {
                        loadBitmap(coverUrl)
                    }
                }

            if (coverBitmap != null) {
                updateNotification(
                    title = result.title,
                    contentText = result.artist,
                    isTerminal = true,
                    contentIntent = pendingIntent,
                    largeIcon = coverBitmap,
                    actionIntent = pendingIntent,
                    actionTitle = getString(R.string.listen_on_echo_music),
                )
            }
            finish()
        }
    }

    private suspend fun loadBitmap(url: String): Bitmap? =
        withContext(Dispatchers.IO) {
            Timber.tag(TAG).d("Loading cover art bitmap from %s", url)
            runCatching {
                val connection = (URL(url).openConnection() as? HttpURLConnection)
                    ?: return@runCatching null
                try {
                    connection.connectTimeout = BITMAP_CONNECT_TIMEOUT_MS
                    connection.readTimeout = BITMAP_READ_TIMEOUT_MS
                    connection.instanceFollowRedirects = true
                    connection.doInput = true
                    connection.connect()
                    connection.inputStream.use(BitmapFactory::decodeStream)
                } finally {
                    connection.disconnect()
                }
            }.getOrNull()
        }

    private fun createResultPendingIntent(result: RecognitionResult): PendingIntent {
        val launchIntent =
            Intent(this, MainActivity::class.java).apply {
                action = MainActivity.ACTION_RECOGNITION
                putExtra(EXTRA_RECOGNITION_TRACK_ID, result.trackId)
                putExtra(EXTRA_RECOGNITION_TITLE, result.title)
                putExtra(EXTRA_RECOGNITION_ARTIST, result.artist)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }

        return PendingIntent.getActivity(
            this,
            RESULT_PENDING_INTENT_REQUEST_CODE,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun finish() {
        // Only "Listening…" goes away with the service; the answer is a notification of its own.
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val channel =
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.recognition_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.recognition_notification_channel_desc)
                setShowBadge(false)
            }

        // Only a channel this important pops up on top. Without a sound: music is playing nearby.
        val resultChannel =
            NotificationChannel(
                RESULT_CHANNEL_ID,
                getString(R.string.recognition_result_channel_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = getString(R.string.recognition_result_channel_desc)
                setSound(null, null)
                setShowBadge(false)
            }

        getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(channel, resultChannel))
    }

    companion object {
        const val EXTRA_RECOGNITION_TRACK_ID = "recognition_track_id"
        const val EXTRA_RECOGNITION_TITLE = "recognition_title"
        const val EXTRA_RECOGNITION_ARTIST = "recognition_artist"

        private const val CHANNEL_ID = "recognition_channel"
        private const val RESULT_CHANNEL_ID = "recognition_result_channel"
        private const val NOTIFICATION_ID = 9100
        const val RESULT_NOTIFICATION_ID = 9102
        private const val RESULT_PENDING_INTENT_REQUEST_CODE = 9101
        private const val TAG = "RecognitionFgService"
        private const val BITMAP_CONNECT_TIMEOUT_MS = 1_200
        private const val BITMAP_READ_TIMEOUT_MS = 1_200
    }
}
