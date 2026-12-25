package hyro.music.bish4l.ui.component

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import hyro.music.bish4l.R

/** Whether the listener has set Hyro's battery usage to Unrestricted. */
fun batteryIsUnrestricted(context: Context): Boolean =
    context.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(context.packageName) == true

/**
 * Asks for unrestricted battery use before something that needs more of it, and opens the page for it.
 * [onReady] runs when the listener comes back with it set, or turns the thing on without it.
 */
@Composable
fun BatteryStep(onReady: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var away by rememberSaveable { mutableStateOf(false) }
    var cameBack by rememberSaveable { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (away) {
            away = false
            if (batteryIsUnrestricted(context)) onReady() else cameBack = true
        }
    }

    DefaultDialog(
        onDismiss = onDismiss,
        title = { Text(stringResource(if (cameBack) R.string.battery_step_again_title else R.string.battery_step_title)) },
        buttons = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
            if (cameBack) TextButton(onClick = onReady) { Text(stringResource(R.string.battery_step_anyway)) }
            TextButton(onClick = { away = openBatterySettings(context) }) { Text(stringResource(R.string.battery_step_open)) }
        },
    ) {
        Text(stringResource(if (cameBack) R.string.battery_step_again_text else R.string.battery_step_text))
    }
}

/** Hyro's own battery page where the phone has one, else its app info, which leads there. */
private fun openBatterySettings(context: Context): Boolean {
    val app = Uri.fromParts("package", context.packageName, null)
    return listOf("android.settings.VIEW_ADVANCED_POWER_USAGE_DETAIL", Settings.ACTION_APPLICATION_DETAILS_SETTINGS).any { page ->
        try {
            context.startActivity(Intent(page, app))
            true
        } catch (e: ActivityNotFoundException) {
            false
        } catch (e: SecurityException) {
            false
        }
    }
}
