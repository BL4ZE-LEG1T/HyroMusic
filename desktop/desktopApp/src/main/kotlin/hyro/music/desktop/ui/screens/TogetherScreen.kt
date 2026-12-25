package hyro.music.desktop.ui.screens

import hyro.music.desktop.ui.shell.BetaBadge
import hyro.music.desktop.ui.components.PageTitle
import hyro.music.desktop.ui.Dialog
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hyro.music.desktop.theme.Corner
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.ui.AppState
import hyro.music.desktop.ui.LocalApp
import hyro.music.desktop.ui.components.Art
import hyro.music.desktop.ui.components.HyroIcons
import hyro.music.desktop.ui.components.Page
import hyro.music.desktop.ui.components.Segmented
import hyro.music.desktop.ui.components.TextBtn
import hyro.music.desktop.ui.components.TextInput
import hyro.music.desktop.ui.shell.Qr
import hyro.music.link.together.RoomPhase
import hyro.music.link.together.RoomState
import hyro.music.link.together.TogetherServer

/** Listen Together: start or join a room, and everything about the room you are in. */
@Composable
fun TogetherScreen() {
    val app = LocalApp.current
    val session = app.together ?: return
    val state = session.state?.collectAsState()?.value ?: RoomState()
    LaunchedEffect(Unit) { if (!app.store.settings.togetherBetaSeen && app.dialog == null) app.dialog = Dialog.TogetherBeta }
    Page(name = "Listen together") { _ ->
        item("title") {
            Row(Modifier, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                PageTitle("Listen together")
                BetaBadge(Modifier.padding(bottom = 16.dp))
            }
        }
        when (state.phase) {
            RoomPhase.IDLE -> item("start") { Card { StartOrJoin(app) } }
            RoomPhase.CONNECTING -> item("connecting") { Card { Note("Opening the room…") } }
            RoomPhase.WAITING -> item("waiting") {
                Card {
                    Text("Waiting for the host", style = HyroTheme.type.headline)
                    Note("The host of room ${state.code} will let you in. Keep this page open.")
                    Buttons { TextBtn("Cancel", session::leave) }
                }
            }
            RoomPhase.ENDED -> item("ended") {
                Card {
                    Text("You've left the room", style = HyroTheme.type.headline)
                    Note(state.ending?.message ?: "The room has ended.")
                    Buttons { TextBtn("OK", session::dismiss, primary = true) }
                }
            }
            RoomPhase.IN_ROOM -> {
                item("room") { Card { RoomHeader(app, state) } }
                if (state.isHost && state.requests.isNotEmpty()) item("requests") { Card { Requests(app, state) } }
                if (state.suggestions.isNotEmpty()) item("suggestions") { Card { Suggestions(app, state) } }
                item("people") { Card { People(app, state) } }
                if (state.isHost) item("rules") { Card { Rules(app, state) } }
                item("queue") { Card { UpNext(state) } }
            }
        }
        item("report") { TextBtn("Report a problem", { app.dialog = Dialog.TogetherReport }) }
    }
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) {
    val c = HyroTheme.colors
    Column(
        Modifier.padding(bottom = 20.dp).widthIn(max = 760.dp).fillMaxWidth().background(c.surface, Corner.card).border(1.dp, c.border, Corner.card).padding(20.dp),
        Arrangement.spacedBy(12.dp),
    ) { content() }
}

@Composable
private fun Note(text: String) = Text(text, style = HyroTheme.type.body, color = HyroTheme.colors.textSecondary)

@Composable
private fun Buttons(content: @Composable () -> Unit) = Row(Modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { content() }

@Composable
private fun StartOrJoin(app: AppState) {
    val session = app.together!!
    val c = HyroTheme.colors
    var name by remember { mutableStateOf(TextFieldValue(app.store.settings.togetherName)) }
    var code by remember { mutableStateOf(TextFieldValue("")) }
    fun saveName() = app.store.updateSettings { it.copy(togetherName = name.text.trim().take(40)) }
    Note("Listen to the same music at the same moment with friends anywhere: different cities, mobile data, any Wi-Fi. Start a room and share its code, or join a friend's.")
    Text("Your name in rooms", style = HyroTheme.type.footnote, color = c.textSecondary)
    Field(name, { name = it }, app.account.profile?.name?.substringBefore(' ') ?: "Your name")
    Buttons { TextBtn("Start a room", { saveName(); session.start() }, primary = true, enabled = !session.busy) }
    Text("Or join with a code", style = HyroTheme.type.footnote, color = c.textSecondary, modifier = Modifier.padding(top = 8.dp))
    Row(Modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Box(Modifier.width(220.dp)) { Field(code, { code = it.copy(text = it.text.uppercase().take(40)) }, "Code or invite link") }
        TextBtn("Join", {
            saveName()
            session.join(code.text.trim().substringAfterLast('/'))
        }, enabled = !session.busy && code.text.isNotBlank())
    }
    session.problem?.let { Text(it, style = HyroTheme.type.body, color = c.danger) }
}

@Composable
private fun Field(value: TextFieldValue, onChange: (TextFieldValue) -> Unit, placeholder: String) {
    val c = HyroTheme.colors
    Box(Modifier.fillMaxWidth().widthIn(max = 360.dp).height(40.dp).background(c.raised, Corner.control).padding(horizontal = 12.dp), Alignment.CenterStart) {
        TextInput(value, onChange, placeholder, Modifier.fillMaxWidth())
    }
}

@Composable
private fun RoomHeader(app: AppState, state: RoomState) {
    val session = app.together!!
    val c = HyroTheme.colors
    val clipboard = LocalClipboardManager.current
    var showQr by remember { mutableStateOf(false) }
    val link = "${TogetherServer.Default}/join/${state.code}"
    Row(Modifier, Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            Text("Room code", style = HyroTheme.type.footnote, color = c.textSecondary)
            Text(state.code.orEmpty().chunked(3).joinToString(" "), style = HyroTheme.type.largeTitle.copy(fontSize = 38.sp, letterSpacing = 3.sp))
            Note(if (state.connected) "Friends enter this code in Hyro Music, or open the invite link." else "Reconnecting…")
        }
        if (showQr) Box(Modifier.size(150.dp).background(Color.White, Corner.card).padding(10.dp), Alignment.Center) { Qr(link) }
    }
    Buttons {
        TextBtn("Copy invite link", {
            clipboard.setText(AnnotatedString(link))
            app.say("Invite link copied")
        })
        TextBtn(if (showQr) "Hide QR code" else "Show QR code", { showQr = !showQr })
        TextBtn("Leave room", session::leave)
    }
    if (!state.mayControl) Note("Only the host controls the music. Play or queue a song to suggest it to the host.")
}

@Composable
private fun Requests(app: AppState, state: RoomState) {
    val client = app.together!!.client()
    Text("Waiting to join", style = HyroTheme.type.headline)
    state.requests.forEach { request ->
        Row(Modifier, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text(request.displayName, Modifier.weight(1f), style = HyroTheme.type.body)
            TextBtn("Not now", { client.rejectJoin(request.requestId) })
            TextBtn("Let in", { client.approveJoin(request.requestId) }, primary = true)
        }
    }
}

@Composable
private fun Suggestions(app: AppState, state: RoomState) {
    val client = app.together!!.client()
    val c = HyroTheme.colors
    Text("Suggestions", style = HyroTheme.type.headline)
    state.suggestions.forEach { s ->
        Row(Modifier, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Art(s.track.thumbnailUrl, 120, Modifier.size(40.dp), Corner.small, HyroIcons.Note)
            Column(Modifier.weight(1f)) {
                Text(s.track.title, style = HyroTheme.type.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${s.track.artist}, suggested by ${s.byName}", style = HyroTheme.type.caption, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (state.isHost) {
                TextBtn("Dismiss", { client.rejectSuggestion(s.suggestionId) })
                TextBtn("Play next", { client.approveSuggestion(s.suggestionId, playNext = true) })
                TextBtn("Add", { client.approveSuggestion(s.suggestionId) }, primary = true)
            } else if (s.byMemberId == state.you?.memberId) {
                TextBtn("Withdraw", { client.rejectSuggestion(s.suggestionId) })
            }
        }
    }
}

@Composable
private fun People(app: AppState, state: RoomState) {
    val client = app.together!!.client()
    val c = HyroTheme.colors
    Text("People (${state.members.size} of ${state.maxMembers})", style = HyroTheme.type.headline)
    state.members.forEach { m ->
        val you = m.memberId == state.you?.memberId
        Row(Modifier, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).background(c.raised, Corner.round), Alignment.Center) {
                Text(m.displayName.take(1).uppercase(), style = HyroTheme.type.headline)
            }
            Column(Modifier.weight(1f)) {
                Text(m.displayName + if (you) " (you)" else "", style = HyroTheme.type.body)
                Text(listOfNotNull("Host".takeIf { m.isHost }, "Reconnecting".takeIf { !m.connected }).joinToString(", ").ifEmpty { "Listening" },
                    style = HyroTheme.type.caption, color = c.textSecondary)
            }
            if (state.isHost && !you) TextBtn("Remove", { client.kick(m.memberId) }, label = "Remove ${m.displayName}")
        }
    }
}

@Composable
private fun Rules(app: AppState, state: RoomState) {
    val client = app.together!!.client()
    Text("Room rules", style = HyroTheme.type.headline)
    Rule("Who controls the music", "When only you do, everyone else can still suggest songs.") {
        Segmented(listOf(false, true), state.hostOnlyControl, { if (it) "Only me" else "Everyone" }, client::setHostOnlyControl, segment = 96.dp)
    }
    Rule("Ask before people join", "Entering the code only asks you; you let each person in.") {
        Segmented(listOf(true, false), state.joinApproval, { if (it) "On" else "Off" }, client::setJoinApproval, segment = 64.dp)
    }
}

@Composable
private fun Rule(title: String, text: String, control: @Composable () -> Unit) {
    Row(Modifier, Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = HyroTheme.type.body)
            Text(text, style = HyroTheme.type.caption, color = HyroTheme.colors.textSecondary)
        }
        control()
    }
}

@Composable
private fun UpNext(state: RoomState) {
    val c = HyroTheme.colors
    val current = state.playback.track
    Text("Playing in the room", style = HyroTheme.type.headline)
    if (current == null) {
        Note(if (state.mayControl) "Nothing yet. Play any song and it plays for everyone." else "Nothing yet. Suggest a song to the host.")
        return
    }
    Text("${current.title}, ${current.artist}" + (state.playback.startedByName?.let { " (started by $it)" } ?: ""), style = HyroTheme.type.body)
    val upcoming = state.queue.items.drop(state.playback.queueIndex + 1)
    if (upcoming.isNotEmpty()) Text("Up next", style = HyroTheme.type.footnote, color = c.textSecondary, modifier = Modifier.padding(top = 4.dp))
    upcoming.take(25).forEach { t ->
        Text(
            listOfNotNull(t.title, t.artist.takeIf { it.isNotBlank() }).joinToString(", ") + (t.addedByName?.let { "  ·  added by $it" } ?: ""),
            style = HyroTheme.type.body, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}
