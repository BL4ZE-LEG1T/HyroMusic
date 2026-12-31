package hyro.music.bish4l.ui.screens

import hyro.music.bish4l.ui.component.listenTogetherOffered
import hyro.music.bish4l.ui.component.ReportProblemDialog
import hyro.music.bish4l.ui.component.ListenTogetherBetaNotice
import hyro.music.bish4l.ui.component.BetaTitle
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton as MaterialIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import coil3.compose.AsyncImage
import hyro.music.bish4l.LocalListenTogetherManager
import hyro.music.bish4l.LocalPlayerAwareWindowInsets
import hyro.music.bish4l.R
import hyro.music.bish4l.ui.component.pageInk
import hyro.music.bish4l.ui.component.SettingsTitle
import hyro.music.bish4l.ui.component.SettingsBarTitle
import hyro.music.bish4l.ui.component.BetaBadge
import androidx.compose.foundation.BorderStroke
import hyro.music.bish4l.ui.component.SettingsSwitch
import hyro.music.bish4l.constants.AppBarHeight
import hyro.music.bish4l.constants.ListenTogetherUsernameKey
import hyro.music.bish4l.listentogether.ListenTogetherEvent
import hyro.music.bish4l.listentogether.ListenTogetherManager
import hyro.music.bish4l.ui.component.DefaultDialog
import hyro.music.bish4l.ui.component.IconButton
import hyro.music.bish4l.ui.component.Material3SettingsGroup
import hyro.music.bish4l.ui.component.Material3SettingsItem
import hyro.music.bish4l.ui.utils.backToMain
import hyro.music.bish4l.utils.rememberPreference
import hyro.music.link.LinkQr
import hyro.music.link.together.RoomMember
import hyro.music.link.together.RoomPhase
import hyro.music.link.together.RoomRequest
import hyro.music.link.together.RoomState
import hyro.music.link.together.RoomSuggestion
import hyro.music.link.together.RoomTrack
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ListenTogetherScreen(
    navController: NavController,
    showTopBar: Boolean = false,
    initialTab: Int = 0,
) {
    val context = LocalContext.current
    val manager = LocalListenTogetherManager.current
    val windowInsets = LocalPlayerAwareWindowInsets.current

    if (manager == null) {
        NotConfiguredContent()
        return
    }
    if (!listenTogetherOffered()) {
        ListenTogetherUnavailable(navController)
        return
    }
    ListenTogetherBetaNotice()
    var showReport by rememberSaveable { mutableStateOf(false) }
    if (showReport) ReportProblemDialog { showReport = false }

    val roomState by manager.roomState.collectAsState()
    val isPendingJoin by manager.isPendingJoin.collectAsState()
    var savedUsername by rememberPreference(ListenTogetherUsernameKey, "")
    var roomCodeInput by rememberSaveable { mutableStateOf("") }
    var usernameInput by rememberSaveable {
        mutableStateOf(savedUsername.ifBlank { manager.resolveDefaultDisplayName() })
    }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedMember by remember { mutableStateOf<RoomMember?>(null) }
    var showQr by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(savedUsername) {
        if (usernameInput.isBlank()) {
            usernameInput = savedUsername.ifBlank { manager.resolveDefaultDisplayName() }
        }
    }

    LaunchedEffect(manager) {
        manager.events.collect { event ->
            when (event) {
                is ListenTogetherEvent.JoinRejected -> {
                    errorMessage = event.reason
                }
                is ListenTogetherEvent.ServerError -> {
                    errorMessage = event.message
                }
                is ListenTogetherEvent.ConnectionError -> {
                    errorMessage = event.error
                }
                is ListenTogetherEvent.JoinApproved -> {
                    errorMessage = null
                }
                is ListenTogetherEvent.RoomCreated -> {
                    errorMessage = null
                    copyToClipboard(context, "ListenTogetherRoom", event.roomCode)
                }
                else -> Unit
            }
        }
    }

    selectedMember?.let { member ->
        UserActionDialog(
            username = member.displayName,
            onKick = {
                manager.kickUser(member.memberId)
                selectedMember = null
            },
            onPermanentKick = {
                manager.blockUser(member.displayName)
                manager.kickUser(member.memberId)
                selectedMember = null
            },
            onDismiss = { selectedMember = null },
        )
    }

    val lazyListState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val scrollToTop = backStackEntry?.savedStateHandle?.getStateFlow("scrollToTop", false)?.collectAsState()

    LaunchedEffect(scrollToTop?.value) {
        if (scrollToTop?.value == true) {
            lazyListState.animateScrollToItem(0)
            backStackEntry?.savedStateHandle?.set("scrollToTop", false)
        }
    }

    LazyColumn(
        state = lazyListState,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = windowInsets.asPaddingValues().calculateTopPadding(),
            bottom = windowInsets.asPaddingValues().calculateBottomPadding() + 24.dp + AppBarHeight,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { SettingsTitle(stringResource(R.string.listen_together), badge = { BetaBadge() }) }
        when (roomState.phase) {
            RoomPhase.ENDED -> {
                item {
                    EndedRoomCard(
                        message = roomState.ending?.message ?: stringResource(R.string.listen_together_ended_title),
                        onDismiss = { manager.dismissEnded() },
                    )
                }
            }

            RoomPhase.CONNECTING -> {
                item {
                    ConnectingRoomCard(
                        roomCode = roomState.code,
                        isJoining = isPendingJoin,
                        onCancel = { manager.leaveRoom() },
                    )
                }
            }

            RoomPhase.WAITING -> {
                item {
                    WaitingApprovalCard(
                        roomCode = roomState.code.orEmpty(),
                        onCancel = { manager.leaveRoom() },
                    )
                }
            }

            RoomPhase.IN_ROOM -> {
                item {
                    RoomStatusCard(
                        room = roomState,
                        showQr = showQr,
                        onToggleQr = { showQr = !showQr },
                        inviteWebUrl = manager.inviteWebUrl(roomState.code.orEmpty()),
                        inviteAppUrl = manager.inviteAppUrl(roomState.code.orEmpty()),
                        context = context,
                    )
                }

                if (roomState.isHost && roomState.requests.isNotEmpty()) {
                    item {
                        PendingJoinRequestsSection(
                            requests = roomState.requests,
                            onApprove = { manager.approveJoin(it) },
                            onReject = { manager.rejectJoin(it) },
                        )
                    }
                }

                val myMemberId = roomState.you?.memberId
                val visibleSuggestions = roomState.suggestions.filter {
                    roomState.isHost || it.byMemberId == myMemberId
                }
                if (visibleSuggestions.isNotEmpty()) {
                    item {
                        PendingSuggestionsSection(
                            suggestions = visibleSuggestions,
                            isHost = roomState.isHost,
                            onApprove = { id, playNext -> manager.approveSuggestion(id, playNext) },
                            onReject = { id -> manager.rejectSuggestion(id) },
                        )
                    }
                }

                if (roomState.playback.track != null || roomState.queue.items.isNotEmpty()) {
                    item {
                        RoomPlaybackQueueCard(
                            room = roomState,
                            onResync = { manager.requestSync() },
                            onJump = { index -> manager.jumpToQueueIndex(index) },
                            onRemove = { videoId -> manager.removeFromQueue(videoId) },
                            onClearUpNext = { manager.clearUpNext() },
                        )
                    }
                }

                item {
                    ConnectedUsersSection(
                        members = roomState.members,
                        maxMembers = roomState.maxMembers,
                        isHost = roomState.isHost,
                        currentMemberId = myMemberId.orEmpty(),
                        onMemberClick = { member ->
                            if (roomState.isHost && member.memberId != myMemberId) {
                                selectedMember = member
                            }
                        },
                    )
                }

                if (roomState.isHost) {
                    item {
                        RoomRulesCard(
                            hostOnlyControl = roomState.hostOnlyControl,
                            onHostOnlyControlChange = { manager.setHostOnlyControl(it) },
                            joinApproval = roomState.joinApproval,
                            onJoinApprovalChange = { manager.setJoinApproval(it) },
                        )
                    }
                }

                item {
                    Button(
                        onClick = {
                            showQr = false
                            manager.leaveRoom()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                        ),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.logout),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(R.string.leave_room),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            RoomPhase.IDLE -> {
                item {
                    JoinCreateRoomSection(
                        initialTab = initialTab,
                        usernameInput = usernameInput,
                        onUsernameChange = {
                            usernameInput = it
                            errorMessage = null
                        },
                        roomCodeInput = roomCodeInput,
                        onRoomCodeChange = {
                            roomCodeInput = ListenTogetherManager.normalizeRoomCode(it).take(6)
                            errorMessage = null
                        },
                        savedUsername = savedUsername,
                        isConnecting = roomState.phase == RoomPhase.CONNECTING,
                        errorMessage = errorMessage,
                        bringIntoViewRequester = bringIntoViewRequester,
                        onCreateRoom = {
                            val name = (usernameInput.takeIf { it.isNotBlank() } ?: savedUsername).trim()
                            if (name.isBlank()) {
                                Toast.makeText(context, R.string.error_username_empty, Toast.LENGTH_SHORT).show()
                            } else {
                                savedUsername = name
                                errorMessage = null
                                manager.createRoom(name)
                            }
                        },
                        onJoinRoom = {
                            val name = (usernameInput.takeIf { it.isNotBlank() } ?: savedUsername).trim()
                            val code = ListenTogetherManager.normalizeRoomCode(roomCodeInput)
                            when {
                                name.isBlank() -> Toast.makeText(context, R.string.error_username_empty, Toast.LENGTH_SHORT).show()
                                code.length != 6 -> errorMessage = context.getString(R.string.invalid_room_code)
                                else -> {
                                    savedUsername = name
                                    errorMessage = null
                                    manager.joinRoom(code, name)
                                }
                            }
                        },
                        onFieldFocused = {
                            coroutineScope.launch { bringIntoViewRequester.bringIntoView() }
                        },
                    )
                }

                item {
                    HowItWorksCard()
                }
            }
        }

        item {
            OutlinedButton(
                onClick = { showReport = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
            ) {
                Icon(painterResource(R.drawable.bug_report), contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.report_problem))
            }
        }

        item {
            SettingsLinkCard(
                onClick = { navController.navigate("settings/integrations/listen_together") },
            )
        }
    }

    TopAppBar(
        title = {
            SettingsBarTitle(stringResource(R.string.listen_together)) {
                lazyListState.firstVisibleItemIndex > 0 || lazyListState.firstVisibleItemScrollOffset > 120
            }
        },
        navigationIcon = {
            IconButton(
                onClick = navController::navigateUp,
                onLongClick = navController::backToMain,
            ) {
                Icon(
                    painterResource(R.drawable.arrow_back),
                    contentDescription = null,
                )
            }
        },
    )
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show()
}

private fun qrBitmap(content: String, pixels: Int = 512): ImageBitmap? = runCatching {
    val matrix = LinkQr.encode(content)
    val w = matrix.width
    val h = matrix.height
    val scale = (pixels / maxOf(w, h)).coerceAtLeast(1)
    val bmp = Bitmap.createBitmap(w * scale, h * scale, Bitmap.Config.ARGB_8888)
    val row = IntArray(w * scale)
    for (y in 0 until h) {
        for (x in 0 until w) {
            val color = if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
            val base = x * scale
            for (dx in 0 until scale) row[base + dx] = color
        }
        for (dy in 0 until scale) {
            bmp.setPixels(row, 0, w * scale, 0, y * scale + dy, w * scale, 1)
        }
    }
    bmp.asImageBitmap()
}.getOrNull()

@Composable
private fun ConnectingRoomCard(
    roomCode: String?,
    isJoining: Boolean,
    onCancel: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = pageInk.copy(alpha = 0.07f),
        ),
        border = BorderStroke(1.dp, pageInk.copy(alpha = 0.13f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
            Text(
                text = if (isJoining && !roomCode.isNullOrBlank()) {
                    stringResource(R.string.joining_room, roomCode)
                } else {
                    stringResource(R.string.creating_room)
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            OutlinedButton(
                onClick = onCancel,
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(stringResource(android.R.string.cancel))
            }
        }
    }
}

@Composable
private fun WaitingApprovalCard(
    roomCode: String,
    onCancel: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = pageInk.copy(alpha = 0.07f),
        ),
        border = BorderStroke(1.dp, pageInk.copy(alpha = 0.13f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
            Text(
                text = stringResource(R.string.listen_together_waiting_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.listen_together_waiting_desc, roomCode),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            OutlinedButton(
                onClick = onCancel,
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(stringResource(R.string.listen_together_cancel_request))
            }
        }
    }
}

@Composable
private fun EndedRoomCard(
    message: String,
    onDismiss: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = pageInk.copy(alpha = 0.07f),
        ),
        border = BorderStroke(1.dp, pageInk.copy(alpha = 0.13f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.listen_together_ended_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(stringResource(android.R.string.ok))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoomStatusCard(
    room: RoomState,
    showQr: Boolean,
    onToggleQr: () -> Unit,
    inviteWebUrl: String,
    inviteAppUrl: String,
    context: Context,
) {
    val code = room.code.orEmpty()
    val qrImage = remember(inviteWebUrl, showQr) {
        if (showQr && code.isNotEmpty()) qrBitmap(inviteWebUrl) else null
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = pageInk.copy(alpha = 0.07f),
        ),
        border = BorderStroke(1.dp, pageInk.copy(alpha = 0.13f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            if (room.connected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.tertiary,
                        ),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.room_code),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = code,
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                letterSpacing = 6.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = when {
                    room.isHost -> stringResource(R.string.listen_together_you_are_host)
                    !room.hostOnlyControl -> stringResource(R.string.listen_together_participant_control_enabled)
                    else -> stringResource(R.string.listen_together_you_are_guest)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(16.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                FilledTonalButton(
                    onClick = { copyToClipboard(context, "Room Code", code) },
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(painterResource(R.drawable.content_copy), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.copy_code))
                }

                FilledTonalButton(
                    onClick = { copyToClipboard(context, "ListenTogetherInvite", inviteWebUrl) },
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(painterResource(R.drawable.link), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.listen_together_copy_link))
                }

                FilledTonalButton(
                    onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(
                                Intent.EXTRA_TEXT,
                                "Join my Hyro Music room ($code): $inviteWebUrl\nApp link: $inviteAppUrl",
                            )
                        }
                        context.startActivity(Intent.createChooser(send, null))
                    },
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(painterResource(R.drawable.share), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.listen_together_share_link))
                }

                OutlinedButton(
                    onClick = onToggleQr,
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(
                        stringResource(
                            if (showQr) R.string.listen_together_hide_qr else R.string.listen_together_show_qr,
                        ),
                    )
                }
            }

            if (showQr && qrImage != null) {
                Spacer(modifier = Modifier.height(16.dp))
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                ) {
                    Image(
                        bitmap = qrImage,
                        contentDescription = stringResource(R.string.listen_together_qr_hint, code),
                        modifier = Modifier
                            .size(180.dp)
                            .padding(14.dp),
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.listen_together_qr_hint, code),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun RoomPlaybackQueueCard(
    room: RoomState,
    onResync: () -> Unit,
    onJump: (Int) -> Unit,
    onRemove: (String) -> Unit,
    onClearUpNext: () -> Unit,
) {
    val current = room.playback.track
    val queueItems = room.queue.items
    val currentIndex = room.queue.index
    val upcoming = remember(queueItems, currentIndex) {
        if (currentIndex in queueItems.indices) {
            queueItems.drop(currentIndex + 1).mapIndexed { offset, track ->
                (currentIndex + 1 + offset) to track
            }
        } else {
            queueItems.mapIndexed { idx, track -> idx to track }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = pageInk.copy(alpha = 0.07f),
        ),
        border = BorderStroke(1.dp, pageInk.copy(alpha = 0.13f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (current != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    AsyncImage(
                        model = current.thumbnailUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = current.title.ifBlank { current.videoId },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (current.artist.isNotBlank()) {
                            Text(
                                text = current.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        val attribution = current.addedByName ?: room.playback.startedByName
                        if (!attribution.isNullOrBlank()) {
                            Text(
                                text = stringResource(R.string.listen_together_added_by, attribution),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    FilledTonalButton(
                        onClick = onResync,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(stringResource(R.string.resync), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            if (upcoming.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "${stringResource(R.string.listen_together_up_next)} (${upcoming.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    if (room.mayControl) {
                        TextButton(onClick = onClearUpNext) {
                            Text(stringResource(R.string.listen_together_clear_queue))
                        }
                    }
                }

                upcoming.take(15).forEach { (queueIdx, track) ->
                    QueueTrackRow(
                        track = track,
                        canControl = room.mayControl,
                        onJump = { onJump(queueIdx) },
                        onRemove = { onRemove(track.videoId) },
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueTrackRow(
    track: RoomTrack,
    canControl: Boolean,
    onJump: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onJump)
            .padding(vertical = 4.dp, horizontal = 4.dp),
    ) {
        AsyncImage(
            model = track.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title.ifBlank { track.videoId },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val sub = buildString {
                if (track.artist.isNotBlank()) append(track.artist)
                if (!track.addedByName.isNullOrBlank()) {
                    if (isNotEmpty()) append(" • ")
                    append(track.addedByName)
                }
            }
            if (sub.isNotEmpty()) {
                Text(
                    text = sub,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (canControl) {
            MaterialIconButton(onClick = onRemove) {
                Icon(
                    painter = painterResource(R.drawable.close),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ConnectedUsersSection(
    members: List<RoomMember>,
    maxMembers: Int,
    isHost: Boolean,
    currentMemberId: String,
    onMemberClick: (RoomMember) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = pageInk.copy(alpha = 0.07f),
        ),
        border = BorderStroke(1.dp, pageInk.copy(alpha = 0.13f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "${stringResource(R.string.connected_users)} (${members.size}/$maxMembers)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                members.forEach { member ->
                    val isMe = member.memberId == currentMemberId
                    MemberAvatar(
                        member = member,
                        isCurrentUser = isMe,
                        isClickable = isHost && !isMe,
                        onClick = { onMemberClick(member) },
                    )
                }
            }
        }
    }
}

@Composable
private fun MemberAvatar(
    member: RoomMember,
    isCurrentUser: Boolean,
    isClickable: Boolean,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(72.dp)
            .clickable(enabled = isClickable, onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier.size(56.dp),
                shape = CircleShape,
                color = when {
                    member.isHost -> MaterialTheme.colorScheme.primary
                    isCurrentUser -> MaterialTheme.colorScheme.secondary
                    else -> MaterialTheme.colorScheme.surfaceVariant
                },
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Text(
                        text = member.displayName.take(1).uppercase(),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            member.isHost -> MaterialTheme.colorScheme.onPrimary
                            isCurrentUser -> MaterialTheme.colorScheme.onSecondary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }

            if (member.isHost || isCurrentUser) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 4.dp, y = 4.dp)
                        .size(20.dp),
                    shape = CircleShape,
                    color = if (member.isHost) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            painter = painterResource(if (member.isHost) R.drawable.crown else R.drawable.person),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = member.displayName,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (isCurrentUser) FontWeight.Bold else FontWeight.Medium,
            color = if (member.isHost) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        when {
            member.isHost -> Text(
                text = stringResource(R.string.host_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
            )
            isCurrentUser -> Text(
                text = stringResource(R.string.you_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.8f),
            )
            !member.connected -> Text(
                text = stringResource(R.string.listen_together_reconnecting),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PendingJoinRequestsSection(
    requests: List<RoomRequest>,
    onApprove: (String) -> Unit,
    onReject: (String) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = pageInk.copy(alpha = 0.07f),
        ),
        border = BorderStroke(1.dp, pageInk.copy(alpha = 0.13f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.listen_together_join_requests),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(12.dp))
            requests.forEach { request ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                ) {
                    Surface(
                        modifier = Modifier.size(40.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondary,
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Text(
                                text = request.displayName.take(1).uppercase(),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondary,
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = request.displayName,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                    MaterialIconButton(onClick = { onApprove(request.requestId) }) {
                        Icon(
                            painter = painterResource(R.drawable.check),
                            contentDescription = stringResource(R.string.approve),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    MaterialIconButton(onClick = { onReject(request.requestId) }) {
                        Icon(
                            painter = painterResource(R.drawable.close),
                            contentDescription = stringResource(R.string.reject),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PendingSuggestionsSection(
    suggestions: List<RoomSuggestion>,
    isHost: Boolean,
    onApprove: (suggestionId: String, playNext: Boolean) -> Unit,
    onReject: (suggestionId: String) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = pageInk.copy(alpha = 0.07f),
        ),
        border = BorderStroke(1.dp, pageInk.copy(alpha = 0.13f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.pending_suggestions),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(12.dp))
            suggestions.forEach { suggestion ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                ) {
                    AsyncImage(
                        model = suggestion.track.thumbnailUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = suggestion.track.title.ifBlank { suggestion.track.videoId },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(R.string.listen_together_suggested_by, suggestion.byName),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (isHost) {
                        TextButton(
                            onClick = { onApprove(suggestion.suggestionId, true) },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) {
                            Text(stringResource(R.string.listen_together_play_next))
                        }
                        TextButton(
                            onClick = { onApprove(suggestion.suggestionId, false) },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) {
                            Text(stringResource(R.string.listen_together_add_to_queue))
                        }
                        MaterialIconButton(onClick = { onReject(suggestion.suggestionId) }) {
                            Icon(
                                painter = painterResource(R.drawable.close),
                                contentDescription = stringResource(R.string.reject),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    } else {
                        TextButton(onClick = { onReject(suggestion.suggestionId) }) {
                            Text(stringResource(R.string.listen_together_withdraw))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JoinCreateRoomSection(
    initialTab: Int,
    usernameInput: String,
    onUsernameChange: (String) -> Unit,
    roomCodeInput: String,
    onRoomCodeChange: (String) -> Unit,
    savedUsername: String,
    isConnecting: Boolean,
    errorMessage: String?,
    bringIntoViewRequester: BringIntoViewRequester,
    onCreateRoom: () -> Unit,
    onJoinRoom: () -> Unit,
    onFieldFocused: () -> Unit = {},
) {
    var selectedTab by rememberSaveable(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 1)) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = pageInk.copy(alpha = 0.07f),
        ),
        border = BorderStroke(1.dp, pageInk.copy(alpha = 0.13f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Button(
                    onClick = { selectedTab = 0 },
                    enabled = !isConnecting,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selectedTab == 0) MaterialTheme.colorScheme.primary else Color.Transparent,
                        contentColor = if (selectedTab == 0) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                ) {
                    Icon(painterResource(R.drawable.add), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.create_room), fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = { selectedTab = 1 },
                    enabled = !isConnecting,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selectedTab == 1) MaterialTheme.colorScheme.tertiary else Color.Transparent,
                        contentColor = if (selectedTab == 1) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                ) {
                    Icon(painterResource(R.drawable.login), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.join_room), fontWeight = FontWeight.SemiBold)
                }
            }

            OutlinedTextField(
                value = usernameInput,
                onValueChange = onUsernameChange,
                label = { Text(stringResource(R.string.username)) },
                placeholder = { Text(stringResource(R.string.enter_username)) },
                leadingIcon = { Icon(painterResource(R.drawable.person), null, tint = MaterialTheme.colorScheme.primary) },
                trailingIcon = {
                    if (usernameInput.isNotBlank()) {
                        MaterialIconButton(onClick = { onUsernameChange("") }) {
                            Icon(painterResource(R.drawable.close), null)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { if (it.isFocused) onFieldFocused() },
            )

            AnimatedVisibility(
                visible = selectedTab == 1,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                OutlinedTextField(
                    value = roomCodeInput,
                    onValueChange = onRoomCodeChange,
                    label = { Text(stringResource(R.string.room_code)) },
                    placeholder = { Text("6 characters (e.g. A2B3C4)") },
                    leadingIcon = { Icon(painterResource(R.drawable.group), null, tint = MaterialTheme.colorScheme.primary) },
                    trailingIcon = {
                        if (roomCodeInput.isNotBlank()) {
                            MaterialIconButton(onClick = { onRoomCodeChange("") }) {
                                Icon(painterResource(R.drawable.close), null)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(bringIntoViewRequester)
                        .onFocusChanged { if (it.isFocused) onFieldFocused() },
                )
            }

            if (errorMessage != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                    ) {
                        Icon(
                            painterResource(R.drawable.error),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }

            val hasUsername = usernameInput.trim().isNotBlank() || savedUsername.isNotBlank()
            val hasRoomCode = ListenTogetherManager.isValidRoomCode(roomCodeInput)

            if (selectedTab == 0) {
                Button(
                    onClick = onCreateRoom,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = hasUsername && !isConnecting,
                    shape = RoundedCornerShape(16.dp),
                ) {
                    if (isConnecting) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Icon(painter = painterResource(R.drawable.add), contentDescription = null, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.create_room), fontWeight = FontWeight.SemiBold)
                }
            } else {
                Button(
                    onClick = onJoinRoom,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = hasUsername && hasRoomCode && !isConnecting,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary),
                ) {
                    if (isConnecting) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onTertiary)
                    } else {
                        Icon(painter = painterResource(R.drawable.login), contentDescription = null, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.join_room), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun RoomRulesCard(
    hostOnlyControl: Boolean,
    onHostOnlyControlChange: (Boolean) -> Unit,
    joinApproval: Boolean,
    onJoinApprovalChange: (Boolean) -> Unit,
) {
    Material3SettingsGroup(
        items = listOf(
            Material3SettingsItem(
                icon = painterResource(R.drawable.settings_note),
                title = { Text(stringResource(R.string.listen_together_host_only_control)) },
                description = { Text(stringResource(R.string.listen_together_host_only_control_desc)) },
                trailingContent = {
                    SettingsSwitch(
                        checked = hostOnlyControl,
                        onCheckedChange = onHostOnlyControlChange,
                    )
                },
                onClick = { onHostOnlyControlChange(!hostOnlyControl) },
            ),
            Material3SettingsItem(
                icon = painterResource(R.drawable.settings_check),
                title = { Text(stringResource(R.string.listen_together_join_approval_rule)) },
                description = { Text(stringResource(R.string.listen_together_join_approval_rule_desc)) },
                trailingContent = {
                    SettingsSwitch(
                        checked = joinApproval,
                        onCheckedChange = onJoinApprovalChange,
                    )
                },
                onClick = { onJoinApprovalChange(!joinApproval) },
            ),
        ),
    )
}

@Composable
private fun SettingsLinkCard(onClick: () -> Unit) {
    Material3SettingsGroup(
        items = listOf(
            Material3SettingsItem(
                icon = painterResource(R.drawable.settings_advanced),
                title = { Text(stringResource(R.string.settings)) },
                description = { Text(stringResource(R.string.listen_together_settings_desc)) },
                onClick = onClick,
            ),
        ),
    )
}

@Composable
private fun HowItWorksCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = pageInk.copy(alpha = 0.07f),
        ),
        border = BorderStroke(1.dp, pageInk.copy(alpha = 0.13f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "How it Works",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            InstructionStep(
                title = "1. Create a Room",
                description = "Start a session and share the 6-character code or invite link with friends on Android or Desktop.",
            )
            InstructionStep(
                title = "2. Join or Suggest",
                description = "Enter the 6-character code or scan the room QR code. Guests can suggest songs to the host's queue.",
            )
            InstructionStep(
                title = "3. Listen in Sync",
                description = "Playback stays synchronized across phones and computers automatically.",
            )
        }
    }
}

@Composable
private fun InstructionStep(title: String, description: String) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 20.sp,
        )
    }
}

/** Instead of Listen Together while it is switched off for everyone. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListenTogetherUnavailable(navController: NavController) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
            Icon(
                painterResource(R.drawable.group), contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(56.dp),
            )
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.listen_together_unavailable), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        }
        TopAppBar(
            title = { BetaTitle(stringResource(R.string.listen_together)) },
            navigationIcon = {
                IconButton(onClick = navController::navigateUp, onLongClick = navController::backToMain) {
                    Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
                }
            },
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

@Composable
private fun NotConfiguredContent() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.group),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(64.dp),
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.listen_together),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.listen_together_not_configured),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun UserActionDialog(
    username: String,
    onKick: () -> Unit,
    onPermanentKick: () -> Unit,
    onDismiss: () -> Unit,
) {
    DefaultDialog(
        onDismiss = onDismiss,
        icon = {
            Icon(
                painter = painterResource(R.drawable.group),
                contentDescription = null,
                modifier = Modifier.size(28.dp),
            )
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = stringResource(R.string.manage_user), fontWeight = FontWeight.Bold)
                Text(
                    text = username,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        buttons = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onKick),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(16.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.close),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.kick_user),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Text(
                            text = stringResource(R.string.kick_user_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onPermanentKick),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(16.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.close),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.permanently_kick_user),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.permanently_kick_user_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
