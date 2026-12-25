package hyro.music.bish4l.playback.video

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import com.music.innertube.video.Connection
import com.music.innertube.video.classifyConnection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber

/**
 * What the connection in use costs, followed as it changes. `NetworkConnectivityObserver` can't
 * say: it reports only connected or not, so it misses Wi-Fi dropping while mobile data is up.
 */
class ConnectionWatcher(context: Context) {
    private val manager = context.applicationContext.getSystemService(ConnectivityManager::class.java)
    private val _connection = MutableStateFlow(Connection.NONE)
    val connection: StateFlow<Connection> = _connection.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            _connection.value = classifyConnection(
                hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
                wifi = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI),
                ethernet = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET),
                cellular = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR),
                notMetered = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
            )
        }

        override fun onLost(network: Network) {
            _connection.value = Connection.NONE
        }
    }

    init {
        try {
            manager.registerDefaultNetworkCallback(callback)
        } catch (e: Exception) {
            // Without it the connection stays NONE, so no video: never a guess that it's free.
            Timber.tag("MusicVideo").w(e, "Can't follow the connection")
        }
    }

    fun stop() {
        runCatching { manager.unregisterNetworkCallback(callback) }
    }
}
