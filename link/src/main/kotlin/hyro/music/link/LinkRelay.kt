package hyro.music.link

import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Which Firebase project carries sign-ins. [headers] go with every request (Android sends its package and certificate). */
class RelayConfig(val projectId: String, val apiKey: String, val headers: Map<String, String> = emptyMap())

/** One device in the group. [linked] and [seen] are server times in milliseconds. */
class LinkedDevice(val id: String, val name: String, val kind: String, val linked: Long?, val seen: Long?)

/** The longest device name stored. */
const val DeviceNameMax = 60

/** The longest song title, artist or picture address stored, and the most queue entries. */
const val TextMax = 300
const val QueueMax = 100

/** A device's song, position and queue (song IDs), for continuing on another device. */
class PlayingState(
    val trackId: String,
    val title: String,
    val artist: String,
    val thumb: String?,
    val durationMs: Long?,
    val positionMs: Long,
    val playing: Boolean,
    val queue: List<String>,
    val index: Int,
)

/**
 * One device's state. [libraryAt] is when it last changed the library, [at] when it wrote what it
 * plays (server times in milliseconds), [took] "device/at" of the state it continued from.
 */
class DeviceState(val device: String, val libraryAt: Long?, val playing: PlayingState?, val at: Long?, val took: String?) {
    /** Where the song is now: still moving on while it plays. */
    fun positionNow(now: Long = System.currentTimeMillis()): Long {
        val playing = playing ?: return 0
        val moved = if (playing.playing && at != null) (now - at).coerceAtLeast(0) else 0
        val position = playing.positionMs + moved
        return playing.durationMs?.let { position.coerceAtMost(it) } ?: position
    }

    /** How this state is named in [took]. */
    val tag: String get() = "$device/${at ?: 0}"
}

/** What the phone answered: a sealed sign-in, a refusal, or nothing yet. */
sealed interface Answer {
    data object Waiting : Answer
    data object Cancelled : Answer
    class Signed(val sealed: LinkCrypto.Sealed) : Answer
    /** The session no longer exists. */
    data object Gone : Answer
}

/** Why a relay call failed, in a form the screens can explain. */
class RelayException(val kind: Kind, message: String) : Exception(message) {
    enum class Kind { OFFLINE, NOT_SET_UP, REFUSED, CONFLICT, OTHER }
}

/**
 * The phone and computer meet in Firestore, through its plain web API so it works in every build,
 * also without Google Play services. Both sign in to Firebase anonymously; nothing personal is
 * sent. The security rules only let the computer that made a
 * session read or delete it, and let a phone answer it once, within two minutes.
 *
 * Documents: links/{session} holds owner and created (the server's time) and later the answer;
 * codes/{six digits} points to a session for typing instead of scanning.
 */
class LinkRelay(
    private val config: RelayConfig,
    private val http: HttpClient,
    /** The anonymous identity's refresh token, kept by the app, so each device stays one user. */
    private val loadIdentity: () -> String?,
    private val saveIdentity: (String) -> Unit,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val documents = "projects/${config.projectId}/databases/(default)/documents"
    private val base = "https://firestore.googleapis.com/v1/$documents"
    private val lock = Mutex()
    private var token: String? = null
    private var tokenUntil = 0L

    /** The anonymous user ID, once signed in. */
    var uid: String? = null
        private set

    // --- The computer ---------------------------------------------------------------------------

    /** Makes the session. The server stamps the time, so a computer with a wrong clock can't stretch it. */
    suspend fun create(session: String) = commit(
        "links/$session",
        buildJsonObject { put("owner", string(uid())) },
        serverTime = "created",
        mustExist = false,
    )

    /** Makes a six-digit code pointing to [session]. False when that code is taken. */
    suspend fun createCode(code: String, session: String, key: ByteArray, label: String): Boolean = try {
        commit(
            "codes/$code",
            buildJsonObject {
                put("owner", string(uid()))
                put("session", string(session))
                put("key", string(LinkCrypto.b64(key)))
                put("label", string(label))
            },
            serverTime = "created",
            mustExist = false,
        )
        true
    } catch (e: RelayException) {
        if (e.kind == RelayException.Kind.CONFLICT || e.kind == RelayException.Kind.REFUSED) false else throw e
    }

    suspend fun answer(session: String): Answer {
        val response = call { http.get("$base/links/$session") { auth(it) } }
        if (response.status.value == 404 || response.status.value == 403) return Answer.Gone
        check(response)
        val fields = json.parseToJsonElement(response.bodyAsText()).jsonObject["fields"]?.jsonObject ?: return Answer.Waiting
        val answer = fields["answer"]?.jsonObject?.get("mapValue")?.jsonObject?.get("fields")?.jsonObject ?: return Answer.Waiting
        if (answer.containsKey("cancelled")) return Answer.Cancelled
        fun text(name: String) = answer[name]?.jsonObject?.get("stringValue")?.jsonPrimitive?.content ?: error("Answer without $name")
        return Answer.Signed(LinkCrypto.Sealed(text("phoneKey"), text("nonce"), text("box")))
    }

    /** Removes a session or code. Already gone counts as done. */
    suspend fun delete(path: String) {
        val response = call { http.delete("$base/$path") { auth(it) } }
        if (response.status.value !in listOf(200, 403, 404)) check(response)
    }

    // --- The phone ------------------------------------------------------------------------------

    /** The session and key behind a typed code, or null when there is no such code (or it ran out). */
    suspend fun lookUp(code: String): LinkInvite? {
        val response = call { http.get("$base/codes/$code") { auth(it) } }
        if (response.status.value == 404 || response.status.value == 403) return null
        check(response)
        val fields = json.parseToJsonElement(response.bodyAsText()).jsonObject["fields"]?.jsonObject ?: return null
        fun text(name: String) = fields[name]?.jsonObject?.get("stringValue")?.jsonPrimitive?.content
        val session = text("session") ?: return null
        val key = text("key") ?: return null
        return LinkInvite.parse("${LinkInvite.Scheme}?v=1&s=$session&k=$key&n=${(text("label") ?: "").encodeURLParameter()}")
    }

    /** Hands the sealed sign-in over. Allowed once per session, and only while it is fresh. */
    suspend fun send(session: String, sealed: LinkCrypto.Sealed) = commit(
        "links/$session",
        buildJsonObject {
            putJsonObject("answer") {
                putJsonObject("mapValue") {
                    putJsonObject("fields") {
                        put("phoneKey", string(sealed.phoneKey))
                        put("nonce", string(sealed.nonce))
                        put("box", string(sealed.box))
                    }
                }
            }
        },
        mask = "answer",
        mustExist = true,
    )

    /** Tells the computer the person said no. */
    suspend fun refuse(session: String) = commit(
        "links/$session",
        buildJsonObject {
            putJsonObject("answer") { putJsonObject("mapValue") { putJsonObject("fields") { putJsonObject("cancelled") { put("booleanValue", true) } } } }
        },
        mask = "answer",
        mustExist = true,
    )

    // --- Device state: library changes and what's playing ---------------------------------------
    //
    // groups/{group}/state/{device}: when this device last changed the library (the other devices
    // then fetch it from YouTube Music, which stays the only copy of the library), and what it is
    // playing, so another device can offer to continue. Only the device itself writes its state.

    /** Tells the other devices the library changed here, once that change reached YouTube Music. */
    suspend fun markLibrary(group: String) {
        val me = uid()
        commitAll(update("groups/$group/state/$me", buildJsonObject {}, serverTimes = listOf("library"), mask = emptyList()))
    }

    /** What this device plays now, or has paused on. [took] names the state this device continued from. */
    suspend fun publishPlaying(group: String, playing: PlayingState, took: String? = null) {
        val me = uid()
        val fields = buildJsonObject {
            putJsonObject("track") {
                putJsonObject("mapValue") {
                    putJsonObject("fields") {
                        put("id", string(playing.trackId))
                        put("title", string(playing.title.take(TextMax)))
                        put("artist", string(playing.artist.take(TextMax)))
                        playing.thumb?.takeIf { it.length <= TextMax }?.let { put("thumb", string(it)) }
                        playing.durationMs?.let { put("duration", buildJsonObject { put("integerValue", it.toString()) }) }
                    }
                }
            }
            put("position", buildJsonObject { put("integerValue", playing.positionMs.coerceAtLeast(0).toString()) })
            put("playing", bool(playing.playing))
            putJsonObject("queue") {
                putJsonObject("arrayValue") { putJsonArray("values") { playing.queue.take(QueueMax).forEach { add(string(it)) } } }
            }
            put("index", buildJsonObject { put("integerValue", playing.index.coerceIn(0, QueueMax - 1).toString()) })
            if (took != null) put("took", string(took.take(TextMax)))
        }
        val mask = listOf("track", "position", "playing", "queue", "index") + if (took != null) listOf("took") else emptyList()
        commitAll(update("groups/$group/state/$me", fields, serverTimes = listOf("at"), mask = mask))
    }

    /** Every device's state in the group, this one's included; null when this device is no longer in the group. */
    suspend fun states(group: String): List<DeviceState>? {
        val response = call { http.get("$base/groups/$group/state?pageSize=50") { auth(it) } }
        if (response.status.value == 403 || response.status.value == 404) return null
        check(response)
        val documents = json.parseToJsonElement(response.bodyAsText()).jsonObject["documents"] as? kotlinx.serialization.json.JsonArray ?: return emptyList()
        return documents.map { it.jsonObject }.map { doc ->
            val fields = doc["fields"]?.jsonObject ?: JsonObject(emptyMap())
            fun obj(name: String) = fields[name]?.jsonObject
            fun time(name: String) = obj(name)?.get("timestampValue")?.jsonPrimitive?.content?.let { runCatching { java.time.Instant.parse(it).toEpochMilli() }.getOrNull() }
            fun long(value: JsonObject?) = value?.get("integerValue")?.jsonPrimitive?.content?.toLongOrNull()
            val track = obj("track")?.get("mapValue")?.jsonObject?.get("fields")?.jsonObject
            fun trackText(name: String) = track?.get(name)?.jsonObject?.get("stringValue")?.jsonPrimitive?.content
            val queue = (obj("queue")?.get("arrayValue")?.jsonObject?.get("values") as? kotlinx.serialization.json.JsonArray)
                ?.mapNotNull { it.jsonObject["stringValue"]?.jsonPrimitive?.content }.orEmpty()
            val playing = trackText("id")?.let { id ->
                PlayingState(
                    trackId = id, title = trackText("title").orEmpty(), artist = trackText("artist").orEmpty(), thumb = trackText("thumb"),
                    durationMs = long(track?.get("duration")?.jsonObject), positionMs = long(obj("position")) ?: 0,
                    playing = obj("playing")?.get("booleanValue")?.jsonPrimitive?.content == "true",
                    queue = queue.ifEmpty { listOf(id) }, index = (long(obj("index")) ?: 0).toInt(),
                )
            }
            DeviceState(doc["name"]!!.jsonPrimitive.content.substringAfterLast('/'), time("library"), playing, time("at"), obj("took")?.get("stringValue")?.jsonPrimitive?.content)
        }
    }

    // --- Linked devices ---------------------------------------------------------------------------
    //
    // groups/{group} lists its members by anonymous user ID; groups/{group}/devices/{user} describes
    // each one. The phone makes the group the first time it logs a computer in, and leaves a
    // short-lived invite for that computer's QR session. Only the computer that opened the sealed
    // sign-in learns the group's ID, so only it can use the invite. Any member can log any device
    // out, which removes both its description and its membership in one step.

    /** This device's anonymous user ID. */
    suspend fun me(): String = uid()

    /** A current Firebase ID token for this device, for services that check who is asking (Listen Together). */
    suspend fun idToken(): String = token()

    /** Makes a group with this device (the phone) as its first member. */
    suspend fun createGroup(group: String, name: String, kind: String) {
        val me = uid()
        commit("groups/$group", buildJsonObject { putJsonObject("members") { putJsonObject("mapValue") { putJsonObject("fields") { put(me, bool(true)) } } } }, serverTime = "created", mustExist = false)
        describe(group, name, kind)
    }

    /** Lets the computer behind [session] join, for the two minutes the session lasts. */
    suspend fun invite(group: String, session: String) =
        commit("groups/$group/invites/$session", buildJsonObject { put("by", string(uid())) }, serverTime = "created", mustExist = false)

    /** Joins with the invite left for [session], describes this device and uses the invite up. */
    suspend fun join(group: String, session: String, name: String, kind: String) {
        val me = uid()
        commitAll(
            update(
                "groups/$group",
                buildJsonObject { putJsonObject("members") { putJsonObject("mapValue") { putJsonObject("fields") { put(me, string(session)) } } } },
                mask = listOf("members.`$me`"), mustExist = true,
            ),
        )
        describe(group, name, kind)
        runCatching { delete("groups/$group/invites/$session") }
    }

    private suspend fun describe(group: String, name: String, kind: String) = commitAll(
        update(
            "groups/$group/devices/${uid()}",
            buildJsonObject {
                put("name", string(name.take(DeviceNameMax)))
                put("kind", string(kind))
            },
            serverTimes = listOf("linked", "seen"), mustExist = false,
        ),
    )

    /** Marks this device as active now ("Last active"). */
    suspend fun touch(group: String) {
        val me = uid()
        commitAll(touchWrite("groups/$group/devices/$me"))
    }

    private fun touchWrite(path: String) =
        buildJsonObject {
            putJsonObject("transform") {
                put("document", "$documents/$path")
                putJsonArray("fieldTransforms") { add(buildJsonObject { put("fieldPath", "seen"); put("setToServerValue", "REQUEST_TIME") }) }
            }
            putJsonObject("currentDocument") { put("exists", true) }
        }

    /** The group's devices, or null when this device is no longer in the group. */
    suspend fun devices(group: String): List<LinkedDevice>? {
        val response = call { http.get("$base/groups/$group/devices?pageSize=50") { auth(it) } }
        if (response.status.value == 403 || response.status.value == 404) return null
        check(response)
        val documents = json.parseToJsonElement(response.bodyAsText()).jsonObject["documents"] as? kotlinx.serialization.json.JsonArray ?: return emptyList()
        return documents.map { it.jsonObject }.mapNotNull { doc ->
            val fields = doc["fields"]?.jsonObject ?: return@mapNotNull null
            fun text(name: String) = fields[name]?.jsonObject?.get("stringValue")?.jsonPrimitive?.content
            fun time(name: String) = fields[name]?.jsonObject?.get("timestampValue")?.jsonPrimitive?.content?.let { runCatching { java.time.Instant.parse(it).toEpochMilli() }.getOrNull() }
            LinkedDevice(doc["name"]!!.jsonPrimitive.content.substringAfterLast('/'), text("name") ?: "Device", text("kind") ?: "computer", time("linked"), time("seen"))
        }
    }

    /** True while this device is in the group, false once it was logged out, null when that can't be told now. */
    suspend fun stillLinked(group: String): Boolean? = try {
        val response = call { http.get("$base/groups/$group/devices/${uid()}") { auth(it) } }
        when (response.status.value) {
            in 200..299 -> true
            403, 404 -> false
            else -> null
        }
    } catch (e: RelayException) {
        null
    }

    /** Logs [device] out of the group: its description and its membership go together. */
    suspend fun removeDevice(group: String, device: String) = commitAll(
        remove("groups/$group/devices/$device"),
        remove("groups/$group/state/$device"),
        update("groups/$group", buildJsonObject { putJsonObject("members") { putJsonObject("mapValue") { putJsonObject("fields") {} } } }, mask = listOf("members.`$device`"), mustExist = true),
    )

    /** Removes invites this device left that were never used. */
    suspend fun clearInvites(group: String) {
        val response = call { http.get("$base/groups/$group/invites?pageSize=50") { auth(it) } }
        if (response.status.value !in 200..299) return
        val me = uid()
        val documents = json.parseToJsonElement(response.bodyAsText()).jsonObject["documents"] as? kotlinx.serialization.json.JsonArray ?: return
        val old = System.currentTimeMillis() - 3 * 60_000
        documents.map { it.jsonObject }.filter { doc ->
            val fields = doc["fields"]?.jsonObject
            val by = fields?.get("by")?.jsonObject?.get("stringValue")?.jsonPrimitive?.content
            val made = fields?.get("created")?.jsonObject?.get("timestampValue")?.jsonPrimitive?.content?.let { runCatching { java.time.Instant.parse(it).toEpochMilli() }.getOrNull() }
            by == me && (made == null || made < old)
        }.forEach { doc -> runCatching { delete("groups/$group/invites/${doc["name"]!!.jsonPrimitive.content.substringAfterLast('/')}") } }
    }

    private fun bool(value: Boolean) = buildJsonObject { put("booleanValue", value) }

    // --- Firestore and Firebase sign-in ---------------------------------------------------------

    private fun string(value: String) = buildJsonObject { put("stringValue", value) }

    private suspend fun commit(path: String, fields: JsonObject, serverTime: String? = null, mask: String? = null, mustExist: Boolean) =
        commitAll(update(path, fields, listOfNotNull(serverTime), mask?.let(::listOf), mustExist))

    /** One document write. Fields in [mask] but missing from [fields] are removed. */
    private fun update(path: String, fields: JsonObject, serverTimes: List<String> = emptyList(), mask: List<String>? = null, mustExist: Boolean? = null) =
        buildJsonObject {
            putJsonObject("update") {
                put("name", "$documents/$path")
                put("fields", fields)
            }
            if (mask != null) putJsonObject("updateMask") { putJsonArray("fieldPaths") { mask.forEach { add(JsonPrimitive(it)) } } }
            if (serverTimes.isNotEmpty()) putJsonArray("updateTransforms") {
                serverTimes.forEach { add(buildJsonObject { put("fieldPath", it); put("setToServerValue", "REQUEST_TIME") }) }
            }
            if (mustExist != null) putJsonObject("currentDocument") { put("exists", mustExist) }
        }

    private fun remove(path: String) = buildJsonObject { put("delete", "$documents/$path") }

    /** Several writes that happen together or not at all. */
    private suspend fun commitAll(vararg writes: JsonObject) {
        val body = buildJsonObject { putJsonArray("writes") { writes.forEach { add(it) } } }
        val response = call {
            http.post("$base:commit") {
                auth(it)
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }
        }
        check(response)
    }

    /** One retry with a fresh token when Firebase says the old one ran out. */
    private suspend fun call(request: suspend (String) -> HttpResponse): HttpResponse {
        val first = try {
            request(token())
        } catch (e: RelayException) {
            throw e
        } catch (e: Exception) {
            throw RelayException(RelayException.Kind.OFFLINE, "No connection")
        }
        if (first.status.value != 401) return first
        lock.withLock { tokenUntil = 0 }
        return try {
            request(token())
        } catch (e: Exception) {
            throw RelayException(RelayException.Kind.OFFLINE, "No connection")
        }
    }

    private fun io.ktor.client.request.HttpRequestBuilder.auth(token: String) {
        header("Authorization", "Bearer $token")
        config.headers.forEach { (name, value) -> header(name, value) }
    }

    private suspend fun check(response: HttpResponse) {
        val code = response.status.value
        if (code in 200..299) return
        val text = runCatching { response.bodyAsText() }.getOrDefault("")
        throw when {
            code == 409 || "ALREADY_EXISTS" in text -> RelayException(RelayException.Kind.CONFLICT, "Already exists")
            code == 403 && ("API key" in text || "API_KEY" in text || "SERVICE_DISABLED" in text || "has not been used" in text) ->
                RelayException(RelayException.Kind.NOT_SET_UP, "Firebase isn't set up for this yet")
            code == 404 && "database" in text.lowercase() ->
                RelayException(RelayException.Kind.NOT_SET_UP, "There is no Firestore database in the Firebase project yet. In the Firebase console: Firestore Database, Create database.")
            code == 403 && "ACCESS_DENIED" in text ->
                RelayException(RelayException.Kind.NOT_SET_UP, "Firestore refused the project. Check that the Firestore database is created in the Firebase console.")
            code == 403 || code == 400 && "FAILED_PRECONDITION" in text -> RelayException(RelayException.Kind.REFUSED, "Refused")
            code == 404 -> RelayException(RelayException.Kind.REFUSED, "Not found")
            else -> RelayException(RelayException.Kind.OTHER, "Firebase answered $code")
        }
    }

    private suspend fun uid(): String {
        token()
        return uid ?: error("Not signed in")
    }

    /** An ID token for the anonymous user, made once per device and refreshed when it runs out. */
    private suspend fun token(): String = lock.withLock {
        val now = System.currentTimeMillis()
        token?.takeIf { now < tokenUntil }?.let { return it }
        val saved = loadIdentity()
        val answer: JsonObject = try {
            if (saved != null) refresh(saved) ?: signUp() else signUp()
        } catch (e: RelayException) {
            throw e
        } catch (e: Exception) {
            throw RelayException(RelayException.Kind.OFFLINE, "No connection")
        }
        fun text(vararg names: String) = names.firstNotNullOfOrNull { answer[it]?.jsonPrimitive?.content } ?: throw RelayException(RelayException.Kind.OTHER, "Unexpected sign-in answer")
        val fresh = text("idToken", "id_token")
        uid = text("localId", "user_id")
        saveIdentity(text("refreshToken", "refresh_token"))
        // Tokens last an hour; renew a few minutes early.
        tokenUntil = now + (text("expiresIn", "expires_in").toLongOrNull() ?: 3600) * 1000 - 300_000
        token = fresh
        fresh
    }

    private suspend fun signUp(): JsonObject {
        val response = http.post("https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=${config.apiKey}") {
            config.headers.forEach { (name, value) -> header(name, value) }
            contentType(ContentType.Application.Json)
            setBody("""{"returnSecureToken":true}""")
        }
        val text = response.bodyAsText()
        if (response.status.value !in 200..299) throw when {
            "CONFIGURATION_NOT_FOUND" in text ->
                RelayException(RelayException.Kind.NOT_SET_UP, "Authentication isn't turned on in the Firebase project. In the Firebase console: Authentication, Get started, then turn on Anonymous.")
            "ADMIN_ONLY_OPERATION" in text || "OPERATION_NOT_ALLOWED" in text ->
                RelayException(RelayException.Kind.NOT_SET_UP, "Anonymous sign-in is off in the Firebase project. In the Firebase console: Authentication, Sign-in method, Anonymous.")
            "API key" in text || "API_KEY" in text || "blocked" in text -> RelayException(RelayException.Kind.NOT_SET_UP, "The Firebase API key doesn't allow this app")
            else -> RelayException(RelayException.Kind.OTHER, "Firebase sign-in answered ${response.status.value}")
        }
        return json.parseToJsonElement(text).jsonObject
    }

    /** Null when the saved identity is no longer valid, so a new one is made. */
    private suspend fun refresh(refreshToken: String): JsonObject? {
        val response = http.post("https://securetoken.googleapis.com/v1/token?key=${config.apiKey}") {
            config.headers.forEach { (name, value) -> header(name, value) }
            contentType(ContentType.Application.FormUrlEncoded)
            setBody("grant_type=refresh_token&refresh_token=${refreshToken.encodeURLParameter()}")
        }
        if (response.status.value == 400) return null
        if (response.status.value !in 200..299) throw RelayException(RelayException.Kind.OTHER, "Firebase sign-in answered ${response.status.value}")
        return json.parseToJsonElement(response.bodyAsText()).jsonObject
    }
}
