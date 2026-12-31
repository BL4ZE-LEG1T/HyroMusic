package hyro.music.bish4l.ui.component

import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonColors
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.exoplayer.offline.Download
import hyro.music.bish4l.R

/** Whether the app itself is light now. The phone's own theme can be the other one. */
val isLightPage: Boolean
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.surface.luminance() > 0.5f

/** Text and icons straight on the page: white in the dark themes, black in the light one. */
val pageInk: Color
    @Composable
    @ReadOnlyComposable
    get() = if (isLightPage) Color.Black else Color.White

/** What shows while a cover is loading. */
val coverPlaceholder: Color
    @Composable
    @ReadOnlyComposable
    get() = if (isLightPage) Color(0xFFE6E6EA) else Color(0xFF1C1C1E)

/** The hairline around covers. */
val coverEdge: Color
    @Composable
    @ReadOnlyComposable
    get() = if (isLightPage) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.12f)

private const val FillAlpha = 0.07f
private const val EdgeAlpha = 0.13f

/** A light veil with a thin outline. The page behind keeps its colours, unlike a grey fill. */
@Composable
fun Modifier.frosted(shape: Shape): Modifier =
    clip(shape)
        .background(pageInk.copy(alpha = FillAlpha))
        .border(1.dp, pageInk.copy(alpha = EdgeAlpha), shape)

/** For controls that can lie on a picture: a soft page-coloured veil keeps their icons readable. */
@Composable
fun Modifier.frostedOverPicture(shape: Shape): Modifier =
    clip(shape)
        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.35f))
        .border(1.dp, pageInk.copy(alpha = EdgeAlpha), shape)

@Composable
fun FrostedRoundButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 50.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .frosted(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        content = content,
    )
}

@Composable
fun FrostedRoundButton(
    icon: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 50.dp,
) {
    FrostedRoundButton(onClick = onClick, modifier = modifier, size = size) {
        Icon(
            painter = painterResource(icon),
            contentDescription = description,
            tint = pageInk,
            modifier = Modifier.size(size * 0.44f),
        )
    }
}

/** Downloads a whole list; shows that it is loading, and when everything is on the phone. */
@Composable
fun DownloadRoundButton(downloadState: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FrostedRoundButton(onClick = onClick, modifier = modifier) { DownloadSymbol(downloadState, 22.dp) }
}

@Composable
fun DownloadSymbol(downloadState: Int, size: Dp = 24.dp) {
    if (downloadState == Download.STATE_DOWNLOADING) {
        CircularProgressIndicator(strokeWidth = 2.dp, color = pageInk, modifier = Modifier.size(20.dp))
    } else {
        val done = downloadState == Download.STATE_COMPLETED
        Icon(
            painter = painterResource(if (done) R.drawable.offline else R.drawable.download),
            contentDescription = stringResource(if (done) R.string.remove_download else R.string.action_download),
            tint = pageInk,
            modifier = Modifier.size(size),
        )
    }
}

/** The same look for Material buttons, which draw their own shape. */
val frostedButtonColors: ButtonColors
    @Composable
    get() = ButtonDefaults.buttonColors(containerColor = pageInk.copy(alpha = FillAlpha), contentColor = pageInk)

val frostedEdge: BorderStroke
    @Composable
    @ReadOnlyComposable
    get() = BorderStroke(1.dp, pageInk.copy(alpha = EdgeAlpha))
