package hyro.music.bish4l.viewmodels

import androidx.datastore.preferences.core.Preferences
import hyro.music.bish4l.constants.OnboardingCompletedKey
import hyro.music.bish4l.constants.SelectedArtistsKey

/**
 * Home builds many rows from searches. When YouTube refuses one it refuses them all, each after 5 to 10 seconds,
 * and asking on makes it last longer. So Home leaves searching alone for a while then.
 */
internal class SearchPause(private val now: () -> Long) {
    @Volatile
    private var until = Long.MIN_VALUE

    val isOn: Boolean get() = now() < until

    fun start() {
        until = now() + LENGTH_MS
    }

    companion object {
        const val LENGTH_MS = 5 * 60_000L
    }
}

/** Home has nothing to build from before the welcome steps are past the artists. */
internal fun Preferences.isReadyForHome(): Boolean =
    this[OnboardingCompletedKey] == true || !this[SelectedArtistsKey].isNullOrEmpty()
