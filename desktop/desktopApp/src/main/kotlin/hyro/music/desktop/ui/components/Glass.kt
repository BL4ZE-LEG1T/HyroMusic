package hyro.music.desktop.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.WinReg
import hyro.music.desktop.theme.HyroColors
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.ClipMode
import org.jetbrains.skia.FilterBlurMode
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.MaskFilter
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect as SkRect
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Shader
import org.jetbrains.skia.Surface

/** Whether this PC can draw real glass. Where it can't, everything that would be glass is solid. */
class GlassState {
    /** Windows draws without a graphics card here, where blur is far too slow. */
    var noGpu by mutableStateOf(false)
    val windowsAllows = windowsTransparency()
    private val guard = SlowFrames()
    private var told = false

    val available: Boolean get() = windowsAllows && !noGpu && GlassPainter.effect != null && Frost != null

    /**
     * Called for every frame while a page scrolls with glass on. Returns true once, when scrolling
     * turns out to be slow. Glass stays on, because that is what the user chose.
     */
    fun onScrollFrame(millis: Float): Boolean {
        if (told || !guard.add(millis)) return false
        told = true
        return true
    }

    /** Whoever switches glass on in Settings doesn't need to hear that it can be slow. */
    fun insist() {
        told = true
    }

    private companion object {
        /** Windows' "Transparency effects" switch. */
        fun windowsTransparency(): Boolean = runCatching {
            val key = "Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize"
            Advapi32Util.registryGetIntValue(WinReg.HKEY_CURRENT_USER, key, "EnableTransparency") != 0
        }.getOrDefault(true)
    }
}

/**
 * Spots scrolling that stays under about 48 fps. It takes three slow stretches in a row, so a
 * hiccup while covers load doesn't count.
 */
class SlowFrames {
    private val frames = FloatArray(60)
    private var count = 0
    private var slowStretches = 0

    fun add(millis: Float): Boolean {
        frames[count++] = millis
        if (count < frames.size) return false
        count = 0
        frames.sort()
        slowStretches = if (frames[frames.size / 2] > 21f) slowStretches + 1 else 0
        return slowStretches >= 3
    }
}

/** Turns what is behind glass into the material itself: richer color, held back where it would swallow text, and a light tint. */
private const val Tone = """
    half3 tone(half3 c, half vivid, half tint) {
        half3 weights = half3(0.2126, 0.7152, 0.0722);
        c = clamp(mix(half3(dot(c, weights)), c, vivid), 0.0, 1.0);
        half light = max(dot(c, weights), 0.001);
        if (dark > 0.5) {
            half kept = light > 0.4 ? 0.4 + (light - 0.4) * 0.15 : light;
            return mix(c * (kept / light), half3(0.15, 0.15, 0.157), tint);
        }
        half kept = light < 0.6 ? 0.6 - (0.6 - light) * 0.15 : light;
        return mix(min(c + (kept - light), 1.0), half3(0.97, 0.97, 0.98), min(tint + 0.2, 1.0));
    }
"""

private val Frost: RuntimeEffect? by lazy {
    runCatching {
        RuntimeEffect.makeForShader(
            """
            uniform shader content;
            uniform float dark;
            $Tone
            half4 main(float2 at) { return half4(tone(content.eval(at).rgb, 1.7, 0.34), 1.0); }
            """.trimIndent(),
        )
    }.getOrNull()
}

/**
 * Frosted glass for panels, menus and dialogs: whatever is behind is blurred for real, with a light
 * tint, a thin bright edge and a soft shine at the top. It only redraws when something behind it
 * does. Without [glass] it is [flat].
 *
 * Never put it inside a layer that fades: in there, nothing is behind it to blur.
 */
fun Modifier.frostedPanel(glass: Boolean, colors: HyroColors, radius: Dp, flat: Color = colors.menu): Modifier = drawWithCache {
    val corner = radius.toPx()
    val bounds = SkRect.makeWH(size.width, size.height)
    val panel = RRect.makeXYWH(0f, 0f, size.width, size.height, corner)
    val sigma = 22.dp.toPx() * 0.57735f + 0.5f
    val frost = if (!glass) null else Frost?.let { effect ->
        val builder = RuntimeShaderBuilder(effect).apply { uniform("dark", if (colors.isDark) 1f else 0f) }
        val blur = ImageFilter.makeBlur(sigma, sigma, FilterTileMode.CLAMP)
        Canvas.SaveLayerRec(bounds, null, ImageFilter.makeRuntimeShader(builder, "content", blur), null, Canvas.SaveLayerFlags())
    }
    val shadow = Paint().apply {
        color = if (colors.isDark) 0x73000000 else 0x2E000000
        maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, 10.dp.toPx())
    }
    val drop = RRect.makeXYWH(0f, 5.dp.toPx(), size.width, size.height, corner)
    val hairline = 1.dp.toPx()
    fun white(alpha: Float) = Color.White.copy(alpha = alpha)
    // Lit from above, like the player.
    val rim = when {
        frost == null -> SolidColor(colors.border)
        colors.isDark -> Brush.verticalGradient(0f to white(0.34f), 0.12f to white(0.15f), 1f to white(0.10f))
        else -> Brush.verticalGradient(0f to white(0.95f), 0.12f to white(0.55f), 1f to white(0.4f))
    }
    val shine = Brush.verticalGradient(listOf(white(0.07f), white(0f)), endY = 90.dp.toPx())
    onDrawBehind {
        val canvas = drawContext.canvas.nativeCanvas
        // Only around the panel. Under see-through glass a shadow would darken it.
        canvas.save()
        canvas.clipRRect(panel, ClipMode.DIFFERENCE, true)
        canvas.drawRRect(drop, shadow)
        canvas.restore()
        if (frost == null) {
            drawRoundRect(flat, cornerRadius = CornerRadius(corner))
        } else {
            canvas.save()
            canvas.clipRRect(panel, true)
            canvas.saveLayer(frost)
            canvas.restore()
            canvas.restore()
            drawRoundRect(shine, cornerRadius = CornerRadius(corner))
        }
        drawRoundRect(
            rim, Offset(hairline / 2, hairline / 2), Size(size.width - hairline, size.height - hairline), CornerRadius(corner - hairline / 2), style = Stroke(hairline),
        )
    }
}

/**
 * Frosted glass across the top of a page, for a header that content scrolls under: what passes
 * beneath is blurred for real and tinted like the sidebar. It shows as much as [shown] says, from 0
 * to 1, and its lowest [edge] melts into the page instead of ending in a line. Without [glass] it
 * is a soft shade of the page color.
 */
fun Modifier.frostedBar(glass: Boolean, colors: HyroColors, edge: Dp, shown: () -> Float): Modifier = drawWithCache {
    val bounds = SkRect.makeWH(size.width, size.height)
    val sigma = 22.dp.toPx() * 0.57735f + 0.5f
    // Fading goes through the layer's own paint: inside a faded layer there would be nothing behind to blur.
    val fade = Paint()
    val frost = if (!glass) null else Frost?.let { effect ->
        val builder = RuntimeShaderBuilder(effect).apply { uniform("dark", if (colors.isDark) 1f else 0f) }
        val blur = ImageFilter.makeBlur(sigma, sigma, FilterTileMode.CLAMP)
        Canvas.SaveLayerRec(bounds, fade, ImageFilter.makeRuntimeShader(builder, "content", blur), null, Canvas.SaveLayerFlags())
    }
    val melt = (1f - edge.toPx() / size.height).coerceIn(0f, 1f)
    val solid = 0xFF000000.toInt()
    val mask = Paint().apply {
        blendMode = BlendMode.DST_IN
        isDither = true
        shader = Shader.makeLinearGradient(0f, 0f, 0f, size.height, intArrayOf(solid, solid, 0), floatArrayOf(0f, melt, 1f))
    }
    val shade = Brush.verticalGradient(0f to colors.base.copy(alpha = 0.92f), melt to colors.base.copy(alpha = 0.8f), 1f to colors.base.copy(alpha = 0f))
    onDrawBehind {
        val alpha = shown()
        if (alpha <= 0f) return@onDrawBehind
        if (frost == null) {
            drawRect(shade, alpha = alpha)
            return@onDrawBehind
        }
        fade.setAlphaf(alpha)
        val canvas = drawContext.canvas.nativeCanvas
        // Only under the bar: unclipped, the blurred backdrop would cover the whole page.
        canvas.save()
        canvas.clipRect(bounds)
        canvas.saveLayer(frost)
        canvas.drawRect(bounds, mask)
        canvas.restore()
        canvas.restore()
    }
}

/**
 * Draws the liquid glass capsule. One pass blurs and bends whatever is already painted behind it,
 * shades it as much as that is bright, and lights the rim from the top left. The shadow, and what
 * stands in for the glass where there is none, are painted once into small images and stretched, so
 * an animated size never recomputes them.
 *
 * Fading must go through [draw]'s alpha: inside a faded layer there is nothing behind to blur.
 */
class GlassPainter(density: Density, private val height: Dp, private val colors: HyroColors) {
    private val heightPx = with(density) { height.toPx() }
    private val lens = with(density) { 17.dp.toPx() }
    private val bend = with(density) { 30.dp.toPx() }
    private val sigma = with(density) { 9.dp.toPx() } * 0.57735f + 0.5f
    private val margin = with(density) { 30.dp.toPx() }
    private val hairline = with(density) { 1.dp.toPx() }
    private val builder = effect?.let { RuntimeShaderBuilder(it) }
    private val blur = ImageFilter.makeBlur(sigma, sigma, FilterTileMode.CLAMP)
    private val imagePaint = Paint().apply { isAntiAlias = false }
    private val layerPaint = Paint()
    private val flatPaint = Paint()

    private val shadow = sprite { canvas, capsule ->
        canvas.clipRRect(capsule, ClipMode.DIFFERENCE, true)
        val drop = margin / 3
        canvas.drawRRect(
            RRect.makeXYWH(capsule.left, capsule.top + drop * 0.6f, capsule.width, capsule.height, heightPx / 2),
            Paint().apply {
                color = if (colors.isDark) 0x8C000000.toInt() else 0x38000000
                maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, drop)
            },
        )
    }

    /** Light from above: a soft shine on the upper half and a rim that is brightest at the top. */
    private val light = sprite { canvas, capsule ->
        fun fade(vararg stops: Pair<Float, Int>) = Shader.makeLinearGradient(
            0f, capsule.top, 0f, capsule.bottom, stops.map { it.second }.toIntArray(), stops.map { it.first }.toFloatArray(),
        )
        canvas.drawRRect(capsule, Paint().apply { shader = fade(0f to 0x26FFFFFF, 0.45f to 0x08FFFFFF, 0.8f to 0x00FFFFFF, 1f to 0x12FFFFFF) })
        val inset = hairline / 2
        canvas.drawRRect(
            RRect.makeXYWH(capsule.left + inset, capsule.top + inset, capsule.width - hairline, capsule.height - hairline, (heightPx - hairline) / 2),
            Paint().apply {
                mode = PaintMode.STROKE
                strokeWidth = hairline
                shader = if (colors.isDark) fade(0f to 0x80FFFFFF.toInt(), 0.5f to 0x24FFFFFF, 1f to 0x52FFFFFF)
                else fade(0f to 0xE6FFFFFF.toInt(), 0.5f to 0x33FFFFFF, 1f to 0x2617171C)
            },
        )
    }

    /** [brightness] goes from 0 to 1 while the pointer is over the glass. */
    fun draw(scope: DrawScope, bounds: Rect, glass: Boolean, alpha: Float, brightness: Float) {
        if (alpha <= 0f || bounds.width <= 0f) return
        val canvas = scope.drawContext.canvas.nativeCanvas
        val capsule = RRect.makeLTRB(bounds.left, bounds.top, bounds.right, bounds.bottom, bounds.height / 2)
        if (glass && builder != null) {
            builder.uniform("origin", bounds.left, bounds.top)
            builder.uniform("size", bounds.width, bounds.height)
            builder.uniform("lens", lens)
            builder.uniform("depth", bend)
            builder.uniform("hairline", hairline)
            builder.uniform("dark", if (colors.isDark) 1f else 0f)
            builder.uniform("brightness", brightness)
            layerPaint.setAlphaf(alpha)
            canvas.save()
            canvas.clipRRect(capsule, true)
            canvas.saveLayer(
                Canvas.SaveLayerRec(
                    SkRect.makeLTRB(bounds.left, bounds.top, bounds.right, bounds.bottom), layerPaint,
                    ImageFilter.makeRuntimeShader(builder, "content", blur), null, Canvas.SaveLayerFlags(),
                ),
            )
            canvas.restore()
            canvas.restore()
            stretch(canvas, shadow, bounds, alpha)
        } else {
            flatPaint.color = if (colors.isDark) 0xFF26262E.toInt() else 0xFFF4F4F7.toInt()
            flatPaint.setAlphaf(0.96f * alpha)
            canvas.drawRRect(capsule, flatPaint)
            stretch(canvas, shadow, bounds, alpha)
            stretch(canvas, light, bounds, alpha * (0.75f + 0.25f * brightness))
        }
    }

    private fun sprite(paint: (Canvas, RRect) -> Unit): Image {
        val width = (margin + heightPx / 2) * 2 + Middle
        val surface = Surface.makeRasterN32Premul(width.toInt() + 1, (heightPx + margin * 2).toInt() + 1)
        paint(surface.canvas, RRect.makeXYWH(margin, margin, heightPx + Middle, heightPx, heightPx / 2))
        return surface.makeImageSnapshot()
    }

    /** Both round ends keep their shape; only the few pixels between them are stretched. */
    private fun stretch(canvas: Canvas, image: Image, bounds: Rect, alpha: Float) {
        imagePaint.setAlphaf(alpha)
        val scale = bounds.height / heightPx
        val end = margin + heightPx / 2
        val tall = heightPx + margin * 2
        val top = bounds.top - margin * scale
        val bottom = top + tall * scale
        val from = floatArrayOf(0f, end + 1, end + Middle - 1, end * 2 + Middle)
        val to = floatArrayOf(
            bounds.left - margin * scale, bounds.left + bounds.height / 2,
            bounds.right - bounds.height / 2, bounds.right + margin * scale,
        )
        for (i in 0..2) {
            if (to[i + 1] <= to[i]) continue
            canvas.drawImageRect(
                image, SkRect.makeLTRB(from[i], 0f, from[i + 1], tall), SkRect.makeLTRB(to[i], top, to[i + 1], bottom),
                SamplingMode.LINEAR, imagePaint, true,
            )
        }
    }

    companion object {
        private const val Middle = 4f

        /**
         * Follows the Android app's lens, which comes from Kyant0/backdrop (Copyright 2025 Kyant0,
         * Apache License 2.0), reduced to a capsule and three color samples. The veil over it is black
         * (white on light themes) and grows with how bright (or dark) the covers behind the whole
         * capsule are, so dark covers stay clear and the text on top stays readable on bright ones.
         */
        val effect: RuntimeEffect? by lazy {
            runCatching {
                RuntimeEffect.makeForShader(
                    """
                    uniform shader content;
                    uniform float2 origin;
                    uniform float2 size;
                    uniform float lens;
                    uniform float depth;
                    uniform float hairline;
                    uniform float dark;
                    uniform float brightness;

                    const half3 Weights = half3(0.2126, 0.7152, 0.0722);

                    // How bright it is behind the capsule as a whole.
                    half around() {
                        half sum = 0.0;
                        for (int i = 0; i < 9; i++) {
                            sum += dot(content.eval(origin + size * float2((float(i) + 0.5) / 9.0, 0.5)).rgb, Weights);
                        }
                        return sum / 9.0;
                    }

                    half3 glass(half3 c) {
                        c = clamp(mix(half3(dot(c, Weights)), c, 1.7), 0.0, 1.0);
                        half light = max(dot(c, Weights), 0.001);
                        half level = mix(around(), light, 0.5);
                        if (dark > 0.5) {
                            // A bright spot in a dark cover is held back by itself.
                            half kept = light > 0.45 ? 0.45 + (light - 0.45) * 0.35 : light;
                            half veil = mix(0.14, 0.55, smoothstep(0.2, 0.8, level));
                            return min(c * (kept / light) * (1.0 - veil) + 0.03 + brightness * 0.035, 1.0);
                        }
                        half kept = light < 0.55 ? 0.55 - (0.55 - light) * 0.35 : light;
                        half veil = mix(0.7, 0.3, smoothstep(0.2, 0.8, level));
                        return min(mix(min(c + (kept - light), 1.0), half3(1.0), veil) + brightness * 0.035, 1.0);
                    }

                    // Strongest where the edge faces the light at the top left or turns its back to it.
                    half4 lit(half3 c, float2 facing, float inside) {
                        half along = abs(facing.x + facing.y) * 0.7071;
                        half rim = (1.0 - smoothstep(0.0, hairline * 1.6, inside)) * (0.08 + 0.5 * along * along);
                        return half4(mix(c, half3(1.0), rim), 1.0);
                    }

                    half4 main(float2 at) {
                        float2 halfSize = size * 0.5;
                        float2 p = at - origin - halfSize;
                        float radius = halfSize.y;
                        float2 spoke = float2(max(abs(p.x) - (halfSize.x - radius), 0.0) * sign(p.x), p.y);
                        float reach = max(length(spoke), 0.001);
                        float inside = max(radius - reach, 0.0);
                        if (inside >= lens) return half4(glass(content.eval(at).rgb), 1.0);
                        float edge = 1.0 - inside / lens;
                        float2 bend = -(1.0 - sqrt(max(1.0 - edge * edge, 0.0))) * depth * spoke / reach;
                        half3 c = content.eval(at + bend).rgb;
                        c.r = content.eval(at + bend * 1.1).r;
                        c.b = content.eval(at + bend * 0.9).b;
                        return lit(glass(c), spoke / reach, inside);
                    }
                    """.trimIndent(),
                )
            }.getOrNull()
        }
    }
}
