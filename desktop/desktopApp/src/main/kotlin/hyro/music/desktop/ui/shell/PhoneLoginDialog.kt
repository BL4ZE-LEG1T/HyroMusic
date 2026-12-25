package hyro.music.desktop.ui.shell

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hyro.music.desktop.account.PhoneLogin
import hyro.music.desktop.theme.Corner
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.ui.AppState
import hyro.music.desktop.ui.components.TextBtn
import hyro.music.link.LinkQr
import kotlinx.coroutines.delay

/** "Log in with your phone": a QR code that renews itself, or a code to type. */
@Composable
internal fun ColumnScope.PhoneLoginDialog(app: AppState, close: () -> Unit) {
    val login = app.phoneLogin ?: return
    val c = HyroTheme.colors
    DisposableEffect(login) {
        login.start(code = false)
        onDispose { login.stop() }
    }
    Text("Log in with your phone", style = HyroTheme.type.title)
    when (val state = login.state) {
        PhoneLogin.State.Idle, PhoneLogin.State.Preparing -> {
            QrFrame { Text("Making a code…", style = HyroTheme.type.body, color = Color(0xFF5A5A60)) }
            Steps()
        }
        is PhoneLogin.State.Showing -> {
            QrFrame { Qr(state.invite.toText()) }
            Steps()
            if (state.code != null) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Or type this code on your phone", style = HyroTheme.type.footnote, color = c.textSecondary)
                    Text(
                        state.code.chunked(3).joinToString(" "), Modifier.padding(top = 4.dp),
                        style = HyroTheme.type.largeTitle.copy(fontSize = 34.sp, letterSpacing = 2.sp),
                    )
                    Text(
                        "Your phone will show ${state.check}. Only confirm if it matches.", Modifier.padding(top = 4.dp),
                        style = HyroTheme.type.footnote, color = c.textSecondary, textAlign = TextAlign.Center,
                    )
                }
            }
            Countdown(state.until)
            Buttons {
                TextBtn(if (state.code == null) "Use a code instead" else "Hide the code", { login.start(code = state.code == null) })
                TextBtn("Cancel", close)
            }
        }
        PhoneLogin.State.Checking -> {
            Text("Got it. Logging in with the account from your phone…", style = HyroTheme.type.body, color = c.textSecondary)
        }
        is PhoneLogin.State.Done -> {
            Text("Logged in as ${state.name}", style = HyroTheme.type.headline)
            Text("Your liked songs, playlists and history are on their way.", style = HyroTheme.type.body, color = c.textSecondary)
            state.note?.let { Text(it, style = HyroTheme.type.body, color = c.textSecondary) }
            LaunchedEffect(state) { app.say("Logged in as ${state.name}") }
            Buttons { TextBtn("Done", close, primary = true) }
        }
        is PhoneLogin.State.Failed -> {
            Text(state.message, style = HyroTheme.type.body, color = c.textSecondary)
            Buttons {
                TextBtn("Close", close)
                if (state.retry) TextBtn("Show a new code", { login.start(code = login.withCode) }, primary = true)
            }
        }
    }
}

@Composable
private fun Steps() {
    Text(
        "Open Hyro Music on your phone, go to Settings > Account and choose Scan QR to log in on desktop. Your password never leaves your phone.",
        style = HyroTheme.type.body, color = HyroTheme.colors.textSecondary,
    )
}

/** Always dark squares on white, which every camera reads, in either theme. */
@Composable
private fun QrFrame(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth(), Alignment.Center) {
        Box(Modifier.size(232.dp).background(Color.White, Corner.card).padding(16.dp), Alignment.Center) { content() }
    }
}

@Composable
internal fun Qr(text: String) {
    val matrix = remember(text) { LinkQr.encode(text) }
    Canvas(Modifier.size(200.dp).semantics { contentDescription = "QR code for logging in with your phone" }) {
        val cell = size.width / matrix.width
        for (y in 0 until matrix.height) for (x in 0 until matrix.width) {
            // A hair larger than a cell, so no seams show between squares.
            if (matrix[x, y]) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
        }
    }
}

@Composable
private fun Countdown(until: Long) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(until) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    val left = ((until - now) / 1000).coerceAtLeast(0)
    Text(
        "A new code appears in ${left / 60}:${(left % 60).toString().padStart(2, '0')}",
        Modifier.fillMaxWidth(), style = HyroTheme.type.footnote, color = HyroTheme.colors.textSecondary, textAlign = TextAlign.Center,
    )
}

@Composable
private fun Buttons(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End)) { content() }
}
