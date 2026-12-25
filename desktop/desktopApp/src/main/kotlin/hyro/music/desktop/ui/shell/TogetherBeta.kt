package hyro.music.desktop.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import hyro.music.desktop.theme.Corner
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.ui.AppState
import hyro.music.desktop.ui.components.TextBtn
import hyro.music.desktop.ui.components.TextInput
import hyro.music.link.together.RoomState
import java.awt.Desktop
import java.net.URI
import java.net.URLEncoder

/** Marks a feature that is still being tried out. */
@Composable
internal fun BetaBadge(modifier: Modifier = Modifier) {
    val c = HyroTheme.colors
    Text("Beta", modifier.background(c.raised, Corner.tiny).padding(horizontal = 6.dp, vertical = 2.dp), style = HyroTheme.type.footnote, color = c.textSecondary, maxLines = 1)
}

/** Shown once, the first time Listen Together is opened. */
@Composable
internal fun ColumnScope.TogetherBetaNotice(app: AppState, close: () -> Unit) {
    fun done() {
        app.store.updateSettings { it.copy(togetherBetaSeen = true) }
        close()
    }
    Text("Listen together is in beta", style = HyroTheme.type.title)
    Text(
        "Listen Together is in beta. Some things may not work perfectly yet. If you run into a problem, tap 'Report a problem' so I can fix it.",
        style = HyroTheme.type.body, color = HyroTheme.colors.textSecondary,
    )
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End)) {
        TextBtn("Don't show again", ::done)
        TextBtn("Got it", ::done, primary = true)
    }
}

/** What happened (optional), handed to a pre-filled GitHub issue the person reads before posting. */
@Composable
internal fun ColumnScope.TogetherReport(app: AppState, close: () -> Unit) {
    val c = HyroTheme.colors
    val details = remember { togetherDetails(app.together?.state?.value) }
    var what by remember { mutableStateOf(TextFieldValue("")) }
    Text("Report a problem", style = HyroTheme.type.title)
    Text("What happened? (optional)", style = HyroTheme.type.footnote, color = c.textSecondary)
    Box(Modifier.fillMaxWidth().height(40.dp).background(c.raised, Corner.control).padding(horizontal = 12.dp), Alignment.CenterStart) {
        TextInput(what, { what = it.copy(text = it.text.take(1_000)) }, "For example: the music stopped after one song", Modifier.fillMaxWidth())
    }
    Text(
        "Opens a GitHub issue with the app version, Windows version and how the room stands. No names, room codes, songs or account data. You can read it before posting.",
        style = HyroTheme.type.footnote, color = c.textSecondary,
    )
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End)) {
        TextBtn("Cancel", close)
        TextBtn("Open GitHub issue", {
            runCatching { Desktop.getDesktop().browse(URI(issueUrl(what.text, details))) }
                .onFailure { app.say("Couldn't open your browser. Go to github.com/BL4ZE-LEG1T/HyroMusic/issues") }
            close()
        }, primary = true)
    }
}

/** Numbers only: nothing that says who is in the room or how to get into it. */
internal fun togetherDetails(room: RoomState?): List<String> = buildList {
    add("app: Hyro Music for desktop ${System.getProperty("jpackage.app-version") ?: "(development build)"}")
    add("system: ${System.getProperty("os.name")} ${System.getProperty("os.version")}")
    if (room == null) return@buildList
    add("phase: ${room.phase.name}, connected: ${room.connected}")
    add("role: ${if (room.isHost) "host" else "guest"}, members: ${room.members.size} of ${room.maxMembers}, host only: ${room.hostOnlyControl}")
    add("playing: ${room.playback.isPlaying}, seq ${room.playback.seq}, song ${room.playback.queueIndex + 1} of ${room.playback.queueLength}")
    room.ending?.let { add("ended: ${it.reason}") }
}

internal fun issueUrl(what: String, details: List<String>): String {
    val body = "**What happened**\n${what.trim().ifEmpty { "(describe it here)" }}\n\n**Details**\n" + details.joinToString("\n") { "- $it" }
    fun encode(text: String) = URLEncoder.encode(text, Charsets.UTF_8)
    return "https://github.com/BL4ZE-LEG1T/HyroMusic/issues/new?title=${encode("Listen Together (beta, desktop): ")}&body=${encode(body)}"
}
