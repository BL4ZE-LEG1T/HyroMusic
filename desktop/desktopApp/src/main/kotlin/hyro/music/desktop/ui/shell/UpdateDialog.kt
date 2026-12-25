package hyro.music.desktop.ui.shell

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import hyro.music.desktop.theme.Corner
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.ui.AppState
import hyro.music.desktop.ui.components.TextBtn
import hyro.music.desktop.update.Update
import hyro.music.desktop.update.UpdateSource
import hyro.music.desktop.update.Updater
import java.awt.Desktop
import java.net.URI

/** A new version, from finding it to the restart. Closing it never stops a download. */
@Composable
internal fun ColumnScope.UpdateDialog(app: AppState, updater: Updater, close: () -> Unit) {
    val inRoom = app.player.room != null
    when (val state = updater.state) {
        is Updater.State.Available -> {
            Heading("Hyro Music ${state.update.version} is available", "You have version ${updater.current}. The download is ${megabytes(state.update.size)}.")
            Notes(state.update)
            Actions {
                TextBtn("Skip this version", { updater.skip(); close() })
                TextBtn("Later", close)
                TextBtn("Update now", updater::downloadNow, primary = true)
            }
        }
        is Updater.State.Downloading -> {
            val done = (updater.progress * state.update.size).toLong()
            Heading("Downloading version ${state.update.version}", "${megabytes(done)} of ${megabytes(state.update.size)}. Your music keeps playing.")
            Bar(updater.progress)
            Actions {
                TextBtn("Cancel", { updater.cancel(); close() })
                TextBtn("Hide", close, primary = true)
            }
        }
        is Updater.State.Ready -> {
            Heading(
                "Version ${state.update.version} is ready",
                "Hyro closes, installs the update and opens again with your queue paused where it was." + if (inRoom) " You leave the room you're listening in." else "",
            )
            Actions {
                TextBtn("Later", close)
                TextBtn("Restart & update", updater::restartAndUpdate, primary = true)
            }
        }
        is Updater.State.Installing -> Heading("Closing to update", "Hyro opens again by itself in about a minute.")
        is Updater.State.Failed -> {
            Heading("The update didn't work", state.message)
            Actions {
                TextBtn("Close", close)
                TextBtn("Download from website", { openWebsite(app); close() }, primary = !state.canRetry)
                if (state.canRetry) TextBtn("Try again", updater::retry, primary = true)
            }
        }
        Updater.State.Checking -> Heading("Checking for updates", "This takes a moment.")
        Updater.State.UpToDate, Updater.State.Idle -> {
            Heading("Hyro Music is up to date", "You have the newest version, ${updater.current ?: "a development build"}.")
            Actions { TextBtn("Close", close, primary = true) }
        }
    }
}

@Composable
private fun Heading(title: String, text: String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = HyroTheme.type.title)
        Text(text, style = HyroTheme.type.body, color = HyroTheme.colors.textSecondary)
    }
}

/** Release notes are Markdown; only headings and list points are used in them. */
@Composable
private fun Notes(update: Update) {
    val c = HyroTheme.colors
    val lines = noteLines(update.notes).ifEmpty { return }
    Column(
        Modifier.fillMaxWidth().heightIn(max = 260.dp).clip(Corner.control).background(c.raised).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 14.dp),
        Arrangement.spacedBy(8.dp),
    ) {
        lines.forEach { (kind, text) ->
            when (kind) {
                NoteLine.HEADING -> Text(text, style = HyroTheme.type.headline)
                NoteLine.TEXT -> Text(text, style = HyroTheme.type.body, color = c.textSecondary)
                NoteLine.POINT -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("•", style = HyroTheme.type.body, color = c.textSecondary)
                    Text(text, style = HyroTheme.type.body)
                }
            }
        }
    }
}

internal enum class NoteLine { HEADING, POINT, TEXT }

internal fun noteLines(notes: String): List<Pair<NoteLine, String>> = notes.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
    val plain = line.trimStart('#', '-', '*').trim().replace("**", "").replace("`", "")
    when {
        line.startsWith("#") -> NoteLine.HEADING to plain
        line.startsWith("- ") || line.startsWith("* ") -> NoteLine.POINT to plain
        else -> NoteLine.TEXT to line.replace("**", "").replace("`", "")
    }
}

@Composable
private fun Bar(progress: Float) {
    val c = HyroTheme.colors
    Box(
        Modifier.fillMaxWidth().height(6.dp).clip(Corner.round).background(c.raised)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f) },
    ) { Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight().clip(Corner.round).background(c.textPrimary)) }
}

@Composable
private fun Actions(content: @Composable () -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.End)) { content() }

private fun megabytes(bytes: Long) = "${(bytes + 512 * 1024) / (1024 * 1024)} MB"

private fun openWebsite(app: AppState) {
    runCatching { Desktop.getDesktop().browse(URI(UpdateSource.Website)) }.onFailure { app.say("Open hyromusic.xyz in your browser") }
}
