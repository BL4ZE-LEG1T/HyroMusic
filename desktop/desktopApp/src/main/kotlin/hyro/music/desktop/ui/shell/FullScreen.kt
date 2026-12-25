package hyro.music.desktop.ui.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowState

/** Reports while [shown] has fully arrived, and takes it back when leaving. */
@Composable
internal fun Covering(shown: State<Float>, report: (Boolean) -> Unit) {
    LaunchedEffect(Unit) { snapshotFlow { shown.value > 0.999f }.collect { report(it) } }
    DisposableEffect(Unit) { onDispose { report(false) } }
}

/** Fills the screen while [on], and puts the window back as it was after. */
@Composable
internal fun FillScreen(window: WindowState, on: Boolean) {
    var before by remember { mutableStateOf<WindowPlacement?>(null) }
    LaunchedEffect(on) {
        if (on) {
            before = window.placement
            window.placement = WindowPlacement.Fullscreen
        } else {
            before?.let { window.placement = it }
            before = null
        }
    }
}
