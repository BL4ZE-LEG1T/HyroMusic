package hyro.music.desktop.theme

import androidx.compose.foundation.LocalScrollbarStyle
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp
import hyro.music.desktop.data.ThemeMode

val LocalHyroColors = staticCompositionLocalOf { DarkColors }

object HyroTheme {
    val colors: HyroColors @Composable @ReadOnlyComposable get() = LocalHyroColors.current
    val motion: HyroMotion @Composable @ReadOnlyComposable get() = LocalHyroMotion.current
    val type = HyroTypography
}

val ThemeMode.colors: HyroColors
    get() = when (this) {
        ThemeMode.DARK -> DarkColors
        ThemeMode.LIGHT -> LightColors
    }

@Composable
fun HyroTheme(mode: ThemeMode, reduceMotion: Boolean, content: @Composable () -> Unit) {
    val colors = mode.colors
    CompositionLocalProvider(
        LocalHyroColors provides colors,
        LocalHyroMotion provides remember(reduceMotion) { HyroMotion(reduceMotion) },
        LocalContentColor provides colors.textPrimary,
        LocalTextStyle provides HyroTypography.body,
        LocalTextSelectionColors provides TextSelectionColors(colors.textPrimary, colors.textPrimary.copy(alpha = 0.28f)),
        LocalScrollbarStyle provides ScrollbarStyle(
            minimalHeight = 40.dp,
            thickness = 8.dp,
            shape = RoundedCornerShape(4.dp),
            hoverDurationMillis = 150,
            unhoverColor = colors.textSecondary.copy(alpha = 0.22f),
            hoverColor = colors.textSecondary.copy(alpha = 0.55f),
        ),
        content = content,
    )
}
