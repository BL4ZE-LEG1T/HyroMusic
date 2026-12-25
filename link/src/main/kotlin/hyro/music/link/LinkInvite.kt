package hyro.music.link

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * What the computer's QR code says: a one-time session ID, the computer's public key for this code
 * only, and a plain label for the phone to show ("Windows PC"). Never a password, token or cookie.
 */
class LinkInvite(val session: String, val key: ByteArray, val label: String) {
    fun toText(): String = "$Scheme?v=1&s=$session&k=${LinkCrypto.b64(key)}&n=${URLEncoder.encode(label, "UTF-8")}"

    companion object {
        const val Scheme = "hyromusic://link"
        private val Session = Regex("^[A-Za-z0-9_-]{22}$")
        private val Key = Regex("^[A-Za-z0-9_-]{87}$")
        const val LabelMax = 40

        /** Null for anything that isn't exactly one of these codes, such as a web link. */
        fun parse(text: String): LinkInvite? = runCatching {
            if (!text.startsWith("$Scheme?") || text.length > 400) return null
            val values = text.substringAfter('?').split('&').associate { it.substringBefore('=') to it.substringAfter('=', "") }
            if (values["v"] != "1") return null
            val session = values["s"]?.takeIf(Session::matches) ?: return null
            val key = values["k"]?.takeIf(Key::matches)?.let(LinkCrypto::unb64) ?: return null
            // Proves it is a real point on the curve.
            LinkCrypto.publicKey(key)
            LinkInvite(session, key, cleanLabel(URLDecoder.decode(values["n"].orEmpty(), "UTF-8")))
        }.getOrNull()

        /** Letters, digits, spaces and a little punctuation, short enough for one line. */
        fun cleanLabel(label: String): String =
            label.filter { it.isLetterOrDigit() || it in " -_.'()" }.trim().take(LabelMax).ifBlank { "a computer" }
    }
}

/**
 * The sign-in the phone hands over: the same values "Login with token" shows. Only ever travels
 * sealed by [LinkCrypto]. [from] names the phone, for the computer's list of devices.
 */
@Serializable
class LinkCredentials(
    val cookie: String,
    val visitorData: String? = null,
    val dataSyncId: String? = null,
    val accountName: String? = null,
    val accountEmail: String? = null,
    val channelHandle: String? = null,
    val from: String? = null,
    /** The phone's device group, which the computer joins ("Linked devices"). */
    val group: String? = null,
) {
    override fun toString() = "LinkCredentials(hidden)"

    fun toBytes(): ByteArray = json.encodeToString(serializer(), this).encodeToByteArray()

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        fun fromBytes(bytes: ByteArray): LinkCredentials = json.decodeFromString(serializer(), bytes.decodeToString())
    }
}
