package hyro.music.bish4l.utils

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
import android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED
import android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import hyro.music.bish4l.R

/** The launcher icons people can pick. [alias] is the matching activity-alias in the manifest. */
enum class AppIcon(
    val alias: String,
    @StringRes val label: Int,
    @DrawableRes val background: Int,
    @DrawableRes val foreground: Int,
) {
    /** What everyone starts with: the only one switched on in the manifest. */
    WHITE(
        "hyro.music.bish4l.MainActivityAlias",
        R.string.app_icon_white,
        R.mipmap.ic_launcher_background,
        R.mipmap.ic_launcher_foreground,
    ),
    OCEAN(
        "hyro.music.bish4l.MainActivityOceanAlias",
        R.string.app_icon_ocean,
        R.mipmap.ic_launcher_ocean_background,
        R.mipmap.ic_launcher_ocean_foreground,
    ),
    GRAPHITE(
        "hyro.music.bish4l.MainActivityGraphiteAlias",
        R.string.app_icon_graphite,
        R.mipmap.ic_launcher_graphite_background,
        R.mipmap.ic_launcher_graphite_foreground,
    ),
    ;

    companion object {
        val DEFAULT = WHITE
    }
}

/**
 * Switches the launcher icon. Android itself remembers the choice (which alias is on), so there is
 * no separate setting that could disagree with what the home screen shows.
 */
object AppIconManager {
    fun current(context: Context): AppIcon =
        AppIcon.entries.firstOrNull { icon ->
            icon != AppIcon.DEFAULT &&
                context.packageManager.getComponentEnabledSetting(component(context, icon)) ==
                COMPONENT_ENABLED_STATE_ENABLED
        } ?: AppIcon.DEFAULT

    fun set(context: Context, icon: AppIcon) {
        // The picked one goes first: Hyro must never be without a launcher entry, even for a moment.
        val states = (listOf(icon) + (AppIcon.entries - icon)).map { it to stateFor(it, picked = icon) }
        val packageManager = context.packageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.setComponentEnabledSettings(
                states.map { (alias, state) ->
                    PackageManager.ComponentEnabledSetting(
                        component(context, alias),
                        state,
                        PackageManager.DONT_KILL_APP,
                    )
                },
            )
        } else {
            states.forEach { (alias, state) ->
                packageManager.setComponentEnabledSetting(
                    component(context, alias),
                    state,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }

    /** Uses the manifest's own state where it already fits, so picking the default leaves no trace. */
    internal fun stateFor(icon: AppIcon, picked: AppIcon): Int = when {
        icon == picked && icon != AppIcon.DEFAULT -> COMPONENT_ENABLED_STATE_ENABLED
        icon != picked && icon == AppIcon.DEFAULT -> COMPONENT_ENABLED_STATE_DISABLED
        else -> COMPONENT_ENABLED_STATE_DEFAULT
    }

    private fun component(context: Context, icon: AppIcon) = ComponentName(context.packageName, icon.alias)
}
