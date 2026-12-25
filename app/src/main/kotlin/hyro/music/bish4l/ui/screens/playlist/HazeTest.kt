package hyro.music.bish4l

import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.haze
import dev.chrisbanes.haze.hazeChild
import dev.chrisbanes.haze.HazeTint

fun testHazeStyle() {
    val state = HazeState()
    val m2 = Modifier.hazeChild(
        state = state,
        style = HazeStyle(
            tint = HazeTint(Color.Black.copy(alpha = 0.5f)),
            blurRadius = 24.dp
        )
    )
}
