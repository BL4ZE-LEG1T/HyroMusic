package hyro.music.link.together

import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Who this device is in a room. [deviceId] stays the same for an install. */
data class TogetherIdentity(val deviceId: String, val displayName: String, val avatarUrl: String? = null)

/** Why starting or joining didn't work. [updateRequired]: the server needs a newer app. */
class TogetherException(val code: String, message: String) : Exception(message) {
    val updateRequired: Boolean get() = code == "update_required"
}

/**
 * One device's connection to a Listen Together room. [state] follows the room; the actions send
 * controls, and the room's answer comes back through [state] like everyone else's, so this device
 * never acts on something the room didn't accept.
 *
 * [http] needs Ktor's WebSockets plugin. [idToken] gives the app's anonymous Firebase ID token.
 */
class TogetherClient(
    private val http: HttpClient,
    private val idToken: suspend () -> String,
    private val scope: CoroutineScope,
    private val server: String = TogetherServer.Default,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val _state = MutableStateFlow(RoomState())
    val state: StateFlow<RoomState> = _state.asStateFlow()
    val clock = RoomClock()

    private var connection: Job? = null
    @Volatile private var socket: DefaultClientWebSocketSession? = null

    /** Frames on their way out, in order. While offline only controls are kept, the newest 64. */
    private val queued = Channel<String>(64, BufferOverflow.DROP_OLDEST)

    /** Starts a room with this device as host. */
    suspend fun start(identity: TogetherIdentity, joinApproval: Boolean = true) {
        val body = identityJson(identity) { put("joinApproval", joinApproval) }
        enter(post("/api/rooms", body))
    }

    /** Joins (or rejoins, with this device's earlier [rejoinToken]) the room with [code]. */
    suspend fun join(code: String, identity: TogetherIdentity, rejoinToken: String? = null) {
        val body = identityJson(identity) { if (rejoinToken != null) put("rejoinToken", rejoinToken) }
        enter(post("/api/rooms/${code.trim().encodeURLPathPart()}/join", body))
    }

    private fun identityJson(identity: TogetherIdentity, more: JsonObjectBuilder.() -> Unit) = buildJsonObject {
        put("protocol", TogetherServer.Protocol)
        put("deviceId", identity.deviceId)
        put("displayName", identity.displayName.trim().take(40))
        identity.avatarUrl?.takeIf { it.startsWith("https://") }?.let { put("avatarUrl", it) }
        more()
    }

    private suspend fun post(path: String, body: JsonObject): JsonObject {
        val token = runCatching { idToken() }.getOrElse { throw TogetherException("unauthenticated", "Couldn't sign in. Check your internet connection.") }
        val response: HttpResponse = try {
            http.post(server + path) {
                header("Authorization", "Bearer $token")
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw TogetherException("offline", "No connection to the Listen Together server.")
        }
        val answer = runCatching { RoomState.json.parseToJsonElement(response.bodyAsText()).jsonObject }.getOrNull() ?: JsonObject(emptyMap())
        if (response.status.value !in 200..299) {
            val code = answer["error"]?.jsonPrimitive?.content ?: "server_error"
            throw TogetherException(code, answer["message"]?.jsonPrimitive?.content ?: "The Listen Together server answered ${response.status.value}.")
        }
        return answer
    }

    private fun enter(answer: JsonObject) {
        val code = answer["code"]?.jsonPrimitive?.content ?: throw TogetherException("server_error", "The server's answer had no room code.")
        val token = answer["token"]?.jsonPrimitive?.content ?: throw TogetherException("server_error", "The server's answer had no token.")
        val waiting = answer["status"]?.jsonPrimitive?.content == "waiting"
        drain()
        _state.value = RoomState(phase = if (waiting) RoomPhase.WAITING else RoomPhase.CONNECTING, code = code, token = token)
        connect(code, token)
    }

    /** Stays connected until the room ends for this device, coming back after a dropped connection. */
    private fun connect(code: String, token: String) {
        connection?.cancel()
        connection = scope.launch {
            var failures = 0
            var lostSince = 0L
            while (isActive) {
                try {
                    http.webSocket("${server.replaceFirst("http", "ws")}/ws/rooms/$code", request = { header("Authorization", "Bearer $token") }) {
                        socket = this
                        failures = 0
                        lostSince = 0
                        _state.update { it.copy(connected = true) }
                        // One sender, so frames leave in the order they were made.
                        val sender = launch { for (text in queued) send(Frame.Text(text)) }
                        val keepAlive = launch { keepAlive() }
                        try {
                            for (frame in incoming) if (frame is Frame.Text) receive(frame.readText())
                        } finally {
                            keepAlive.cancel()
                            sender.cancel()
                            socket = null
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failures++
                }
                _state.update { it.copy(connected = false) }
                if (_state.value.phase == RoomPhase.ENDED) return@launch
                if (lostSince == 0L) lostSince = now()
                // Past the server's grace period the seat is gone: find out, rather than retry forever.
                if (now() - lostSince > 40_000 && !stillInRoom(code, token)) {
                    _state.update { it.copy(phase = RoomPhase.ENDED, ending = RoomEnding("lost", "The connection was lost and the room moved on.")) }
                    return@launch
                }
                delay((1_000L shl failures.coerceAtMost(4)).coerceAtMost(15_000))
            }
        }
    }

    private suspend fun stillInRoom(code: String, token: String): Boolean = try {
        http.get("$server/api/rooms/$code") { header("Authorization", "Bearer $token") }.status.value != 401
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        true
    }

    /** Clock samples (often at first, then calmly) and the state every five seconds. */
    private suspend fun keepAlive() {
        var pings = 0
        var lastSync = 0L
        while (true) {
            send(buildJsonObject { put("type", "ping"); put("clientMs", now()) })
            pings++
            if (_state.value.phase == RoomPhase.IN_ROOM && now() - lastSync >= 5_000) {
                send(buildJsonObject { put("type", "sync") })
                lastSync = now()
            }
            delay(if (pings < 6) 1_000 else 5_000)
        }
    }

    private fun receive(text: String) {
        val frame = runCatching { RoomState.json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
        if (frame["type"]?.jsonPrimitive?.content == "pong") {
            val sent = frame["clientMs"]?.jsonPrimitive?.content?.toLongOrNull() ?: return
            val server = frame["serverMs"]?.jsonPrimitive?.content?.toLongOrNull() ?: return
            clock.sample(sent, server, now())
            return
        }
        val next = _state.updateAndGet { it.apply(frame) }
        if (next.queueBehind) send(buildJsonObject { put("type", "syncQueue") })
        if (next.phase == RoomPhase.ENDED) scope.launch { runCatching { socket?.close() } }
    }

    private fun send(frame: JsonObject) {
        // Offline, pings and syncs are pointless later; controls go out when the connection is back.
        if (socket == null && frame["type"]?.jsonPrimitive?.content != "control") return
        queued.trySend(frame.toString())
    }

    /** Nothing from an earlier room goes out in a new one. */
    private fun drain() {
        while (queued.tryReceive().isSuccess) Unit
    }

    /** Leaves the room (or the waiting list) for good. */
    suspend fun leave() {
        val current = _state.value
        connection?.cancel()
        connection = null
        runCatching { socket?.close() }
        socket = null
        drain()
        if (current.code != null && current.token != null && current.phase != RoomPhase.ENDED) {
            runCatching { http.post("$server/api/rooms/${current.code}/leave") { header("Authorization", "Bearer ${current.token}") } }
        }
        _state.value = RoomState()
    }

    /** Where the room's song is right now, by the server's clock. */
    fun playheadNow(): Long = _state.value.playback.positionAt(clock.serverNow(now()))

    fun serverNow(): Long = clock.serverNow(now())

    // --- Actions ----------------------------------------------------------------------------------

    fun control(action: String, fields: JsonObjectBuilder.() -> Unit = {}) =
        send(buildJsonObject { put("type", "control"); put("action", action); fields() })

    private fun trackJson(track: RoomTrack) = RoomState.json.encodeToJsonElement(track.copy(addedBy = null, addedByName = null))

    fun play(positionMs: Long? = null) = control("play") { positionMs?.let { put("positionMs", it) } }
    fun pause(positionMs: Long? = null) = control("pause") { positionMs?.let { put("positionMs", it) } }
    fun seek(positionMs: Long) = control("seek") { put("positionMs", positionMs) }
    fun next() = control("next")
    fun previous() = control("previous")

    /** Plays [tracks] from [start]: the queue first, then the song, so nobody points into a queue they lack. */
    fun playTracks(tracks: List<RoomTrack>, start: Int) {
        if (tracks.isEmpty()) return
        val index = start.coerceIn(0, tracks.lastIndex)
        control("setQueue") { put("queue", JsonArray(tracks.map(::trackJson))); put("queueIndex", index) }
        control("setTrack") { put("track", trackJson(tracks[index])); put("positionMs", 0); put("isPlaying", true); put("queueIndex", index) }
    }

    fun jumpTo(index: Int) {
        val track = _state.value.queue.items.getOrNull(index) ?: return
        control("setTrack") { put("track", trackJson(track)); put("positionMs", 0); put("isPlaying", true); put("queueIndex", index) }
    }

    fun queueAdd(tracks: List<RoomTrack>, playNext: Boolean = false) =
        control("queueAdd") { put("tracks", JsonArray(tracks.map(::trackJson))); put("playNext", playNext) }

    fun queueRemove(videoId: String) = control("queueRemove") { put("videoId", videoId) }
    fun queueClear() = control("queueClear")
    fun queueMove(fromIndex: Int, toIndex: Int, videoId: String) =
        control("queueMove") { put("fromIndex", fromIndex); put("toIndex", toIndex); put("videoId", videoId) }

    fun suggest(track: RoomTrack) = control("suggest") { put("track", trackJson(track)) }
    fun approveSuggestion(id: String, playNext: Boolean = false) = control("approveSuggestion") { put("suggestionId", id); put("playNext", playNext) }
    fun rejectSuggestion(id: String) = control("rejectSuggestion") { put("suggestionId", id) }
    fun approveJoin(requestId: String) = control("approveJoin") { put("requestId", requestId) }
    fun rejectJoin(requestId: String) = control("rejectJoin") { put("requestId", requestId) }
    fun setHostOnlyControl(enabled: Boolean) = control("setHostOnlyControl") { put("enabled", enabled) }
    fun setJoinApproval(enabled: Boolean) = control("setJoinApproval") { put("enabled", enabled) }
    fun kick(memberId: String) = control("kick") { put("memberId", memberId) }

    /** Clears a shown error once the person has seen it. */
    fun clearError() = _state.update { it.copy(lastError = null) }

}
