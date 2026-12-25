package hyro.music.bish4l.ui.screens.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import hyro.music.bish4l.R

internal val GenreColors = mapOf(
    "Hindi" to Color(0xFFE2452C),
    "International" to Color(0xFF0D8390),
    "Tamil" to Color(0xFFE59412),
    "Punjabi" to Color(0xFFD0246A),
    "Malayalam" to Color(0xFF239A56),
    "Telugu" to Color(0xFFEE6A25),
    "Marathi" to Color(0xFFA8541F),
    "Kannada" to Color(0xFFA92C86),
    "Bengali" to Color(0xFFC98A10),
    "English Pop" to Color(0xFFC73A4C),
)

private fun Color.hsv(change: (FloatArray) -> Unit): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(toArgb(), hsv)
    change(hsv)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/** The same hue, dark enough that white text on it can be read. */
internal fun Color.behindText(): Color {
    var color = this
    while (color.luminance() > 0.18f) color = color.hsv { it[2] *= 0.94f }
    return color
}

/** This color when [amount] is 1, and a grey as bright as it when 0. */
internal fun Color.toned(amount: Float): Color {
    val grey = 0.299f * red + 0.587f * green + 0.114f * blue
    return lerp(Color(grey, grey, grey), this, amount)
}

/** The same for photos. */
internal fun tone(amount: Float) = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(amount) })

/** Frosted look for cards on the chrome. The chrome is already soft, so there is nothing to blur. */
internal fun Modifier.frosted() = this
    .clip(RoundedCornerShape(24.dp))
    .background(Color(0xA8121214))
    .background(Brush.verticalGradient(0f to Color(0x1AFFFFFF), 0.55f to Color.Transparent))
    .border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(24.dp))

/** The white tick on whatever is picked. */
@Composable
internal fun Tick(modifier: Modifier = Modifier) {
    Box(modifier.size(24.dp).background(Color.White, CircleShape), Alignment.Center) {
        Icon(painterResource(R.drawable.check), null, Modifier.size(16.dp), tint = Color.Black)
    }
}
