package hyro.music.desktop.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import kotlin.math.abs

/** Up to four colors that cover much of a picture, the most common first. Greys are left out. */
fun coverPalette(image: ImageBitmap): List<Color> {
    val pixels = image.toPixelMap()
    val hsb = FloatArray(3)
    // Twelve hues, each in a dark and a light tone.
    val counts = IntArray(24)
    val sums = Array(24) { FloatArray(3) }
    for (y in 0 until image.height step (image.height / 64).coerceAtLeast(1)) {
        for (x in 0 until image.width step (image.width / 64).coerceAtLeast(1)) {
            val color = pixels[x, y]
            val argb = color.toArgb()
            java.awt.Color.RGBtoHSB(argb shr 16 and 0xFF, argb shr 8 and 0xFF, argb and 0xFF, hsb)
            if (hsb[1] < 0.2f || hsb[2] < 0.12f) continue
            val slot = (hsb[0] * 12).toInt().coerceAtMost(11) * 2 + if (hsb[2] > 0.5f) 1 else 0
            counts[slot]++
            sums[slot][0] += color.red
            sums[slot][1] += color.green
            sums[slot][2] += color.blue
        }
    }
    return counts.indices.filter { counts[it] >= 40 }.sortedByDescending { counts[it] }.take(4)
        .map { Color(sums[it][0] / counts[it], sums[it][1] / counts[it], sums[it][2] / counts[it]) }
}

/** Finds the color that stands out in a cover, or null for black-and-white art. A few stray pixels don't count. */
fun coverColor(image: ImageBitmap): Color? {
    val pixels = image.toPixelMap()
    val hsb = FloatArray(3)
    var best: Color? = null
    var bestScore = 0f
    var looked = 0
    var colorful = 0
    for (y in 0 until image.height step (image.height / 48).coerceAtLeast(1)) {
        for (x in 0 until image.width step (image.width / 48).coerceAtLeast(1)) {
            val argb = pixels[x, y].toArgb()
            java.awt.Color.RGBtoHSB(argb shr 16 and 0xFF, argb shr 8 and 0xFF, argb and 0xFF, hsb)
            val (hue, saturation, brightness) = hsb
            looked++
            if (saturation < 0.18f || brightness < 0.15f) continue
            colorful++
            val score = saturation * 1.8f + (1f - abs(brightness - 0.65f)) * 0.9f
            if (score > bestScore) {
                bestScore = score
                best = Color(java.awt.Color.HSBtoRGB(hue, saturation.coerceAtMost(0.75f), brightness))
            }
        }
    }
    return best.takeIf { colorful > looked / 20 }
}
