package hyro.music.desktop.account

import kotlinx.coroutines.delay
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The outside world of an account: Google's page and YouTube Music. Tests use a fake one. */
interface AccountService {
    /** False where this app has no way to show Google's page or keep the session safe. */
    val supported: Boolean

    sealed interface Login {
        class Done(val session: Session) : Login
        data object Cancelled : Login
        class Failed(val reason: String) : Login
    }

    suspend fun isOnline(): Boolean

    /** Opens Google's page and waits until someone has signed in or closed it. */
    suspend fun login(): Login
    fun cancelLogin()

    enum class Problem { OFFLINE, EXPIRED }
    /** [why] says in plain words why a check failed. It never contains anything from the account. */
    class Check(val profile: Profile?, val problem: Problem?, val why: String? = null)

    /** Asks YouTube Music who the current session belongs to. */
    suspend fun check(): Check

    /** Makes every request use [session], or none. */
    suspend fun use(session: Session?)

    /** The library of whoever is in use. Belongs here so a pretend account never reaches a real library. */
    val library: RemoteLibrary
}

/** Signing in and out, and staying signed in. State changes happen on the UI thread. */
class AccountManager(private val service: AccountService, private val sessions: SessionStore, private val scope: CoroutineScope) {
    var profile by mutableStateOf<Profile?>(null)
        private set
    var signingIn by mutableStateOf(false)
        private set

    /** Google ended the session. The profile stays visible with a way to sign in again. */
    var expired by mutableStateOf(false)
        private set

    /** Why Google's session ended, and when, once it has. Nothing personal is in it. */
    var ended by mutableStateOf<String?>(null)
        private set

    /** Told why a session ended, to keep a note of it. */
    var onEnded: (note: String) -> Unit = {}

    /** When the session in use was signed in, if known. */
    private var signedInAt: Long? = null

    /** Why the last sign-in did not work, in words for the user. */
    var error by mutableStateOf<String?>(null)
        private set

    /** Goes up whenever requests start to answer for someone else, so open pages load again. */
    var generation by mutableIntStateOf(0)
        private set
    val supported: Boolean get() = service.supported

    /** YouTube Music confirmed the account, given by its fingerprint. */
    var onReady: (account: String) -> Unit = {}

    /** The account can't be used anymore; [forget] is true when the user signed out. */
    var onGone: (forget: Boolean) -> Unit = {}

    private var job: Job? = null

    /** Picks up the saved session. Being offline keeps you signed in; only YouTube's "no" ends it. */
    fun restore() {
        job = scope.launch {
            val saved = withContext(Dispatchers.IO) { sessions.load() } ?: return@launch
            service.use(saved)
            signedInAt = saved.signedInAt
            profile = saved.profile ?: Profile("YouTube Music")
            generation++
            confirm(saved)
        }
    }

    /** Asks until there is a clear answer, which can take a while when starting without internet. */
    private suspend fun confirm(session: Session) {
        while (true) {
            val result = service.check()
            when {
                result.profile != null -> {
                    profile = result.profile
                    val complete = session.with(result.profile)
                    withContext(Dispatchers.IO) { runCatching { sessions.save(complete) } }
                    onReady(complete.fingerprint)
                    return
                }
                result.problem == AccountService.Problem.EXPIRED -> return expire(result.why)
                else -> delay(Retry)
            }
        }
    }

    private suspend fun expire(why: String?) {
        ended = endedNote(why, signedInAt, System.currentTimeMillis())
        onEnded(ended!!)
        onGone(false)
        expired = true
        service.use(null)
        generation++
    }

    /** Something was refused. Finds out whether the session ended or only that request failed. */
    fun recheck() {
        if (profile == null || expired || signingIn) return
        scope.launch { service.check().takeIf { it.problem == AccountService.Problem.EXPIRED && !expired }?.let { expire(it.why) } }
    }

    fun signIn() {
        if (signingIn) return
        job?.cancel()
        error = null
        signingIn = true
        job = scope.launch {
            try {
                if (!service.isOnline()) {
                    error = NoInternet
                    return@launch
                }
                when (val result = service.login()) {
                    AccountService.Login.Cancelled -> Unit
                    is AccountService.Login.Failed -> error = result.reason
                    is AccountService.Login.Done -> accept(result.session)
                }
            } finally {
                signingIn = false
            }
        }
    }

    /**
     * A session handed over by the phone. It is checked with YouTube Music like any sign-in and
     * replaces a session that ended. True once YouTube Music accepted it.
     */
    suspend fun signInWith(session: Session): Boolean {
        if (signingIn) cancelSignIn()
        job?.cancel()
        error = null
        if (!service.isOnline()) {
            error = NoInternet
            return false
        }
        return accept(session)
    }

    private suspend fun accept(fresh: Session): Boolean {
        val session = fresh.signedIn(System.currentTimeMillis())
        signedInAt = session.signedInAt
        ended = null
        service.use(session)
        val check = service.check()
        val who = check.profile
        if (who == null) {
            service.use(null)
            error = if (check.problem == AccountService.Problem.OFFLINE) NoInternet else "Google signed you in, but YouTube Music didn't accept the account. Try again."
            return false
        }
        profile = who
        expired = false
        generation++
        withContext(Dispatchers.IO) { runCatching { sessions.save(session.with(who)) } }
            .onFailure { error = "You're signed in, but Windows couldn't store the session safely. You'll have to sign in again after a restart." }
        onReady(session.with(who).fingerprint)
        return true
    }

    fun cancelSignIn() = service.cancelLogin()

    fun signOut() {
        job?.cancel()
        onGone(true)
        profile = null
        expired = false
        error = null
        scope.launch {
            withContext(Dispatchers.IO) { sessions.clear() }
            service.use(null)
            generation++
        }
    }

    fun clearError() {
        error = null
    }

    private companion object {
        const val Retry = 30_000L
        const val NoInternet = "Hyro Music can't reach YouTube Music. Check your internet connection, then try again."
    }
}

/** "YouTube Music refused the session (error 401), 3 days after signing in." */
internal fun endedNote(why: String?, signedInAt: Long?, now: Long): String {
    val reason = why ?: "YouTube Music stopped accepting the session"
    val age = signedInAt?.let { now - it }?.takeIf { it >= 0 } ?: return "$reason."
    val minutes = age / 60_000
    val after = when {
        minutes < 60 -> "$minutes min"
        minutes < 48 * 60 -> "${minutes / 60} h"
        else -> "${minutes / (24 * 60)} days"
    }
    return "$reason, $after after signing in."
}
