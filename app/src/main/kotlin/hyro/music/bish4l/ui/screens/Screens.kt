

package hyro.music.bish4l.ui.screens

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import hyro.music.bish4l.R

@Immutable
sealed class Screens(
    @StringRes val titleId: Int,
    @DrawableRes val iconIdInactive: Int,
    @DrawableRes val iconIdActive: Int,
    val route: String,
) {
    object Home : Screens(
        titleId = R.string.home,
        iconIdInactive = R.drawable.tab_home_outlined,
        iconIdActive = R.drawable.tab_home_filled,
        route = "home"
    )

    object Explore : Screens(
        titleId = R.string.explore,
        iconIdInactive = R.drawable.tab_explore_outlined,
        iconIdActive = R.drawable.tab_explore_filled,
        route = "explore"
    )

    object Radio : Screens(
        titleId = R.string.radio,
        iconIdInactive = R.drawable.tab_radio_outlined,
        iconIdActive = R.drawable.tab_radio_filled,
        route = "radio"
    )

    object Search : Screens(
        titleId = R.string.search,
        iconIdInactive = R.drawable.search,
        iconIdActive = R.drawable.search,
        route = "search_input"
    )

    object ListenTogether : Screens(
        titleId = R.string.together,
        iconIdInactive = R.drawable.group_outlined,
        iconIdActive = R.drawable.group_filled,
        route = "listen_together"
    )

    object Library : Screens(
        titleId = R.string.filter_library,
        iconIdInactive = R.drawable.tab_library_outlined,
        iconIdActive = R.drawable.tab_library_filled,
        route = "library"
    )

    companion object {
        val MainScreens = listOf(Home, Explore, Radio, Library, Search)
    }
}
