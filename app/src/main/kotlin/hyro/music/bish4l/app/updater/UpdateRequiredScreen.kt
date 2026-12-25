package hyro.music.bish4l.app.updater

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import hyro.music.bish4l.R

/**
 * "Please update Hyro Music", over the whole app. [onLater] is null when the update can't be put
 * off (Remote Config "force_update"); then back and taps outside do nothing either.
 */
@Composable
fun UpdateRequiredScreen(
    reason: UpdatePrompt.Reason,
    onUpdate: () -> Unit,
    onLater: (() -> Unit)?,
) {
    Dialog(
        onDismissRequest = { onLater?.invoke() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = onLater != null,
            dismissOnClickOutside = false,
        ),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(
                Modifier.fillMaxSize().padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    painterResource(R.drawable.update), contentDescription = null,
                    Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(24.dp))
                Text(
                    stringResource(if (reason == UpdatePrompt.Reason.LISTEN_TOGETHER) R.string.update_required_room_title else R.string.update_required_title),
                    style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(if (reason == UpdatePrompt.Reason.LISTEN_TOGETHER) R.string.update_required_room_body else R.string.update_required_body),
                    Modifier.widthIn(max = 420.dp), style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(32.dp))
                Button(onClick = onUpdate, Modifier.fillMaxWidth().widthIn(max = 360.dp)) {
                    Text(stringResource(R.string.update_required_action))
                }
                if (onLater != null) {
                    TextButton(onClick = onLater, Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.later)) }
                }
            }
        }
    }
}
