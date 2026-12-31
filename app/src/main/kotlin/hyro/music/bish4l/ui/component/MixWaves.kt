package hyro.music.bish4l.ui.component

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import hyro.music.bish4l.playback.mix.BandLevels
import hyro.music.bish4l.playback.mix.MixLine
import hyro.music.bish4l.playback.mix.MixLines
import hyro.music.bish4l.playback.mix.MixTool
import hyro.music.bish4l.playback.mix.SongWave
import kotlin.math.max
import kotlin.math.min

// How a mix is drawn: in its editor and in the player.

/** Bass, mids, the heart of the mids and highs: the same for every song, so that a wave can be read like a DJ's. */
val MixWaveColors = listOf(Color(0xFF2438D6), Color(0xFFC8782C), Color(0xFF87491A), Color(0xFFF6EAD3))
private val VolumeColor = Color(0xFF4DB4E8)
private val ToneColor = Color(0xFFF6C344)
private val FilterColor = Color(0xFFEC95EE)
val MixTool.isTone: Boolean get() = this == MixTool.BASS || this == MixTool.MID || this == MixTool.HIGH
val MixTool.color: Color get() = if (this == MixTool.VOLUME) VolumeColor else if (this == MixTool.FILTER) FilterColor else ToneColor

/** Where things are on the stage. The first song lies above, the second below, both on the same time. */
class MixStage(size: Size, density: Float, gapDp: Float = 60f, leftDp: Float = 40f) {
    private val gap = gapDp * density
    val laneHeight = (size.height - gap) / 2
    val left = leftDp * density
    val width = size.width - 2 * left
    private val pad = 13 * density
    private val apart = 7 * density
    fun top(old: Boolean) = if (old) 0f else laneHeight + gap
    fun x(p: Float) = left + p * width
    fun p(x: Float) = (x - left) / width
    /** Each kind of line keeps a little inside the one before, so that they don't cover each other at the top and bottom. */
    private fun pad(tool: MixTool) = pad + (if (tool == MixTool.VOLUME) 0f else if (tool == MixTool.FILTER) 2 * apart else apart)
    fun y(old: Boolean, level: Float, tool: MixTool) = top(old) + pad(tool) + (1 - level) * (laneHeight - 2 * pad(tool))
    fun level(old: Boolean, y: Float, tool: MixTool) = (1 - (y - top(old) - pad(tool)) / (laneHeight - 2 * pad(tool))).coerceIn(0f, 1f)
}

fun DrawScope.mixLine(place: MixStage, old: Boolean, tool: MixTool, line: MixLine, color: Color, width: Float) {
    val path = Path()
    for (i in 0..160) {
        val p = i / 160f
        val y = place.y(old, line.valueAt(p.toDouble()), tool)
        if (i == 0) path.moveTo(place.x(p), y) else path.lineTo(place.x(p), y)
    }
    drawPath(path, color, style = Stroke(width * density, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** The layers of one wave, in the order of [MixWaveColors]. With [lines] each is as high as that sound will be heard. */
fun mixWavePaths(wave: SongWave, place: MixStage, old: Boolean, startMs: Double, lengthMs: Double, lines: MixLines?): List<Path> {
    val middle = place.top(old) + place.laneHeight / 2
    val room = place.laneHeight / 2 - 4
    val step = max(2f, place.width / 420)
    val count = ((place.width + 2 * place.left) / step).toInt() + 1
    val heights = Array(3) { FloatArray(count) }
    val levels = BandLevels()
    for (i in 0 until count) {
        val p = place.p(i * step).toDouble()
        val from = (startMs + p * lengthMs) * SongWave.PER_SECOND / 1000
        val to = from + step / place.width * lengthMs * SongWave.PER_SECOND / 1000
        if (lines != null) levels.read(lines, old, p)
        for (band in 0..2) {
            var v = 0f
            if (to - from < 1) {
                // Fewer values than pixels: slide from one to the next
                val n = kotlin.math.floor(from).toInt()
                val t = (from - n).toFloat()
                v = wave.at(n, band) * (1 - t) + wave.at(n + 1, band) * t
            } else for (n in from.toInt()..min(to.toInt(), from.toInt() + 400)) v = max(v, wave.at(n, band))
            heights[band][i] = v * SIZE[band] * room * (if (lines != null) levels[band] else 1f)
        }
    }
    return LAYERS.map { (band, part) ->
        val h = heights[band]
        Path().apply {
            moveTo(0f, middle)
            for (i in 0 until count) lineTo(i * step, middle - h[i] * part)
            for (i in count - 1 downTo 0) lineTo(i * step, middle + h[i] * part)
            close()
        }
    }
}

private val SIZE = floatArrayOf(1f, 0.72f, 0.26f)
private val LAYERS = listOf(0 to 1f, 1 to 1f, 1 to 0.6f, 2 to 1f)
