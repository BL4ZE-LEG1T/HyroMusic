package hyro.music.desktop.together

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import hyro.music.desktop.data.ArtistRef
import hyro.music.desktop.data.Track
import hyro.music.desktop.player.PlayerController
import hyro.music.link.together.RoomPhase
import hyro.music.link.together.RoomState
import hyro.music.link.together.RoomTrack
import hyro.music.link.together.TogetherClient
import hyro.music.link.together.TogetherException
import hyro.music.link.together.TogetherIdentity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Listen Together on this PC: joins the room through the shared [TogetherClient] and keeps the
 * player in step with it. While in a room, the player's buttons send controls to the room, and
 * the room's state (not the button press) moves the music, the same for everyone.
 */
class TogetherSession(
    private val client: TogetherClient?,
    private val player: PlayerController,
    private val scope: CoroutineScope,
    /** This install's ID and the name others see, kept in the settings. */
    private val identity: () -> TogetherIdentity,
    private val say: (String) -> Unit,
) {
    val available: Boolean get() = client != null

    /** The room connection, for the room page's host and suggestion actions. */
    fun client(): TogetherClient = client!!
    val state: StateFlow<RoomState>? get() = client?.state

    /** What went wrong starting or joining, in words for the person. */
    var problem by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set

    private var following: Job? = null
    private var appliedQueue = -1
    private var appliedTrack: String? = null
    private var lastSeekAt = 0L
    private var seenRequests = emptySet<String>()

    fun start() = enter { client!!.start(identity()) }

    fun join(code: String) = enter { client!!.join(code, identity()) }

    private fun enter(action: suspend () -> Unit) {
        if (client == null || busy) return
        problem = null
        busy = true
        scope.launch {
            try {
                action()
                follow()
            } catch (e: TogetherException) {
                problem = if (e.updateRequired) "Update Hyro Music to join this room." else e.message
            } finally {
                busy = false
            }
        }
    }

    fun leave() {
        val c = client ?: return
        stopFollowing()
        scope.launch { c.leave() }
    }

    /** After a room ended: back to the start screen. */
    fun dismiss() {
        stopFollowing()
        scope.launch { client?.leave() }
    }

    private fun stopFollowing() {
        following?.cancel()
        following = null
        player.room = null
        appliedQueue = -1
        appliedTrack = null
        seenRequests = emptySet()
    }

    // --- Keeping the player in step ---------------------------------------------------------------

    private fun follow() {
        val c = client ?: return
        player.room = remote
        following?.cancel()
        following = scope.launch {
            while (true) {
                val room = c.state.value
                when (room.phase) {
                    RoomPhase.IN_ROOM -> {
                        step(c, room)
                        notices(room)
                    }
                    RoomPhase.ENDED -> {
                        player.followPause()
                        player.room = null
                        room.ending?.let { say(it.message) }
                        return@launch
                    }
                    RoomPhase.IDLE -> {
                        player.room = null
                        return@launch
                    }
                    else -> Unit
                }
                delay(250)
            }
        }
    }

    /** One look at the room: right queue and song, playing or not at the right moment, and not drifting. */
    private fun step(c: TogetherClient, room: RoomState) {
        val playback = room.playback
        val track = playback.track
        if (track == null) {
            player.followPause()
            return
        }
        if (room.queue.seq != appliedQueue || track.videoId != appliedTrack || player.current?.id != track.videoId) {
            var tracks = room.queue.items.map(::toTrack)
            var index = playback.queueIndex.takeIf { it in tracks.indices && tracks[it].id == track.videoId }
                ?: tracks.indexOfFirst { it.id == track.videoId }
            if (index < 0) {
                tracks = listOf(toTrack(track))
                index = 0
            }
            player.followQueue(tracks, index)
            appliedQueue = room.queue.seq
            appliedTrack = track.videoId
        }
        if (!player.isLoaded) return
        val serverNow = c.serverNow()
        val target = playback.positionAt(serverNow)
        val here = player.engine.positionMs.value
        val now = System.currentTimeMillis()
        when {
            // A start scheduled a moment ahead: wait at the starting point.
            playback.isPlaying && serverNow < playback.anchorMs -> {
                player.followPause()
                if (abs(here - playback.positionMs) > 300) player.followSeek(playback.positionMs)
            }
            playback.isPlaying && !player.engine.isPlaying.value -> {
                player.followSeek(target)
                player.followResume()
                lastSeekAt = now
            }
            !playback.isPlaying && player.engine.isPlaying.value -> {
                player.followPause()
                player.followSeek(target)
            }
            // More than a little off, and not right after a seek that's still settling: catch up.
            abs(here - target) > DriftMs && now - lastSeekAt > 2_000 && !runningOut(track.durationMs, here, target) -> {
                player.followSeek(target)
                lastSeekAt = now
            }
        }
    }

    /** Join requests (for the host) and refusals the server sent, as short notes. */
    private fun notices(room: RoomState) {
        val ids = room.requests.map { it.requestId }.toSet()
        room.requests.filter { it.requestId !in seenRequests }.forEach { say("${it.displayName} wants to join your room") }
        seenRequests = ids
        room.lastError?.let {
            say(it)
            client?.clearError()
        }
    }

    // --- The player's buttons, in a room ------------------------------------------------------------

    private val remote = object : PlayerController.Room {
        private val room get() = client!!.state.value

        /** Under host-only control a guest's song choice becomes a suggestion. */
        private fun orSuggest(tracks: List<Track>, act: () -> Unit) {
            if (room.mayControl) return act()
            tracks.take(5).forEach { client!!.suggest(toRoomTrack(it)) }
            say(if (tracks.size == 1) "Suggested to the host" else "Suggested ${tracks.size.coerceAtMost(5)} songs to the host")
        }

        private fun controlled(act: () -> Unit) = if (room.mayControl) act() else say("Only the host controls the music in this room")

        override fun play(tracks: List<Track>, start: Int) = orSuggest(listOf(tracks[start.coerceIn(tracks.indices)])) {
            client!!.playTracks(tracks.take(26).map(::toRoomTrack), start.coerceAtMost(25))
        }

        override fun addToQueue(tracks: List<Track>, next: Boolean) = orSuggest(tracks) { client!!.queueAdd(tracks.map(::toRoomTrack), next) }

        override fun jumpTo(index: Int) = controlled { client!!.jumpTo(index) }

        override fun toggle() = controlled {
            val c = client!!
            if (room.playback.isPlaying) c.pause(c.playheadNow()) else c.play(c.playheadNow())
        }

        override fun next() = controlled { client!!.next() }

        override fun previous() = controlled {
            val c = client!!
            // Like the player on its own: restart the song first, go back on a second press.
            if (c.playheadNow() > 3_000) c.seek(0) else c.previous()
        }

        override fun seekTo(ms: Long) = controlled { client!!.seek(ms) }

        override fun remove(index: Int) = controlled {
            room.queue.items.getOrNull(index)?.let { client!!.queueRemove(it.videoId) }
        }

        override fun clearUpNext() = controlled { client!!.queueClear() }

        /** The host moves the room on when the song ends; everyone else waits for that. */
        override fun ended() {
            if (!room.isHost) return
            val c = client!!
            if (room.playback.queueIndex < room.queue.items.lastIndex) c.next() else c.pause(room.playback.track?.durationMs ?: c.playheadNow())
        }
    }

    companion object {
        /** How far this PC may drift from the room before it jumps back in. */
        const val DriftMs = 800L

        /**
         * The room and this player are both at the song's end. Listed lengths are whole seconds, so
         * the song plays on a little past them: catching up here would replay its last moments.
         */
        internal fun runningOut(lengthMs: Long?, here: Long, target: Long): Boolean =
            lengthMs != null && lengthMs > 0 && minOf(here, target) >= lengthMs - 1_500

        fun toTrack(t: RoomTrack) = Track(
            id = t.videoId,
            title = t.title.ifBlank { "Song" },
            artists = t.artist.split(", ").filter { it.isNotBlank() }.map { ArtistRef(it) },
            durationSec = t.durationMs?.let { (it / 1000).toInt() },
            thumb = t.thumbnailUrl,
        )

        fun toRoomTrack(t: Track) = RoomTrack(
            videoId = t.id,
            title = t.title,
            artist = t.artists.joinToString(", ") { it.name },
            thumbnailUrl = t.thumb?.takeIf { it.startsWith("https://") },
            durationMs = t.durationSec?.let { it * 1000L },
        )
    }
}
