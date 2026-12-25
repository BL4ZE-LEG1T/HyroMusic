package hyro.music.bish4l.utils

import hyro.music.bish4l.extensions.toMediaItem
import hyro.music.bish4l.models.toMediaMetadata
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.camera.core.ImageProxy
import com.google.firebase.FirebaseApp
import com.music.innertube.utils.parseCookieString
import hyro.music.bish4l.constants.AccountChannelHandleKey
import hyro.music.bish4l.constants.AccountEmailKey
import hyro.music.bish4l.constants.AccountNameKey
import hyro.music.bish4l.constants.DataSyncIdKey
import hyro.music.bish4l.constants.InnerTubeCookieKey
import hyro.music.bish4l.constants.VisitorDataKey
import hyro.music.link.LinkCredentials
import hyro.music.link.LinkQr
import hyro.music.link.LinkRelay
import hyro.music.link.RelayConfig
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.flow.first
import java.security.MessageDigest

/**
 * Logging in on a computer from the phone ("Scan QR to log in on desktop"). The computer's QR code
 * holds a one-time session and a public key; the phone seals its sign-in with that key and hands it
 * over through Firestore, which only ever sees the sealed box. It uses Firestore's web API, so it
 * works the same in the build without Google Play services.
 */
object DesktopLink {
    @Volatile
    private var relay: LinkRelay? = null

    /** Null when this build has no Firebase project (no google-services.json). */
    fun relay(context: Context): LinkRelay? {
        relay?.let { return it }
        val app = context.applicationContext
        val firebase = FirebaseApp.getApps(app).firstOrNull() ?: return null
        val projectId = firebase.options.projectId ?: return null
        val identity = app.getSharedPreferences("hyro_link", Context.MODE_PRIVATE)
        // Firebase keys may be limited to this app; these headers say which app is asking.
        val headers = buildMap {
            put("X-Android-Package", app.packageName)
            signingCertificate(app)?.let { put("X-Android-Cert", it) }
        }
        val http = HttpClient(OkHttp) {
            install(HttpTimeout) {
                connectTimeoutMillis = 8_000
                requestTimeoutMillis = 15_000
            }
        }
        return LinkRelay(
            RelayConfig(projectId, firebase.options.apiKey, headers), http,
            loadIdentity = { identity.getString("identity", null) },
            saveIdentity = { identity.edit().putString("identity", it).apply() },
        ).also { relay = it }
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("hyro_link", Context.MODE_PRIVATE)

    /** This phone's device group and the identity that made it, once it has logged a computer in. */
    fun group(context: Context): String? = prefs(context).getString("group", null)

    /** The name other devices see: the one set in Android's settings, or else the model. */
    fun deviceName(context: Context): String {
        val set = runCatching { android.provider.Settings.Global.getString(context.contentResolver, "device_name") }.getOrNull()
        val model = if (Build.MODEL.startsWith(Build.MANUFACTURER, ignoreCase = true)) Build.MODEL else "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}"
        return (set?.takeIf { it.isNotBlank() } ?: model).take(hyro.music.link.DeviceNameMax)
    }

    /**
     * Gets this phone's group ready for a computer to join through [session]: makes the group the
     * first time, then leaves an invite that lasts as long as the session. Null when that didn't
     * work, in which case the computer is logged in without joining.
     */
    suspend fun prepareGroup(context: Context, relay: LinkRelay, session: String): String? = runCatching {
        val prefs = prefs(context)
        val me = relay.me()
        var group = prefs.getString("group", null)?.takeIf { prefs.getString("groupBy", null) == me }
        if (group == null) {
            group = hyro.music.link.LinkCrypto.newSessionId()
            relay.createGroup(group, deviceName(context), "phone")
            prefs.edit().putString("group", group).putString("groupBy", me).apply()
        }
        relay.invite(group, session)
        group
    }.getOrNull()

    private var lastCheck = 0L

    /**
     * The app came to the front: keeps "Last active" fresh, clears invites that were never used,
     * and notices when another device logged this phone out, in which case it signs out here.
     * Only a definite answer counts; offline or a lost identity changes nothing.
     */
    suspend fun onAppVisible(context: Context) {
        val now = System.currentTimeMillis()
        if (now - lastCheck < 60_000) return
        lastCheck = now
        val prefs = prefs(context)
        val group = prefs.getString("group", null) ?: return
        val relay = relay(context) ?: return
        val me = runCatching { relay.me() }.getOrNull() ?: return
        if (prefs.getString("groupBy", null) != me) {
            prefs.edit().remove("group").remove("groupBy").apply()
            return
        }
        when (relay.stillLinked(group)) {
            false -> {
                prefs.edit().remove("group").remove("groupBy").apply()
                hyro.music.bish4l.App.forgetAccount(context)
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    android.widget.Toast.makeText(context, context.getString(hyro.music.bish4l.R.string.link_logged_out_remotely), android.widget.Toast.LENGTH_LONG).show()
                }
            }
            true -> {
                if (now - prefs.getLong("touched", 0) > 15 * 60_000) {
                    runCatching { relay.touch(group) }.onSuccess { prefs.edit().putLong("touched", now).apply() }
                }
                runCatching { relay.clearInvites(group) }
            }
            null -> Unit
        }
    }

    // --- Continue on phone, and faster library sync -----------------------------------------------

    /** Another device's song, offered to continue on this phone. */
    class Offer(val state: hyro.music.link.DeviceState, val from: String) {
        val playing: hyro.music.link.PlayingState get() = state.playing!!
    }

    /** What to offer right now; the main screen shows it as a message with a Continue button. */
    val offer = kotlinx.coroutines.flow.MutableStateFlow<Offer?>(null)

    /** Library changes made while this is in the future came from a sync, not from the person. */
    @Volatile var pullingUntil = 0L

    /** Tells the other devices the library changed here (they fetch it from YouTube Music). */
    suspend fun markLibrary(context: Context) {
        if (System.currentTimeMillis() < pullingUntil) return
        val group = group(context) ?: return
        val relay = relay(context) ?: return
        runCatching { relay.markLibrary(group) }
    }

    suspend fun publish(context: Context, playing: hyro.music.link.PlayingState) {
        val group = group(context) ?: return
        val relay = relay(context) ?: return
        val prefs = prefs(context)
        val took = prefs.getString("took", null)
        relay.publishPlaying(group, playing, took)
        if (took != null) prefs.edit().remove("took").apply()
    }

    /**
     * Looks at the other devices' states: returns true when one of them changed the library since
     * the last look (then this phone syncs with YouTube Music), and updates [offer].
     * [current] and [playing] describe this phone's player.
     */
    suspend fun lookAround(context: Context, current: String?, playing: Boolean): Boolean {
        val group = group(context) ?: return false
        val relay = relay(context) ?: return false
        val prefs = prefs(context)
        val me = runCatching { relay.me() }.getOrNull() ?: return false
        val states = runCatching { relay.states(group) }.getOrNull() ?: return false
        val others = states.filter { it.device != me }
        val newest = others.mapNotNull { it.libraryAt }.maxOrNull() ?: 0
        val mark = prefs.getLong("libraryMark", -1)
        prefs.edit().putLong("libraryMark", maxOf(mark, newest)).apply()
        val changed = mark >= 0 && newest > mark

        val now = System.currentTimeMillis()
        val dismissed = prefs.getStringSet("dismissed", emptySet()).orEmpty()
        val takenOver = states.mapNotNull { it.took }.toSet()
        val names = runCatching { relay.devices(group) }.getOrNull().orEmpty().associate { it.id to it.name }
        offer.value = if (playing) null else others
            .filter { it.playing != null && it.at != null && it.tag !in dismissed && it.tag !in takenOver }
            .filter { now - it.at!! < if (it.playing!!.playing) 20 * 60_000L else 3 * 60 * 60_000L }
            .filter { it.playing!!.trackId != current }
            .maxByOrNull { it.at!! }
            ?.let { Offer(it, names[it.device] ?: context.getString(hyro.music.bish4l.R.string.continue_other_device)) }
        return changed
    }

    fun dismiss(context: Context) {
        val chosen = offer.value ?: return
        offer.value = null
        remember(context, chosen.state.tag)
    }

    /** The other device's queue, as media items, ready to play here; empty when it couldn't be loaded. */
    suspend fun accept(context: Context): Pair<Offer, List<androidx.media3.common.MediaItem>>? {
        val chosen = offer.value ?: return null
        offer.value = null
        remember(context, chosen.state.tag)
        val ids = chosen.playing.queue
        val found = ids.chunked(50).flatMap { chunk -> com.music.innertube.YouTube.queue(videoIds = chunk).getOrNull().orEmpty() }.associateBy { it.id }
        val items = ids.mapNotNull { found[it]?.toMediaMetadata()?.toMediaItem() }
        // The other device, if it's a computer, pauses once it sees this.
        prefs(context).edit().putString("took", chosen.state.tag).apply()
        return chosen to items
    }

    private fun remember(context: Context, tag: String) {
        val prefs = prefs(context)
        val kept = prefs.getStringSet("dismissed", emptySet()).orEmpty().toMutableSet().apply { add(tag) }
        prefs.edit().putStringSet("dismissed", kept.toList().takeLast(20).toSet()).apply()
    }

    /** The sign-in to hand over, the same values "Login with token" shows. Null when not signed in. */
    suspend fun credentials(context: Context, group: String? = null): LinkCredentials? {
        val settings = context.dataStore.data.first()
        val cookie = settings[InnerTubeCookieKey].orEmpty()
        if ("SAPISID" !in parseCookieString(cookie)) return null
        return LinkCredentials(
            cookie = cookie,
            visitorData = settings[VisitorDataKey]?.takeIf { it.isNotBlank() },
            dataSyncId = settings[DataSyncIdKey]?.takeIf { it.isNotBlank() },
            accountName = settings[AccountNameKey]?.takeIf { it.isNotBlank() },
            accountEmail = settings[AccountEmailKey]?.takeIf { it.isNotBlank() },
            channelHandle = settings[AccountChannelHandleKey]?.takeIf { it.isNotBlank() },
            from = deviceName(context),
            group = group,
        )
    }

    /** Reads a QR code from a camera frame's brightness plane. */
    fun decode(image: ImageProxy): String? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer.duplicate().apply { rewind() }
        val stride = plane.rowStride
        val bytes = ByteArray(maxOf(stride * image.height, buffer.remaining()))
        buffer.get(bytes, 0, buffer.remaining())
        return LinkQr.decode(bytes, image.width, image.height, stride)
    }

    @Suppress("DEPRECATION")
    private fun signingCertificate(context: Context): String? = runCatching {
        val manager = context.packageManager
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            manager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo?.apkContentsSigners
        } else {
            manager.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
        }
        val first = signatures?.firstOrNull() ?: return null
        MessageDigest.getInstance("SHA-1").digest(first.toByteArray()).joinToString("") { "%02X".format(it) }
    }.getOrNull()
}
