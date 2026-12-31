package hyro.music.desktop.account

import kotlinx.serialization.Serializable

/**
 * What this PC knows about one list in the account. Comparing it with the list here shows what
 * changed on this PC; comparing it with the list there shows what changed on other devices.
 */
@Serializable
data class Known(
    /** Found in the account at the last look. */
    val seen: Set<String> = emptySet(),
    /** Sent from here but not found there yet. YouTube can lag, and leaves out items it can't show. */
    val sent: Set<String> = emptySet(),
) {
    operator fun contains(id: String) = id in seen || id in sent
    val all: Set<String> get() = seen + sent
    fun added(id: String) = if (id in seen) this else copy(sent = sent + id)
    fun removed(id: String) = Known(seen - id, sent - id)
}

@Serializable
data class KnownPlaylist(
    val name: String,
    val tracks: Known = Known(),
    /** Found in the account at least once. */
    val seen: Boolean = false,
    /** The picture both sides agreed on last: a file here, and what the account sends for it. */
    val cover: String? = null,
    val coverUrl: String? = null,
    val coverHash: String? = null,
    /** When a change of the picture was sent. YouTube shows the old one for a while after that. */
    val coverSentAt: Long? = null,
)

/** Kept in the library file, so a change made offline is still sent days later. */
@Serializable
data class SyncState(
    /** Which account this belongs to, as a fingerprint. Null when no account was ever synced. */
    val account: String? = null,
    val likes: Known = Known(),
    val saved: Known = Known(),
    /** By the playlist's id in the account. */
    val playlists: Map<String, KnownPlaylist> = emptyMap(),
)

internal class Merged<T>(val items: List<T>, val known: Known)

/**
 * Brings the account's list into the one on this PC.
 *
 * Something leaves this PC only if it was seen in the account before and is missing now. An empty
 * answer, or one missing more than half of a longer list, is taken for a fault and removes nothing.
 * [justRemoved] are things taken out from here that YouTube may still show for a while.
 */
internal fun <T> mergeFromAccount(local: List<T>, remote: List<T>, known: Known, justRemoved: Set<String>, id: (T) -> String): Merged<T> {
    val there = remote.mapTo(LinkedHashSet(), id)
    val here = local.associateBy(id)
    val missing = here.keys.filterTo(HashSet()) { it in known.seen && it !in there }
    val believable = there.isNotEmpty() && (missing.size <= 10 || missing.size * 2 <= known.seen.size)
    val onlyHere = local.filter { id(it) !in there && id(it) !in missing }
    // Keeps the account's order. Things removed here while the answer was on its way stay removed.
    val shared = remote.distinctBy(id).mapNotNull { here[id(it)] ?: it.takeIf { r -> id(r) !in known && id(r) !in justRemoved } }
    val kept = if (believable) emptyList() else local.filter { id(it) in missing }
    return Merged(onlyHere + shared + kept, Known(there - justRemoved + if (believable) emptySet() else missing, known.sent - there))
}

/** Too much at once to be someone clicking. Not sent, so a fault here can't empty the account. */
internal fun tooManyRemovals(removals: Int, total: Int) = removals > 20 && removals * 2 > total
