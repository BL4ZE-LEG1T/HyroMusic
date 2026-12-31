package hyro.music.bish4l.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import hyro.music.bish4l.R
import hyro.music.bish4l.ui.component.Material3SettingsItem
import hyro.music.bish4l.ui.component.Material3SettingsGroup
import hyro.music.bish4l.ui.component.SettingsBarTitle
import hyro.music.bish4l.ui.component.SettingsTitle
import hyro.music.bish4l.ui.component.IconButton
import hyro.music.bish4l.ui.utils.backToMain
import hyro.music.bish4l.utils.DesktopLink
import hyro.music.link.LinkedDevice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** The computers this phone logged in, and any other device in its group. Any of them can be logged out here. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinkedDevicesScreen(navController: NavController, scrollBehavior: TopAppBarScrollBehavior) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val relay = remember { DesktopLink.relay(context) }
    val group = remember { DesktopLink.group(context) }
    var devices by remember { mutableStateOf<List<LinkedDevice>?>(null) }
    var me by remember { mutableStateOf<String?>(null) }
    var problem by remember { mutableStateOf<Int?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var removing by remember { mutableStateOf<LinkedDevice?>(null) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(reload) {
        if (relay == null || group == null) return@LaunchedEffect
        problem = null
        try {
            me = relay.me()
            val found = relay.devices(group)
            if (found == null) problem = R.string.linked_devices_left
            else devices = found.sortedWith(compareByDescending<LinkedDevice> { it.id == me }.thenByDescending { it.seen ?: 0 })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            problem = R.string.link_offline
        }
    }

    val scrollState = rememberScrollState()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { SettingsBarTitle(stringResource(R.string.linked_devices)) { scrollState.value > 120 } },
                navigationIcon = {
                    IconButton(onClick = navController::navigateUp, onLongClick = navController::backToMain) {
                        Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(scrollState).padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SettingsTitle(stringResource(R.string.linked_devices))
            val list = devices
            when {
                relay == null -> Text(stringResource(R.string.link_not_set_up), style = MaterialTheme.typography.bodyLarge)
                group == null -> Text(stringResource(R.string.linked_devices_none), style = MaterialTheme.typography.bodyLarge)
                problem != null -> {
                    Text(stringResource(problem!!), style = MaterialTheme.typography.bodyLarge)
                    Button(onClick = { reload++ }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.link_try_again)) }
                }
                list == null -> Row(Modifier.fillMaxWidth().padding(top = 32.dp), Arrangement.Center) { CircularProgressIndicator() }
                else -> Material3SettingsGroup(
                    items = list.map { device ->
                        val mine = device.id == me
                        Material3SettingsItem(
                            icon = painterResource(if (device.kind == "phone") R.drawable.settings_screen else R.drawable.settings_desktop),
                            title = { Text(device.name) },
                            description = {
                                Text(
                                    when {
                                        mine -> stringResource(R.string.linked_this_phone)
                                        device.kind == "phone" -> stringResource(R.string.linked_phone, activeText(device.seen))
                                        else -> stringResource(R.string.linked_computer, activeText(device.seen))
                                    },
                                )
                            },
                            trailingContent = if (mine) null else ({
                                OutlinedButton(onClick = { removing = device }) { Text(stringResource(R.string.linked_log_out)) }
                            }),
                        )
                    },
                )
            }
            if (list != null && problem == null) PhonePlaylistsOffer(Modifier.padding(top = 16.dp))
        }
    }

    removing?.let { device ->
        AlertDialog(
            onDismissRequest = { if (!busy) removing = null },
            title = { Text(stringResource(R.string.linked_log_out_title, device.name)) },
            text = { Text(stringResource(R.string.linked_log_out_body, device.name)) },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    val relay = relay ?: return@TextButton
                    val group = group ?: return@TextButton
                    busy = true
                    scope.launch {
                        try {
                            relay.removeDevice(group, device.id)
                            devices = devices?.filterNot { it.id == device.id }
                            removing = null
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            problem = R.string.link_offline
                            removing = null
                        } finally {
                            busy = false
                        }
                    }
                }) { Text(stringResource(R.string.linked_log_out)) }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { removing = null }) { Text(stringResource(R.string.link_cancel)) } },
        )
    }
}

/** "active now", "active 5 min ago", "active 3 h ago", "active 4 days ago". */
@Composable
private fun activeText(seen: Long?): String {
    val minutes = ((System.currentTimeMillis() - (seen ?: return stringResource(R.string.linked_not_active))).coerceAtLeast(0)) / 60_000
    return when {
        minutes < 2 -> stringResource(R.string.linked_active_now)
        minutes < 60 -> stringResource(R.string.linked_active_minutes, minutes.toInt())
        minutes < 48 * 60 -> stringResource(R.string.linked_active_hours, (minutes / 60).toInt())
        else -> stringResource(R.string.linked_active_days, (minutes / (24 * 60)).toInt())
    }
}
