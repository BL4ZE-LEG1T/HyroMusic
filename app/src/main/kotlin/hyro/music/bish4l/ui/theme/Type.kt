

package hyro.music.bish4l.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import android.content.Context
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import hyro.music.bish4l.R
import hyro.music.bish4l.constants.AppFont

val GeistFontFamily = FontFamily(
    Font(R.font.geist_regular, FontWeight.Normal),
    Font(R.font.geist_medium, FontWeight.Medium),
    Font(R.font.geist_semibold, FontWeight.SemiBold),
    Font(R.font.geist_bold, FontWeight.Bold)
)

/**
 * Every weight draws one step lighter than its name: Medium draws Regular, Bold draws SemiBold.
 * SF Pro looks heavier than the phone's font, and this way text with its own weight follows too.
 */
val SfProFontFamily = FontFamily(
    Font(R.font.sf_pro_regular, FontWeight.Normal),
    Font(R.font.sf_pro_regular, FontWeight.Medium),
    Font(R.font.sf_pro_medium, FontWeight.SemiBold),
    Font(R.font.sf_pro_semibold, FontWeight.Bold),
    Font(R.font.sf_pro_bold, FontWeight.ExtraBold)
)

/**
 * The font the user chose. A [TextStyle] made from scratch has no font of its own and falls back
 * to the phone's, so it must be given this one.
 */
val appFontFamily: FontFamily?
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.typography.bodyLarge.fontFamily

fun getSfProFontFamily(context: Context? = null): FontFamily = SfProFontFamily

fun getFontFamily(font: AppFont, context: Context? = null): FontFamily? {
    return when (font) {
        AppFont.DEFAULT -> null
        AppFont.SF_PRO -> SfProFontFamily
        AppFont.GEIST -> GeistFontFamily
    }
}

private fun TextStyle.adjustForFont(
    font: AppFont,
    fontFamily: FontFamily?,
    isBodyOrLabel: Boolean
): TextStyle = when (font) {
    AppFont.DEFAULT -> this
    AppFont.SF_PRO -> copy(
        fontFamily = fontFamily,
        // SemiBold is the step that draws the Medium cut, see SfProFontFamily.
        fontWeight = if (fontWeight == FontWeight.Medium) FontWeight.SemiBold else fontWeight,
        letterSpacing = sfProLetterSpacing(fontSize.value, isBodyOrLabel),
    )
    AppFont.GEIST -> copy(
        fontFamily = fontFamily,
        fontSize = (fontSize.value * GEIST_SCALE).sp,
        lineHeight = (lineHeight.value * GEIST_SCALE).sp,
        fontWeight = if (isBodyOrLabel) FontWeight.Medium else fontWeight,
    )
}

private const val GEIST_SCALE = 1.03f

/** The Display cut is made for large text: small text needs more room, large titles a little less. */
private fun sfProLetterSpacing(size: Float, isBodyOrLabel: Boolean) = when {
    size >= 34f -> -0.5f
    size >= 30f -> -0.4f
    size >= 22f -> -0.25f
    size >= 20f -> -0.2f
    size >= 16f -> if (isBodyOrLabel) 0.2f else 0.05f
    else -> 0.3f
}.sp

fun Typography.withFontFamily(fontFamily: FontFamily?): Typography {
    if (fontFamily == null) return this
    val font = when (fontFamily) {
        SfProFontFamily -> AppFont.SF_PRO
        GeistFontFamily -> AppFont.GEIST
        else -> AppFont.DEFAULT
    }
    return withFontFamily(font)
}

fun Typography.withFontFamily(font: AppFont): Typography {
    if (font == AppFont.DEFAULT) {
        return this
    }
    val fontFamily = getFontFamily(font)
    return copy(
        displayLarge = displayLarge.adjustForFont(font, fontFamily, isBodyOrLabel = false),
        displayMedium = displayMedium.adjustForFont(font, fontFamily, isBodyOrLabel = false),
        displaySmall = displaySmall.adjustForFont(font, fontFamily, isBodyOrLabel = false),
        headlineLarge = headlineLarge.adjustForFont(font, fontFamily, isBodyOrLabel = false),
        headlineMedium = headlineMedium.adjustForFont(font, fontFamily, isBodyOrLabel = false),
        headlineSmall = headlineSmall.adjustForFont(font, fontFamily, isBodyOrLabel = false),
        titleLarge = titleLarge.adjustForFont(font, fontFamily, isBodyOrLabel = false),
        titleMedium = titleMedium.adjustForFont(font, fontFamily, isBodyOrLabel = false),
        titleSmall = titleSmall.adjustForFont(font, fontFamily, isBodyOrLabel = false),
        bodyLarge = bodyLarge.adjustForFont(font, fontFamily, isBodyOrLabel = true),
        bodyMedium = bodyMedium.adjustForFont(font, fontFamily, isBodyOrLabel = true),
        bodySmall = bodySmall.adjustForFont(font, fontFamily, isBodyOrLabel = true),
        labelLarge = labelLarge.adjustForFont(font, fontFamily, isBodyOrLabel = true),
        labelMedium = labelMedium.adjustForFont(font, fontFamily, isBodyOrLabel = true),
        labelSmall = labelSmall.adjustForFont(font, fontFamily, isBodyOrLabel = true)
    )
}








val AppTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 57.sp,
        lineHeight = 64.sp,
        letterSpacing = (-0.25).sp
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 45.sp,
        lineHeight = 52.sp,
        letterSpacing = 0.sp
    ),
    displaySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 36.sp,
        lineHeight = 44.sp,
        letterSpacing = 0.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = 0.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        letterSpacing = 0.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        letterSpacing = 0.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal, 
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.15.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp 
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.25.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp
    )
)
