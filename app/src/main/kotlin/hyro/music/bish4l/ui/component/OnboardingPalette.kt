package hyro.music.bish4l.ui.component

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * Shared palette for all onboarding visuals (Welcome, Genres, Artists).
 * Single source of truth for all onboarding colors.
 *
 * Palette specifications:
 * - Deep Navy Shadows: #01061F, #031145, #0A2A9E
 * - Main Band Colours (icon blue): #0049FD (primary), #1769FF (mid blue)
 * - Soft Glow Edges: #60ADFF (light blue), #A8D8FF (highlight)
 * - White Highlights: #FFFFFF, #DCEBFF
 * - Title Accent & Underline: #4D8DFF (light and clearly readable over bright bands)
 * - Inactive Step Dots: #3A4A78 (clearly visible against navy background)
 * - Active Step Dots & Selection: #0049FD
 */
object OnboardingPalette {
    // Deep Navy Shadows
    val ink = Color(0xFF01061F)             // Darkest base background & navy shadow
    val lapis = Color(0xFF031145)           // Deep shadow layer
    val storm = Color(0xFF0A2A9E)           // Deep navy shadow transition

    // Main Saturated Band Colours (Icon Blue)
    val primary = Color(0xFF0049FD)         // Main saturated band blue #0049FD
    val midBlue = Color(0xFF1769FF)         // Main saturated band blue #1769FF

    // Soft Glow Edges
    val lightBlue = Color(0xFF60ADFF)       // Soft glow edge #60ADFF
    val highlight = Color(0xFFA8D8FF)       // Soft glow edge / warm-down highlight #A8D8FF

    // White Highlights
    val whiteCore = Color(0xFFFFFFFF)       // Pure white core highlight
    val whiteHighlight = Color(0xFFDCEBFF)  // Soft white highlight

    // Title Accent & Underline
    val titleAccent = Color(0xFF4D8DFF)     // "Music" title text & matching accent #4D8DFF
    val underline = Color(0xFF4D8DFF)       // Welcome underline #4D8DFF

    // Step Dots
    val activeStepDot = primary             // Active pill #0049FD
    val inactiveStepDot = Color(0xFF3A4A78) // Clearly visible against navy background #3A4A78

    // Selection States (Genre & Artist screens)
    val selectedBorder = primary            // #0049FD
    val selectedContainer = primary.copy(alpha = 0.25f)
    val selectedBadge = primary

    // Button Gradients
    val buttonBorderStart = lightBlue       // #60ADFF
    val buttonBorderMid = midBlue           // #1769FF
    val buttonBorderEnd = primary           // #0049FD

    val primaryButtonBrush = Brush.horizontalGradient(
        colors = listOf(primary, midBlue)
    )

    val accentTextBrush = Brush.horizontalGradient(
        colors = listOf(titleAccent, lightBlue)
    )
}
