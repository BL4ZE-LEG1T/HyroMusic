package hyro.music.link.together

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Listen Together, as both apps see it: the room's state built from the server's frames. The
 * protocol follows BitChord's (github.com/kushagrasinghx/BitChord, GPL-3.0).
 */

/** Where Hyro's room server lives. */
object TogetherServer {
    const val Default = "https://hyro-listen-together.hyromusic-app.workers.dev"
    const val Protocol = 1
}

/** A song in a room: enough to find and show it. Each device finds its own stream. */
@Serializable
data class RoomTrack(
    val videoId: String,
    val title: String = "",
    val artist: String = "",
    val thumbnailUrl: String? = null,
    val durationMs: Long? = null,
    val fromAutoplay: Boolean = false,
    val addedBy: String? = null,
    val addedByName: String? = null,
)

/** Where the room is: [positionMs] was true at server time [anchorMs]. */
@Serializable
data class RoomPlayback(
    val seq: Int = 0,
    val track: RoomTrack? = null,
    val queueSeq: Int = 0,
    val queueIndex: Int = -1,
    val queueLength: Int = 0,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val anchorMs: Long = 0,
    val updatedBy: String? = null,
    val startedBy: String? = null,
    val startedByName: String? = null,
    val autoplayEnabled: Boolean = false,
) {
    /** Where every device should be at server time [serverMs]. Before a scheduled start, it holds. */
    fun positionAt(serverMs: Long): Long {
        if (!isPlaying) return positionMs
        val position = positionMs + (serverMs - anchorMs).coerceAtLeast(0)
        return track?.durationMs?.takeIf { it > 0 }?.let { position.coerceAtMost(it) } ?: position
    }
}

@Serializable
data class RoomQueue(val seq: Int = 0, val index: Int = -1, val items: List<RoomTrack> = emptyList())

@Serializable
data class RoomMember(
    val memberId: String,
    val userId: String = "",
    val displayName: String,
    val avatarUrl: String? = null,
    val isHost: Boolean = false,
    val connected: Boolean = false,
)

@Serializable
data class RoomSuggestion(val suggestionId: String, val track: RoomTrack, val byMemberId: String, val byName: String)

@Serializable
data class RoomRequest(val requestId: String, val displayName: String, val avatarUrl: String? = null)

@Serializable
data class RoomSnapshot(
    val code: String,
    val maxMembers: Int = 5,
    val hostOnlyControl: Boolean = false,
    val joinApproval: Boolean = true,
    val members: List<RoomMember> = emptyList(),
    val playback: RoomPlayback = RoomPlayback(),
    val queue: RoomQueue = RoomQueue(),
    val suggestions: List<RoomSuggestion> = emptyList(),
)

enum class RoomPhase { IDLE, CONNECTING, WAITING, IN_ROOM, ENDED }

/** Why a room ended for this device, in words for the person. */
data class RoomEnding(val reason: String, val message: String)

/** Something someone did, for a short note ("Sam skipped the song"). */
data class RoomActivity(val memberId: String, val displayName: String, val action: String, val atMs: Long)

data class RoomState(
    val phase: RoomPhase = RoomPhase.IDLE,
    val code: String? = null,
    /** This device's room token: needed to come back after a dropped connection. */
    val token: String? = null,
    val you: RoomMember? = null,
    val members: List<RoomMember> = emptyList(),
    val playback: RoomPlayback = RoomPlayback(),
    val queue: RoomQueue = RoomQueue(),
    val suggestions: List<RoomSuggestion> = emptyList(),
    /** People waiting to be let in (only the host sees them). */
    val requests: List<RoomRequest> = emptyList(),
    val hostOnlyControl: Boolean = false,
    val joinApproval: Boolean = true,
    val maxMembers: Int = 5,
    val connected: Boolean = false,
    val ending: RoomEnding? = null,
    val lastError: String? = null,
    val activity: RoomActivity? = null,
) {
    val isHost: Boolean get() = you != null && (members.firstOrNull { it.memberId == you.memberId }?.isHost ?: you.isHost)

    /** Whether this device may play, pause, skip or change the queue right now. */
    val mayControl: Boolean get() = !hostOnlyControl || isHost

    /** The queue is older than the state says: ask for it again. */
    val queueBehind: Boolean get() = phase == RoomPhase.IN_ROOM && playback.queueSeq != queue.seq

    /** Applies one frame from the server. A state or queue older than the one held is ignored. */
    fun apply(frame: JsonObject): RoomState {
        fun <T> read(serializer: kotlinx.serialization.KSerializer<T>, element: JsonElement?): T? =
            element?.let { runCatching { json.decodeFromJsonElement(serializer, it) }.getOrNull() }
        fun text(name: String) = frame[name]?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
        return when (text("type")) {
            "welcome" -> {
                val room = read(RoomSnapshot.serializer(), frame["room"]) ?: return this
                copy(
                    phase = RoomPhase.IN_ROOM, code = room.code, you = read(RoomMember.serializer(), frame["you"]) ?: you,
                    members = room.members, playback = room.playback, queue = room.queue, suggestions = room.suggestions,
                    requests = read(kotlinx.serialization.builtins.ListSerializer(RoomRequest.serializer()), frame["requests"]).orEmpty(),
                    hostOnlyControl = room.hostOnlyControl, joinApproval = room.joinApproval, maxMembers = room.maxMembers,
                    connected = true, ending = null, lastError = null,
                )
            }
            "waiting" -> copy(phase = RoomPhase.WAITING, connected = true)
            "state" -> {
                val next = read(RoomPlayback.serializer(), frame["playback"]) ?: return this
                if (next.seq < playback.seq) this else copy(playback = next)
            }
            "queue" -> {
                val next = read(RoomQueue.serializer(), frame["queue"]) ?: return this
                if (next.seq < queue.seq) this else copy(queue = next)
            }
            "members" -> {
                val list = read(kotlinx.serialization.builtins.ListSerializer(RoomMember.serializer()), frame["members"]) ?: return this
                copy(
                    members = list,
                    you = you?.let { y -> list.firstOrNull { it.memberId == y.memberId } ?: y },
                    maxMembers = text("maxMembers")?.toIntOrNull() ?: maxMembers,
                    hostOnlyControl = text("hostOnlyControl")?.toBooleanStrictOrNull() ?: hostOnlyControl,
                    joinApproval = text("joinApproval")?.toBooleanStrictOrNull() ?: joinApproval,
                )
            }
            "suggestions" -> copy(suggestions = read(kotlinx.serialization.builtins.ListSerializer(RoomSuggestion.serializer()), frame["suggestions"]) ?: suggestions)
            "requests" -> copy(requests = read(kotlinx.serialization.builtins.ListSerializer(RoomRequest.serializer()), frame["requests"]) ?: requests)
            "activity" -> copy(
                activity = RoomActivity(text("memberId").orEmpty(), text("displayName").orEmpty(), text("action").orEmpty(), text("serverMs")?.toLongOrNull() ?: 0),
            )
            "error" -> copy(lastError = text("message") ?: text("error"))
            "bye" -> copy(phase = RoomPhase.ENDED, connected = false, ending = RoomEnding(text("reason") ?: "ended", text("message") ?: "The room has ended."))
            else -> this
        }
    }

    companion object {
        internal val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    }
}

/**
 * The server's clock as seen from here. Each ping's round trip bounds the error by half the trip,
 * so the sample with the shortest trip wins (like NTP); this is what keeps devices together over
 * mobile data.
 */
class RoomClock(private val keep: Int = 10) {
    private val samples = ArrayDeque<Pair<Long, Long>>()

    /** Milliseconds to add to this device's clock to get the server's. */
    @Volatile
    var offset: Long = 0
        private set

    @Synchronized
    fun sample(sentAtMs: Long, serverMs: Long, receivedAtMs: Long) {
        val roundTrip = receivedAtMs - sentAtMs
        if (roundTrip < 0) return
        samples.addLast(roundTrip to serverMs - (sentAtMs + receivedAtMs) / 2)
        while (samples.size > keep) samples.removeFirst()
        offset = samples.minBy { it.first }.second
    }

    val samplesTaken: Int @Synchronized get() = samples.size

    fun serverNow(localMs: Long = System.currentTimeMillis()): Long = localMs + offset
}
