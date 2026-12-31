package hyro.music.bish4l.ui.screens.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import hyro.music.bish4l.LocalPlayerAwareWindowInsets
import hyro.music.bish4l.R
import hyro.music.bish4l.app.updater.UpdateManager
import hyro.music.bish4l.app.updater.getAutoUpdateCheckSetting
import hyro.music.bish4l.app.updater.getUpdateNotificationsSetting
import hyro.music.bish4l.app.updater.saveAutoUpdateCheckSetting
import hyro.music.bish4l.app.updater.saveUpdateAvailableState
import hyro.music.bish4l.app.updater.saveUpdateNotificationsSetting
import hyro.music.bish4l.ui.component.SettingsBarTitle
import hyro.music.bish4l.ui.component.SettingsSwitch
import hyro.music.bish4l.ui.component.SettingsTitle
import hyro.music.bish4l.ui.component.IconButton
import hyro.music.bish4l.ui.component.Material3SettingsGroup
import hyro.music.bish4l.ui.component.Material3SettingsItem
import hyro.music.bish4l.ui.utils.backToMain

/** The way to the rarely used half of the Appearance, Player and Content pages. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdvancedSettings(navController: NavController, highlightKey: String? = null) {
    val scrollState = rememberScrollState()
    val pageTitle = stringResource(R.string.advanced_settings)
    Column(
        Modifier
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal))
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Top)))
        SettingsTitle(pageTitle)
        Spacer(Modifier.height(16.dp))
        Material3SettingsGroup(
            items = listOf(
                Material3SettingsItem(
                    icon = painterResource(R.drawable.settings_appearance),
                    title = { Text(stringResource(R.string.advanced_appearance)) },
                    description = { Text(stringResource(R.string.advanced_appearance_desc)) },
                    onClick = { navController.navigate("settings/advanced/appearance") },
                ),
                Material3SettingsItem(
                    icon = painterResource(R.drawable.settings_player),
                    title = { Text(stringResource(R.string.advanced_player)) },
                    description = { Text(stringResource(R.string.advanced_player_desc)) },
                    onClick = { navController.navigate("settings/advanced/player") },
                ),
                Material3SettingsItem(
                    icon = painterResource(R.drawable.settings_content),
                    title = { Text(stringResource(R.string.advanced_content)) },
                    description = { Text(stringResource(R.string.advanced_content_desc)) },
                    onClick = { navController.navigate("settings/advanced/content") },
                ),
            ),
        )
        Spacer(Modifier.height(16.dp))
        UpdateSettings(highlightKey)
        Spacer(Modifier.height(16.dp))
        Spacer(Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom)))
    }

    TopAppBar(
        title = { SettingsBarTitle(pageTitle) { scrollState.value > 120 } },
        navigationIcon = {
            IconButton(onClick = navController::navigateUp, onLongClick = navController::backToMain) {
                Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
            }
        },
    )
}

/** Kept off the About page, which stays short. */
@Composable
private fun UpdateSettings(highlightKey: String?) {
    val context = LocalContext.current
    var checks by remember { mutableStateOf(getAutoUpdateCheckSetting(context)) }
    var notifies by remember { mutableStateOf(getUpdateNotificationsSetting(context)) }
    // Does nothing where it is allowed already.
    val askForNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val setChecks = { on: Boolean ->
        checks = on
        saveAutoUpdateCheckSetting(context, on)
        UpdateManager.scheduleBackgroundChecks(context)
        if (!on) saveUpdateAvailableState(context, false)
    }
    val setNotifies = { on: Boolean ->
        notifies = on
        saveUpdateNotificationsSetting(context, on)
        if (on && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) askForNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    Material3SettingsGroup(
        title = stringResource(R.string.advanced_updates),
        items = listOf(
            Material3SettingsItem(
                isHighlighted = highlightKey == stringResource(R.string.auto_update_check),
                icon = painterResource(R.drawable.settings_timer),
                title = { Text(stringResource(R.string.auto_update_check)) },
                description = { Text(stringResource(R.string.auto_update_check_subtitle)) },
                trailingContent = { SettingsSwitch(checked = checks, onCheckedChange = { setChecks(it) }) },
                onClick = { setChecks(!checks) },
            ),
            Material3SettingsItem(
                isHighlighted = highlightKey == stringResource(R.string.update_notifications),
                icon = painterResource(R.drawable.settings_bell),
                title = { Text(stringResource(R.string.update_notifications)) },
                description = { Text(stringResource(R.string.update_notifications_subtitle)) },
                trailingContent = { SettingsSwitch(checked = notifies, onCheckedChange = { setNotifies(it) }) },
                onClick = { setNotifies(!notifies) },
            ),
        ),
    )
}
