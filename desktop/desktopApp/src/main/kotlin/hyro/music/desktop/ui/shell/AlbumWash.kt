package hyro.music.desktop.ui.shell

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import hyro.music.desktop.data.ArtLoader
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.ui.AppState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.Color
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Matrix33
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Shader
import org.jetbrains.skia.Surface

/**
 * The colors of the current cover, strongest under the sidebar and gone by the middle of the page.
 * Glass needs something behind it, and pages are otherwise black there. With nothing playing it
 * shows the last song. Blurred once into a small picture, so it costs little to draw.
 */
@Composable
internal fun AlbumWash(app: AppState) {
    if (!app.showsGlass) return
    val motion = HyroTheme.motion
    val dark = HyroTheme.colors.isDark
    val library = app.store.library
    val cover = (app.player.current ?: library.recent.firstOrNull() ?: library.liked.firstOrNull())?.thumb
    // The last picture stays until the next one is ready, so a song change never fades through nothing.
    var wash by remember { mutableStateOf<Image?>(null) }
    LaunchedEffect(cover, dark) {
        val art = cover?.let { ArtLoader.load(ArtLoader.sized(it, 240)) }
        if (art != null || cover == null) wash = art?.let { withContext(Dispatchers.Default) { paint(it, dark) } }
    }
    Crossfade(wash, Modifier.fillMaxSize(), tween(if (motion.reduced) 0 else 600)) { image ->
        if (image != null) Spacer(
            Modifier.fillMaxSize().drawBehind {
                drawContext.canvas.nativeCanvas.drawImageRect(
                    image, Rect.makeWH(image.width.toFloat(), image.height.toFloat()), Rect.makeWH(minOf(size.width * 0.62f, 900.dp.toPx()), size.height),
                    SamplingMode.LINEAR, null, true,
                )
            },
        )
    }
}

private const val Width = 960
private const val Height = 600

private fun paint(cover: ImageBitmap, dark: Boolean): Image {
    val all = Rect.makeWH(Width.toFloat(), Height.toFloat())
    val soft = soften(cover)
    // Bright covers are dimmed, and dark ones lightened in the light theme, so text stays readable.
    val light = brightness(cover)
    val shade = if (dark) ((light - 0.38f) / light.coerceAtLeast(0.01f)).coerceIn(0.1f, 0.6f) else (0.45f + (0.6f - light) * 0.4f).coerceIn(0.4f, 0.68f)
    fun ink(strength: Float, color: Int = Color.BLACK) = Color.withA(color, (strength * 255).toInt())
    val colors = soft.makeShader(FilterTileMode.CLAMP, FilterTileMode.CLAMP, SamplingMode.LINEAR, Matrix33.makeScale(all.width / soft.width, all.height / soft.height))
    val shaded = Shader.makeBlend(BlendMode.SRC_OVER, colors, Shader.makeColor(ink(shade, if (dark) Color.BLACK else Color.WHITE)))
    val fade = Shader.makeLinearGradient(
        0f, 0f, all.width, 0f, intArrayOf(ink(0.92f), ink(0.58f), ink(0.2f), ink(0.05f), ink(0f)), floatArrayOf(0f, 0.28f, 0.5f, 0.75f, 1f),
    )
    val surface = Surface.makeRasterN32Premul(Width, Height)
    surface.canvas.drawRect(
        all,
        Paint().apply {
            shader = Shader.makeBlend(BlendMode.DST_IN, shaded, fade)
            // A faint picture has few shades. Scattering them keeps stripes away.
            isDither = true
        },
    )
    return surface.makeImageSnapshot()
}

/** A cover without its details: blurred once, at a small size, and then only stretched. */
internal fun soften(cover: ImageBitmap): Image {
    // Large enough to be stretched without visible steps.
    val size = 256
    val surface = Surface.makeRasterN32Premul(size, size)
    val picture = Image.makeFromBitmap(cover.asSkiaBitmap())
    surface.canvas.drawImageRect(
        picture, Rect.makeWH(cover.width.toFloat(), cover.height.toFloat()), Rect.makeWH(size.toFloat(), size.toFloat()), SamplingMode.LINEAR,
        Paint().apply { imageFilter = ImageFilter.makeBlur(36f, 36f, FilterTileMode.CLAMP) }, true,
    )
    return surface.makeImageSnapshot()
}

/** How bright a cover is on the whole, from 0 to 1. */
private fun brightness(cover: ImageBitmap): Float {
    val one = Surface.makeRasterN32Premul(8, 8)
    val picture = Image.makeFromBitmap(cover.asSkiaBitmap())
    one.canvas.drawImageRect(picture, Rect.makeWH(cover.width.toFloat(), cover.height.toFloat()), Rect.makeWH(8f, 8f), SamplingMode.MITCHELL, null, true)
    val pixels = org.jetbrains.skia.Bitmap().apply { allocN32Pixels(8, 8) }
    one.readPixels(pixels, 0, 0)
    var sum = 0f
    for (y in 0 until 8) for (x in 0 until 8) pixels.getColor(x, y).let { sum += 0.2126f * Color.getR(it) + 0.7152f * Color.getG(it) + 0.0722f * Color.getB(it) }
    return sum / 64 / 255
}
