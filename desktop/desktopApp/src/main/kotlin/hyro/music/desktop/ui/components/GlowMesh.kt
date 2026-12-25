package hyro.music.desktop.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.window.WindowState
import hyro.music.desktop.data.ArtLoader
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.ui.LocalApp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Shader
import org.jetbrains.skia.Surface

/** How many colors of a cover take part. Always the same number, so one song's can turn into the next one's. */
internal const val GlowCount = 5

/** One round of the glows, after which they are exactly where they began. */
private const val RoundMs = 20_000L
private const val FadeMs = 1_000L

/** 30 pictures a second are enough for something this slow. */
private const val FrameMs = 33L

/**
 * The Android app's "Glow animated" background: six soft glows in the colors of the cover that drift
 * and blend. One picture for the whole window, shared by the pages, the side panel and
 * Now Playing, so there is never more than one being painted. It is tiny, painted on
 * a background thread and stretched by the graphics card.
 */
@Stable
internal class SharedGlow {
    /** The latest picture, or null until the first one is painted. */
    var picture by mutableStateOf<Image?>(null)
        internal set

    /** How far the glows have drifted. Kept while they stand still, so they go on from there. */
    internal var roundMs = 0L
    internal val painter by lazy { GlowPainter() }
}

internal val LocalGlow = staticCompositionLocalOf { SharedGlow() }

/**
 * Paints [glow] for the current song. It drifts only while Now Playing
 * is open: behind pages and in the side panel it stands still, so nothing there redraws while the
 * app is idle. It also stands still with reduced motion or without glass effects, colors still
 * cross-fade when the song changes, and nothing is painted while the window is minimized.
 */
@Composable
internal fun GlowEngine(glow: SharedGlow, window: WindowState) {
    val app = LocalApp.current
    // Without a graphics card nothing shows it: a flat tint stands in.
    if (app.glass.noGpu) return
    val dark = HyroTheme.colors.isDark
    val moving = app.expanded && !HyroTheme.motion.reduced && app.showsGlass
    val library = app.store.library
    // With nothing playing, the last song.
    val cover = (app.player.current ?: library.recent.firstOrNull() ?: library.liked.firstOrNull())?.thumb
    // Until the cover is read, a single color that is already known stands in for it.
    val colors = remember(dark) { GlowColors(List(GlowCount) { (app.coverColor ?: Color(0xFF3A3A3C)).forGlow(dark) }) }
    var changes by remember(dark) { mutableIntStateOf(0) }

    LaunchedEffect(cover, dark) {
        val art = cover?.let { ArtLoader.load(ArtLoader.sized(it, 240)) }
        val next = withContext(Dispatchers.Default) { glowColors(art, dark) }
        // The first colors are there at once.
        colors.turnTo(next, nowMs(), if (changes == 0 && glow.picture == null) 0 else FadeMs)
        changes++
    }
    LaunchedEffect(colors, changes, moving) {
        fun hidden() = window.isMinimized
        withContext(Dispatchers.Default) {
            var last = nowMs()
            while (true) {
                // Asked here and not while composing: a minimized window isn't composed, so it would never hear of it.
                if (glow.picture != null && hidden()) {
                    snapshotFlow(::hidden).first { !it }
                    last = nowMs()
                }
                val now = nowMs()
                if (moving) glow.roundMs = (glow.roundMs + now - last) % RoundMs
                last = now
                glow.picture = glow.painter.paint(colors.at(now), glow.roundMs / RoundMs.toFloat(), dark)
                if (!moving && colors.settled(now)) break
                delay((FrameMs - (nowMs() - now)).coerceAtLeast(1))
            }
        }
    }
}

/** The shared glow, stretched over this space. In a layer of its own: a new picture doesn't draw what is in front again. */
@Composable
internal fun GlowImage(modifier: Modifier = Modifier) {
    val glow = LocalGlow.current
    val paint = remember { Paint().apply { isDither = true } }
    Spacer(
        modifier.graphicsLayer {}.drawBehind {
            val image = glow.picture ?: return@drawBehind
            drawContext.canvas.nativeCanvas.drawImageRect(
                image, Rect.makeWH(image.width.toFloat(), image.height.toFloat()), Rect.makeWH(size.width, size.height), SamplingMode.LINEAR, paint, true,
            )
        },
    )
}

/** The same for every glow on screen, so moving from one to the other doesn't jump. */
private fun nowMs() = System.nanoTime() / 1_000_000

/** The colors right now, on their way from one song's to the next one's. */
internal class GlowColors(first: List<Color>) {
    private var from = first
    private var to = first
    private var began = 0L
    private var length = 0L

    /** Starts from whatever is showing, also in the middle of another change. */
    @Synchronized
    fun turnTo(next: List<Color>, now: Long, over: Long = FadeMs) {
        from = at(now)
        to = next
        began = now
        length = over
    }

    @Synchronized
    fun at(now: Long): List<Color> {
        if (settled(now)) return to
        val t = ((now - began) / length.toFloat()).coerceIn(0f, 1f)
        val eased = t * t * (3 - 2 * t)
        return List(GlowCount) { lerp(from[it], to[it], eased) }
    }

    @Synchronized
    fun settled(now: Long) = now - began >= length
}

/** One glow: where its center moves, how large it gets, and how strong it is in the middle and halfway out. */
private class Glow(
    val x0: Float, val x1: Float, val xPhase: Float, val y0: Float, val y1: Float, val yPhase: Float,
    val r0: Float, val r1: Float, val rPhase: Float, val middle: Float, val half: Float,
)

/** Places, sizes and strengths exactly as in the Android app. */
private val Glows = listOf(
    Glow(0.0f, 1.0f, 0.00f, 0.0f, 0.5f, 0.07f, 0.8f, 1.6f, 0.12f, 0.85f, 0.50f),
    Glow(1.0f, 0.0f, 0.20f, 0.5f, 1.0f, 0.25f, 0.7f, 1.5f, 0.18f, 0.80f, 0.45f),
    Glow(0.2f, 0.8f, 0.33f, 0.8f, 0.2f, 0.36f, 0.6f, 1.4f, 0.29f, 0.75f, 0.40f),
    Glow(0.3f, 0.7f, 0.44f, 0.2f, 0.8f, 0.41f, 0.9f, 1.7f, 0.47f, 0.70f, 0.35f),
    Glow(0.4f, 0.6f, 0.55f, 0.0f, 1.0f, 0.51f, 0.7f, 1.5f, 0.58f, 0.65f, 0.30f),
    Glow(0.0f, 1.0f, 0.66f, 0.5f, 0.7f, 0.62f, 0.8f, 1.8f, 0.69f, 0.60f, 0.25f),
)

private fun swing(round: Float, from: Float, to: Float, phase: Float) = from + (to - from) * (sin(2 * PI.toFloat() * (round + phase)) + 1) / 2

/** Every glow wanders through all [colors] during one [round]. */
internal fun glowColorAt(colors: List<Color>, index: Int, round: Float): Color {
    val at = index + round * colors.size
    val first = floor(at).toInt()
    return lerp(colors[first % colors.size], colors[(first + 1) % colors.size], at - first)
}

internal class GlowPainter {
    // Finer than 8 bits a channel: stretched this far, single color steps would show as bands.
    private val surface = Surface.makeRaster(ImageInfo(Width, Height, ColorType.RGBA_F16, ColorAlphaType.PREMUL))
    private val recent = ArrayDeque<Image>()

    fun paint(colors: List<Color>, round: Float, dark: Boolean): Image {
        val canvas = surface.canvas
        val all = Rect.makeWH(Width.toFloat(), Height.toFloat())
        // The phone measures glows by its short side. This gives them the same share of a wide screen.
        val unit = sqrt(Width.toFloat() * Height) / 1.45f
        canvas.clear(if (dark) 0xFF050505.toInt() else 0xFFFFFFFF.toInt())
        Glows.forEachIndexed { i, glow ->
            val color = glowColorAt(colors, i, round)
            fill(
                all, swing(round, glow.x0, glow.x1, glow.xPhase) * Width, swing(round, glow.y0, glow.y1, glow.yPhase) * Height, swing(round, glow.r0, glow.r1, glow.rPhase) * unit,
                color.copy(alpha = glow.middle), color.copy(alpha = glow.half), color.copy(alpha = 0f),
            )
        }
        // Calms the whole picture a little and its edges more, where the buttons are.
        val veil = if (dark) Color.Black else Color.White
        fill(all, Width / 2f, Height / 2f, Width * 0.62f, veil.copy(alpha = 0.18f), veil.copy(alpha = 0.22f), veil.copy(alpha = 0.42f))
        val image = surface.makeImageSnapshot()
        // Pictures that can't be on their way to the screen anymore give their memory back right away.
        recent += image
        while (recent.size > 4) recent.removeFirst().close()
        return image
    }

    private fun fill(area: Rect, x: Float, y: Float, radius: Float, middle: Color, half: Color, edge: Color) {
        Shader.makeRadialGradient(x, y, radius, intArrayOf(middle.toArgb(), half.toArgb(), edge.toArgb())).use { gradient ->
            Paint().use { paint ->
                paint.shader = gradient
                surface.canvas.drawRect(area, paint)
            }
        }
    }

    private companion object {
        // The glows are far wider than this, so stretching loses nothing.
        const val Width = 96
        const val Height = 54
    }
}

// --- Colors of a cover -------------------------------------------------------------------------------

/** What to look for, like Android's Palette: [light] and [vivid] are ideals, the ranges what still counts. */
private class Wanted(val light: Float, val lightRange: ClosedFloatingPointRange<Float>, val vivid: Float, val vividRange: ClosedFloatingPointRange<Float>)

/** In the order the Android app uses them: vibrant, light and dark vibrant, muted, light and dark muted. */
private val Looks = listOf(
    Wanted(0.50f, 0.30f..0.70f, 1.0f, 0.35f..1f), Wanted(0.74f, 0.55f..1f, 1.0f, 0.35f..1f), Wanted(0.26f, 0f..0.45f, 1.0f, 0.35f..1f),
    Wanted(0.50f, 0.30f..0.70f, 0.3f, 0f..0.40f), Wanted(0.74f, 0.55f..1f, 0.3f, 0f..0.40f), Wanted(0.26f, 0f..0.45f, 0.3f, 0f..0.40f),
)

private class Swatch(val color: Color, val count: Int) {
    val light: Float
    val vivid: Float

    init {
        val high = maxOf(color.red, color.green, color.blue)
        val low = minOf(color.red, color.green, color.blue)
        light = (high + low) / 2
        vivid = if (high == low) 0f else ((high - low) / (1 - abs(2 * light - 1))).coerceIn(0f, 1f)
    }
}

/** Three to five colors of [cover], repeated to [GlowCount] and kept where text stays readable. Greys without a cover. */
internal fun glowColors(cover: ImageBitmap?, dark: Boolean): List<Color> {
    val swatches = cover?.let(::swatches).orEmpty()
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
    val shade = if (dark && cover != null) ((blackShare(cover) - 0.5f) * 1.2f).coerceIn(0f, 0.6f) else 0f
    return List(GlowCount) { lerp(found[it % found.size].forGlow(dark), Color.Black, shade) }
}

/** How much of a cover is black or nearly so, from 0 to 1. */
private fun blackShare(cover: ImageBitmap): Float {
    val pixels = cover.toPixelMap()
    var all = 0
    var black = 0
    for (y in 0 until cover.height step (cover.height / 32).coerceAtLeast(1)) for (x in 0 until cover.width step (cover.width / 32).coerceAtLeast(1)) {
        all++
        if (pixels[x, y].let { maxOf(it.red, it.green, it.blue) } < 0.14f) black++
    }
    return black / all.toFloat()
}

/** The most common colors that differ from each other, leaving out near-black and near-white like Android does. */
private fun swatches(cover: ImageBitmap): List<Swatch> {
    val pixels = cover.toPixelMap()
    val counts = IntArray(4096)
    val sums = FloatArray(4096 * 3)
    for (y in 0 until cover.height step (cover.height / 64).coerceAtLeast(1)) for (x in 0 until cover.width step (cover.width / 64).coerceAtLeast(1)) {
        val c = pixels[x, y]
        val light = (maxOf(c.red, c.green, c.blue) + minOf(c.red, c.green, c.blue)) / 2
        if (light < 0.05f || light > 0.95f) continue
        val slot = ((c.red * 15.99f).toInt() shl 8) or ((c.green * 15.99f).toInt() shl 4) or (c.blue * 15.99f).toInt()
        counts[slot]++
        sums[slot * 3] += c.red
        sums[slot * 3 + 1] += c.green
        sums[slot * 3 + 2] += c.blue
    }
    val out = ArrayList<Swatch>()
    for (slot in counts.indices.filter { counts[it] > 0 }.sortedByDescending { counts[it] }) {
        val n = counts[slot]
        val color = Color(sums[slot * 3] / n, sums[slot * 3 + 1] / n, sums[slot * 3 + 2] / n)
        val near = out.indexOfFirst { abs(it.color.red - color.red) + abs(it.color.green - color.green) + abs(it.color.blue - color.blue) < 0.28f }
        if (near >= 0) out[near] = Swatch(out[near].color, out[near].count + n) else if (out.size < 16) out += Swatch(color, n)
    }
    // A handful of pixels is not a color of the cover.
    val all = out.sumOf { it.count }
    return out.filter { it.count * 200 >= all }
}

/**
 * Glows lie behind white text in the dark theme and black text in the light one. Blending never makes
 * them brighter than the brightest of their colors, so limiting each color limits the whole picture.
 */
internal fun Color.forGlow(dark: Boolean): Color {
    var color = copy(alpha = 1f)
    if (dark) {
        // Darkening alone would turn pastels grey, so they get richer first. Real greys stay grey.
        val high = maxOf(color.red, color.green, color.blue)
        val vivid = if (high == 0f) 0f else (high - minOf(color.red, color.green, color.blue)) / high
        if (vivid >= 0.08f) {
            val more = maxOf(vivid, (vivid * 2.6f).coerceAtMost(0.62f)) / vivid
            fun richer(part: Float) = (high - (high - part) * more).coerceIn(0f, 1f)
            color = Color(richer(color.red), richer(color.green), richer(color.blue))
        }
        while (color.luminance() > 0.16f) color = lerp(color, Color.Black, 0.06f)
    } else {
        color = lerp(color, Color.White, 0.35f)
        while (color.luminance() < 0.5f) color = lerp(color, Color.White, 0.06f)
    }
    return color
}
