package hyro.music.bish4l.listentogether

import android.content.Context
import hyro.music.bish4l.constants.ListenTogetherServerUrlKey
import hyro.music.bish4l.constants.ListenTogetherUseCustomServerKey
import hyro.music.bish4l.utils.RemoteFlags
import hyro.music.bish4l.utils.dataStore
import hyro.music.bish4l.utils.get
import hyro.music.link.together.TogetherServer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class ListenTogetherServer(
    val name: String,
    val url: String,
    val location: String,
    val operator: String,
)

enum class ServerSource {
    DEFAULT,
    REMOTE_CONFIG,
    CUSTOM,
}

object ListenTogetherServers {
    private val builtIn = ListenTogetherServer(
        name = "Hyro Music Server",
        url = TogetherServer.Default,
        location = "Global Edge",
        operator = "Hyro Music",
    )

    private val _servers = MutableStateFlow(listOf(builtIn))
    val serversFlow: StateFlow<List<ListenTogetherServer>> = _servers

    val servers: List<ListenTogetherServer>
        get() = _servers.value

    val defaultServerUrl: String
        get() = builtIn.url

    /**
     * Converts Remote Config or hand-entered addresses into the HTTP(S) base URL [TogetherClient]
     * expects. Already-deployed 1.1.0 Remote Config values look like `wss://.../ws`; normalizing
     * keeps that single key working for both 1.1.0 and newer builds.
     */
    fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return defaultServerUrl
        val withScheme = when {
            trimmed.startsWith("wss://", ignoreCase = true) -> "https://" + trimmed.substring(6)
            trimmed.startsWith("ws://", ignoreCase = true) -> "http://" + trimmed.substring(5)
            trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true) -> trimmed
            else -> "https://$trimmed"
        }
        var clean = withScheme.trimEnd('/')
        if (clean.endsWith("/ws", ignoreCase = true)) {
            clean = clean.dropLast(3).trimEnd('/')
        }
        return clean.ifEmpty { defaultServerUrl }
    }

    /** Precedence: explicit custom server > Remote Config `listen_together_server` > built-in default. */
    fun resolveServerUrl(context: Context): String {
        val useCustom = runCatching { context.dataStore.get(ListenTogetherUseCustomServerKey, false) }.getOrDefault(false)
        val customUrl = runCatching { context.dataStore.get(ListenTogetherServerUrlKey, "") }.getOrDefault("").trim()
        if (useCustom && customUrl.isNotEmpty()) {
            return normalizeUrl(customUrl)
        }
        val remote = RemoteFlags.flags.value.listenTogetherServer.trim()
        if (remote.isNotEmpty()) {
            return normalizeUrl(remote)
        }
        return defaultServerUrl
    }

    fun activeSource(context: Context): ServerSource {
        val useCustom = runCatching { context.dataStore.get(ListenTogetherUseCustomServerKey, false) }.getOrDefault(false)
        val customUrl = runCatching { context.dataStore.get(ListenTogetherServerUrlKey, "") }.getOrDefault("").trim()
        if (useCustom && customUrl.isNotEmpty()) return ServerSource.CUSTOM
        if (RemoteFlags.flags.value.listenTogetherServer.isNotBlank()) return ServerSource.REMOTE_CONFIG
        return ServerSource.DEFAULT
    }

    fun findByUrl(url: String): ListenTogetherServer? {
        val normalized = normalizeUrl(url)
        return servers.firstOrNull { normalizeUrl(it.url) == normalized }
    }
}
