package hyro.music.bish4l.ui.component

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.chrisbanes.haze.HazeState
import hyro.music.bish4l.R
import hyro.music.bish4l.constants.PlayerBackgroundStyle

val availablePlayerBackgroundStyles: List<PlayerBackgroundStyle>
    get() = PlayerBackgroundStyle.entries.filter {
        it != PlayerBackgroundStyle.BLUR || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    }

@Composable
fun PlayerBackgroundStyle.getDisplayName(): String = when (this) {
    PlayerBackgroundStyle.DEFAULT -> stringResource(R.string.follow_theme)
    PlayerBackgroundStyle.GRADIENT -> stringResource(R.string.gradient)
    PlayerBackgroundStyle.BLUR -> stringResource(R.string.player_background_blur)
    PlayerBackgroundStyle.GLOW_ANIMATED -> stringResource(R.string.glow_animated)
    PlayerBackgroundStyle.APPLE_MUSIC -> stringResource(R.string.apple_music)
    PlayerBackgroundStyle.LIVE_MESH -> stringResource(R.string.live_mesh)
}

@Composable
fun PlayerBackgroundStyleDialog(
    current: PlayerBackgroundStyle,
    onDismiss: () -> Unit,
    onSelect: (PlayerBackgroundStyle) -> Unit,
    hazeState: HazeState? = null,
) {
    EnumDialog(
        onDismiss = onDismiss,
        onSelect = onSelect,
        title = stringResource(R.string.player_background_style),
        current = current,
        values = availablePlayerBackgroundStyles,
        valueText = { it.getDisplayName() },
        hazeState = hazeState,
    )
}
