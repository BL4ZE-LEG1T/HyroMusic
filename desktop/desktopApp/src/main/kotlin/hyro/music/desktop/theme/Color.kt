package hyro.music.desktop.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** Black, white and grey only. Album covers are the one source of color in the app. */
@Immutable
data class HyroColors(
    val isDark: Boolean,
    /** Page background. Also the ink on anything filled with [textPrimary]. */
    val base: Color,
    /** Tiles, buttons and the side panel. */
    val surface: Color,
    /** Text fields, empty covers and hovered tiles. */
    val raised: Color,
    /** Menus and dialogs. */
    val menu: Color,
    /** Also marks whatever is active: there is no accent color. */
    val textPrimary: Color,
    val textSecondary: Color,
    val border: Color,
    val borderStrong: Color,
    val hover: Color,
    /** Behind the selected item and switched-on buttons. */
    val fill: Color,
    /** Unfilled part of sliders. */
    val track: Color,
    /** Only for deleting things. */
    val danger: Color,
    val scrim: Color,
    /** How strongly the current cover colors the top of a page. */
    val glow: Float,
)

/** Darkens a cover so a white icon on it can be seen. The same in both themes. */
val CoverShade = Color(0x80000000)

val DarkColors = HyroColors(
    isDark = true,
    base = Color.Black,
    surface = Color(0xFF1C1C1E),
    raised = Color(0xFF2C2C2E),
    menu = Color(0xFF2C2C2E),
    textPrimary = Color.White,
    textSecondary = Color(0xFF9C9CA3),
    border = Color(0x1AFFFFFF),
    borderStrong = Color(0x2EFFFFFF),
    hover = Color(0x14FFFFFF),
    fill = Color(0x2BFFFFFF),
    track = Color(0x38FFFFFF),
    danger = Color(0xFFC4303B),
    scrim = Color(0x99000000),
    glow = 0.26f,
)

val LightColors = HyroColors(
    isDark = false,
    base = Color.White,
    surface = Color(0xFFF2F2F7),
    raised = Color(0xFFE5E5EA),
    menu = Color.White,
    textPrimary = Color.Black,
    textSecondary = Color(0xFF66666D),
    border = Color(0x1F3C3C43),
    borderStrong = Color(0x383C3C43),
    hover = Color(0x0F000000),
    fill = Color(0x1C000000),
    track = Color(0x29000000),
    danger = Color(0xFFC4303B),
    scrim = Color(0x59000000),
    glow = 0.16f,
)

/** Text and icons on glass, where the background can be any cover. */
fun HyroColors.onGlass(): HyroColors =
    if (isDark) copy(
        textSecondary = Color(0xFFDCDCE3),
        hover = Color(0x24FFFFFF),
        fill = Color(0x3DFFFFFF),
        track = Color(0x4DFFFFFF),
    ) else copy(
        textSecondary = Color(0xFF34343C),
        hover = Color(0x14000000),
        fill = Color(0x24000000),
        track = Color(0x40000000),
    )
