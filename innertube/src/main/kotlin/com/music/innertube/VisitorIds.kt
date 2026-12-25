package com.music.innertube

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps the anonymous id YouTube gives every install a working one. YouTube refuses about one in six
 * from the very start, and goes on refusing it, so an install that keeps such an id never plays a song.
 *
 * @param renew fetches a new id and makes it the [current] one; null when that fails.
 * @param refused whether an error is about the id, and not about the connection.
 */
internal class VisitorIds(
    private val current: () -> String?,
    private val renew: suspend () -> String?,
    private val refused: (Throwable) -> Boolean,
    private val now: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    private val lock = Mutex()
    private var restUntil: Long? = null

    /** Asks with the id there is, and again with new ones while YouTube refuses them. */
    suspend fun <T> withWorkingId(ask: suspend () -> Result<T>): Result<T> {
        if (current() == null) replace(null)
        repeat(NEW_IDS) {
            val id = current()
            val answer = ask()
            val error = answer.exceptionOrNull() ?: return answer
            if (!refused(error) || !replace(id)) return answer
        }
        return ask().onFailure {
            // It can't be the ids: leave them alone for a while.
            if (refused(it)) lock.withLock { restUntil = now() + REST_MS }
        }
    }

    /** @return whether there is another id than [id] now. Several songs can be asked for at once: one new id does. */
    private suspend fun replace(id: String?): Boolean = lock.withLock {
        if (current() != id) return true
        if (restUntil?.let { now() < it } == true) return false
        renew() != null
    }

    private companion object {
        const val NEW_IDS = 3
        const val REST_MS = 10 * 60_000L
    }
}
