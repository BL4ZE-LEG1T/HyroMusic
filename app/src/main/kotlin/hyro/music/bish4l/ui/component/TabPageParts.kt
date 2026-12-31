package hyro.music.bish4l.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import hyro.music.bish4l.R

/** How far everything on Explore and Radio stands from the sides. */
val TabPageSide = 16.dp

@Composable
fun TabSectionTitle(title: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = onClick != null) { onClick?.invoke() }
            .padding(start = TabPageSide, end = TabPageSide, top = 24.dp, bottom = 12.dp),
    ) {
        Text(
            text = title,
            color = pageInk,
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (onClick != null) {
            Icon(
                painter = painterResource(R.drawable.arrow_forward),
                contentDescription = null,
                tint = pageInk.copy(alpha = 0.6f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** Tapping the tab that is already open goes back to the top of its page. */
@Composable
fun ScrollToTopOnTabTap(navController: NavController, route: String, listState: LazyListState) {
    val handle = remember(navController) {
        navController.currentBackStackEntry?.takeIf { it.destination.route == route }?.savedStateHandle
    } ?: return
    val asked by remember(handle) { handle.getStateFlow("scrollToTop", false) }.collectAsState()
    LaunchedEffect(asked) {
        if (asked) {
            listState.animateScrollToItem(0)
            handle["scrollToTop"] = false
        }
    }
}
