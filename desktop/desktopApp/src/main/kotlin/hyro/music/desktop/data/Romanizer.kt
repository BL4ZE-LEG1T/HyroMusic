package hyro.music.desktop.data

import com.atilika.kuromoji.ipadic.Token
import com.atilika.kuromoji.ipadic.Tokenizer
import com.github.promeg.pinyinhelper.Pinyin
import java.text.Normalizer

/**
 * Writes lyrics in Latin letters, so they can be sung along without reading the script. Works offline
 * for the scripts the Android app covers: Hindi, Punjabi, Japanese, Korean, Chinese and Cyrillic.
 */
object Romanizer {
    /** The Japanese dictionary is large, so it is only read for the first Japanese song. */
    private val japanese by lazy { Tokenizer() }

    fun applies(lines: List<String>) = lines.any { it.any(::known) }

    /** One entry for every line, null where there is nothing to rewrite. */
    fun romanize(lines: List<String>): List<String?> {
        val all = lines.joinToString("\n")
        // Japanese lines can be all kanji. Kana anywhere in the song tells them from Chinese.
        val isJapanese = all.any { it in Kana }
        val cyrillic = language(all)
        return lines.map { line ->
            if (line.none(::known)) return@map null
            var text = Normalizer.normalize(line, Normalizer.Form.NFC)
            if (text.any { it in Hangul }) text = korean(text)
            if (text.any { it in Kana || it in Han }) text = if (isJapanese) japanese(text) else chinese(text)
            if (text.any { it in Devanagari || it in Gurmukhi }) text = indic(text)
            // A line in another Cyrillic language than the rest of the song is judged by itself.
            if (text.any { it in CyrillicRange }) text = (cyrillic ?: language(text))?.let { cyrillic(text, it) } ?: text
            text.replace(Regex(" {2,}"), " ").trim().takeIf { it != line && it.isNotEmpty() }
        }
    }

    private val Kana = '\u3041'..'\u30FF'
    private val Han = '\u4E00'..'\u9FFF'
    private val Hangul = '\uAC00'..'\uD7A3'
    private val Devanagari = '\u0900'..'\u097F'
    private val Gurmukhi = '\u0A00'..'\u0A7F'
    private val CyrillicRange = '\u0400'..'\u04FF'

    private fun known(c: Char) = c in Kana || c in Han || c in Hangul || c in Devanagari || c in Gurmukhi || c in CyrillicRange

    // --- Japanese --------------------------------------------------------------------------------

    private fun japanese(text: String): String {
        val out = StringBuilder()
        // A small tsu at the end of one part doubles the first letter of the next.
        var double = false
        for (token in japanese.tokenize(text)) {
            val part = latin(token)
            if (part.isBlank()) {
                if (!double) out.append(' ')
                double = double || token.surface.endsWith('っ') || token.surface.endsWith('ッ')
                continue
            }
            val closes = part.all { it in ",.!?)\"…" }
            // Endings belong to the word before them: "tabemashita", not "tabe mashi ta".
            val ending = token.partOfSpeechLevel1 == "助動詞" || token.partOfSpeechLevel2 == "接尾" ||
                (token.partOfSpeechLevel2 == "接続助詞" && token.surface in setOf("て", "で", "ば"))
            if (out.isNotEmpty() && !closes && !ending && !double && out.last() !in " (\"") out.append(' ')
            if (double) out.append(if (part.startsWith("ch")) 't' else part.first())
            out.append(part)
            double = token.surface.endsWith('っ') || token.surface.endsWith('ッ')
        }
        return out.toString()
    }

    private fun latin(token: Token): String {
        if (token.partOfSpeechLevel1 == "助詞") when (token.surface) {
            "は" -> return "wa"
            "へ" -> return "e"
        }
        return kana(token.reading?.takeIf { it.isNotEmpty() && it != "*" } ?: token.surface)
    }

    private fun kana(text: String): String {
        val letters = text.map { if (it in '\u3041'..'\u3096') it + 0x60 else it }.joinToString("")
        val out = StringBuilder()
        var i = 0
        var double = false
        while (i < letters.length) {
            if (letters[i] == 'ッ') {
                double = true
                i++
                continue
            }
            val pair = letters.substring(i, minOf(i + 2, letters.length)).takeIf { it.length == 2 && it in KanaLetters }
            val sound = if (pair != null) KanaLetters.getValue(pair) else KanaLetters[letters[i].toString()] ?: Marks[letters[i]] ?: letters[i].toString()
            if (double && sound.isNotEmpty()) out.append(if (sound.startsWith("ch")) 't' else sound.first())
            double = false
            out.append(sound)
            i += pair?.length ?: 1
        }
        return out.toString().lowercase()
    }

    private val Marks = mapOf(
        '、' to ",", '。' to ".", '，' to ",", '！' to "!", '？' to "?", '（' to "(", '）' to ")", '　' to " ", '・' to " ", '「' to "\"", '」' to "\"",
    )

    // --- Korean ----------------------------------------------------------------------------------

    private fun korean(text: String): String {
        val out = StringBuilder()
        var last: String? = null
        for (c in text) {
            if (c !in Hangul) {
                last?.let { out.append(HangulLast[it]) }
                last = null
                out.append(c)
                continue
            }
            val at = c.code - 0xAC00
            val first = (0x1100 + at / 588).toChar().toString()
            val middle = (0x1161 + at % 588 / 28).toChar().toString()
            val blended = last?.let { HangulLast[it + first] }
            // Blended sounds already contain this syllable's first consonant.
            if (blended != null) out.append(blended) else {
                last?.let { out.append(HangulLast[it]) }
                out.append(HangulFirst[first])
            }
            out.append(HangulMiddle[middle])
            last = (at % 28).takeIf { it > 0 }?.let { (0x11A7 + it).toChar().toString() }
        }
        last?.let { out.append(HangulLast[it]) }
        return out.toString()
    }

    // --- Chinese ---------------------------------------------------------------------------------

    private fun chinese(text: String): String {
        val out = StringBuilder()
        for (c in text) {
            if (c in Han) {
                if (out.isNotEmpty() && out.last() !in " (\"") out.append(' ')
                out.append(Pinyin.toPinyin(c).lowercase()).append(' ')
            } else {
                val mark = Marks[c] ?: c.toString()
                if (mark in ",.!?)") while (out.isNotEmpty() && out.last() == ' ') out.setLength(out.length - 1)
                out.append(mark)
                if (mark in ",.!?") out.append(' ')
            }
        }
        return out.toString()
    }

    // --- Hindi and Punjabi -----------------------------------------------------------------------

    /** A consonant with the vowel after it. [vowel] is null for the "a" that isn't written. */
    private class Syllable(val sound: String, var vowel: String? = null, var silent: Boolean = false, var nasal: Boolean = false) {
        /** Ends in a consonant: one without a vowel, or an n that is said in full and not through the nose. */
        var closed = silent
    }

    private val IndicWord = Regex("""[\u0900-\u0963\u0971-\u097F\u0A01-\u0A65\u0A70-\u0A75]+""")

    private fun indic(text: String): String {
        val words = IndicWord.replace(Normalizer.normalize(text, Normalizer.Form.NFD)) { word(it.value) }
        return words.map {
            when (it) {
                in '०'..'९' -> '0' + (it - '०')
                in '੦'..'੯' -> '0' + (it - '੦')
                '।', '॥' -> '.'
                else -> it
            }
        }.joinToString("")
    }

    private fun word(word: String): String {
        IndicWords[word]?.let { return it }
        val parts = ArrayList<Syllable>()
        var double = false
        for (i in word.indices) {
            val c = word[i]
            val consonant = IndicConsonants[c]
            val last = parts.lastOrNull()
            when {
                consonant != null -> {
                    val dotted = word.getOrNull(i + 1) == '\u093C' || word.getOrNull(i + 1) == '\u0A3C'
                    val sound = if (dotted) DottedConsonants[c] ?: consonant else consonant
                    // "gy" is how the two letters are said together.
                    if (c == '\u091E' && last?.silent == true && last.sound == "j") parts[parts.lastIndex] = Syllable("gy")
                    else parts += Syllable(if (double) "${sound.first()}$sound" else sound)
                    double = false
                }
                c in IndicVowels -> parts += Syllable("", IndicVowels.getValue(c))
                c in IndicSigns -> last?.vowel = IndicSigns.getValue(c)
                c == '\u094D' || c == '\u0A4D' -> last?.apply { silent = true; closed = true }
                c in Nasals -> last?.apply { nasal = true; closed = c != '\u0901' }
                c == '\u0A71' -> double = true
                c == '\u0903' -> parts += Syllable("h", silent = true)
            }
        }
        // The unwritten "a" is not said at the end of a word, nor between two syllables that have a vowel.
        for (i in parts.indices.reversed()) {
            val part = parts[i]
            if (part.vowel != null || part.silent || part.nasal || i == 0) continue
            val next = parts.getOrNull(i + 1)
            val before = parts[i - 1]
            if (next == null || (!before.closed && next.sound.isNotEmpty() && !next.silent)) part.silent = true
        }
        val out = StringBuilder()
        parts.forEachIndexed { i, part ->
            out.append(part.sound)
            val end = i == parts.lastIndex
            if (!part.silent) out.append(
                when (val vowel = part.vowel ?: "a") {
                    "aa" -> if (end && !part.nasal) "a" else vowel
                    "ee" -> if (end || parts[i + 1].sound.isEmpty()) "i" else vowel
                    "oo" -> if (end && !part.nasal) "u" else vowel
                    else -> vowel
                },
            )
            if (part.nasal) out.append(if (parts.getOrNull(i + 1)?.sound?.firstOrNull() in setOf('p', 'b', 'm')) 'm' else 'n')
        }
        return out.toString()
    }

    /** Words everyone spells differently from how they are written. */
    private val IndicWords = mapOf("में" to "mein", "ॐ" to "Om", "ੴ" to "Ek Onkar")
    private val Nasals = setOf('\u0902', '\u0901', '\u0A01', '\u0A02', '\u0A70')

    private val IndicConsonants = mapOf(
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "ng", 'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "ny",
        'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n", 'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
        'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m", 'य' to "y", 'र' to "r", 'ल' to "l", 'ळ' to "l", 'व' to "v",
        'श' to "sh", 'ष' to "sh", 'स' to "s", 'ह' to "h",
        'ਕ' to "k", 'ਖ' to "kh", 'ਗ' to "g", 'ਘ' to "gh", 'ਙ' to "ng", 'ਚ' to "ch", 'ਛ' to "chh", 'ਜ' to "j", 'ਝ' to "jh", 'ਞ' to "ny",
        'ਟ' to "t", 'ਠ' to "th", 'ਡ' to "d", 'ਢ' to "dh", 'ਣ' to "n", 'ਤ' to "t", 'ਥ' to "th", 'ਦ' to "d", 'ਧ' to "dh", 'ਨ' to "n",
        'ਪ' to "p", 'ਫ' to "ph", 'ਬ' to "b", 'ਭ' to "bh", 'ਮ' to "m", 'ਯ' to "y", 'ਰ' to "r", 'ਲ' to "l", 'ਵ' to "v", 'ੜ' to "r", 'ਸ' to "s", 'ਹ' to "h",
    )

    /** Letters with a dot below. */
    private val DottedConsonants = mapOf(
        'क' to "q", 'ख' to "kh", 'ग' to "g", 'ज' to "z", 'ड' to "d", 'ढ' to "dh", 'फ' to "f",
        'ਸ' to "sh", 'ਖ' to "kh", 'ਗ' to "g", 'ਜ' to "z", 'ਫ' to "f",
    )
    private val IndicVowels = mapOf(
        'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "ee", 'उ' to "u", 'ऊ' to "oo", 'ऋ' to "ri", 'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au", 'ऑ' to "o", 'ऍ' to "e",
        'ਅ' to "a", 'ਆ' to "aa", 'ਇ' to "i", 'ਈ' to "ee", 'ਉ' to "u", 'ਊ' to "oo", 'ਏ' to "e", 'ਐ' to "ai", 'ਓ' to "o", 'ਔ' to "au",
    )

    /** Vowels attached to a consonant. Written as codes, because alone they would merge with the quote before them. */
    private val IndicSigns = mapOf(
        '\u093E' to "aa", '\u093F' to "i", '\u0940' to "ee", '\u0941' to "u", '\u0942' to "oo", '\u0943' to "ri", '\u0945' to "e", '\u0947' to "e", '\u0948' to "ai",
        '\u0949' to "o", '\u094B' to "o", '\u094C' to "au",
        '\u0A3E' to "aa", '\u0A3F' to "i", '\u0A40' to "ee", '\u0A41' to "u", '\u0A42' to "oo", '\u0A47' to "e", '\u0A48' to "ai", '\u0A4B' to "o", '\u0A4C' to "au",
    )

    // --- Cyrillic --------------------------------------------------------------------------------

    private fun language(text: String): Cyrillic? {
        val letters = text.filterTo(StringBuilder()) { it in CyrillicRange }.toSet()
        return if (letters.isEmpty()) null else CyrillicLanguages.firstOrNull { language -> letters.all { it in language.letters } }
    }

    private fun cyrillic(text: String, language: Cyrillic): String {
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            val three = text.substring(i, minOf(i + 3, text.length))
            // "его" and "ого" are said with a v, but only at the end of a word.
            if (language.name == "Russian" && text.getOrNull(i - 1)?.isLetter() == true && three in language.own && text.getOrNull(i + 3)?.isLetter() != true) {
                out.append(language.own[three])
                i += 3
                continue
            }
            val c = text[i]
            val before = text.getOrNull(i - 1)?.takeIf { it.isLetter() }
            out.append(
                when {
                    // Standing alone it is the word for "his".
                    three.lowercase() == "его" && before == null && text.getOrNull(i + 3)?.isLetter() != true && language.name == "Russian" ->
                        (if (c == 'е') "yevo" else "Yevo").also { i += 2 }
                    c in "еЕ" && before == null && language.name in setOf("Russian", "Belarusian") -> if (c == 'е') "ye" else "Ye"
                    c in "юяЮЯ" && language.name == "Ukrainian" && before != null && before !in "АаЕеЄєИиІіЇїОоУуЮюЯяЫыЭэ" ->
                        (if (c.isUpperCase()) "I" else "i") + if (c in "юЮ") "u" else "a"
                    else -> language.own[c.toString()] ?: CyrillicLetters[c.toString()] ?: c.toString()
                },
            )
            i++
        }
        return out.toString()
    }
}

private val Word = Regex("""\S+""")

/**
 * The same line in other letters. Word timing is kept: word for word where both have as many words,
 * and otherwise spread over the time the line is sung.
 */
fun LyricLine.rewritten(text: String): LyricLine {
    if (words.isEmpty()) return copy(text = text)
    val old = Word.findAll(this.text).map { it.range }.toList()
    val new = Word.findAll(text).map { it.range }.toList()
    if (new.isEmpty()) return copy(text = text, words = emptyList())
    if (old.size == new.size) {
        fun place(at: Int, word: Int): Int {
            val (a, b) = old[word] to new[word]
            return b.first + (at - a.first) * (b.last + 1 - b.first) / (a.last + 1 - a.first)
        }
        val moved = words.mapNotNull { w ->
            val first = old.indexOfFirst { w.start in it }
            val last = old.indexOfFirst { w.end - 1 in it }
            if (first < 0 || last < 0) null else w.copy(start = place(w.start, first), end = place(w.end, last))
        }.filter { it.end > it.start }
        if (moved.isNotEmpty()) return copy(text = text, words = moved)
    }
    val from = words.first().fromMs
    val length = words.last().toMs - from
    val letters = new.sumOf { it.last + 1 - it.first }
    var done = 0
    return copy(text = text, words = new.map { word ->
        val start = done
        done += word.last + 1 - word.first
        LyricWord(word.first, word.last + 1, from + length * start / letters, from + length * done / letters)
    })
}
