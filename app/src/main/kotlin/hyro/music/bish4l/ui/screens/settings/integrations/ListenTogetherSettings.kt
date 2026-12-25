package hyro.music.bish4l.ui.screens.settings.integrations

import hyro.music.bish4l.ui.screens.ListenTogetherUnavailable
import hyro.music.bish4l.ui.component.listenTogetherOffered
import hyro.music.bish4l.ui.component.ReportProblemDialog
import hyro.music.bish4l.ui.component.ListenTogetherBetaNotice
import hyro.music.bish4l.ui.component.BetaTitle
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import hyro.music.bish4l.LocalPlayerAwareWindowInsets
import hyro.music.bish4l.R
import hyro.music.bish4l.constants.ListenTogetherAutoApprovalKey
import hyro.music.bish4l.constants.ListenTogetherInTopBarKey
import hyro.music.bish4l.constants.ListenTogetherServerUrlKey
import hyro.music.bish4l.constants.ListenTogetherSmartResyncKey
import hyro.music.bish4l.constants.ListenTogetherUseCustomServerKey
import hyro.music.bish4l.constants.ListenTogetherUsernameKey
import hyro.music.bish4l.listentogether.ListenTogetherEvent
import hyro.music.bish4l.listentogether.ListenTogetherManager
import hyro.music.bish4l.listentogether.ListenTogetherServers
import hyro.music.bish4l.listentogether.LogEntry
import hyro.music.bish4l.listentogether.LogLevel
import hyro.music.bish4l.listentogether.ServerSource
import hyro.music.bish4l.ui.component.DefaultDialog
import hyro.music.bish4l.ui.component.IconButton
import hyro.music.bish4l.ui.component.IntegrationCard
import hyro.music.bish4l.ui.component.IntegrationCardItem
import hyro.music.bish4l.ui.utils.backToMain
import hyro.music.bish4l.utils.RemoteFlags
import hyro.music.bish4l.utils.rememberPreference
import hyro.music.bish4l.viewmodels.ListenTogetherViewModel
import hyro.music.link.together.RoomPhase
import kotlinx.coroutines.flow.collectLatest

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListenTogetherSettings(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    viewModel: ListenTogetherViewModel = hiltViewModel(),
    highlightKey: String? = null,
) {
    if (!listenTogetherOffered()) {
        ListenTogetherUnavailable(navController)
        return
    }
    ListenTogetherBetaNotice()
    val context = LocalContext.current
    var showReport by rememberSaveable { mutableStateOf(false) }
    if (showReport) ReportProblemDialog { showReport = false }

    val roomState by viewModel.roomState.collectAsState()
    val logs by viewModel.logs.collectAsState()
    val blockedUsernames by viewModel.blockedUsernames.collectAsState()
    val remoteFlags by RemoteFlags.flags.collectAsState()

    var useCustomServer by rememberPreference(ListenTogetherUseCustomServerKey, false)
    var customServerUrl by rememberPreference(ListenTogetherServerUrlKey, "")
    var username by rememberPreference(ListenTogetherUsernameKey, "")
    var autoApproval by rememberPreference(ListenTogetherAutoApprovalKey, false)
    var smartResync by rememberPreference(ListenTogetherSmartResyncKey, true)
    var showOnHome by rememberPreference(ListenTogetherInTopBarKey, true)

    var showServerUrlDialog by rememberSaveable { mutableStateOf(false) }
    var showUsernameDialog by rememberSaveable { mutableStateOf(false) }
    var showLogsDialog by rememberSaveable { mutableStateOf(false) }
    var showBlockedUsersDialog by rememberSaveable { mutableStateOf(false) }

    val inActiveRoom = roomState.phase == RoomPhase.IN_ROOM || roomState.phase == RoomPhase.WAITING

    LaunchedEffect(Unit) {
        viewModel.events.collectLatest { event ->
            when (event) {
                is ListenTogetherEvent.JoinApproved ->
                    Toast.makeText(context, "Joined room: ${event.roomCode}", Toast.LENGTH_SHORT).show()
                is ListenTogetherEvent.JoinRejected ->
                    Toast.makeText(context, event.reason, Toast.LENGTH_SHORT).show()
                is ListenTogetherEvent.Kicked ->
                    Toast.makeText(context, event.reason, Toast.LENGTH_SHORT).show()
                is ListenTogetherEvent.ConnectionError ->
                    Toast.makeText(context, event.error, Toast.LENGTH_SHORT).show()
                is ListenTogetherEvent.ServerError ->
                    Toast.makeText(context, event.message, Toast.LENGTH_SHORT).show()
                else -> Unit
            }
        }
    }

    val remoteUrlRaw = remoteFlags.listenTogetherServer.trim()
    val effectiveServerUrl = remember(useCustomServer, customServerUrl, remoteUrlRaw) {
        when {
            useCustomServer && customServerUrl.isNotBlank() -> ListenTogetherServers.normalizeUrl(customServerUrl)
            remoteUrlRaw.isNotBlank() -> ListenTogetherServers.normalizeUrl(remoteUrlRaw)
            else -> ListenTogetherServers.defaultServerUrl
        }
    }
    val serverSource = remember(useCustomServer, customServerUrl, remoteUrlRaw) {
        when {
            useCustomServer && customServerUrl.isNotBlank() -> ServerSource.CUSTOM
            remoteUrlRaw.isNotBlank() -> ServerSource.REMOTE_CONFIG
            else -> ServerSource.DEFAULT
        }
    }

    if (showServerUrlDialog) {
        ServerChooserDialog(
            useCustomServer = useCustomServer,
            customServerUrl = customServerUrl,
            remoteServerUrl = remoteUrlRaw.takeIf { it.isNotBlank() }?.let { ListenTogetherServers.normalizeUrl(it) },
            onSelectDefault = {
                useCustomServer = false
                showServerUrlDialog = false
            },
            onUseCustom = { customUrl ->
                val normalized = ListenTogetherServers.normalizeUrl(customUrl)
                customServerUrl = normalized
                useCustomServer = true
                showServerUrlDialog = false
            },
            onDismiss = { showServerUrlDialog = false },
        )
    }

    if (showUsernameDialog) {
        var tempUsername by rememberSaveable(showUsernameDialog) {
            mutableStateOf(username.ifBlank { viewModel.resolveDefaultDisplayName() })
        }

        DefaultDialog(
            onDismiss = { showUsernameDialog = false },
            icon = { Icon(painterResource(R.drawable.person), contentDescription = null) },
            title = { Text(stringResource(R.string.listen_together_username)) },
            buttons = {
                TextButton(onClick = { username = ""; showUsernameDialog = false }) {
                    Text(stringResource(R.string.reset))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(onClick = { username = tempUsername.trim().take(40); showUsernameDialog = false }) {
                    Text(stringResource(android.R.string.ok))
                }
            },
        ) {
            OutlinedTextField(
                value = tempUsername,
                onValueChange = { tempUsername = it },
                label = { Text(stringResource(R.string.listen_together_username)) },
                leadingIcon = { Icon(painterResource(R.drawable.person), contentDescription = null) },
                trailingIcon = {
                    if (tempUsername.isNotBlank()) {
                        IconButton(onClick = { tempUsername = "" }, onLongClick = {}) {
                            Icon(painterResource(R.drawable.close), contentDescription = null)
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showLogsDialog) {
        LogsDialog(
            logs = logs,
            onClear = { viewModel.clearLogs() },
            onDismiss = { showLogsDialog = false },
        )
    }

    if (showBlockedUsersDialog) {
        BlockedUsersDialog(
            blockedUsernames = blockedUsernames,
            onUnblock = { viewModel.unblockUser(it) },
            onDismiss = { showBlockedUsersDialog = false },
        )
    }

    Column(
        Modifier
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal))
            .verticalScroll(rememberScrollState()),
    ) {
        Spacer(
            Modifier.windowInsetsPadding(
                LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Top),
            ),
        )

        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            IntegrationCard(
                title = stringResource(R.string.listen_together),
                items = listOf(
                    IntegrationCardItem(
                        icon = painterResource(if (inActiveRoom) R.drawable.group_filled else R.drawable.group_outlined),
                        title = {
                            BetaTitle(
                                if (inActiveRoom) stringResource(R.string.open_room)
                                else stringResource(R.string.listen_together),
                            )
                        },
                        description = {
                            Text(
                                if (inActiveRoom && roomState.code != null) {
                                    stringResource(R.string.room_code_label, roomState.code!!)
                                } else {
                                    stringResource(R.string.listen_together_desc)
                                },
                            )
                        },
                        onClick = { navController.navigate("listen_together?tab=0") },
                    ),
                ),
            )

            Spacer(modifier = Modifier.height(12.dp))

            IntegrationCard(
                title = stringResource(R.string.settings),
                items = listOf(
                    IntegrationCardItem(
                        icon = painterResource(R.drawable.person),
                        title = { Text(stringResource(R.string.listen_together_blocked_users)) },
                        description = {
                            Text(
                                if (blockedUsernames.isNotEmpty())
                                    stringResource(R.string.listen_together_blocked_users_count, blockedUsernames.size)
                                else
                                    stringResource(R.string.listen_together_no_blocked_users),
                            )
                        },
                        onClick = if (blockedUsernames.isNotEmpty()) ({ showBlockedUsersDialog = true }) else null,
                    ),
                    IntegrationCardItem(
                        icon = painterResource(R.drawable.cloud),
                        title = { Text(stringResource(R.string.listen_together_server_url)) },
                        description = {
                            Text(
                                when (serverSource) {
                                    ServerSource.CUSTOM -> "Custom: $effectiveServerUrl"
                                    ServerSource.REMOTE_CONFIG -> stringResource(R.string.listen_together_default_server_remote_desc, effectiveServerUrl)
                                    ServerSource.DEFAULT -> "${ListenTogetherServers.servers.first().name} ($effectiveServerUrl)"
                                },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        onClick = { showServerUrlDialog = true },
                    ),
                    IntegrationCardItem(
                        icon = painterResource(R.drawable.person),
                        title = { Text(stringResource(R.string.listen_together_username)) },
                        description = {
                            Text(username.ifEmpty { viewModel.resolveDefaultDisplayName() })
                        },
                        onClick = if (!inActiveRoom) {
                            { showUsernameDialog = true }
                        } else {
                            {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.listen_together_cannot_edit_username_in_room),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                    ),
                    IntegrationCardItem(
                        icon = painterResource(R.drawable.home_outlined),
                        title = { Text(stringResource(R.string.listen_together_show_on_home)) },
                        description = { Text(stringResource(R.string.listen_together_show_on_home_desc)) },
                        trailingContent = {
                            Switch(
                                checked = showOnHome,
                                onCheckedChange = { showOnHome = it },
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(id = if (showOnHome) R.drawable.check else R.drawable.close),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { showOnHome = !showOnHome },
                    ),
                    IntegrationCardItem(
                        icon = painterResource(R.drawable.done),
                        title = { Text(stringResource(R.string.listen_together_auto_approval)) },
                        description = { Text(stringResource(R.string.listen_together_auto_approval_desc)) },
                        trailingContent = {
                            Switch(
                                checked = autoApproval,
                                onCheckedChange = { autoApproval = it },
                                enabled = !inActiveRoom || roomState.isHost,
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(id = if (autoApproval) R.drawable.check else R.drawable.close),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { if (!inActiveRoom || roomState.isHost) autoApproval = !autoApproval },
                    ),
                    IntegrationCardItem(
                        icon = painterResource(R.drawable.automation_slow_connecttion),
                        title = { Text(stringResource(R.string.listen_together_smart_resync)) },
                        description = { Text(stringResource(R.string.listen_together_smart_resync_desc)) },
                        trailingContent = {
                            Switch(
                                checked = smartResync,
                                onCheckedChange = { smartResync = it },
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(id = if (smartResync) R.drawable.check else R.drawable.close),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { smartResync = !smartResync },
                    ),
                    IntegrationCardItem(
                        icon = painterResource(R.drawable.bug_report),
                        title = { Text(stringResource(R.string.listen_together_view_logs)) },
                        description = { Text(stringResource(R.string.listen_together_view_logs_desc)) },
                        onClick = { showLogsDialog = true },
                    ),
                    IntegrationCardItem(
                        icon = painterResource(R.drawable.bug_report),
                        title = { Text(stringResource(R.string.report_problem)) },
                        description = { Text(stringResource(R.string.report_problem_desc)) },
                        onClick = { showReport = true },
                    ),
                ),
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        Spacer(Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom)))
    }

    TopAppBar(
        title = { BetaTitle(stringResource(R.string.listen_together)) },
        navigationIcon = {
            IconButton(
                onClick = navController::navigateUp,
                onLongClick = navController::backToMain,
            ) {
                Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
            }
        },
    )
}

@Composable
private fun ServerChooserDialog(
    useCustomServer: Boolean,
    customServerUrl: String,
    remoteServerUrl: String?,
    onSelectDefault: () -> Unit,
    onUseCustom: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var draftCustomUrl by rememberSaveable(customServerUrl) {
        mutableStateOf(customServerUrl.ifBlank { ListenTogetherServers.defaultServerUrl })
    }
    val trimmed = draftCustomUrl.trim()

    DefaultDialog(
        onDismiss = onDismiss,
        icon = { Icon(painterResource(R.drawable.cloud), contentDescription = null) },
        title = { Text(stringResource(R.string.listen_together_choose_server)) },
        buttons = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onSelectDefault),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (!useCustomServer) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.listen_together_use_default_server),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (remoteServerUrl != null) {
                                stringResource(R.string.listen_together_default_server_remote_desc, remoteServerUrl)
                            } else {
                                stringResource(R.string.listen_together_default_server_builtin_desc)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = remoteServerUrl ?: ListenTogetherServers.defaultServerUrl,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (!useCustomServer) {
                        Icon(
                            painter = painterResource(R.drawable.done),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            HorizontalDivider()

            Text(
                text = stringResource(R.string.listen_together_custom_server),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            OutlinedTextField(
                value = draftCustomUrl,
                onValueChange = { draftCustomUrl = it },
                label = { Text(stringResource(R.string.listen_together_server_url)) },
                leadingIcon = { Icon(painterResource(R.drawable.link), contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { onUseCustom(trimmed) },
                enabled = trimmed.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(stringResource(R.string.listen_together_use_custom_server))
            }
        }
    }
}

@Composable
fun LogsDialog(
    logs: List<LogEntry>,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val listState = rememberLazyListState()

    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty()) {
            listState.animateScrollToItem(logs.size - 1)
        }
    }

    val context = LocalContext.current

    DefaultDialog(
        onDismiss = onDismiss,
        icon = { Icon(painterResource(R.drawable.bug_report), contentDescription = null) },
        title = { Text(stringResource(R.string.listen_together_logs)) },
        buttons = {
            TextButton(
                onClick = {
                    val textToCopy = logs.joinToString("\n") { log ->
                        buildString {
                            append(log.timestamp)
                            append(" [")
                            append(log.level.name)
                            append("] ")
                            append(log.message)
                            log.details?.let { d -> append(" -- $d") }
                        }
                    }
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("ListenTogetherLogs", textToCopy))
                    Toast.makeText(context, R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show()
                },
                enabled = logs.isNotEmpty(),
            ) {
                Text(stringResource(R.string.copy))
            }
            TextButton(onClick = onClear) {
                Text(stringResource(R.string.clear))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(onClick = onDismiss) {
                Text(stringResource(android.R.string.ok))
            }
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(350.dp),
        ) {
            if (logs.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.listen_together_no_logs),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                    items(logs) { log -> LogEntryItem(log) }
                }
            }
        }
    }
}

@Composable
fun LogEntryItem(log: LogEntry) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = log.timestamp,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = when (log.level) {
                    LogLevel.ERROR -> MaterialTheme.colorScheme.errorContainer
                    LogLevel.WARNING -> Color(0xFFFFF3CD)
                    LogLevel.DEBUG -> MaterialTheme.colorScheme.surfaceVariant
                    LogLevel.INFO -> MaterialTheme.colorScheme.primaryContainer
                },
            ) {
                Text(
                    text = log.level.name,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                    color = when (log.level) {
                        LogLevel.ERROR -> MaterialTheme.colorScheme.onErrorContainer
                        LogLevel.WARNING -> Color(0xFF856404)
                        LogLevel.DEBUG -> MaterialTheme.colorScheme.onSurfaceVariant
                        LogLevel.INFO -> MaterialTheme.colorScheme.onPrimaryContainer
                    },
                )
            }
        }

        Text(
            text = log.message,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
        )
        log.details?.let { details ->
            Text(
                text = details,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun BlockedUsersDialog(
    blockedUsernames: Set<String>,
    onUnblock: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val listState = rememberLazyListState()

    DefaultDialog(
        onDismiss = onDismiss,
        icon = { Icon(painterResource(R.drawable.person), contentDescription = null) },
        title = { Text(stringResource(R.string.listen_together_blocked_users)) },
        buttons = {
            Button(onClick = onDismiss) {
                Text(stringResource(android.R.string.ok))
            }
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp),
        ) {
            if (blockedUsernames.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.listen_together_no_blocked_users),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(blockedUsernames.toList()) { username ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Icon(
                                    painter = painterResource(R.drawable.person),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(text = username, style = MaterialTheme.typography.bodyMedium)
                            }
                            TextButton(onClick = { onUnblock(username) }) {
                                Text(stringResource(R.string.unblock))
                            }
                        }
                    }
                }
            }
        }
    }
}
