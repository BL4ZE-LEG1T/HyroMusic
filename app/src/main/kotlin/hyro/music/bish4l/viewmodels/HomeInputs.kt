package hyro.music.bish4l.viewmodels

import androidx.datastore.preferences.core.Preferences
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.YTItem
import com.music.innertube.pages.HomePage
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

/** YouTube's rows with the pictures people chose themselves; [covers] by the account's playlist id. */
internal fun HomePage.withOwnCovers(covers: Map<String, String>): HomePage {
    fun own(item: YTItem) = (item as? PlaylistItem)?.let { covers[it.id] }?.takeIf { it != item.thumbnail }
    if (sections.none { section -> section.items.any { own(it) != null } }) return this
    return copy(sections = sections.map { section ->
        if (section.items.none { own(it) != null }) section
        else section.copy(items = section.items.map { item -> own(item)?.let { (item as PlaylistItem).copy(thumbnail = it) } ?: item })
    })
}

internal fun Preferences.homeInputs(): HomeInputs {
    val all = asMap()
    return HomeInputs(all[InnerTubeCookieKey] as? String, all[DataSyncIdKey] as? String, HOME_SETTINGS.map { all[it] })
}
