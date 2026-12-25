package hyro.music.bish4l.ui.component

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hyro.music.bish4l.ui.utils.GlassDiagnostics

/**
 * Shows the latest [GlassDiagnostics] report with a copy button, so users without
 * adb can send it. Read-only: it does not change any glass setting.
 */
@Composable
fun GlassDiagnosticsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val report by GlassDiagnostics.report.collectAsState()
    val text = report?.text ?: "Diagnostics are not available yet. Go back to the home screen, wait a few seconds and reopen this."

    DefaultDialog(
        onDismiss = onDismiss,
        title = { Text("Liquid Glass diagnostics") },
        horizontalAlignment = Alignment.Start,
        buttons = {
            TextButton(
                enabled = report != null,
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(ClipData.newPlainText("Hyro glass diagnostics", text))
                    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                }
            ) { Text("Copy") }
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    ) {
        SelectionContainer(
            modifier = Modifier
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState())
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 8.dp)
        ) {
            Text(
                text = text,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
