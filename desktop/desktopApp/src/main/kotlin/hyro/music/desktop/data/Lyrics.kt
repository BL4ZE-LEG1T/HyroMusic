package hyro.music.desktop.data

/** A word, or a part of one, inside a line's text. [start] and [end] are positions in that text. */
data class LyricWord(val start: Int, val end: Int, val fromMs: Long, val toMs: Long)

/** Who sings a line in a duet, which decides the side it stands on. */
enum class Voice { FIRST, SECOND, TOGETHER }

/** [timeMs] is null for lyrics that come without timing, [words] for lines without timing inside them. */
data class LyricLine(
    val timeMs: Long?,
    val text: String,
    val words: List<LyricWord> = emptyList(),
    val voice: Voice? = null,
    /** Backing vocals, sung along with the line before. */
    val backing: Boolean = false,
)

data class Lyrics(val lines: List<LyricLine>, val source: String? = null)

private val Stamp = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
private val WordStamp = Regex("""<(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?>\s*""")
private val Agent = Regex("""\{agent:([^}]+)\}""")
private val Entity = Regex("""&(#x[0-9a-fA-F]+|#\d+|amp|lt|gt|quot|apos|nbsp);""")

private fun MatchResult.millis(): Long {
    val (min, sec, frac) = destructured
    return min.toLong() * 60_000 + sec.toLong() * 1000 + frac.padEnd(3, '0').take(3).toLong()
}

private fun String.decoded() = Entity.replace(this) { m ->
    when (val name = m.groupValues[1]) {
        "amp" -> "&"
        "lt" -> "<"
        "gt" -> ">"
        "quot" -> "\""
        "apos" -> "'"
        "nbsp" -> " "
        else -> runCatching {
            String(Character.toChars(if (name.startsWith("#x")) name.drop(2).toInt(16) else name.drop(1).toInt()))
        }.getOrDefault(m.value)
    }
}

/**
 * Reads the same format as the Android app: LRC lines, optionally with a time before every word
 * (`<00:12.34>`), the singer (`{agent:v1}`) and a mark for backing vocals (`{bg}`).
 */
fun parseLyrics(raw: String): List<LyricLine> {
    // Some sources send the text as a quoted, escaped string.
    val text = raw.trim().removeSurrounding("\"").replace("\\n", "\n").replace("\\r", "").replace("\\\"", "\"")
    val timed = text.lineSequence().flatMap { line ->
        val stamps = Stamp.findAll(line).map { it.millis() }.toList()
        if (stamps.isEmpty()) return@flatMap emptySequence()
        var rest = line.replace(Stamp, "").trim()
        val agent = Agent.find(rest)?.groupValues?.get(1)
        rest = rest.replace(Agent, "").trim()
        val backing = rest.startsWith("{bg}")
        if (backing) rest = rest.removePrefix("{bg}").trim()
        val voice = when (agent) {
            "v1" -> Voice.FIRST
            "v2" -> Voice.SECOND
            "v1000" -> Voice.TOGETHER
            else -> null
        }
        stamps.asSequence().map { at -> line(at, rest, voice, backing) }
    }.sortedBy { it.timeMs }.toList()
    if (timed.isEmpty()) return text.lines().map { LyricLine(null, it.trim().decoded()) }.dropWhile { it.text.isEmpty() }.dropLastWhile { it.text.isEmpty() }
    return timed.mapIndexed { i, line -> line.closeLastWord(timed.drop(i + 1).firstOrNull { !it.backing }?.timeMs) }
}

/** A word whose end isn't known yet. */
private const val Open = -1L

private fun line(at: Long, content: String, voice: Voice?, backing: Boolean): LyricLine {
    val stamps = WordStamp.findAll(content).toList()
    if (stamps.isEmpty()) return LyricLine(at, content.decoded(), voice = voice, backing = backing)
    val text = StringBuilder(content.substring(0, stamps.first().range.first).decoded())
    val words = ArrayList<LyricWord>()
    stamps.forEachIndexed { i, stamp ->
        val next = stamps.getOrNull(i + 1)
        val part = content.substring(stamp.range.last + 1, next?.range?.first ?: content.length).decoded()
        val from = text.length
        text.append(part)
        // A time with nothing after it only says when the word before it ends.
        if (part.isNotBlank()) words += LyricWord(from, from + part.trimEnd().length, stamp.millis(), next?.millis() ?: Open)
    }
    // Brackets around backing vocals are implied by how they look.
    val whole = text.toString()
    val lead = whole.length - whole.trimStart().length
    val shown = whole.trim()
    return LyricLine(at, shown, words.map { it.copy(start = it.start - lead, end = (it.end - lead).coerceAtMost(shown.length)) }, voice, backing).withoutGaps()
}

/** Scripts written without spaces: Japanese and Chinese, with their punctuation. */
private fun Char.runsOn() = this in '\u3001'..'\u30FF' || this in '\u3400'..'\u9FFF' || this in '\uFF01'..'\uFF60'

/** Some sources put a space after every timed syllable. Where most have one, they are not part of the text. */
private fun LyricLine.withoutGaps(): LyricLine {
    val gaps = text.indices.filter { text[it] == ' ' && it > 0 && it < text.lastIndex && text[it - 1].runsOn() && text[it + 1].runsOn() }
    val seams = words.zipWithNext().count { (a, b) -> text[a.end - 1].runsOn() && text[b.start].runsOn() }
    if (gaps.isEmpty() || gaps.size * 2 <= seams) return this
    fun moved(at: Int) = at - gaps.count { it < at }
    return copy(text = text.filterIndexed { i, _ -> i !in gaps }, words = words.map { it.copy(start = moved(it.start), end = moved(it.end)) })
}

/** The last word ends where the next line starts, but a pause in the singing doesn't stretch it. */
private fun LyricLine.closeLastWord(nextLine: Long?): LyricLine {
    val last = words.lastOrNull()?.takeIf { it.toMs == Open } ?: return this
    val end = (nextLine ?: (last.fromMs + 500)).coerceIn(last.fromMs + 100, last.fromMs + 2000)
    return copy(words = words.dropLast(1) + last.copy(toMs = end))
}

/** Lines start to light up at least this long before they are sung, so the eye arrives in time. */
const val LineLeadMs = 300L

/** And this long when the line before is already over, so they are fully lit with the first word. */
private const val FullLeadMs = 500L

/** When each line starts to light up. Never falls, and is empty for lyrics without timing. */
fun List<LyricLine>.cues(): LongArray {
    if (any { it.timeMs == null }) return LongArray(0)
    var over = Long.MIN_VALUE
    var last = Long.MIN_VALUE
    return LongArray(size) { i ->
        val line = this[i]
        if (!line.backing) {
            last = maxOf(last, over.coerceIn(line.timeMs!! - FullLeadMs, line.timeMs - LineLeadMs))
            over = line.timing().maxOfOrNull { it.toMs } ?: line.timeMs
        }
        last
    }
}

/** Index of the line being sung at [positionMs], or -1 before the first one. Backing vocals don't count. */
fun List<LyricLine>.lineAt(cues: LongArray, positionMs: Long): Int = cues.indices.lastOrNull { !this[it].backing && cues[it] <= positionMs } ?: -1

/** Every word's timing. Lines without it fill quickly from the first word to the last, like the phone does. */
fun LyricLine.timing(): List<LyricWord> {
    if (words.isNotEmpty() || timeMs == null) return words
    return Regex("""\S+""").findAll(text).mapIndexed { i, word ->
        LyricWord(word.range.first, word.range.last + 1, timeMs + i * 30, timeMs + i * 30 + 180)
    }.toList()
}
