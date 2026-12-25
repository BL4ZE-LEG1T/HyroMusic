package hyro.music.bish4l.utils

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.crashlytics.CustomKeysAndValues
import com.google.firebase.crashlytics.FirebaseCrashlytics
import hyro.music.bish4l.BuildConfig
import timber.log.Timber
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.SSLException

/**
 * Reports problems that do not crash the app: records them in Crashlytics as non-fatal
 * issues (with custom keys) and logs an Analytics `app_error` event.
 *
 * Privacy: no account data, names, emails, cookies, search text or file paths. Exception
 * messages are scrubbed of URL query strings, IP addresses, emails and storage paths
 * before they are sent. Custom keys are limited to the screen route template, the
 * current song's video ID, the network type and app build info.
 *
 * [userReport] is different: a person sends it on purpose from a "Report a problem" form, with
 * their own words (scrubbed the same way) and technical details the form describes.
 *
 * Safe without Firebase (forks built without google-services.json): every call is a no-op.
 */
object ErrorReporter {

    enum class Category(val key: String) {
        PLAYBACK("playback"),
        NETWORK("network"),
        API("api"),
        DOWNLOAD("download"),
        STORAGE("storage"),
        LOGIN("login"),
        PERMISSION("permission"),
        OTHER("other"),
    }

    private const val TAG = "ErrorReporter"

    /** Same category and exception type recorded at most this often per app session. */
    private const val MAX_RECORDS_PER_KIND = 3

    @Volatile private var appContext: Context? = null
    @Volatile private var crashlytics: FirebaseCrashlytics? = null
    @Volatile private var analytics: FirebaseAnalytics? = null
    @Volatile private var currentScreen: String = "start"
    private val recordCounts = ConcurrentHashMap<String, Int>()

    /** Call once from Application.onCreate, after Firebase has started. */
    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        if (FirebaseApp.getApps(app).isEmpty()) {
            Timber.tag(TAG).i("Firebase not configured; error reporting disabled")
            return
        }
        crashlytics = runCatching { FirebaseCrashlytics.getInstance() }.getOrNull()
        analytics = runCatching { FirebaseAnalytics.getInstance(app) }.getOrNull()
        crashlytics?.apply {
            setCustomKey("app_version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            setCustomKey("flavor", if (BuildConfig.CAST_AVAILABLE) "gms" else "foss")
            setCustomKey("abi", Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown")
            setCustomKey("screen", currentScreen)
            setCustomKey("song_id", "none")
        }
        // The existing reportException() call sites (mostly network/API calls) report here.
        exceptionReporter = { throwable -> record(throwable, Category.API) }
    }

    /** Navigation route template, e.g. "album/{browseId}" → "album". No arguments are kept. */
    fun setScreen(route: String?) {
        val screen = route?.substringBefore('/')?.substringBefore('?')?.take(40).orEmpty().ifBlank { "unknown" }
        if (screen == currentScreen) return
        currentScreen = screen
        crashlytics?.setCustomKey("screen", screen)
        crashlytics?.log("screen: $screen")
    }

    /** Current song's YouTube video ID (a public content ID, not user data). */
    fun setSong(mediaId: String?) {
        crashlytics?.setCustomKey("song_id", mediaId?.take(64) ?: "none")
    }

    /** Breadcrumb attached to the next crash or non-fatal report. Never pass user-entered text. */
    fun breadcrumb(message: String) {
        crashlytics?.log(message.take(200))
    }

    /** Records [throwable] as a non-fatal issue plus an Analytics event. */
    fun record(throwable: Throwable, category: Category, detail: String? = null) {
        Timber.tag(TAG).w(throwable, "[%s] %s", category.key, detail.orEmpty())
        val c = crashlytics
        val a = analytics
        if (c == null && a == null) return

        val network = networkType()
        val offline = network == "none" || throwable.causes().any { it.isConnectivityError() }

        a?.logEvent("app_error", Bundle().apply {
            putString("category", category.key)
            putString("error_type", throwable.javaClass.simpleName.take(100))
            putString("screen", currentScreen)
            putString("network", network)
            putString("offline", offline.toString())
            detail?.let { putString("detail", scrub(it).take(100)) }
        })
        if (c == null) return

        val kind = "${category.key}:${throwable.javaClass.name}"
        val count = recordCounts.merge(kind, 1, Int::plus) ?: 1
        if (offline || count > MAX_RECORDS_PER_KIND) {
            // Expected while offline, or a repeat: keep it as a breadcrumb only.
            c.log("${category.key}: ${throwable.javaClass.simpleName} (${if (offline) "offline" else "repeat"})")
            return
        }
        c.recordException(
            sanitize(throwable),
            CustomKeysAndValues.Builder()
                .putString("category", category.key)
                .putString("network_type", network)
                .putString("detail", detail?.let(::scrub)?.take(100).orEmpty())
                .build(),
        )
    }

    /**
     * A problem without an exception, such as a denied permission that blocks a feature.
     * Logged to Analytics and as a Crashlytics breadcrumb, not as a Crashlytics issue:
     * these are user choices, not bugs.
     */
    fun problem(category: Category, what: String) {
        Timber.tag(TAG).i("[%s] %s", category.key, what)
        breadcrumb("${category.key}: $what")
        analytics?.logEvent("app_problem", Bundle().apply {
            putString("category", category.key)
            putString("what", what.take(100))
            putString("screen", currentScreen)
        })
    }

    /**
     * A report someone sent from a form, as a non-fatal issue with [keys] attached. Not limited like
     * [record], and kept until there is a connection. False in debug builds and when Firebase isn't configured.
     */
    fun userReport(kind: String, message: String, keys: Map<String, String>): Boolean {
        // Debug builds never send anything (see app/build.gradle.kts): don't claim they did.
        if (BuildConfig.DEBUG) return false
        val c = crashlytics ?: return false
        val values = CustomKeysAndValues.Builder().putString("category", "user_report").putString("report", kind)
            .putString("what_happened", scrub(message).trim().take(1_000).ifEmpty { "(nothing written)" })
        keys.forEach { (name, value) -> values.putString(name, value.take(1_000)) }
        c.recordException(UserReport(kind), values.build())
        return true
    }

    /** One issue per form in Crashlytics, whatever people write. */
    private class UserReport(kind: String) : Exception("Reported by a user: $kind")

    private fun networkType(): String {
        val cm = appContext?.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return "unknown"
        return try {
            val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return "none"
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "vpn"
                else -> "other"
            }
        } catch (_: SecurityException) {
            "unknown"
        }
    }

    private fun Throwable.causes(): Sequence<Throwable> =
        generateSequence(this) { it.cause?.takeIf { cause -> cause !== it } }.take(10)

    private fun Throwable.isConnectivityError(): Boolean =
        this is UnknownHostException || this is ConnectException || this is SocketTimeoutException ||
            this is NoRouteToHostException || (this is SSLException && message?.contains("reset", true) == true)

    private val urlQuery = Regex("""(https?://[^\s?#"')]+)[?#][^\s"')]*""")
    private val ipv4 = Regex("""\b\d{1,3}(\.\d{1,3}){3}\b""")
    private val email = Regex("""[\w.+-]+@[\w-]+\.[\w.]+""")
    private val storagePath = Regex("""(content://|/storage/|/sdcard/|/mnt/)\S*""")

    /** Removes query strings (tokens, signatures, ip=), IPs, emails and file paths. */
    fun scrub(text: String): String = text
        .replace(urlQuery, "$1?…")
        .replace(email, "<email>")
        .replace(ipv4, "<ip>")
        .replace(storagePath, "<path>")

    /**
     * Returns [throwable] unchanged when its messages contain nothing to scrub (so the
     * Crashlytics issue keeps the real exception type), otherwise a copy with scrubbed
     * messages and the original stack traces.
     */
    private fun sanitize(throwable: Throwable): Throwable {
        val chain = throwable.causes().toList()
        if (chain.none { t -> t.message?.let { scrub(it) != it } == true }) return throwable
        var rebuilt: Throwable? = null
        for (t in chain.asReversed()) {
            rebuilt = ScrubbedException(t, rebuilt)
        }
        return rebuilt ?: throwable
    }

    private class ScrubbedException(original: Throwable, cause: Throwable?) :
        Exception("${original.javaClass.name}: ${original.message?.let(::scrub)}", cause) {
        init {
            stackTrace = original.stackTrace
        }
    }
}
