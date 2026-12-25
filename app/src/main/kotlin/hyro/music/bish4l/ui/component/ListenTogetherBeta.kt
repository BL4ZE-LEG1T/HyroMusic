package hyro.music.bish4l.ui.component

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hyro.music.bish4l.LocalListenTogetherManager
import hyro.music.bish4l.R
import hyro.music.bish4l.constants.ListenTogetherBetaNoticeSeenKey
import hyro.music.bish4l.listentogether.ProblemReport
import hyro.music.bish4l.utils.RemoteFlags
import hyro.music.bish4l.utils.rememberPreference
import hyro.music.link.together.RoomPhase

/**
 * Whether to offer Listen Together. The Remote Config flag can switch it off for everyone; a room
 * that is already open stays reachable, so nobody gets stuck in one.
 */
@Composable
fun listenTogetherOffered(): Boolean {
    val flags by RemoteFlags.flags.collectAsState()
    val room = LocalListenTogetherManager.current?.roomState?.collectAsState()?.value
    return flags.listenTogetherEnabled || (room != null && room.phase != RoomPhase.IDLE && room.phase != RoomPhase.ENDED)
}

@Composable
fun BetaBadge(modifier: Modifier = Modifier, fontSize: TextUnit = 10.sp) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    ) {
        Text(
            stringResource(R.string.beta), Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
            fontSize = fontSize, lineHeight = fontSize * 1.3f, fontWeight = FontWeight.SemiBold, maxLines = 1,
        )
    }
}

/** A title with the Beta badge behind it. */
@Composable
fun BetaTitle(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis)
        BetaBadge()
    }
}

/** Shown once, the first time someone opens Listen Together. */
@Composable
fun ListenTogetherBetaNotice() {
    var seen by rememberPreference(ListenTogetherBetaNoticeSeenKey, false)
    var closed by rememberSaveable { mutableStateOf(false) }
    if (seen || closed) return
    AlertDialog(
        onDismissRequest = { closed = true },
        title = { BetaTitle(stringResource(R.string.listen_together)) },
        text = { Text(stringResource(R.string.listen_together_beta_notice)) },
        confirmButton = {
            TextButton(onClick = {
                closed = true
                seen = true
            }) { Text(stringResource(R.string.listen_together_beta_got_it)) }
        },
        dismissButton = {
            TextButton(onClick = {
                closed = true
                seen = true
            }) { Text(stringResource(R.string.listen_together_beta_dont_show)) }
        },
    )
}

/** A short form: what happened (optional), sent with the app version, phone, room numbers and log. */
@Composable
fun ReportProblemDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val manager = LocalListenTogetherManager.current
    // Taken when the form opens: that is when the problem was fresh.
    val report = remember { ProblemReport.collect(manager) }
    var what by rememberSaveable { mutableStateOf("") }
    fun toast(id: Int) = Toast.makeText(context, id, Toast.LENGTH_LONG).show()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.report_problem)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = what,
                    onValueChange = { what = it.take(1_000) },
                    label = { Text(stringResource(R.string.report_problem_what)) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp),
                    maxLines = 6,
                )
                Text(
                    stringResource(R.string.report_problem_contents),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, report.issueUrl(what)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        .onSuccess { onDismiss() }
                        .onFailure { toast(R.string.report_problem_no_browser) }
                }) { Text(stringResource(R.string.report_problem_github)) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                toast(if (report.send(what)) R.string.report_problem_sent else R.string.report_problem_not_available)
                onDismiss()
            }) { Text(stringResource(R.string.report_problem_send)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}
