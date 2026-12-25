package hyro.music.bish4l.ui.component

import hyro.music.bish4l.ui.theme.appFontFamily
import androidx.compose.ui.platform.LocalFontFamilyResolver
import android.graphics.BlurMaskFilter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hyro.music.bish4l.LocalPlayerConnection
import hyro.music.bish4l.constants.AppleMusicLyricsBlurKey
import hyro.music.bish4l.constants.LyricsRomanizeAsMainKey
import hyro.music.bish4l.lyrics.LyricsEntry
import hyro.music.bish4l.ui.screens.settings.LyricsPosition
import hyro.music.bish4l.ui.utils.LocalPerformanceProfile
import hyro.music.bish4l.utils.rememberPreference
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

data class HyphenGroupWord(
    val pos: Int,
    val groupSize: Int,
    val isLast: Boolean,
    val groupStartMs: Long,
    val groupEndMs: Long
)


private data class MetroWordTimestamp(
    val text: String,
    val startTime: Double,
    val endTime: Double,
    val hasTrailingSpace: Boolean
)




fun String.containsComplexScript(): Boolean {
    for (char in this) {
        val directionality = Character.getDirectionality(char)
        if (directionality == Character.DIRECTIONALITY_RIGHT_TO_LEFT ||
            directionality == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC) {
            return true
        }
        
        val block = Character.UnicodeBlock.of(char)
        if (block == Character.UnicodeBlock.DEVANAGARI ||
            block == Character.UnicodeBlock.BENGALI ||
            block == Character.UnicodeBlock.GURMUKHI ||
            block == Character.UnicodeBlock.GUJARATI ||
            block == Character.UnicodeBlock.ORIYA ||
            block == Character.UnicodeBlock.TAMIL ||
            block == Character.UnicodeBlock.TELUGU ||
            block == Character.UnicodeBlock.KANNADA ||
            block == Character.UnicodeBlock.MALAYALAM ||
            block == Character.UnicodeBlock.SINHALA ||
            block == Character.UnicodeBlock.THAI ||
            block == Character.UnicodeBlock.LAO ||
            block == Character.UnicodeBlock.TIBETAN ||
            block == Character.UnicodeBlock.MYANMAR ||
            block == Character.UnicodeBlock.KHMER) {
            return true
        }
    }
    return false
}

@Composable
fun MetroLyricsLine(
    entry: LyricsEntry,
    nextEntryTime: Long?,
    effectivePlaybackPosition: () -> Long = { 0L },
    lyricsOffset: Long = 0L,
    isSynced: Boolean,
    isActive: Boolean,
    distanceFromCurrent: Int,
    lyricsTextPosition: LyricsPosition,
    textColor: Color,
    showRomanized: Boolean,
    showTranslated: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    isSelected: Boolean,
    isSelectionModeActive: Boolean,
    isAutoScrollActive: Boolean,
    expressiveAccent: Color,
    lyricsTextSize: Float = 36f,
    lyricsLineSpacing: Float = 1.3f,
    pullTranslationY: () -> Float = { 0f },
    pullAlpha: () -> Float = { 1f },
    modifier: Modifier = Modifier
) {
    val perfProfile = LocalPerformanceProfile.current
    val (appleMusicLyricsBlur) = rememberPreference(AppleMusicLyricsBlurKey, true)
    val (romanizeAsMain) = rememberPreference(LyricsRomanizeAsMainKey, false)
    
    val romanizedTextState by entry.romanizedTextFlow.collectAsState()
    val isRomanizedAvailable = romanizedTextState != null
    
    val mainTextRaw = if (showRomanized && romanizeAsMain && isRomanizedAvailable) romanizedTextState else entry.text
    val subTextRaw = if (showRomanized && romanizeAsMain && isRomanizedAvailable) entry.text else if (showRomanized) romanizedTextState else null
    
    val mainText = if (entry.isBackground) mainTextRaw?.removePrefix("(")?.removeSuffix(")") ?: "" else mainTextRaw ?: ""
    val subText = if (entry.isBackground) subTextRaw?.removePrefix("(")?.removeSuffix(")") else subTextRaw
    
    val targetBlur = if (!appleMusicLyricsBlur || !perfProfile.allowBlurEffects || !isAutoScrollActive || isActive || !isSynced || isSelectionModeActive || distanceFromCurrent > 2) {
        0f
    } else {
        0f
    }

    val animatedBlur by animateFloatAsState(
        targetValue = targetBlur,
        animationSpec = tween(durationMillis = 500), label = "blur"
    )

    val focusedAlpha = if (entry.isBackground) 0.5f else 0.3f
    val activeAlpha = 1f
    
    val targetAlpha = when {
        !isSynced || (isSelectionModeActive && isSelected) -> 1f
        entry.isBackground || isActive -> activeAlpha
        isAutoScrollActive && distanceFromCurrent >= 0 -> {
            when (distanceFromCurrent) {
                0 -> focusedAlpha
                1, 2 -> 0.2f
                3 -> 0.15f
                4 -> 0.1f
                else -> 0.08f
            }
        }
        else -> 0.2f
    }

    val animatedAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = 300),
        label = "lineAlpha"
    )

    val itemModifier = modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .combinedClickable(
            enabled = true,
            onClick = onClick,
            onLongClick = onLongClick
        )
        .background(
            if (isSelected && isSelectionModeActive)
                MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
            else Color.Transparent
        )
        .padding(horizontal = 24.dp, vertical = (8 * lyricsLineSpacing).dp)
        .then(if (animatedBlur > 0.01f && perfProfile.allowBlurEffects) Modifier.blur((animatedBlur * perfProfile.blurRadiusScale).dp) else Modifier)
        .graphicsLayer {
            translationY = pullTranslationY()
            alpha = pullAlpha()
        }

    val agentAlignment = when {
        entry.isBackground -> Alignment.CenterHorizontally
        entry.agent == "v1" -> Alignment.Start
        entry.agent == "v2" -> Alignment.End
        entry.agent == "v1000" -> Alignment.CenterHorizontally
        else -> when (lyricsTextPosition) {
            LyricsPosition.LEFT -> Alignment.Start
            LyricsPosition.CENTER -> Alignment.CenterHorizontally
            LyricsPosition.RIGHT -> Alignment.End
        }
    }

    val agentTextAlign = when {
        entry.isBackground -> TextAlign.Center
        entry.agent == "v1" -> TextAlign.Left
        entry.agent == "v2" -> TextAlign.Right
        entry.agent == "v1000" -> TextAlign.Center
        else -> when (lyricsTextPosition) {
            LyricsPosition.LEFT -> TextAlign.Left
            LyricsPosition.CENTER -> TextAlign.Center
            LyricsPosition.RIGHT -> TextAlign.Right
        }
    }

    val fontFamily = appFontFamily
    val lyricStyle = remember(lyricsTextSize, lyricsLineSpacing, agentTextAlign, entry.isBackground, fontFamily) {
        TextStyle(
        fontFamily = fontFamily,
        fontSize = lyricsTextSize.sp,
        fontWeight = FontWeight.Bold,
        fontStyle = if (entry.isBackground) FontStyle.Italic else FontStyle.Normal,
        lineHeight = (lyricsTextSize * lyricsLineSpacing).sp,
        letterSpacing = (-0.5).sp,
        textAlign = agentTextAlign,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.Both
        )
    )}


    Column(
        modifier = itemModifier,
        horizontalAlignment = agentAlignment
    ) {
        val wordList = entry.words
        val effectiveWords: List<MetroWordTimestamp> = remember(wordList, showRomanized, romanizeAsMain, isRomanizedAvailable, mainText, entry.text, entry.time) {
            if (wordList != null && wordList.isNotEmpty() && (!showRomanized || !romanizeAsMain || !isRomanizedAvailable || mainText == entry.text)) {
                val spaces = hyro.music.bish4l.lyrics.LyricsUtils.computeTrailingSpaces(wordList, mainText)
                wordList.mapIndexed { idx, word ->
                    MetroWordTimestamp(
                        text = word.text,
                        startTime = word.startTime,
                        endTime = word.endTime,
                        hasTrailingSpace = spaces.getOrElse(idx) { false }
                    )
                }
            } else {
                val words = mainText.split(Regex("\\s+")).filter { it.isNotBlank() }
                val wordDurationSec = 0.18
                val wordStaggerSec = 0.03
                val startTimeSec = entry.time / 1000.0
                words.mapIndexed { idx, wordText ->
                    MetroWordTimestamp(
                        text = wordText,
                        startTime = startTimeSec + (idx * wordStaggerSec),
                        endTime = startTimeSec + (idx * wordStaggerSec) + wordDurationSec,
                        hasTrailingSpace = idx < words.size - 1
                    )
                }
            }
        }

        val baseLineColor = if (entry.isBackground) expressiveAccent.copy(alpha = focusedAlpha) else expressiveAccent
        
        if (isSynced && effectiveWords.isNotEmpty() && (isActive || distanceFromCurrent <= 3) && mainText.isNotEmpty()) {
            WordLevelCanvasLyrics(
                mainText = mainText,
                words = effectiveWords,
                isActiveLine = isActive,
                effectivePlaybackPosition = effectivePlaybackPosition,
                lyricsOffset = lyricsOffset,
                lyricStyle = lyricStyle,
                lineColor = if (isActive && !entry.isBackground) expressiveAccent.copy(alpha = 1f) else baseLineColor,
                expressiveAccent = expressiveAccent,
                isBackground = entry.isBackground,
                focusedAlpha = focusedAlpha,
                alignment = agentTextAlign
            )
        } else {
            Text(
                text = mainText,
                style = lyricStyle.copy(color = if (isActive && !entry.isBackground) expressiveAccent else baseLineColor),
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (subText != null) {
            Text(
                text = subText,
                fontSize = 18.sp,
                color = baseLineColor.copy(alpha = 0.6f),
                textAlign = agentTextAlign,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 2.dp).fillMaxWidth(),
                lineHeight = (18 * lyricsLineSpacing.coerceAtMost(1.3f)).sp
            )
        }

        if (showTranslated) {
            val translatedText by entry.translatedTextFlow.collectAsState()
            translatedText?.let { translated ->
                Text(
                    text = translated,
                    fontSize = 16.sp,
                    color = expressiveAccent.copy(alpha = 0.8f),
                    textAlign = agentTextAlign,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(top = 4.dp).fillMaxWidth(),
                    lineHeight = (16 * lyricsLineSpacing.coerceAtMost(1.3f)).sp
                )
            }
        }
    }
}

@Composable
private fun WordLevelCanvasLyrics(
    mainText: String,
    words: List<MetroWordTimestamp>,
    isActiveLine: Boolean,
    effectivePlaybackPosition: () -> Long = { 0L },
    lyricsOffset: Long = 0L,
    lyricStyle: TextStyle,
    lineColor: Color,
    expressiveAccent: Color,
    isBackground: Boolean,
    focusedAlpha: Float,
    alignment: TextAlign
) {
    val perfProfile = LocalPerformanceProfile.current
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    // The glow is drawn under the letters, so it needs the very same font.
    val fontResolver = LocalFontFamilyResolver.current
    val boldTypeface = remember(fontResolver, lyricStyle.fontFamily) {
        fontResolver.resolve(lyricStyle.fontFamily, FontWeight.Bold).value as android.graphics.Typeface
    }
    val glowPaint = remember(boldTypeface) {
        android.graphics.Paint().apply {
            isAntiAlias = true
            typeface = boldTypeface
        }
    }

    val playerConnection = LocalPlayerConnection.current
    val isPlaying by playerConnection?.isPlaying?.collectAsState() ?: remember { mutableStateOf(false) }

    var smoothPosition by remember { mutableLongStateOf(effectivePlaybackPosition() + lyricsOffset) }

    LaunchedEffect(isActiveLine, isPlaying, lyricsOffset, playerConnection) {
        if (isActiveLine && playerConnection != null) {
            var lastPlayerPos = playerConnection.songTime()
            var lastUpdateTime = System.currentTimeMillis()
            smoothPosition = lastPlayerPos + lyricsOffset

            if (isPlaying) {
                while (isActive) {
                    withFrameMillis {
                        val now = System.currentTimeMillis()
                        val playerPos = playerConnection.songTime()
                        if (playerPos != lastPlayerPos) {
                            lastPlayerPos = playerPos
                            lastUpdateTime = now
                        }
                        val elapsed = now - lastUpdateTime
                        smoothPosition = lastPlayerPos + lyricsOffset + elapsed
                    }
                }
            } else {
                snapshotFlow { effectivePlaybackPosition() }.collect { pos ->
                    smoothPosition = pos
                }
            }
        }
    }

    LaunchedEffect(isActiveLine) {
        if (!isActiveLine) {
            smoothPosition = effectivePlaybackPosition()
        }
    }

    val (effectiveWords, effectiveToOriginalIdx) = remember(words, isBackground) {
        words.flatMapIndexed { originalIdx, word ->
            val shouldSplit = word.text.contains('-') && word.text.length > 1 &&
                (!word.hasTrailingSpace || words.size == 1)
            if (shouldSplit) {
                val segments = mutableListOf<String>()
                var start = 0
                for (i in 0 until word.text.length) {
                    if (word.text[i] == '-') {
                        segments.add(word.text.substring(start, i + 1))
                        start = i + 1
                    }
                }
                if (start < word.text.length) {
                    segments.add(word.text.substring(start))
                }

                if (segments.size > 1) {
                    val totalDuration = word.endTime - word.startTime
                    val segmentDuration = totalDuration / segments.size
                    segments.mapIndexed { index, segmentText ->
                        MetroWordTimestamp(
                            text = segmentText,
                            startTime = word.startTime + index * segmentDuration,
                            endTime = word.startTime + (index + 1) * segmentDuration,
                            hasTrailingSpace = if (index == segments.size - 1) word.hasTrailingSpace else false
                        ) to originalIdx
                    }
                } else listOf(word to originalIdx)
            } else listOf(word to originalIdx)
        }.let { data -> data.map { it.first } to data.map { it.second } }
    }

    val charToWordData = remember(mainText, effectiveWords, isBackground) {
        val wordIdxMap = IntArray(mainText.length) { -1 }
        val charInWordMap = IntArray(mainText.length) { 0 }
        val wordLenMap = IntArray(mainText.length) { 1 }
        var currentPos = 0
        effectiveWords.forEachIndexed { wordIdx, word ->
            val rawWordText = word.text.let { 
                if (isBackground) {
                    var t = it
                    if (wordIdx == 0) t = t.removePrefix("(")
                    if (wordIdx == effectiveWords.size - 1) t = t.removeSuffix(")")
                    t
                } else it
            }
            val indexInMain = mainText.indexOf(rawWordText, currentPos)
            if (indexInMain != -1) {
                for (i in 0 until rawWordText.length) {
                    val pos = indexInMain + i
                    wordIdxMap[pos] = wordIdx
                    charInWordMap[pos] = i
                    wordLenMap[pos] = rawWordText.length
                }
                if (indexInMain + rawWordText.length < mainText.length && mainText[indexInMain + rawWordText.length] == ' ') {
                    val pos = indexInMain + rawWordText.length
                    if (pos < mainText.length) {
                        wordIdxMap[pos] = wordIdx
                        charInWordMap[pos] = rawWordText.length
                        wordLenMap[pos] = rawWordText.length + 1
                    }
                }
                currentPos = indexInMain + rawWordText.length
            }
        }
        Triple(wordIdxMap, charInWordMap, wordLenMap)
    }

    val hyphenGroupData = remember(effectiveWords) {
        val map = mutableMapOf<Int, HyphenGroupWord>()
        var currentGroup = mutableListOf<Int>()
        effectiveWords.forEachIndexed { wordIdx, word ->
            currentGroup.add(wordIdx)
            if (!word.text.endsWith("-")) {
                if (currentGroup.size > 1) {
                    val groupSize = currentGroup.size
                    val groupStartMs = (effectiveWords[currentGroup.first()].startTime * 1000).toLong()
                    val groupEndMs = (word.endTime * 1000).toLong()
                    currentGroup.forEachIndexed { pos, idx ->
                        map[idx] = HyphenGroupWord(pos, groupSize, pos == groupSize - 1, groupStartMs, groupEndMs)
                    }
                }
                currentGroup = mutableListOf()
            }
        }
        map
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val maxWidthPx = constraints.maxWidth
        val layoutResult = remember(mainText, maxWidthPx, lyricStyle) {
            textMeasurer.measure(
                text = mainText,
                style = lyricStyle,
                constraints = Constraints(minWidth = maxWidthPx, maxWidth = maxWidthPx),
                softWrap = true
            )
        }
        
        val letterLayouts = remember(mainText, lyricStyle) {
            mainText.map { textMeasurer.measure(it.toString(), lyricStyle) }
        }
        
        val useSafeRendering = remember(mainText) { mainText.containsComplexScript() }
        val wordSungFactors = remember(effectiveWords.size) { FloatArray(effectiveWords.size) }
        val wordIsSungArr = remember(effectiveWords.size) { BooleanArray(effectiveWords.size) }
        val wordWobblesBuf = remember(words.size) { FloatArray(words.size) }
        val lineCurrentPushesBuf = remember(layoutResult.lineCount) { FloatArray(layoutResult.lineCount) }
        val lineTotalPushesBuf = remember(layoutResult.lineCount) { FloatArray(layoutResult.lineCount) }

        val gradientSteps = perfProfile.lyricsGradientSteps
        val allowGlow = perfProfile.allowWordGlowShadow
        val allowWave = isPlaying && perfProfile.allowLiveShaders

        Canvas(modifier = Modifier
            .fillMaxWidth()
            .height(with(density) { layoutResult.size.height.toDp() })
            .graphicsLayer(clip = false)
        ) {
            if (mainText.isEmpty()) return@Canvas
            if (!isActiveLine) {
                drawText(layoutResult, color = lineColor)
            } else {
                val frameWallTime = if (allowWave) System.currentTimeMillis() else 0L
                val (wordIdxMap, charInWordMap, wordLenMap) = charToWordData
                for (wIdx in effectiveWords.indices) {
                    val word = effectiveWords[wIdx]
                    val wStartMs = (word.startTime * 1000).toLong()
                    val wEndMs = (word.endTime * 1000).toLong()
                    val isWordSung = smoothPosition > wEndMs
                    val isWordActive = smoothPosition in wStartMs..wEndMs
                    wordIsSungArr[wIdx] = isWordSung
                    wordSungFactors[wIdx] = if (isWordSung) 1f
                        else if (isWordActive) ((smoothPosition - wStartMs).toFloat() / (wEndMs - wStartMs).coerceAtLeast(1)).coerceIn(0f, 1f)
                        else 0f
                }
                for (wIdx in words.indices) {
                    val startMs = (words[wIdx].startTime * 1000).toLong()
                    val timeSinceStart = (smoothPosition - startMs).toFloat()
                    wordWobblesBuf[wIdx] = if (timeSinceStart in 0f..750f) {
                        if (timeSinceStart < 125f) timeSinceStart / 125f
                        else (1f - (timeSinceStart - 125f) / 625f).coerceAtLeast(0f)
                    } else 0f
                }
                lineCurrentPushesBuf.fill(0f)
                lineTotalPushesBuf.fill(0f)

                if (useSafeRendering) {
                    val wordWobblesCS = wordWobblesBuf
                    val lineCurrentPushesCS = lineCurrentPushesBuf
                    val lineTotalPushesCS = lineTotalPushesBuf

                    
                    for (i in mainText.indices) {
                        val lineIdx = layoutResult.getLineForOffset(i)
                        val wordIdx = wordIdxMap[i]
                        val originalWordIdx = if (wordIdx != -1) effectiveToOriginalIdx[wordIdx] else -1
                        val sungFactor = if (wordIdx != -1) wordSungFactors[wordIdx] else 0f
                        val wordItem = if (wordIdx != -1) effectiveWords[wordIdx] else null
                        val isWordSung = if (wordIdx != -1) wordIsSungArr[wordIdx] else false
                        val wobble = if (originalWordIdx != -1) wordWobblesCS[originalWordIdx] else 0f
                        var crescendoDeltaX = 0f
                        val groupWord = if (wordIdx != -1) hyphenGroupData[wordIdx] else null
                        if (groupWord != null) {
                            val p = sungFactor
                            val pOut = ((smoothPosition - groupWord.groupEndMs).toFloat() / 600f).coerceIn(0f, 1f)
                            val peakScale = 0.06f; val decay = 2.5f; val freq = 10.0f; val bsps = 0.012f
                            crescendoDeltaX = when {
                                pOut > 0f       -> (groupWord.pos * bsps + peakScale) * exp(-decay * pOut) * cos(freq * pOut * PI.toFloat()) * (1f - pOut)
                                groupWord.isLast -> groupWord.pos * bsps + peakScale * (1f - exp(-decay * p) * cos(freq * p * PI.toFloat()) * (1f - p))
                                else             -> groupWord.pos * bsps + (if (p > 0f) 0.02f * (1f - p) else 0f)
                            }
                        }
                        val charLp = if (wordItem != null) {
                            val sMs = wordItem.startTime * 1000
                            val dur = (wordItem.endTime * 1000 - sMs).coerceAtLeast(100.0)
                            ((((smoothPosition.toDouble() - sMs) / dur) - charInWordMap[i].toDouble() / wordLenMap[i].toDouble()) * wordLenMap[i].toDouble()).coerceIn(0.0, 1.0).toFloat()
                        } else 0f
                        val nudgeScale = if (wordItem != null && !isWordSung && sungFactor > 0f) 0.038f * sin(charLp * PI.toFloat()) * exp(-3f * charLp) else 0f
                        val charScaleX = 1f + (wobble * 0.025f) + crescendoDeltaX + (nudgeScale * 0.3f)
                        lineTotalPushesCS[lineIdx] += layoutResult.getBoundingBox(i).width * (charScaleX - 1f)
                    }

                    
                    for (i in mainText.indices) {
                        val lineIdx    = layoutResult.getLineForOffset(i)
                        val charBounds = layoutResult.getBoundingBox(i)
                        val wordIdx    = wordIdxMap[i]
                        val originalWordIdx = if (wordIdx != -1) effectiveToOriginalIdx[wordIdx] else -1

                        val alignShift = when (alignment) {
                            TextAlign.Center -> -lineTotalPushesCS[lineIdx] / 2f
                            TextAlign.Right  -> -lineTotalPushesCS[lineIdx]
                            else             -> 0f
                        }

                        val sungFactor = if (wordIdx != -1) wordSungFactors[wordIdx] else 0f
                        val wordItem = if (wordIdx != -1) effectiveWords[wordIdx] else null
                        val isWordSung = if (wordIdx != -1) wordIsSungArr[wordIdx] else false
                        val wobble  = if (originalWordIdx != -1) wordWobblesCS[originalWordIdx] else 0f
                        val wobbleX = wobble * 0.025f
                        val wobbleY = wobble * 0.015f

                        val charLp = if (wordItem != null) {
                            val sMs = wordItem.startTime * 1000
                            val dur = (wordItem.endTime * 1000 - sMs).coerceAtLeast(100.0)
                            ((((smoothPosition.toDouble() - sMs) / dur) - charInWordMap[i].toDouble() / wordLenMap[i].toDouble()) * wordLenMap[i].toDouble()).coerceIn(0.0, 1.0).toFloat()
                        } else 0f

                        var crescendoDeltaX = 0f
                        var crescendoDeltaY = 0f
                        val groupWord = if (wordIdx != -1) hyphenGroupData[wordIdx] else null
                        if (groupWord != null) {
                            val p = sungFactor
                            val pOut = ((smoothPosition - groupWord.groupEndMs).toFloat() / 600f).coerceIn(0f, 1f)
                            val peakScale = 0.06f; val decay = 3.5f; val freq = 5.0f; val bsps = 0.012f
                            when {
                                pOut > 0f -> {
                                    val spring = (groupWord.pos * bsps + peakScale) * exp(-decay * pOut) * cos(freq * pOut * PI.toFloat()) * (1f - pOut)
                                    crescendoDeltaX = spring; crescendoDeltaY = spring
                                }
                                groupWord.isLast -> {
                                    val v = groupWord.pos * bsps + peakScale * (1f - exp(-decay * p) * cos(freq * p * PI.toFloat()) * (1f - p))
                                    crescendoDeltaX = v; crescendoDeltaY = v
                                }
                                else -> {
                                    val v = groupWord.pos * bsps + (if (p > 0f) 0.02f * (1f - p) else 0f)
                                    crescendoDeltaX = v; crescendoDeltaY = v
                                }
                            }
                        }

                        val nudgeScale = if (wordItem != null && !isWordSung && sungFactor > 0f) 0.038f * sin(charLp * PI.toFloat()) * exp(-3f * charLp) else 0f
                        val charScaleX = 1f + wobbleX + crescendoDeltaX + nudgeScale * 0.3f
                        val charScaleY = 1f + wobbleY + crescendoDeltaY + nudgeScale

                        
                        
                        val layoutOffset = Offset(-charBounds.left, -charBounds.top)

                        withTransform({
                            var waveOffset = 0f
                            if (allowWave && groupWord != null) {
                                val timeInGroup    = (smoothPosition - groupWord.groupStartMs).toFloat()
                                val timeToGroupEnd = (groupWord.groupEndMs - smoothPosition).toFloat()
                                val waveFade = (timeInGroup / 200f).coerceIn(0f, 1f) * (timeToGroupEnd / 200f).coerceIn(0f, 1f)
                                if (waveFade > 0.01f) {
                                    waveOffset = sin(frameWallTime * 0.006f + i * 0.4f) * 3.24f * waveFade
                                }
                            }
                            translate(left = alignShift + lineCurrentPushesCS[lineIdx] + charBounds.left, top = charBounds.top + waveOffset)
                            if (wordIdx != -1) {
                                scale(charScaleX, charScaleY, pivot = Offset(charBounds.width / 2f, charBounds.height))
                            }
                        }) {
                            val baseAlpha = if (isWordSung || charLp > 0.99f) 1f else (focusedAlpha + (1f - focusedAlpha) * sungFactor)
                            
                            clipRect(left = 0f, top = 0f, right = charBounds.width, bottom = charBounds.height) {
                                drawText(layoutResult, topLeft = layoutOffset,
                                    color = expressiveAccent.copy(alpha = if (wordIdx == -1) focusedAlpha else baseAlpha))
                            }
                            
                            if (!isWordSung && charLp > 0f && charLp < 1f) {
                                val fXL = charBounds.width * charLp
                                val eW  = (charBounds.width * 0.45f).coerceAtLeast(1f)
                                val sWL = (fXL - eW).coerceAtLeast(0f)
                                if (sWL > 0f) {
                                    clipRect(left = 0f, top = 0f, right = sWL, bottom = charBounds.height) {
                                        drawText(layoutResult, topLeft = layoutOffset, color = expressiveAccent)
                                    }
                                }
                                val stepsF = gradientSteps.toFloat()
                                for (j in 0 until gradientSteps) {
                                    val start = sWL + (j * eW / stepsF)
                                    val end   = (sWL + ((j + 1) * eW / stepsF) + 0.5f).coerceAtMost(fXL)
                                    if (end > start) {
                                        clipRect(left = start, top = 0f, right = end, bottom = charBounds.height) {
                                            drawText(layoutResult, topLeft = layoutOffset,
                                                color = expressiveAccent.copy(alpha = 1f - (j + 0.5f) / stepsF))
                                        }
                                    }
                                }
                            }
                        }
                        lineCurrentPushesCS[lineIdx] += charBounds.width * (charScaleX - 1f)
                    }
                    return@Canvas
                }


                val wordWobbles = wordWobblesBuf
                val lineCurrentPushes = lineCurrentPushesBuf
                val lineTotalPushes = lineTotalPushesBuf
                glowPaint.textSize = lyricStyle.fontSize.toPx()
                var lastGlowRadius = -1f
                var lastGlowFilter: BlurMaskFilter? = null

                for (i in mainText.indices) {
                    val lineIdx = layoutResult.getLineForOffset(i)
                    val wordIdx = wordIdxMap[i]
                    val originalWordIdx = if (wordIdx != -1) effectiveToOriginalIdx[wordIdx] else -1
                    val sungFactor = if (wordIdx != -1) wordSungFactors[wordIdx] else 0f
                    val wordItem = if (wordIdx != -1) effectiveWords[wordIdx] else null
                    val isWordSung = if (wordIdx != -1) wordIsSungArr[wordIdx] else false
                    val wobble = if (originalWordIdx != -1) wordWobbles[originalWordIdx] else 0f
                    var crescendoDeltaX = 0f
                    val groupWord = if (wordIdx != -1) hyphenGroupData[wordIdx] else null
                    if (groupWord != null) {
                        val p = sungFactor
                        val timeSinceEnd = (smoothPosition - groupWord.groupEndMs).toFloat()
                        val exitDuration = 600f
                        val pOut = (timeSinceEnd / exitDuration).coerceIn(0f, 1f)
                        val peakScale = 0.06f
                        val decay = 2.5f
                        val freq = 10.0f
                        val baseScalePerSegment = 0.012f
                        if (pOut > 0f) {
                            val baseAtEnd = groupWord.pos * baseScalePerSegment
                            val totalAtEnd = baseAtEnd + peakScale
                            crescendoDeltaX = totalAtEnd * exp(-decay * pOut) * cos(freq * pOut * PI.toFloat()) * (1f - pOut)
                        } else if (groupWord.isLast) {
                            val base = groupWord.pos * baseScalePerSegment
                            val springPart = peakScale * (1f - exp(-decay * p) * cos(freq * p * PI.toFloat()) * (1f - p))
                            crescendoDeltaX = base + springPart
                        } else {
                            val boost = if (p > 0f) 0.02f * (1f - p) else 0f
                            crescendoDeltaX = (groupWord.pos * baseScalePerSegment) + boost
                        }
                    }

                    val charLp = if (wordItem != null) {
                        val sMs = wordItem.startTime * 1000
                        val dur = (wordItem.endTime * 1000 - wordItem.startTime * 1000).coerceAtLeast(100.0)
                        val wProg = (smoothPosition.toDouble() - sMs) / dur
                        val cInW = charInWordMap[i].toDouble()
                        val wLen = wordLenMap[i].toDouble()
                        ((wProg - cInW / wLen) * wLen).coerceIn(0.0, 1.0).toFloat()
                    } else 0f

                    val nudgeScale = if (wordItem != null && !isWordSung && sungFactor > 0f) {
                        0.038f * sin(charLp * PI.toFloat()) * exp(-3f * charLp)
                    } else 0f

                    val charScaleX = 1f + (wobble * 0.025f) + crescendoDeltaX + (nudgeScale * 0.3f)
                    val charBounds = layoutResult.getBoundingBox(i)
                    lineTotalPushes[lineIdx] += charBounds.width * (charScaleX - 1f)
                }

                for (i in mainText.indices) {
                    val lineIdx = layoutResult.getLineForOffset(i)
                    val charBounds = layoutResult.getBoundingBox(i)
                    val wordIdx = wordIdxMap[i]
                    val originalWordIdx = if (wordIdx != -1) effectiveToOriginalIdx[wordIdx] else -1
                    
                    val alignShift = when(alignment) {
                        TextAlign.Center -> -lineTotalPushes[lineIdx] / 2f
                        TextAlign.Right -> -lineTotalPushes[lineIdx]
                        else -> 0f
                    }
                    
                    val sungFactor = if (wordIdx != -1) wordSungFactors[wordIdx] else 0f
                    val wordItem = if (wordIdx != -1) effectiveWords[wordIdx] else null
                    val isWordSung = if (wordIdx != -1) wordIsSungArr[wordIdx] else false
                    val wobble = if (originalWordIdx != -1) wordWobbles[originalWordIdx] else 0f
                    val wobbleX = wobble * 0.025f
                    val wobbleY = wobble * 0.015f
                    
                    val charLp = if (wordItem != null) {
                        val sMs = wordItem.startTime * 1000
                        val dur = (wordItem.endTime * 1000 - wordItem.startTime * 1000).coerceAtLeast(100.0)
                        val wProg = (smoothPosition.toDouble() - sMs) / dur
                        val cInW = charInWordMap[i].toDouble()
                        val wLen = wordLenMap[i].toDouble()
                        ((wProg - cInW / wLen) * wLen).coerceIn(0.0, 1.0).toFloat()
                    } else 0f

                    val shouldGlow = allowGlow && wordItem != null && !isWordSung && sungFactor > 0.001f

                    var crescendoDeltaX = 0f
                    var crescendoDeltaY = 0f
                    val groupWord = if (wordIdx != -1) hyphenGroupData[wordIdx] else null
                    if (groupWord != null) {
                        val p = sungFactor
                        val timeSinceEnd = (smoothPosition - groupWord.groupEndMs).toFloat()
                        val exitDuration = 600f
                        val pOut = (timeSinceEnd / exitDuration).coerceIn(0f, 1f)
                        val peakScale = 0.06f
                        val decay = 3.5f
                        val freq = 5.0f
                        val baseScalePerSegment = 0.012f
                        if (pOut > 0f) {
                            val baseAtEnd = groupWord.pos * baseScalePerSegment
                            val totalAtEnd = baseAtEnd + peakScale
                            val springOut = totalAtEnd * exp(-decay * pOut) * cos(freq * pOut * PI.toFloat()) * (1f - pOut)
                            crescendoDeltaX = springOut
                            crescendoDeltaY = springOut
                        } else if (groupWord.isLast) {
                            val base = groupWord.pos * baseScalePerSegment
                            val springPart = peakScale * (1f - exp(-decay * p) * cos(freq * p * PI.toFloat()) * (1f - p))
                            crescendoDeltaX = base + springPart
                            crescendoDeltaY = base + springPart
                        } else {
                            val boost = if (p > 0f) 0.02f * (1f - p) else 0f
                            val base = (groupWord.pos * baseScalePerSegment) + boost
                            crescendoDeltaX = base
                            crescendoDeltaY = base
                        }
                    }

                    val nudgeStrength = 0.038f
                    val nudgeScale = if (wordItem != null && !isWordSung && sungFactor > 0f) {
                        nudgeStrength * sin(charLp * PI.toFloat()) * exp(-3f * charLp)
                    } else 0f
                    
                    val charScaleX = 1f + wobbleX + crescendoDeltaX + nudgeScale * 0.3f
                    val charScaleY = 1f + wobbleY + crescendoDeltaY + nudgeScale

                    withTransform({
                        var waveOffset = 0f
                        if (allowWave && groupWord != null) {
                            val adjSmoothPos = smoothPosition
                            val timeInGroup = (adjSmoothPos - groupWord.groupStartMs).toFloat()
                            val timeToGroupEnd = (groupWord.groupEndMs - adjSmoothPos).toFloat()
                            val waveFade = (timeInGroup / 200f).coerceIn(0f, 1f) * (timeToGroupEnd / 200f).coerceIn(0f, 1f)
                            if (waveFade > 0.01f) {
                                val waveSpeed = 0.006f
                                val waveHeight = 3.24f
                                val phaseOffset = i * 0.4f
                                waveOffset = sin(frameWallTime * waveSpeed + phaseOffset) * waveHeight * waveFade
                            }
                        }

                        translate(left = alignShift + lineCurrentPushes[lineIdx] + charBounds.left, top = charBounds.top + waveOffset)
                        if (wordIdx != -1) {
                            scale(
                                charScaleX,
                                charScaleY,
                                pivot = Offset(charBounds.width / 2f, charBounds.height)
                            )
                        }
                    }) {
                        if (shouldGlow) {
                            val sMs = wordItem!!.startTime * 1000
                            val eMs = wordItem.endTime * 1000
                            val dur = eMs - sMs
                            val wordLenText = wordItem.text.length.coerceAtLeast(1)
                            val impactRatio = dur.toFloat() / wordLenText
                            val fadeFactor = (sungFactor * 5f).coerceIn(0f, 1f) * ((1f - sungFactor) * 8f).coerceIn(0f, 1f)
                            val impactFactor = (((impactRatio - 100f) / 250f).coerceIn(0f, 1f) * 0.6f + ((dur.toFloat() - 300f) / 1500f).coerceIn(0f, 1f) * 0.4f).coerceIn(0f, 1f) * fadeFactor
                            if (impactFactor > 0.01f) {
                                val glowAlpha = (0.35f * impactFactor).coerceIn(0f, 0.4f)
                                val baseGlowRadius = (12.dp.toPx() * impactFactor).coerceAtLeast(1f)
                                if (kotlin.math.abs(baseGlowRadius - lastGlowRadius) > 0.5f || lastGlowFilter == null) {
                                    lastGlowRadius = baseGlowRadius
                                    lastGlowFilter = BlurMaskFilter(baseGlowRadius, BlurMaskFilter.Blur.NORMAL)
                                }
                                drawIntoCanvas { canvas ->
                                    glowPaint.maskFilter = lastGlowFilter
                                    glowPaint.color = expressiveAccent.copy(alpha = glowAlpha).toArgb()
                                    canvas.nativeCanvas.drawText(letterLayouts[i].layoutInput.text.text, 0f, letterLayouts[i].firstBaseline, glowPaint)
                                }
                            }
                        }
                        val baseAlpha = if (isWordSung || charLp > 0.99f) 1f else (focusedAlpha + (1f - focusedAlpha) * sungFactor)
                        drawText(letterLayouts[i], color = expressiveAccent.copy(alpha = if (wordIdx == -1) focusedAlpha else baseAlpha))
                        if (!isWordSung && charLp > 0f && charLp < 1f) {
                            val fXL = charBounds.width * charLp
                            val eW = (charBounds.width * 0.45f).coerceAtLeast(1f)
                            val sWL = (fXL - eW).coerceAtLeast(0f)
                            if (sWL > 0f) {
                                clipRect(left = 0f, top = 0f, right = sWL, bottom = charBounds.height) { drawText(letterLayouts[i], color = expressiveAccent) }
                            }
                            val stepsF = gradientSteps.toFloat()
                            for (j in 0 until gradientSteps) {
                                val start = sWL + (j * eW / stepsF)
                                val end = (sWL + ((j + 1) * eW / stepsF) + 0.5f).coerceAtMost(fXL)
                                if (end > start) {
                                    clipRect(left = start, top = 0f, right = end, bottom = charBounds.height) { drawText(letterLayouts[i], color = expressiveAccent.copy(alpha = 1f - (j + 0.5f) / stepsF)) }
                                }
                            }
                        }
                    }
                    lineCurrentPushes[lineIdx] += charBounds.width * (charScaleX - 1f)
                }
            }
        }
    }
}
