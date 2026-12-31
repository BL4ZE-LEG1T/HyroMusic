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
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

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
    val normal = remember { arrayOfNulls<Pair<DpSize, WindowPosition>>(1) }
    // The full screen replaces the size a maximized window goes back to, so that is put right once it is needed.
    val owed = remember { arrayOfNulls<Pair<DpSize, WindowPosition>>(1) }
    LaunchedEffect(window) {
        snapshotFlow { (window.size to window.position).takeIf { window.placement == WindowPlacement.Floating } }.collectLatest {
            if (it == null) return@collectLatest
            // On its way between two states a window is called normal for a moment, at the size of the screen.
            delay(120)
            val right = owed[0]
            owed[0] = null
            if (right == null) normal[0] = it
            else {
                window.size = right.first
                window.position = right.second
            }
        }
    }
    LaunchedEffect(on) {
        if (on) {
            before = window.placement
            if (before == WindowPlacement.Maximized) owed[0] = normal[0]
            window.placement = WindowPlacement.Fullscreen
        } else {
            before?.let { window.placement = it }
            before = null
        }
    }
}
