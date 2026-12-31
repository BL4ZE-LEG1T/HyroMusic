package hyro.music.desktop.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** What the floating player is doing, apart from the music itself. */
class PillState {
    /** Closed with X. Playing something brings it back. */
    var closed by mutableStateOf(false)

    /** Kept small with the mini player button, even at the top of a page or under the pointer. */
    var pinned by mutableStateOf(false)
    var scrolledAway by mutableStateOf(false)

    /** The volume slider is open above the player, which then stays full size. */
    var volumeOpen by mutableStateOf(false)

    /** Scrolls the open page, for wheel turns over the player. */
    var scrollPage: (Float) -> Unit = {}

    /** The queue entry the player was closed on. If it was still loading, it must not start playing. */
    var closedOn: Long? = null
}

/** Turns scroll positions into "moved down the page" or "came back up". Small wobbles are ignored. */
class ScrollWatcher(private val threshold: Int, private var index: Int = 0, private var offset: Int = 0) {
    private var travel = 0
    var away = false
        private set

    /** [byUser] is false when the list moved because its content changed. */
    fun moveTo(index: Int, offset: Int, byUser: Boolean): Boolean {
        // Rows have different heights, so passing one simply counts as far enough.
        val step = if (index == this.index) offset - this.offset else (index - this.index).coerceIn(-1, 1) * threshold
        this.index = index
        this.offset = offset
        if (!byUser || step == 0) return away
        travel = if (step > 0 == travel > 0) travel + step else step
        when {
            index == 0 && offset < threshold -> away = false
            travel >= threshold -> away = true
            travel <= -threshold -> away = false
        }
        return away
    }
}
