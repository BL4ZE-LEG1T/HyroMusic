package hyro.music.desktop.account

import com.music.innertube.YouTube
import hyro.music.desktop.data.MusicRepository
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import kotlin.concurrent.thread

/**
 * Signs in the way the Android app does: Google's own page in a web view, then YouTube Music's
 * session from it. The password only ever goes to Google's page. [browserData] holds the web view's
 * files while it is open and is deleted afterwards.
 */
class YouTubeAccountService(private val repo: MusicRepository, private val browserData: File) : AccountService {
    @Volatile private var window: WebViewWindow? = null

    override val supported: Boolean get() = WebViewWindow.supported
    override val library: RemoteLibrary = YouTubeLibrary()

    override suspend fun isOnline(): Boolean = withContext(Dispatchers.IO) { withTimeoutOrNull(12_000) { YouTube.visitorData().isSuccess } == true }

    override suspend fun login(): AccountService.Login {
        val result = CompletableDeferred<AccountService.Login>()
        browserData.deleteRecursively()
        val opened = WebViewWindow("Sign in to Hyro Music", browserData, LoginPage) { url -> if (url.startsWith(Music)) capture(result) }
        window = opened
        thread(name = "hyro-sign-in", isDaemon = true) {
            runCatching { opened.run() }.onFailure {
                result.complete(AccountService.Login.Failed("Windows couldn't open the sign-in window (${it.message}). Install Microsoft Edge WebView2, then try again."))
            }
            // Closed by hand, unless a result came first.
            result.complete(AccountService.Login.Cancelled)
            window = null
            forget()
        }
        try {
            return result.await()
        } finally {
            opened.close()
        }
    }

    /** The page reloads a few times on the way in, so it only counts once it says someone is signed in. */
    private fun WebViewWindow.capture(result: CompletableDeferred<AccountService.Login>) = evaluate(Identity) { answer ->
        val page = pageIdentity(answer)
        if (page != null && page.signedIn) cookies(Music) { json ->
            cookieHeader(json)?.let { result.complete(AccountService.Login.Done(Session(it, page.visitorData, page.dataSyncId))) }
        }
    }

    /** The browser lets go of its files a moment after the window closes. */
    private fun forget() {
        repeat(20) {
            if (browserData.deleteRecursively() || !browserData.exists()) return
            Thread.sleep(500)
        }
    }

    override fun cancelLogin() {
        window?.close()
    }

    override suspend fun check(): AccountService.Check = withContext(Dispatchers.IO) {
        val answer = withTimeoutOrNull(20_000) { YouTube.accountInfo() }
        currentCoroutineContext().ensureActive()
        val info = answer?.getOrNull()
        if (info != null) AccountService.Check(Profile(info.name, info.email?.takeIf { it.isNotBlank() }, info.thumbnailUrl), null)
        else AccountService.Check(null, problemOf(answer?.exceptionOrNull()), reasonOf(answer?.exceptionOrNull()))
    }

    override suspend fun use(session: Session?) = repo.useAccount(session)

    companion object {
        private const val Music = "https://music.youtube.com"
        private const val LoginPage = "https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com"
        private const val Identity =
            "(function(){var c=(window.yt&&window.yt.config_)||{};return JSON.stringify([c.VISITOR_DATA||null,c.DATASYNC_ID||null,c.LOGGED_IN===true])})()"

        /**
         * Only a clear "no" ends a session: a refused request, or an answer without an account in it.
         * Server trouble and lost connections leave it alone.
         */
        /**
         * In plain words, for the note on why a session ended: the kind of answer and, for an answer
         * that couldn't be read, the place in the shared code that gave up. Never anything personal.
         */
        internal fun reasonOf(error: Throwable?): String = when (error) {
            null -> "YouTube Music didn't answer"
            is ResponseException -> "YouTube Music refused the session (error ${error.response.status.value})"
            is NullPointerException -> "YouTube Music answered without an account in it" +
                (error.stackTrace.firstOrNull { it.className.startsWith("com.music.innertube") }?.let { " (read at ${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber})" } ?: "")
            else -> "YouTube Music's answer couldn't be used (${error.javaClass.simpleName})"
        }

        internal fun problemOf(error: Throwable?): AccountService.Problem = when (error) {
            is ResponseException -> if (error.response.status.value in listOf(401, 403)) AccountService.Problem.EXPIRED else AccountService.Problem.OFFLINE
            is NullPointerException -> AccountService.Problem.EXPIRED
            else -> AccountService.Problem.OFFLINE
        }
    }
}
