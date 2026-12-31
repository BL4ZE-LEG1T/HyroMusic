package hyro.music.desktop

import hyro.music.link.together.TogetherIdentity
import hyro.music.link.together.TogetherClient
import hyro.music.desktop.together.TogetherSession
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import hyro.music.desktop.account.AccountManager
import hyro.music.desktop.account.AccountService
import hyro.music.desktop.account.ComputerRelay
import hyro.music.desktop.account.EncryptedSessionStore
import hyro.music.desktop.account.GroupRelay
import hyro.music.desktop.account.Handoff
import hyro.music.desktop.account.LibrarySync
import hyro.music.desktop.account.LinkedDevices
import hyro.music.desktop.account.PhoneLogin
import hyro.music.desktop.account.YouTubeAccountService
import hyro.music.desktop.account.forComputer
import hyro.music.desktop.account.forGroup
import hyro.music.desktop.data.ArtLoader
import hyro.music.desktop.data.LibraryStore
import hyro.music.desktop.data.MusicRepository
import hyro.music.desktop.data.toTrack
import hyro.music.desktop.download.Downloads
import hyro.music.desktop.player.PlayerController
import hyro.music.desktop.player.PlayerEngine
import hyro.music.desktop.player.StreamResolver
import com.music.innertube.video.MusicVideoQuality
import hyro.music.desktop.player.mpv.MpvPicture
import hyro.music.desktop.player.mpv.MpvPlayerEngine
import hyro.music.desktop.player.video.Metered
import hyro.music.desktop.player.video.PicturePlayer
import hyro.music.desktop.player.video.SongVersions
import hyro.music.desktop.player.video.VideoController
import hyro.music.desktop.player.video.VideoStreams
import hyro.music.desktop.theme.colors
import hyro.music.desktop.ui.AppState
import hyro.music.desktop.ui.Dialog
import hyro.music.desktop.ui.shell.HyroApp
import hyro.music.desktop.ui.shell.HyroLogo
import hyro.music.desktop.ui.shell.WindowResizeHelper
import hyro.music.desktop.update.Updater
import hyro.music.desktop.update.Version
import hyro.music.link.LinkRelay
import hyro.music.link.RelayConfig
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.io.PrintStream

/** Builds the app around an audio [engine], so tests can pass a silent one. */
fun createApp(
    engine: PlayerEngine,
    audioAvailable: Boolean,
    scope: CoroutineScope,
    service: (MusicRepository, File) -> AccountService = { repo, dir -> YouTubeAccountService(repo, File(dir, "sign-in-browser")) },
    /** Where phone sign-ins meet; tests pass a stand-in so they never reach the real project. */
    relay: (File) -> Pair<ComputerRelay, GroupRelay>? = { dir -> firebaseRelay(dir)?.let { it.forComputer() to it.forGroup() } },
    /** Listen Together; tests leave it out so they never reach the real server. */
    together: (File, CoroutineScope) -> TogetherClient? = { dir, s ->
        // For development: -Dhyro.together.server=http://127.0.0.1:8787 uses a local server, without signing in to Firebase.
        val local = System.getProperty("hyro.together.server")
        if (local != null) TogetherClient(togetherHttp, { "local" }, s, local)
        else firebaseRelay(dir)?.let { link -> TogetherClient(togetherHttp, { link.idToken() }, s) }
    },
    /** The silent player of music videos; tests leave it out. */
    makePicture: (() -> PicturePlayer?)? = null,
): AppState {
    val dir = LibraryStore.defaultDir()
    val store = LibraryStore(dir, scope)
    val repo = MusicRepository()
    val accounts = service(repo, dir)
    val account = AccountManager(accounts, EncryptedSessionStore(File(dir, "account.bin")), scope)
    lateinit var app: AppState
    val sync = LibrarySync(store, accounts.library, scope, account::recheck, { app.say(it) })
    account.onReady = sync::start
    // A short local note of why sessions ended, to tell Google ending them from a reply that couldn't be read.
    account.onEnded = { note -> runCatching { keepNote(File(dir, "account-notes.txt"), note) } }
    val downloads = Downloads(File(dir, "downloads"), scope, StreamResolver::resolveStream)
    ArtLoader.kept = downloads::coverFor
    val player = PlayerController(engine, store, scope, audioAvailable, { id -> downloads.streamOf(id)?.let { Result.success(it) } ?: StreamResolver.resolveStream(id) }, repo::radio)
    val relays = relay(dir)
    val linked = LinkedDevices(relays?.second, scope, File(dir, "link-group.txt"), LinkedDevices.computerName())
    val phone = PhoneLogin(relays?.first, account, scope, File(dir, "link-pending.txt"), onLinked = linked::join)
    // Signing out here leaves the phone's devices too; being logged out from another device signs out here.
    account.onGone = { forget ->
        sync.stop(forget)
        if (forget) linked.leave()
    }
    val handoff = Handoff(relays?.second, linked, player, scope) { ids -> continueTracks(ids) }
    linked.onChecked = handoff::check
    handoff.onLibraryChanged = sync::syncNow
    handoff.say = { app.say(it) }
    sync.onSentHere = handoff::libraryChanged
    handoff.start()
    linked.onRemoved = {
        account.signOut()
        app.say("This PC was logged out from another of your devices")
    }
    val rooms = TogetherSession(together(dir, scope), player, scope, identity = {
        val settings = store.settings
        val device = settings.togetherDevice.ifBlank {
            java.util.UUID.randomUUID().toString().also { id -> store.updateSettings { it.copy(togetherDevice = id) } }
        }
        TogetherIdentity(device, settings.togetherName.ifBlank { account.profile?.name?.substringBefore(' ') ?: "Hyro listener" })
    }, say = { app.say(it) })
    val streams = VideoStreams()
    val video = makePicture?.let {
        VideoController(
            player, scope, streams::find, streams::forget, repo::videoType, Metered::check,
            mode = { store.settings.video },
            // Without a graphics card, large pictures are slow to draw.
            quality = { store.settings.videoQuality.let { q -> if (q == MusicVideoQuality.AUTO && app.glass.noGpu) MusicVideoQuality.P480 else q } },
            makePicture = it,
        )
    }
    val version = Version.of(System.getProperty("jpackage.app-version"))
    val updater = Updater(dir, version, store, player, scope, note = { line -> runCatching { keepNote(File(dir, "update-log.txt"), line, 200) } })
    updater.say = { app.say(it) }
    // A new version never takes the place of something the person is in the middle of: it waits its turn.
    var waiting: Job? = null
    updater.onShow = {
        waiting?.cancel()
        // Already open: it shows the news by itself, and must not come back once it is closed.
        if (app.dialog != Dialog.Update) waiting = scope.launch {
            snapshotFlow { app.dialog == null && app.menu == null }.first { it }
            if (updater.hasNews) app.dialog = Dialog.Update
        }
    }
    app = AppState(store, repo, player, account, sync, scope, phone, linked, handoff, rooms, updater, video, video?.let { SongVersions(player, File(dir, "video-choices.json"), it::typeOf) }, downloads)
    downloads.say = { app.say(it) }
    downloads.start()
    video?.start()
    sync.follow(player)
    account.restore()
    return app
}

/**
 * The shared YouTube code prints everything it reads from a library, and a stack trace for every
 * empty list. Song lists don't belong in a console, so those lines are dropped and the rest is kept.
 */
private class QuietStream(out: PrintStream) : PrintStream(out, true) {
    private var inTrace = false

    override fun println(x: Any?) {
        val line = x.toString()
        inTrace = "No content found for browseId" in line || (inTrace && line.startsWith("\tat "))
        if (!inTrace && !line.startsWith("[UPLOAD_DEBUG]")) super.println(x)
    }
}

fun main() {
    System.setOut(QuietStream(System.out))
    System.setErr(QuietStream(System.err))
    // Two copies would overwrite each other's library, and keep an update from replacing the app.
    val only = OnlyCopy(LibraryStore.defaultDir())
    if (!only.isFirst) return only.showFirst()
    run(only)
}

private fun run(only: OnlyCopy) = application {
    val app = remember {
        val engine = MpvPlayerEngine()
        createApp(engine, engine.isDllAvailable, CoroutineScope(SupervisorJob() + Dispatchers.Main), makePicture = { MpvPicture.create() })
    }
    val close = {
        app.account.cancelSignIn()
        app.store.flush()
        app.downloads?.flush()
        app.video?.release()
        app.player.engine.release()
        exitApplication()
    }
    LaunchedEffect(Unit) {
        app.updater?.onRestart = close
        app.updater?.start()
    }
    val window = rememberWindowState(size = DpSize(1320.dp, 820.dp), position = WindowPosition(Alignment.Center))
    Window(
        onCloseRequest = close,
        state = window,
        title = app.player.current?.let { "${it.title} · Hyro Music" } ?: "Hyro Music",
        icon = remember { HyroLogo?.let { BitmapPainter(it) } },
        undecorated = true,
        onPreviewKeyEvent = app::onKey,
    ) {
        LaunchedEffect(Unit) {
            WindowResizeHelper.attach(this@Window.window)
            snapshotFlow { window.placement }.collect { WindowResizeHelper.showFrame(this@Window.window, it == WindowPlacement.Floating) }
        }
        LaunchedEffect(Unit) {
            only.onShow {
                window.isMinimized = false
                val frame = this@Window.window
                // Windows only lets a window come forward by itself while it is always on top.
                frame.isAlwaysOnTop = true
                frame.toFront()
                frame.isAlwaysOnTop = false
            }
        }
        LaunchedEffect(Unit) {
            snapshotFlow { window.isMinimized }.collect {
                app.minimized = it
                app.video?.windowShows = !it
            }
        }
        val colors = app.store.settings.theme.colors
        LaunchedEffect(colors) { WindowResizeHelper.colorFrame(this@Window.window, colors.base, colors.isDark) }
        HyroApp(app, window, close)
    }
}

/** Adds a dated line and keeps only the last ones. */
internal fun keepNote(file: File, note: String, keep: Int = 30) {
    val lines = (if (file.exists()) file.readLines() else emptyList()) + "${java.time.LocalDateTime.now().withNano(0)}  $note"
    file.writeText(lines.takeLast(keep).joinToString("\n", postfix = "\n"))
}

/**
 * The Firebase project that carries phone sign-ins, written into the app when it is built (from
 * desktop/firebase.local.properties, or else the Android app's google-services.json). Null when
 * neither was there, which hides "Log in with your phone".
 */
private val relays = HashMap<File, LinkRelay?>()

/** WebSockets for Listen Together; reads never time out, because rooms are quiet for long stretches. */
private val togetherHttp by lazy {
    HttpClient(OkHttp) {
        engine { config { readTimeout(0, java.util.concurrent.TimeUnit.MILLISECONDS); pingInterval(20, java.util.concurrent.TimeUnit.SECONDS) } }
        install(io.ktor.client.plugins.websocket.WebSockets)
    }
}

private fun firebaseRelay(dir: File): LinkRelay? = synchronized(relays) { relays.getOrPut(dir) { makeRelay(dir) } }

private fun makeRelay(dir: File): LinkRelay? {
    val settings = java.util.Properties()
    AppState::class.java.getResourceAsStream("/hyro-relay.properties")?.use(settings::load) ?: return null
    val project = settings.getProperty("projectId")?.takeIf { it.isNotBlank() } ?: return null
    val key = settings.getProperty("apiKey")?.takeIf { it.isNotBlank() } ?: return null
    val (load, save) = PhoneLogin.identityStore(File(dir, "link-identity.bin"))
    val http = HttpClient(OkHttp) {
        install(HttpTimeout) {
            connectTimeoutMillis = 8_000
            requestTimeoutMillis = 15_000
        }
    }
    return LinkRelay(RelayConfig(project, key), http, load, save)
}

/** The songs behind another device's queue, in order, fetched from YouTube Music 50 at a time. */
private suspend fun continueTracks(ids: List<String>): List<hyro.music.desktop.data.Track> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
    val found = ids.chunked(50).flatMap { chunk -> com.music.innertube.YouTube.queue(videoIds = chunk).getOrNull().orEmpty() }.associateBy { it.id }
    ids.mapNotNull { found[it]?.toTrack() }
}
