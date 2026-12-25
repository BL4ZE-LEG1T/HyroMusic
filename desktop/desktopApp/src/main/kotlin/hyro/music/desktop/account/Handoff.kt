package hyro.music.desktop.account

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import hyro.music.desktop.data.Track
import hyro.music.desktop.player.PlayerController
import hyro.music.link.DeviceState
import hyro.music.link.PlayingState
import hyro.music.link.QueueMax
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * "Continue on desktop" and faster library sync, through each device's state in the group.
 *
 * This PC writes what it plays when the song or play/pause changes and once a minute while it
 * plays. After each check of the group (once a minute, and when the window comes to the front) it
 * reads the other devices' states: a newer library change there starts a sync with YouTube Music,
 * which holds the only copy of the library; a song another device paused or played recently is
 * offered to continue here; and if another device continued from this PC, this PC pauses.
 */
class Handoff(
    private val relay: GroupRelay?,
    private val linked: LinkedDevices,
    private val player: PlayerController,
    private val scope: CoroutineScope,
    /** Songs for these IDs, in that order, as far as they can be found. */
    private val load: suspend (List<String>) -> List<Track>,
) {
    /** Another device's song, offered to continue here. */
    class Offer(val state: DeviceState, val from: String) {
        val playing: PlayingState get() = state.playing!!
    }

    var offer by mutableStateOf<Offer?>(null)
        private set
    var busy by mutableStateOf(false)
        private set

    /** Another device changed the library: fetch it from YouTube Music. */
    var onLibraryChanged: () -> Unit = {}
    var say: (String) -> Unit = {}

    private var libraryMark: Long? = null
    private val dismissed = HashSet<String>()
    private var paused: String? = null
    private var took: String? = null
    private var published: Pair<String, Boolean>? = null
    private var publishedAt = 0L

    /** Watches the player and writes what it plays. */
    fun start() {
        scope.launch {
            while (true) {
                delay(3_000)
                runCatching { publishIfChanged() }
            }
        }
    }

    /** This PC changed the library and the change reached YouTube Music. */
    fun libraryChanged() {
        val relay = relay ?: return
        val group = linked.group ?: return
        scope.launch { runCatching { relay.markLibrary(group) } }
    }

    /** Called after each successful check of the group. */
    suspend fun check() {
        val relay = relay ?: return
        val group = linked.group ?: return
        val me = linked.me ?: return
        val states = runCatching { relay.states(group) }.getOrNull() ?: return
        val mine = states.firstOrNull { it.device == me }
        val others = states.filter { it.device != me }

        val newest = others.mapNotNull { it.libraryAt }.maxOrNull()
        val mark = libraryMark
        // The first look only notes where things stand: the PC syncs when it starts anyway.
        if (mark != null && newest != null && newest > mark) onLibraryChanged()
        libraryMark = maxOf(mark ?: 0, newest ?: 0)

        if (mine != null && mine.at != null && paused != mine.tag && others.any { it.took == mine.tag }) {
            paused = mine.tag
            if (player.engine.isPlaying.value) {
                player.toggle()
                say("Paused: you continued on ${nameOf(others.first { it.took == mine.tag }.device)}")
            }
        }

        val now = System.currentTimeMillis()
        val takenOver = states.mapNotNull { it.took }.toSet()
        offer = others
            .filter { it.playing != null && it.at != null && it.tag !in dismissed && it.tag !in takenOver && fresh(it, now) }
            .filter { it.playing!!.trackId != player.current?.id }
            .maxByOrNull { it.at!! }
            ?.takeIf { !player.engine.isPlaying.value }
            ?.let { Offer(it, nameOf(it.device)) }
    }

    fun dismiss() {
        offer?.let { dismissed += it.state.tag }
        offer = null
    }

    /** Plays the other device's queue here from where it is now. */
    fun accept() {
        val chosen = offer ?: return
        offer = null
        dismissed += chosen.state.tag
        scope.launch {
            busy = true
            try {
                val playing = chosen.playing
                val tracks = runCatching { load(playing.queue) }.getOrDefault(emptyList())
                if (tracks.isEmpty()) return@launch say("Couldn't load ${playing.title}. Check your internet connection.")
                val index = tracks.indexOfFirst { it.id == playing.trackId }.takeIf { it >= 0 } ?: 0
                player.play(tracks, index)
                // Seeking works once the song has started.
                withTimeoutOrNull(15_000) {
                    while (!(player.current?.id == tracks[index].id && player.engine.isPlaying.value)) delay(100)
                }
                val position = chosen.state.positionNow()
                if (position > 2_000) player.seekTo(position)
                took = chosen.state.tag
                publishIfChanged(force = true)
            } finally {
                busy = false
            }
        }
    }

    private suspend fun publishIfChanged(force: Boolean = false) {
        val relay = relay ?: return
        val group = linked.group ?: return
        val track = player.current ?: return
        val playing = player.engine.isPlaying.value
        val now = System.currentTimeMillis()
        val key = track.id to playing
        if (!force && key == published && !(playing && now - publishedAt > 60_000)) return
        val entries = player.queue.entries
        val index = player.queue.index.coerceAtLeast(0)
        // Up to 100 songs around the current one.
        val from = (index - 10).coerceIn(0, (entries.size - QueueMax).coerceAtLeast(0))
        val window = entries.drop(from).take(QueueMax).map { it.track.id }
        relay.publishPlaying(
            group,
            PlayingState(
                trackId = track.id, title = track.title, artist = track.artists.joinToString(", ") { it.name }, thumb = track.thumb,
                durationMs = track.durationSec?.let { it * 1000L } ?: player.engine.durationMs.value.takeIf { it > 0 },
                positionMs = player.toSongTime(player.engine.positionMs.value), playing = playing,
                queue = window.ifEmpty { listOf(track.id) }, index = (index - from).coerceAtLeast(0),
            ),
            took = took,
        )
        took = null
        published = key
        publishedAt = now
    }

    private fun nameOf(device: String) = linked.devices?.firstOrNull { it.id == device }?.name ?: "your other device"

    companion object {
        /** A song still playing elsewhere is offered for this long after its last update, a paused one for longer. */
        const val PlayingFresh = 20 * 60_000L
        const val PausedFresh = 3 * 60 * 60_000L

        fun fresh(state: DeviceState, now: Long): Boolean {
            val age = now - (state.at ?: return false)
            return age < if (state.playing?.playing == true) PlayingFresh else PausedFresh
        }
    }
}
