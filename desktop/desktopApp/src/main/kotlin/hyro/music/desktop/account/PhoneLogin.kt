package hyro.music.desktop.account

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sun.jna.platform.win32.Crypt32Util
import hyro.music.link.Answer
import hyro.music.link.LinkCredentials
import hyro.music.link.LinkCrypto
import hyro.music.link.LinkInvite
import hyro.music.link.LinkRelay
import hyro.music.link.RelayException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.KeyPair
import java.security.SecureRandom

/** The relay as the computer uses it: [LinkRelay] in the app, a stand-in in tests. */
interface ComputerRelay {
    suspend fun create(session: String)
    suspend fun createCode(code: String, session: String, key: ByteArray, label: String): Boolean
    suspend fun answer(session: String): Answer
    suspend fun delete(path: String)
}

fun LinkRelay.forComputer(): ComputerRelay = object : ComputerRelay {
    override suspend fun create(session: String) = this@forComputer.create(session)
    override suspend fun createCode(code: String, session: String, key: ByteArray, label: String) = this@forComputer.createCode(code, session, key, label)
    override suspend fun answer(session: String) = this@forComputer.answer(session)
    override suspend fun delete(path: String) = this@forComputer.delete(path)
}

/**
 * "Log in with your phone". Every QR code carries a new one-time session and a new key pair, lasts
 * two minutes and is then replaced. The phone seals its sign-in with the key; only this computer
 * can open it. Sessions and codes are deleted from the relay as soon as they are answered, run out
 * or the window closes, and any left behind by a crash are deleted at the next start.
 */
class PhoneLogin(
    private val relay: ComputerRelay?,
    private val account: AccountManager,
    private val scope: CoroutineScope,
    /** Sessions and codes still in the relay, so a crash doesn't leave them there. */
    private val pending: File,
    /** What the phone shows: "Log in on Windows PC?" */
    val label: String = "Windows PC",
    /** How long each code shows before a new one takes its place. */
    private val lifetime: Long = Lifetime,
    /** Joins the phone's device group after the login ("Linked devices"). */
    private val onLinked: suspend (group: String, session: String) -> Unit = { _, _ -> },
) {
    sealed interface State {
        data object Idle : State
        data object Preparing : State

        /** [code] and [check] are there when a code is shown instead of only the QR code. */
        class Showing(val invite: LinkInvite, val code: String?, val check: String?, val until: Long) : State
        data object Checking : State
        /** [note] says what didn't work besides the login itself. */
        class Done(val name: String, val note: String? = null) : State
        class Failed(val message: String, val retry: Boolean = true) : State
    }

    /** Whether this build knows which Firebase project to use. */
    val available: Boolean get() = relay != null

    var state by mutableStateOf<State>(State.Idle)
        private set
    var withCode by mutableStateOf(false)
        private set

    private var job: Job? = null
    private val random = SecureRandom()

    init {
        if (relay != null) scope.launch(Dispatchers.IO) { runCatching { clearLeftovers() } }
    }

    /** Shows a QR code, and also a six-digit code when [code] is true. Replaces whatever was showing. */
    fun start(code: Boolean = withCode) {
        val relay = relay ?: return run { state = State.Failed(NotSetUp, retry = false) }
        withCode = code
        val previous = job
        job = scope.launch {
            previous?.cancel()
            previous?.join()
            rounds(relay)
        }
    }

    /** The window closed: stop asking and remove what is in the relay. */
    fun stop() {
        job?.cancel()
        job = null
        state = State.Idle
    }

    private suspend fun rounds(relay: ComputerRelay) {
        while (true) {
            state = State.Preparing
            val keys = LinkCrypto.newKeyPair()
            val key = LinkCrypto.publicBytes(keys.public)
            val session = LinkCrypto.newSessionId()
            val made = mutableListOf("links/$session")
            try {
                remember(made)
                relay.create(session)
                val code = if (withCode) newCode(relay, session, key)?.also { made += "codes/$it"; remember(made) } else null
                if (withCode && code == null) return fail("Couldn't make a code. Try again.")
                val until = System.currentTimeMillis() + lifetime
                state = State.Showing(LinkInvite(session, key, label), code, code?.let { LinkCrypto.checkCode(key) }, until)
                when (val answer = wait(relay, session, until)) {
                    is Answer.Signed -> {
                        forget(relay, made)
                        return finish(answer, keys, session)
                    }
                    Answer.Cancelled -> {
                        forget(relay, made)
                        return fail("Login was cancelled on your phone.")
                    }
                    // Ran out: a new code takes its place.
                    else -> forget(relay, made)
                }
            } catch (e: RelayException) {
                withContext(NonCancellable) { forget(relay, made) }
                return fail(explain(e), retry = e.kind != RelayException.Kind.NOT_SET_UP)
            } finally {
                // Closing the window cancels this; the relay still gets cleaned.
                withContext(NonCancellable) { if (made.isNotEmpty()) forget(relay, made) }
            }
        }
    }

    /** Asks every second and a half until the phone answers or the code runs out. A lost connection only skips a turn. */
    private suspend fun wait(relay: ComputerRelay, session: String, until: Long): Answer? {
        while (System.currentTimeMillis() < until) {
            delay(Poll)
            val answer = try {
                relay.answer(session)
            } catch (e: RelayException) {
                if (e.kind == RelayException.Kind.OFFLINE) continue else throw e
            }
            when (answer) {
                Answer.Waiting -> Unit
                Answer.Gone -> return null
                else -> return answer
            }
        }
        return null
    }

    private suspend fun finish(answer: Answer.Signed, keys: KeyPair, session: String) {
        state = State.Checking
        val credentials = runCatching { LinkCredentials.fromBytes(LinkCrypto.open(answer.sealed, keys, session)) }.getOrNull()
            ?: return fail("What the phone sent couldn't be opened. Try again.")
        val profile = credentials.accountName?.takeIf { it.isNotBlank() }?.let { Profile(it, credentials.accountEmail?.takeIf(String::isNotBlank)) }
        val signedIn = account.signInWith(Session(credentials.cookie, credentials.visitorData, credentials.dataSyncId, profile))
        if (!signedIn) return fail(account.error ?: "YouTube Music didn't accept the account from your phone. Try again.")
        // The login stands even if joining the phone's devices doesn't work.
        val note = credentials.group?.let { group ->
            runCatching { onLinked(group, session) }.exceptionOrNull()?.let { "This PC couldn't be added to your linked devices. You can still use it." }
        }
        state = State.Done(account.profile?.name ?: profile?.name ?: "your account", note)
    }

    private fun fail(message: String, retry: Boolean = true) {
        state = State.Failed(message, retry)
    }

    /** A free six-digit code. Taken codes are skipped. */
    private suspend fun newCode(relay: ComputerRelay, session: String, key: ByteArray): String? {
        repeat(6) {
            val code = (random.nextInt(900_000) + 100_000).toString()
            if (relay.createCode(code, session, key, label)) return code
        }
        return null
    }

    private suspend fun forget(relay: ComputerRelay, made: MutableList<String>) {
        if (made.isEmpty()) return
        made.toList().forEach { path -> runCatching { relay.delete(path) }.onSuccess { made -= path } }
        remember(made)
    }

    private suspend fun clearLeftovers() {
        val relay = relay ?: return
        val left = withContext(Dispatchers.IO) { if (pending.exists()) pending.readLines().filter { it.isNotBlank() } else emptyList() }
        if (left.isEmpty()) return
        forget(relay, left.toMutableList())
    }

    private suspend fun remember(made: List<String>) = withContext(Dispatchers.IO) {
        runCatching {
            if (made.isEmpty()) pending.delete() else {
                pending.parentFile?.mkdirs()
                pending.writeText(made.joinToString("\n"))
            }
        }
    }

    private fun explain(e: RelayException) = when (e.kind) {
        RelayException.Kind.OFFLINE -> "No internet connection. Connect and try again."
        RelayException.Kind.NOT_SET_UP -> "Phone sign-in isn't ready yet. ${e.message}"
        RelayException.Kind.REFUSED -> "The sign-in service refused the request. Try again in a moment."
        else -> "Something went wrong (${e.message}). Try again."
    }

    companion object {
        /** A little under two minutes, so the code disappears here before the server stops accepting it. */
        const val Lifetime = 115_000L
        const val Poll = 1_500L
        const val NotSetUp = "Phone sign-in isn't set up in this copy of Hyro Music"

        /** The anonymous Firebase identity, encrypted for this Windows user like the session. */
        fun identityStore(file: File): Pair<() -> String?, (String) -> Unit> =
            { runCatching { Crypt32Util.cryptUnprotectData(file.readBytes()).decodeToString() }.getOrNull() } to
                { token: String -> runCatching { file.parentFile?.mkdirs(); file.writeBytes(Crypt32Util.cryptProtectData(token.encodeToByteArray())) } }
    }
}
