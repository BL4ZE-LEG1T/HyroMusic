package hyro.music.desktop.account

import com.sun.jna.platform.win32.Crypt32Util
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/** Who is signed in. Nothing here gives access to the account. */
@Serializable
data class Profile(val name: String, val email: String? = null, val avatar: String? = null)

/**
 * What YouTube Music needs to recognize the account: the same three values the Android app keeps.
 * [cookie] is as good as a password, so this is never printed and only ever stored encrypted.
 */
@Serializable
class Session(
    val cookie: String,
    val visitorData: String?,
    val dataSyncId: String?,
    val profile: Profile? = null,
    /** When Google signed in, in milliseconds. Unknown for sessions saved before this was kept. */
    val signedInAt: Long? = null,
) {
    fun with(profile: Profile) = Session(cookie, visitorData, dataSyncId, profile, signedInAt)
    fun signedIn(at: Long) = Session(cookie, visitorData, dataSyncId, profile, at)
    override fun toString() = "Session(hidden)"

    /** Tells accounts apart without saying whose they are. */
    val fingerprint: String
        get() = MessageDigest.getInstance("SHA-256").digest((dataSyncId ?: profile?.email ?: profile?.name ?: "").encodeToByteArray())
            .take(8).joinToString("") { "%02x".format(it) }
}

interface SessionStore {
    fun load(): Session?
    fun save(session: Session)
    fun clear()
}

/**
 * One file that only this Windows user on this PC can decrypt (Windows Data Protection, what browsers
 * use for their cookies too). Windows Credential Manager holds at most 2.5 KB per entry, which a
 * Google session can exceed.
 */
class EncryptedSessionStore(private val file: File) : SessionStore {
    /** An unreadable file, such as one copied from another PC, counts as signed out. */
    override fun load(): Session? {
        if (!file.exists()) return null
        return runCatching { Json.decodeFromString(Session.serializer(), Crypt32Util.cryptUnprotectData(file.readBytes()).decodeToString()) }.getOrNull()
    }

    override fun save(session: Session) {
        file.parentFile.mkdirs()
        val temp = File(file.path + ".tmp")
        temp.writeBytes(Crypt32Util.cryptProtectData(Json.encodeToString(Session.serializer(), session).encodeToByteArray()))
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    override fun clear() {
        file.delete()
    }
}

/** Turns DevTools' cookie list into a request header, or null when Google has not signed anyone in yet. */
internal fun cookieHeader(devToolsJson: String?): String? {
    val cookies = runCatching { Json.parseToJsonElement(devToolsJson.orEmpty()).jsonObject["cookies"]!!.jsonArray }.getOrNull() ?: return null
    val pairs = cookies.mapNotNull { c ->
        val name = c.jsonObject["name"]?.jsonPrimitive?.contentOrNull
        val value = c.jsonObject["value"]?.jsonPrimitive?.contentOrNull
        if (name.isNullOrEmpty() || value == null) null else name to value
    }
    // The same cookie the Android app checks for.
    return if (pairs.any { it.first == "SAPISID" && it.second.isNotEmpty() }) pairs.joinToString("; ") { "${it.first}=${it.second}" } else null
}

/** What the page says about itself: visitor data, account id and whether it is signed in. */
internal class PageIdentity(val visitorData: String?, val dataSyncId: String?, val signedIn: Boolean)

/** [result] is a JSON list wrapped in a JSON string, which is how WebView2 returns text from a page. */
internal fun pageIdentity(result: String?): PageIdentity? = runCatching {
    val list = Json.parseToJsonElement(Json.parseToJsonElement(result!!).jsonPrimitive.content) as JsonArray
    fun text(i: Int) = (list[i] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    PageIdentity(text(0), text(1)?.substringBefore("||"), text(2) == "true")
}.getOrNull()
