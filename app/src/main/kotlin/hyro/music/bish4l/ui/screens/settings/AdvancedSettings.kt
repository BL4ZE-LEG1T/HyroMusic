package hyro.music.bish4l.ui.screens.settings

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import hyro.music.bish4l.LocalPlayerAwareWindowInsets
import hyro.music.bish4l.R
import hyro.music.bish4l.ui.component.IconButton
import hyro.music.bish4l.ui.component.Material3SettingsGroup
import hyro.music.bish4l.ui.component.Material3SettingsItem
import hyro.music.bish4l.ui.utils.backToMain

/** The way to the rarely used half of the Appearance, Player and Content pages. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdvancedSettings(navController: NavController) {
    Column(
        Modifier
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Top)))
        Spacer(Modifier.height(16.dp))
        Material3SettingsGroup(
            showChevron = true,
            items = listOf(
                Material3SettingsItem(
                    icon = painterResource(R.drawable.palette),
                    title = { Text(stringResource(R.string.advanced_appearance)) },
                    description = { Text(stringResource(R.string.advanced_appearance_desc)) },
                    onClick = { navController.navigate("settings/advanced/appearance") },
                ),
                Material3SettingsItem(
                    icon = painterResource(R.drawable.play),
                    title = { Text(stringResource(R.string.advanced_player)) },
                    description = { Text(stringResource(R.string.advanced_player_desc)) },
                    onClick = { navController.navigate("settings/advanced/player") },
                ),
                Material3SettingsItem(
                    icon = painterResource(R.drawable.language),
                    title = { Text(stringResource(R.string.advanced_content)) },
                    description = { Text(stringResource(R.string.advanced_content_desc)) },
                    onClick = { navController.navigate("settings/advanced/content") },
                ),
            ),
        )
        Spacer(Modifier.height(16.dp))
        Spacer(Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom)))
    }

    TopAppBar(
        title = { Text(stringResource(R.string.advanced_settings)) },
        navigationIcon = {
            IconButton(onClick = navController::navigateUp, onLongClick = navController::backToMain) {
                Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
            }
        },
    )
}
