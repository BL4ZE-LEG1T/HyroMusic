package hyro.music.bish4l.viewmodels

import androidx.datastore.preferences.core.Preferences
import hyro.music.bish4l.constants.*

/** The saved settings that change what Home shows. Home reloads when one of these changes, and for no other. */
internal data class HomeInputs(val cookie: String?, val channel: String?, val settings: List<Any?>) {
    fun sameAccount(other: HomeInputs) = cookie == other.cookie && channel == other.channel
}

private val HOME_SETTINGS = listOf<Preferences.Key<*>>(
    HideExplicitKey, HideVideoSongsKey, HideYoutubeShortsKey,
    ContentCountryKey, ContentLanguageKey, AppLanguageKey,
    SelectedArtistsKey, SelectedLanguagesKey, QuickPicksKey,
    UseLoginForBrowse,
    // A refresh also syncs the library, which someone who just turned sync on is waiting for.
    YtmSyncKey,
)

internal fun Preferences.homeInputs(): HomeInputs {
    val all = asMap()
    return HomeInputs(all[InnerTubeCookieKey] as? String, all[DataSyncIdKey] as? String, HOME_SETTINGS.map { all[it] })
}
