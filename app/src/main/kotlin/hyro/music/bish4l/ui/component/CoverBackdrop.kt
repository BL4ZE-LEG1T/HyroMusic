package hyro.music.bish4l.ui.component

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.scale
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin

/**
 * What lies behind the home page's big card: the desktop app's look. The cover itself, blurred until only its
 * colors are left, strongest at the top left, over soft glows in five of its colors that melt into
 * the page. Painted once per cover into a small picture, so scrolling over it costs nothing.
 */
object CoverBackdrop {
    private const val Width = 270
    private const val Height = 315
    private val painted = LruCache<String, ImageBitmap>(10)

    /** The backdrop for the cover at [url] on a page of color [page], or null if the cover can't be loaded. */
    suspend fun load(context: Context, url: String, page: Color): ImageBitmap? {
        val key = "$url ${page.toArgb()}"
        painted.get(key)?.let { return it }
        val request = ImageRequest.Builder(context)
            .data(url)
            .size(96, 96)
            .allowHardware(false)
            .memoryCacheKey("backdrop_$url")
            .build()
        val cover = context.imageLoader.execute(request).image?.toBitmap() ?: return null
        return withContext(Dispatchers.Default) {
            val pixels = IntArray(CoverSize * CoverSize)
            // Video pictures in 4:3 have black bars above and below, which aren't part of the picture.
            val bars = if (cover.width * 10 in cover.height * 13..cover.height * 14) cover.height / 8 else 0
            Bitmap.createBitmap(cover, 0, bars, cover.width, cover.height - 2 * bars).scale(CoverSize, CoverSize).getPixels(pixels, 0, CoverSize, 0, 0, CoverSize, CoverSize)
            val picture = paintBackdrop(pixels, page, Width, Height)
            Bitmap.createBitmap(picture, Width, Height, Bitmap.Config.ARGB_8888).asImageBitmap().also { painted.put(key, it) }
        }
    }
}

/** Covers are read at this many pixels a side. */
internal const val CoverSize = 64

/** How much of the page color covers the glows on the way down, and of the blurred cover on the way from the top left. */
private val PageStops = floatArrayOf(0f, 0.30f, 0.22f, 0.42f, 0.45f, 0.66f, 0.68f, 0.86f, 0.90f, 1f)
private val WashStops = floatArrayOf(0f, 0.92f, 0.28f, 0.58f, 0.50f, 0.20f, 0.75f, 0.05f, 1f, 0f)

/** One glow: its center, its radius in widths, and how strong it is in the middle and halfway out. */
private class Glow(val x: Float, val y: Float, val radius: Float, val middle: Float, val half: Float)

private fun swing(from: Float, to: Float, phase: Float) = from + (to - from) * (sin(2 * PI.toFloat() * phase) + 1) / 2

/** The player's "Glow animated" background, standing still. */
private val Glows = listOf(
    Glow(swing(0.0f, 1.0f, 0.00f), swing(0.0f, 0.5f, 0.07f), swing(0.8f, 1.6f, 0.12f), 0.85f, 0.50f),
    Glow(swing(1.0f, 0.0f, 0.20f), swing(0.5f, 1.0f, 0.25f), swing(0.7f, 1.5f, 0.18f), 0.80f, 0.45f),
    Glow(swing(0.2f, 0.8f, 0.33f), swing(0.8f, 0.2f, 0.36f), swing(0.6f, 1.4f, 0.29f), 0.75f, 0.40f),
    Glow(swing(0.3f, 0.7f, 0.44f), swing(0.2f, 0.8f, 0.41f), swing(0.9f, 1.7f, 0.47f), 0.70f, 0.35f),
    Glow(swing(0.4f, 0.6f, 0.55f), swing(0.0f, 1.0f, 0.51f), swing(0.7f, 1.5f, 0.58f), 0.65f, 0.30f),
    Glow(swing(0.0f, 1.0f, 0.66f), swing(0.5f, 0.7f, 0.62f), swing(0.8f, 1.8f, 0.69f), 0.60f, 0.25f),
)

/** [cover] is [CoverSize] pixels a side. */
internal fun paintBackdrop(cover: IntArray, page: Color, width: Int, height: Int): IntArray {
    val soft = Array(3) { channel -> soften(FloatArray(cover.size) { (cover[it] shr (16 - 8 * channel) and 0xFF) / 255f }) }
    val light = cover.indices.sumOf { (0.2126 * soft[0][it] + 0.7152 * soft[1][it] + 0.0722 * soft[2][it]) }.toFloat() / cover.size
    // Bright covers are dimmed, and dark ones lightened in the light theme, so text stays readable.
    val dark = page.luminance() < 0.5f
    val shade = if (dark) ((light - 0.38f) / light.coerceAtLeast(0.01f)).coerceIn(0.1f, 0.6f) else (0.45f + (0.6f - light) * 0.4f).coerceIn(0.4f, 0.68f)
    val shadeTo = if (dark) 0f else 1f
    val colors = glowColors(cover, dark).map { floatArrayOf(it.red, it.green, it.blue) }
    val ground = floatArrayOf(page.red, page.green, page.blue)
    val aspect = height / width.toFloat()
    val out = IntArray(width * height)
    val pixel = FloatArray(3)
    for (y in 0 until height) {
        val v = y / (height - 1f)
        val covered = at(PageStops, v)
        for (x in 0 until width) {
            val u = x / (width - 1f)
            pixel.fill(if (dark) 0.02f else 1f)
            Glows.forEachIndexed { i, glow ->
                val far = hypot(u - glow.x, (v - glow.y) * aspect) / glow.radius
                val strength = if (far < 0.5f) glow.middle + (glow.half - glow.middle) * far * 2 else glow.half * (2 - far * 2).coerceAtLeast(0f)
                val color = colors[i % colors.size]
                for (c in 0..2) pixel[c] += (color[c] - pixel[c]) * strength
            }
            val wash = at(WashStops, u * 0.35f + v)
            // Colors change so slowly here that single steps would show as stripes. Scattering them hides it.
            val grain = (52.9829189f * ((0.06711056f * x + 0.00583715f * y) % 1f)) % 1f
            var argb = 0xFF
            for (c in 0..2) {
                val glow = pixel[c] + (ground[c] - pixel[c]) * covered
                val blurred = sample(soft[c], u, v)
                val value = glow + (blurred + (shadeTo - blurred) * shade - glow) * wash
                argb = argb shl 8 or (value * 255 + grain).toInt().coerceIn(0, 255)
            }
            out[y * width + x] = argb
        }
    }
    return out
}

/** The value of [stops] (place, value, place, value, ...) at [place]. */
private fun at(stops: FloatArray, place: Float): Float {
    var i = 0
    while (i < stops.size - 2 && stops[i + 2] < place) i += 2
    if (i >= stops.size - 2) return stops.last()
    val t = ((place - stops[i]) / (stops[i + 2] - stops[i])).coerceIn(0f, 1f)
    return stops[i + 1] + (stops[i + 3] - stops[i + 1]) * t
}

/** Three box blurs each way come very close to a real one. */
private fun soften(channel: FloatArray): FloatArray {
    var from = channel
    repeat(3) {
        from = blurRows(from, turned = false)
        from = blurRows(from, turned = true)
    }
    return from
}

private fun blurRows(from: FloatArray, turned: Boolean): FloatArray {
    val reach = CoverSize / 8
    val to = FloatArray(from.size)
    fun index(line: Int, i: Int) = if (turned) i * CoverSize + line else line * CoverSize + i
    for (line in 0 until CoverSize) for (i in 0 until CoverSize) {
        var sum = 0f
        for (d in -reach..reach) sum += from[index(line, (i + d).coerceIn(0, CoverSize - 1))]
        to[index(line, i)] = sum / (2 * reach + 1)
    }
    return to
}

private fun sample(channel: FloatArray, u: Float, v: Float): Float {
    val x = u * (CoverSize - 1)
    val y = v.coerceIn(0f, 1f) * (CoverSize - 1)
    val x0 = x.toInt().coerceAtMost(CoverSize - 2)
    val y0 = y.toInt().coerceAtMost(CoverSize - 2)
    val i = y0 * CoverSize + x0
    val top = channel[i] + (channel[i + 1] - channel[i]) * (x - x0)
    val bottom = channel[i + CoverSize] + (channel[i + CoverSize + 1] - channel[i + CoverSize]) * (x - x0)
    return top + (bottom - top) * (y - y0)
}

// --- Colors of a cover, picked as the desktop app does ---------------------------------------------------

/** What to look for, like Android's Palette: [light] and [vivid] are ideals, the ranges what still counts. */
private class Wanted(val light: Float, val lightRange: ClosedFloatingPointRange<Float>, val vivid: Float, val vividRange: ClosedFloatingPointRange<Float>)

/** Vibrant, light and dark vibrant, muted, light and dark muted. */
private val Looks = listOf(
    Wanted(0.50f, 0.30f..0.70f, 1.0f, 0.35f..1f), Wanted(0.74f, 0.55f..1f, 1.0f, 0.35f..1f), Wanted(0.26f, 0f..0.45f, 1.0f, 0.35f..1f),
    Wanted(0.50f, 0.30f..0.70f, 0.3f, 0f..0.40f), Wanted(0.74f, 0.55f..1f, 0.3f, 0f..0.40f), Wanted(0.26f, 0f..0.45f, 0.3f, 0f..0.40f),
)

private const val GlowCount = 5

private class Swatch(val color: Color, val count: Int) {
    private val high = maxOf(color.red, color.green, color.blue)
    private val low = minOf(color.red, color.green, color.blue)
    val light = (high + low) / 2
    val vivid = if (high == low) 0f else ((high - low) / (1 - abs(2 * light - 1))).coerceIn(0f, 1f)
}

/** Three to five colors of [cover], repeated to [GlowCount] and kept where text stays readable. */
internal fun glowColors(cover: IntArray, dark: Boolean): List<Color> {
    val swatches = swatches(cover)
    val most = swatches.maxOfOrNull { it.count } ?: 1
    val left = swatches.toMutableList()
    val found = Looks.mapNotNull { look ->
        left.filter { it.light in look.lightRange && it.vivid in look.vividRange }
            .maxByOrNull { (1 - abs(it.vivid - look.vivid)) * 0.24f + (1 - abs(it.light - look.light)) * 0.52f + it.count / most.toFloat() * 0.24f }
            ?.also(left::remove)?.color
    }.ifEmpty { swatches.take(3).map { it.color } }.ifEmpty { listOf(Color(0xFF3A3A3C)) }.take(GlowCount).toMutableList()
    // Covers with one or two colors get a lighter and a darker shade, so there is something to blend.
    if (found.size < 3) found += lerp(found[0], Color.White, 0.25f)
    if (found.size < 3) found += lerp(found[0], Color.Black, 0.45f)
    // A black cover stays a dark background, whatever little color it has.
    val black = cover.count { maxOf(it shr 16 and 0xFF, it shr 8 and 0xFF, it and 0xFF) < 36 } / cover.size.toFloat()
    val shade = if (dark) ((black - 0.5f) * 1.2f).coerceIn(0f, 0.6f) else 0f
    return List(GlowCount) { lerp(found[it % found.size].forGlow(dark), Color.Black, shade) }
}

/** The most common colors that differ from each other, leaving out near-black and near-white. */
private fun swatches(cover: IntArray): List<Swatch> {
    val counts = IntArray(4096)
    val sums = FloatArray(4096 * 3)
    for (argb in cover) {
        val c = Color(argb)
        if ((maxOf(c.red, c.green, c.blue) + minOf(c.red, c.green, c.blue)) / 2 !in 0.05f..0.95f) continue
        val slot = ((c.red * 15.99f).toInt() shl 8) or ((c.green * 15.99f).toInt() shl 4) or (c.blue * 15.99f).toInt()
        counts[slot]++
        sums[slot * 3] += c.red
        sums[slot * 3 + 1] += c.green
        sums[slot * 3 + 2] += c.blue
    }
    val out = ArrayList<Swatch>()
    for (slot in counts.indices.filter { counts[it] > 0 }.sortedByDescending { counts[it] }) {
        val n = counts[slot]
        val color = Color((sums[slot * 3] / n).coerceIn(0f, 1f), (sums[slot * 3 + 1] / n).coerceIn(0f, 1f), (sums[slot * 3 + 2] / n).coerceIn(0f, 1f))
        val near = out.indexOfFirst { abs(it.color.red - color.red) + abs(it.color.green - color.green) + abs(it.color.blue - color.blue) < 0.28f }
        if (near >= 0) out[near] = Swatch(out[near].color, out[near].count + n) else if (out.size < 16) out += Swatch(color, n)
    }
    // A handful of pixels is not a color of the cover.
    val all = out.sumOf { it.count }
    return out.filter { it.count * 200 >= all }
}

/** Dark enough for white text, or light enough for black text in the light theme. */
private fun Color.forGlow(dark: Boolean): Color {
    var color = this
    if (!dark) {
        color = lerp(color, Color.White, 0.35f)
        while (color.luminance() < 0.5f) color = lerp(color, Color.White, 0.06f)
        return color
    }
    // Darkening alone would turn pastels grey, so they get richer first. Real greys stay grey.
    val high = maxOf(red, green, blue)
    val vivid = if (high == 0f) 0f else (high - minOf(red, green, blue)) / high
    if (vivid >= 0.08f) {
        val more = maxOf(vivid, (vivid * 2.6f).coerceAtMost(0.62f)) / vivid
        fun richer(part: Float) = (high - (high - part) * more).coerceIn(0f, 1f)
        color = Color(richer(red), richer(green), richer(blue))
    }
    while (color.luminance() > 0.16f) color = lerp(color, Color.Black, 0.06f)
    return color
}
