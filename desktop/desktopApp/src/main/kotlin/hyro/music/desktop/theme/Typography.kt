package hyro.music.desktop.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

val Inter = FontFamily(
    Font("font/inter_regular.ttf", FontWeight.Normal),
    Font("font/inter_medium.ttf", FontWeight.Medium),
    Font("font/inter_semibold.ttf", FontWeight.SemiBold),
    Font("font/inter_bold.ttf", FontWeight.Bold),
)

object HyroTypography {
    private fun style(size: Int, line: Int, weight: FontWeight, spacing: Double = 0.0) = TextStyle(
        fontFamily = Inter,
        fontSize = size.sp,
        lineHeight = line.sp,
        fontWeight = weight,
        letterSpacing = spacing.em,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )

    /** One per page. */
    val largeTitle = style(34, 41, FontWeight.Bold, -0.022)

    /** Section headings and dialog titles. */
    val title = style(21, 28, FontWeight.Bold, -0.016)

    /** Names of songs, albums and artists, and text on buttons. */
    val headline = style(14, 20, FontWeight.SemiBold, -0.006)
    val nav = style(14, 20, FontWeight.Medium, -0.006)
    val body = style(14, 20, FontWeight.Normal, -0.006)

    /** Second lines: artists, counts, explanations. */
    val caption = style(13, 18, FontWeight.Normal)

    /** Small group titles, shortcuts and tooltips. */
    val footnote = style(12, 16, FontWeight.SemiBold)

    /** Times and counts: digits of equal width, so they don't jitter. */
    val number = caption.copy(fontFeatureSettings = "tnum")
    val lyric = style(20, 28, FontWeight.Bold, -0.015)
}
