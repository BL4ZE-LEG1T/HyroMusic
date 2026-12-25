package hyro.music.desktop.ui.lyrics

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hyro.music.desktop.data.LyricWord
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Draws one line of lyrics while it is sung, with the movements and timings of the Android app's
 * "Metro" style: letters fill from left to right with a soft edge and swell a little as they are
 * reached, every word gives a small push when it starts, long notes glow, and words sung in parts
 * ("re-mem-ber") grow with each part and spring back.
 *
 * Scripts whose letters join or stack, such as Devanagari or Arabic, fill word by word: cutting them
 * into letters would tear them apart.
 */
internal class SungLine(val layout: TextLayoutResult, words: List<LyricWord>, measurer: TextMeasurer, style: TextStyle) {
    /** A piece of a word on one row of the text. Strokes may reach out by [before] and [after] without touching a neighbor. */
    private class Piece(val row: Int, val left: Float, val right: Float, val before: Float, val after: Float)

    /** A word sung in parts, [place] counting from 0. */
    private class Chain(val place: Int, val last: Boolean, val fromMs: Long, val toMs: Long)

    private class Part(
        val start: Int, val end: Int, val fromMs: Long, val toMs: Long, val wordFromMs: Long,
        val pieces: List<Piece>, val chain: Chain?, val rtl: Boolean,
    ) {
        val length get() = end - start
        fun filled(at: Long) = if (at >= toMs) 1f else ((at - fromMs).toFloat() / (toMs - fromMs).coerceAtLeast(100)).coerceIn(0f, 1f)

        /** Nothing about it changes anymore. */
        fun settled(at: Long) = at > toMs && at > wordFromMs + Push && (chain == null || at > chain.toMs + Release)
        fun waiting(at: Long) = at < fromMs && at < wordFromMs && (chain == null || at < chain.fromMs)
    }

    private val text = layout.layoutInput.text.text
    private val joined = text.joins()
    private val align = style.textAlign
    private val em = layout.layoutInput.run { density.run { style.fontSize.toPx() } }
    private val parts = split(words)
    private val letters: Map<Char, TextLayoutResult> =
        if (joined) emptyMap() else text.toSet().filterNot { it.isWhitespace() }.associateWith { measurer.measure(it.toString(), style.copy(textAlign = TextAlign.Left), constraints = Constraints()) }
    private val push = FloatArray(layout.lineCount)
    private val total = FloatArray(layout.lineCount)

    val startsAt = parts.firstOrNull()?.fromMs ?: Long.MAX_VALUE

    /** From here on the line looks the same until it is replaced. */
    val restsAt = parts.maxOfOrNull { max(max(it.toMs, it.wordFromMs + Push), (it.chain?.toMs ?: 0) + if (it.chain == null) 0 else Release) } ?: 0L

    private fun split(words: List<LyricWord>): List<Part> {
        class Bit(val start: Int, val end: Int, val from: Long, val to: Long, val word: Long)
        val bits = words.filter { it.start < it.end && it.end <= text.length }.flatMap { w ->
            val spaced = w.end < text.length && text[w.end] == ' '
            val cuts = if (spaced && words.size > 1) emptyList() else (w.start until w.end - 1).filter { text[it] == '-' }.map { it + 1 }
            val edges = listOf(w.start) + cuts + w.end
            val each = (w.toMs - w.fromMs) / (edges.size - 1)
            edges.zipWithNext().mapIndexed { i, (a, b) -> Bit(a, b, w.fromMs + i * each, w.fromMs + (i + 1) * each, w.fromMs) }
        }
        val chains = arrayOfNulls<Chain>(bits.size)
        var first = 0
        bits.forEachIndexed { i, bit ->
            if (text[bit.end - 1] == '-' && i < bits.lastIndex) return@forEachIndexed
            if (i > first) for (k in first..i) chains[k] = Chain(k - first, k == i, bits[first].from, bit.to)
            first = i + 1
        }
        return bits.mapIndexed { i, b ->
            Part(b.start, b.end, b.from, b.to, b.word, pieces(b.start, b.end), chains[i], layout.getBidiRunDirection(b.start) == ResolvedTextDirection.Rtl)
        }
    }

    private fun pieces(start: Int, end: Int): List<Piece> = (start until end).groupBy { layout.getLineForOffset(it) }.map { (row, at) ->
        val boxes = at.map { layout.getBoundingBox(it) }
        val left = boxes.minOf { it.left }
        val right = boxes.maxOf { it.right }
        val others = (layout.getLineStart(row) until layout.getLineEnd(row)).filter { (it < start || it >= end) && !text[it].isWhitespace() }.map { layout.getBoundingBox(it) }
        // Half the gap to the next word on each side. Spaces are narrow in some fonts.
        fun room(gap: Float?) = minOf(em * 0.12f, (gap ?: em).coerceAtLeast(0f) / 2)
        val middle = (left + right) / 2
        Piece(
            row, left, right,
            room(others.filter { it.center.x < middle }.maxOfOrNull { it.right }?.let { left - it }),
            room(others.filter { it.center.x > middle }.minOfOrNull { it.left }?.let { it - right }),
        )
    }

    /** [ink] is the color of sung text; what is still to come shows at [rest] of it. [wave] is a running clock in ms. */
    fun draw(scope: DrawScope, at: Long, ink: Color, rest: Float, glow: Boolean, wave: Long): Unit = with(scope) {
        if (at < startsAt || parts.isEmpty()) return drawFaint(layout, ink.copy(alpha = ink.alpha * rest), joined)
        if (at > restsAt) return drawFaint(layout, ink, joined)
        push.fill(0f)
        total.fill(0f)
        // Centered and right-aligned text grows from its own side, so the growth has to be known first.
        if (align == TextAlign.Center || align == TextAlign.Right) parts.forEach { p -> if (!p.settled(at) && !p.waiting(at)) grow(p, at) { row, by -> total[row] += by } }
        for (part in parts) {
            when {
                part.settled(at) -> run(part, ink, 1f)
                part.waiting(at) -> run(part, ink, rest)
                joined -> word(part, at, ink, rest, glow)
                else -> letters(part, at, ink, rest, glow, wave)
            }
        }
    }

    private fun shift(row: Int) = push[row] - when (align) {
        TextAlign.Center -> total[row] / 2
        TextAlign.Right -> total[row]
        else -> 0f
    }

    private fun grow(part: Part, at: Long, add: (Int, Float) -> Unit) {
        if (joined) return part.pieces.forEach { add(it.row, (it.right - it.left) * (swell(part, at, 0.025f))) }
        for (i in part.start until part.end) {
            val box = layout.getBoundingBox(i)
            add(layout.getLineForOffset(i), box.width * (swell(part, at, 0.025f) + nudge(part, i, at) * 0.3f))
        }
    }

    /** How far the letter at [i] is filled. */
    private fun reached(part: Part, i: Int, at: Long): Float {
        val along = (at - part.fromMs).toFloat() / (part.toMs - part.fromMs).coerceAtLeast(100)
        return (along * part.length - (i - part.start)).coerceIn(0f, 1f)
    }

    private fun nudge(part: Part, i: Int, at: Long): Float {
        if (at < part.fromMs || at > part.toMs) return 0f
        val p = reached(part, i, at)
        return 0.038f * sin(p * PI.toFloat()) * exp(-3f * p)
    }

    /** The push at the start of a word, [strength] at its peak, plus the growth of a word sung in parts. */
    private fun swell(part: Part, at: Long, strength: Float): Float {
        val since = (at - part.wordFromMs).toFloat()
        val push = when {
            since < 0f || since > Push -> 0f
            since < Peak -> since / Peak
            else -> 1f - (since - Peak) / (Push - Peak)
        }
        val chain = part.chain ?: return push * strength
        val step = chain.place * 0.012f
        val p = part.filled(at)
        val out = ((at - chain.toMs) / Release.toFloat()).coerceIn(0f, 1f)
        fun spring(t: Float) = exp(-3.5f * t) * cos(5f * t * PI.toFloat()) * (1f - t)
        return push * strength + when {
            out > 0f -> (step + 0.06f) * spring(out)
            chain.last -> step + 0.06f * (1f - spring(p))
            else -> step + if (p > 0f) 0.02f * (1f - p) else 0f
        }
    }

    /** Text that isn't moving, drawn in one go. */
    private fun DrawScope.run(part: Part, ink: Color, alpha: Float) = part.pieces.forEach { piece ->
        cut(piece) { translated(shift(piece.row)) { drawFaint(layout, ink.copy(alpha = ink.alpha * alpha), joined) } }
    }

    private inline fun DrawScope.translated(x: Float, draw: DrawScope.() -> Unit) = withTransform({ translate(x, 0f) }) { draw() }

    /** Limits drawing to one piece. Where it borders on a space, strokes that reach out a little stay whole. */
    private inline fun DrawScope.cut(piece: Piece, draw: DrawScope.() -> Unit) {
        val x = shift(piece.row)
        clipRect(
            piece.left + x - piece.before, layout.getLineTop(piece.row) - em * 0.3f,
            piece.right + x + piece.after, layout.getLineBottom(piece.row) + em * 0.3f,
        ) { draw() }
    }

    private fun glowOf(part: Part, at: Long): Float {
        val length = (part.toMs - part.fromMs).toFloat()
        val filled = part.filled(at)
        val edge = (filled * 5f).coerceIn(0f, 1f) * ((1f - filled) * 8f).coerceIn(0f, 1f)
        val slow = ((length / part.length - 100f) / 250f).coerceIn(0f, 1f) * 0.6f + ((length - 300f) / 1500f).coerceIn(0f, 1f) * 0.4f
        return slow * edge
    }

    private fun DrawScope.shadow(strength: Float, ink: Color): Shadow? {
        if (strength <= 0.01f) return null
        // Whole steps, so the blur isn't prepared anew for changes nobody can see.
        val radius = ((12.dp.toPx() * strength) * 2).roundToInt().coerceAtLeast(2) / 2f
        return Shadow(ink.copy(alpha = (0.35f * strength).coerceAtMost(0.4f)), blurRadius = radius * 2)
    }

    private fun DrawScope.letters(part: Part, at: Long, ink: Color, rest: Float, glow: Boolean, wave: Long) {
        val filled = part.filled(at)
        val dim = rest + (1f - rest) * filled
        val sideways = swell(part, at, 0.025f)
        val up = swell(part, at, 0.015f)
        val shadow = if (glow && at in part.fromMs..part.toMs) shadow(glowOf(part, at), ink) else null
        for (i in part.start until part.end) {
            val row = layout.getLineForOffset(i)
            val box = layout.getBoundingBox(i)
            val letter = letters[text[i]]
            val nudge = nudge(part, i, at)
            val scaleX = 1f + sideways + nudge * 0.3f
            if (letter != null) {
                val top = layout.getLineTop(row)
                val height = layout.getLineBottom(row) - top
                val lift = ripple(part, i, at, wave)
                withTransform({
                    translate(shift(row) + box.left, top + lift)
                    scale(scaleX, 1f + up + nudge, Offset(box.width / 2, height))
                }) {
                    val reached = if (at > part.toMs) 1f else reached(part, i, at)
                    if (shadow != null) drawText(letter, ink.copy(alpha = 0.02f), shadow = shadow)
                    drawText(letter, ink.copy(alpha = ink.alpha * if (reached > 0.99f) 1f else dim))
                    if (reached > 0f && reached < 0.99f) fill(box.width * reached, box.width * 0.45f, -em * 0.2f, height + em * 0.2f, ink) { drawText(letter, it) }
                }
            }
            push[row] += box.width * (scaleX - 1f)
        }
    }

    private fun DrawScope.word(part: Part, at: Long, ink: Color, rest: Float, glow: Boolean) {
        val filled = part.filled(at)
        val sideways = swell(part, at, 0.025f)
        val shadow = if (glow && at in part.fromMs..part.toMs) shadow(glowOf(part, at), ink) else null
        val whole = part.pieces.sumOf { (it.right - it.left).toDouble() }.toFloat()
        var before = 0f
        for (piece in part.pieces) {
            val width = piece.right - piece.left
            val mine = (filled * whole - before).coerceIn(0f, width)
            val bottom = layout.getLineBottom(piece.row)
            withTransform({
                translate(shift(piece.row), 0f)
                scale(1f + sideways, 1f + swell(part, at, 0.015f), Offset(piece.left, bottom))
            }) {
                val top = layout.getLineTop(piece.row) - em * 0.3f
                val low = bottom + em * 0.3f
                if (shadow != null) clipRect(piece.left - em, top - em * 0.3f, piece.right + em, low + em * 0.3f) { drawText(layout, ink.copy(alpha = 0.02f), shadow = shadow) }
                clipRect(piece.left - piece.before, top, piece.right + piece.after, low) {
                    val dim = if (filled >= 1f) 1f else rest + (1f - rest) * filled
                    if (mine <= 0f || filled >= 1f) {
                        drawFaint(layout, ink.copy(alpha = ink.alpha * dim), true)
                    } else {
                        val way = if (part.rtl) -1 else 1
                        val from = if (part.rtl) piece.right else piece.left
                        val edge = Brush.horizontalGradient(
                            listOf(Color.Black, Color.Black.copy(alpha = dim)),
                            startX = from + way * (mine - width / part.length * 0.45f).coerceAtLeast(0f), endX = from + way * mine,
                        )
                        together(layout, ink.alpha) {
                            drawText(layout, ink.copy(alpha = 1f))
                            drawRect(edge, Offset(piece.left - piece.before, top), Size(width + piece.before + piece.after, low - top), blendMode = BlendMode.DstIn)
                        }
                    }
                }
            }
            before += width
            push[piece.row] += width * sideways
        }
    }

    /** Full color up to [width], with an edge of [soft] pixels that fades out. */
    private inline fun DrawScope.fill(width: Float, soft: Float, top: Float, bottom: Float, ink: Color, draw: DrawScope.(Color) -> Unit) {
        val solid = (width - soft).coerceAtLeast(0f)
        if (solid > 0f) clipRect(-em * 0.12f, top, solid, bottom) { draw(ink) }
        val step = (width - solid) / Steps
        for (k in 0 until Steps) {
            clipRect(solid + k * step, top, solid + (k + 1) * step, bottom) { draw(ink.copy(alpha = ink.alpha * (1f - (k + 0.5f) / Steps))) }
        }
    }

    /** Letters of a word sung in parts ride a small wave. */
    private fun DrawScope.ripple(part: Part, i: Int, at: Long, wave: Long): Float {
        val chain = part.chain ?: return 0f
        val fade = ((at - chain.fromMs) / 200f).coerceIn(0f, 1f) * ((chain.toMs - at) / 200f).coerceIn(0f, 1f)
        return if (fade <= 0.01f || wave == 0L) 0f else sin((wave % 1_000_000) * 0.006f + i * 0.4f) * 1.1.dp.toPx() * fade
    }

    private companion object {
        const val Push = 750L
        const val Peak = 125f
        const val Release = 600L
        const val Steps = 6
    }
}

/** Scripts that can be drawn letter by letter without changing how they look. */
private val Separate = setOf(
    Character.UnicodeScript.LATIN, Character.UnicodeScript.CYRILLIC, Character.UnicodeScript.GREEK, Character.UnicodeScript.HAN,
    Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA, Character.UnicodeScript.HANGUL, Character.UnicodeScript.COMMON,
)

/** Whether letters connect, as in Hindi and Arabic. */
internal fun String.joins() = any { it.isSurrogate() || Character.UnicodeScript.of(it.code) !in Separate }

/** Connected letters must not be pulled apart or together. With letter spacing their lines would also break far too early. */
internal fun TextStyle.suiting(text: String) = if (text.joins()) copy(letterSpacing = 0.sp) else this

/** Draws text that may be see-through. Connected letters overlap, so they are faded together or every join would show. */
internal fun DrawScope.drawFaint(layout: TextLayoutResult, ink: Color, joined: Boolean) {
    if (!joined || ink.alpha > 0.99f) return drawText(layout, ink)
    together(layout, ink.alpha) { drawText(layout, ink.copy(alpha = 1f)) }
}

private inline fun DrawScope.together(layout: TextLayoutResult, alpha: Float, draw: DrawScope.() -> Unit) {
    val room = layout.size.height.toFloat()
    val canvas = drawContext.canvas
    canvas.saveLayer(Rect(-room, -room, layout.size.width + room, layout.size.height + room), Paint().apply { this.alpha = alpha })
    draw()
    canvas.restore()
}
