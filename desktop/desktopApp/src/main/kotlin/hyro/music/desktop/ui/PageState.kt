package hyro.music.desktop.ui

import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** What the open page tells the bar above it. */
class PageState {
    var name by mutableStateOf("")

    /** The large title has scrolled away, so the bar shows a small one. */
    var titleGone by mutableStateOf(false)
    var scrolled by mutableStateOf(false)

    /** Round buttons at the top right, next to the window buttons. */
    var actions by mutableStateOf<@Composable RowScope.() -> Unit>({})
}

/** Width taken on each side: by the floating sidebar and panel for a page, by its margins for a row in it. */
data class Edges(val start: Dp, val end: Dp)

/** Pages run under the sidebar and side panel and keep their text clear of them. */
val LocalWindowEdges = staticCompositionLocalOf { Edges(0.dp, 0.dp) }

/** How far a row inside the page may reach out to touch both window edges. */
val LocalPageEdges = staticCompositionLocalOf { Edges(0.dp, 0.dp) }
