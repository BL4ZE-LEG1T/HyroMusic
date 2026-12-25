package hyro.music.bish4l.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import hyro.music.bish4l.LocalSyncUtils
import hyro.music.bish4l.R
import hyro.music.bish4l.extensions.isUserLoggedIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A computer shows the playlists in the YouTube Music account, so the ones made only on this phone
 * are missing there. Offers to put them in the account; nothing is sent before the button is tapped.
 * Shows nothing when there are none.
 */
@Composable
fun PhonePlaylistsOffer(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val sync = LocalSyncUtils.current
    var signedIn by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { signedIn = withContext(Dispatchers.IO) { context.isUserLoggedIn() } }
    val lists by remember { sync.phonePlaylists }.collectAsState(emptyList())
    val upload by sync.playlistUpload.collectAsState()
    var started by remember { mutableStateOf(false) }
    if (!signedIn) return

    val going = upload
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when {
            going?.running == true -> {
                Text(stringResource(R.string.phone_playlists_adding, going.finished, going.playlists), style = MaterialTheme.typography.titleMedium)
                LinearProgressIndicator(
                    progress = { if (going.songs == 0) 0f else going.songsDone.toFloat() / going.songs },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    stringResource(R.string.phone_playlists_adding_note), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            started && going != null -> Text(
                if (going.failed.isEmpty()) stringResource(R.string.phone_playlists_added)
                else stringResource(R.string.phone_playlists_failed, going.failed.joinToString()),
                style = MaterialTheme.typography.bodyLarge,
            )
            lists.isNotEmpty() -> {
                Text(pluralStringResource(R.plurals.phone_playlists_title, lists.size, lists.size), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.phone_playlists_body, names(lists.map { it.name })), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = {
                        started = true
                        sync.uploadPlaylists(lists.map { it.id })
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(pluralStringResource(R.plurals.phone_playlists_add, lists.size, lists.size)) }
            }
        }
    }
}

/** The first few by name: "Rush2, Heylo, Bleach +9". */
private fun names(all: List<String>): String = all.take(3).joinToString() + if (all.size > 3) " +${all.size - 3}" else ""
