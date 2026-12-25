package hyro.music.bish4l.playback

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource
import hyro.music.bish4l.constants.PlaybackErrorCategory

object PlaybackErrorClassifier {

    fun getHttpResponseCode(error: PlaybackException): Int? {
        var cause: Throwable? = error.cause
        while (cause != null) {
            if (cause is HttpDataSource.InvalidResponseCodeException) {
                return cause.responseCode
            }
            cause = cause.cause
        }
        return null
    }

    fun isNetworkConnected(context: Context?): Boolean {
        if (context == null) return true
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val activeNetwork = cm?.activeNetwork ?: return false
            val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (e: Exception) {
            true
        }
    }

    fun classify(error: PlaybackException, context: Context? = null): PlaybackErrorCategory {
        val httpStatus = getHttpResponseCode(error)
        if (httpStatus != null) {
            if (httpStatus in listOf(403, 404, 410, 416, 429) || httpStatus >= 500) {
                return PlaybackErrorCategory.STALE_URL
            }
        }

        if (error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS) {
            return PlaybackErrorCategory.STALE_URL
        }

        val rawMessage = (error.cause?.cause?.message ?: error.cause?.message ?: error.message ?: "").uppercase()
        val isExplicitUnplayable = rawMessage.contains("LOGIN_REQUIRED") ||
                rawMessage.contains("AGE_VERIFICATION_REQUIRED") ||
                rawMessage.contains("AGE_CHECK_REQUIRED") ||
                rawMessage.contains("CONTENT_CHECK_REQUIRED") ||
                rawMessage.contains("SIGN IN TO CONFIRM YOUR AGE") ||
                rawMessage.contains("CONFIRM YOUR AGE") ||
                rawMessage.contains("THIS VIDEO IS UNAVAILABLE") ||
                rawMessage.contains("UNPLAYABLE") ||
                rawMessage.contains("COULD NOT FIND FORMAT") ||
                rawMessage.contains("NO AUDIO FORMATS")

        val isNetworkIo = error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                error.cause is java.net.ConnectException ||
                error.cause is java.net.UnknownHostException ||
                error.cause is java.net.SocketTimeoutException

        if (isExplicitUnplayable && !isNetworkIo) {
            return PlaybackErrorCategory.UNPLAYABLE
        }

        val connected = isNetworkConnected(context)

        if (error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
            (error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED && !connected) ||
            error.cause is java.net.ConnectException ||
            error.cause is java.net.UnknownHostException ||
            error.cause is java.net.SocketTimeoutException) {
            return PlaybackErrorCategory.NETWORK
        }

        return PlaybackErrorCategory.OTHER
    }
}

