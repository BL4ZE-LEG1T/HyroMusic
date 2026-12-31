package hyro.music.bish4l.ui.component

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val BarRowHeight = 72.dp

/** How far above the bars the fade begins. */
private val FadeLead = 72.dp

/** Many small steps along a curve: a straight fade shows where it begins, and stripes in dark colors. */
private const val FadeSteps = 12

/**
 * The page sinks into its own background color behind the bars at the bottom, dark in the dark theme.
 * [barRows] is how many bars lie above each other there, [bottomInset] what the system keeps below them.
 */
@Composable
fun BottomBarFade(barRows: Int, bottomInset: Dp, modifier: Modifier = Modifier) {
    val height by animateDpAsState(
        targetValue = if (barRows == 0) 0.dp else bottomInset + BarRowHeight * barRows + FadeLead,
        label = "bottomBarFade",
    )
    val color = MaterialTheme.colorScheme.background
    val brush = remember(color) {
        Brush.verticalGradient(
            List(FadeSteps + 1) { step ->
                val way = step / FadeSteps.toFloat()
                color.copy(alpha = way * way)
            },
        )
    }
    Box(modifier.fillMaxWidth().height(height).background(brush))
}
