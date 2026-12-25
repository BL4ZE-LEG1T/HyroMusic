

package hyro.music.bish4l.ui.component

import hyro.music.bish4l.ui.theme.appFontFamily
import hyro.music.bish4l.lyrics.LyricsUtils
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hyro.music.bish4l.constants.AppleMusicLyricsBlurKey
import hyro.music.bish4l.lyrics.LyricsEntry
import hyro.music.bish4l.ui.screens.settings.LyricsPosition
import hyro.music.bish4l.ui.utils.LocalPerformanceProfile
import hyro.music.bish4l.utils.rememberPreference

private data class HyroWordDisplayData(
    val text: String,
    val startRelative: Long,
    val endRelative: Long,
    val hasTrailingSpace: Boolean = false
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun hyroLyricsLine(
    entry: LyricsEntry,
    nextEntryTime: Long?,
    effectivePlaybackPositionProvider: () -> Long,
    isSynced: Boolean,
    isActive: Boolean,
    isPast: Boolean = false,
    distanceFromCurrent: Int,
    lyricsTextPosition: LyricsPosition,
    textColor: Color,
    showRomanized: Boolean,
    showTranslated: Boolean,
    textSize: Float,
    lineSpacing: Float,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    isSelected: Boolean,
    isSelectionModeActive: Boolean,
    isAutoScrollActive: Boolean,
    expressiveAccent: Color,
    modifier: Modifier = Modifier
) {
    val perfProfile = LocalPerformanceProfile.current
    val (appleMusicLyricsBlur) = rememberPreference(AppleMusicLyricsBlurKey, true)

    val targetBlur = if (!appleMusicLyricsBlur || !perfProfile.allowBlurEffects || !isAutoScrollActive || isActive || !isSynced || isSelectionModeActive) {
        0f
    } else {
        when (distanceFromCurrent) {
            1 -> 0f
            2 -> 0f
            3 -> 2f
            4 -> 4f
            else -> 6f
        }
    }

    val animatedBlur by if (perfProfile.allowBlurEffects) {
        animateFloatAsState(
            targetValue = targetBlur,
            animationSpec = tween(durationMillis = 1000), label = "blur"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    val duration = remember(entry.time, nextEntryTime) {
        if (nextEntryTime != null) nextEntryTime - entry.time else 4000L
    }

    
    val activeDuration = remember(duration) {
        (duration * 0.95).toLong().coerceAtLeast(300L)
    }

    
    val wordData = remember(entry.text, entry.words, activeDuration) {
        val isHindiText = LyricsUtils.isHindi(entry.text)
        if (!isHindiText && entry.words?.isNotEmpty() == true) {
            val words = entry.words!!
            var searchPos = 0
            words.mapIndexed { index, word ->
                val wordStart = ((word.startTime * 1000).toLong() - entry.time).coerceAtLeast(0L)
                val wordEnd = ((word.endTime * 1000).toLong() - entry.time).coerceAtLeast(wordStart + 50L)
                val (hasSpace, nextPos) = LyricsUtils.shouldAddTrailingSpace(
                    wordIndex = index,
                    wordsSize = words.size,
                    currentWordText = word.text,
                    fullLineText = entry.text,
                    searchPos = searchPos
                )
                searchPos = nextPos
                HyroWordDisplayData(word.text, wordStart, wordEnd, hasSpace)
            }
        } else {
            val words = entry.text.split(" ").filter { it.isNotEmpty() }
            if (words.isEmpty()) {
                listOf(HyroWordDisplayData(entry.text, 0L, activeDuration, false))
            } else {
                val totalChars = entry.text.length
                var accumulatedTime = 0L
                words.mapIndexed { index, word ->
                    val wordLength = word.length
                    val includeSpace = index < words.size - 1
                    val charCount = if (includeSpace) wordLength + 1 else wordLength
                    val wordStart = accumulatedTime
                    val wordDur = if (totalChars > 0) (activeDuration * charCount.toFloat() / totalChars).toLong() else activeDuration
                    val wordEnd = wordStart + wordDur
                    accumulatedTime += wordDur
                    HyroWordDisplayData(word, wordStart, wordEnd, includeSpace)
                }
            }
        }
    }

    val targetAlpha = when {
        !isSynced || (isSelectionModeActive && isSelected) -> 1f
        isActive -> 1f
        distanceFromCurrent == 1 -> 0.65f 
        distanceFromCurrent == 2 -> 0.45f 
        else -> 0.35f 
    }

    val animatedAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = 300),
        label = "lineAlpha"
    )

    val scale by animateFloatAsState(
        targetValue = if (isActive) 1.05f else 1f,
        animationSpec = tween(durationMillis = 400),
        label = "lineScale"
    )

    val itemModifier = modifier
        .fillMaxWidth()
        .graphicsLayer {
            this.alpha = animatedAlpha
            this.scaleX = scale
            this.scaleY = scale
        }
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
        .padding(horizontal = 24.dp, vertical = (8 * lineSpacing).dp)
        .then(if (animatedBlur > 0.01f && perfProfile.allowBlurEffects) Modifier.blur((animatedBlur * perfProfile.blurRadiusScale).dp) else Modifier)

    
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

    Column(
        modifier = itemModifier,
        horizontalAlignment = agentAlignment
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = when (agentTextAlign) {
                TextAlign.Center -> Arrangement.Center
                TextAlign.Right -> Arrangement.End
                else -> Arrangement.Start
            },
            verticalArrangement = Arrangement.spacedBy(
                
                with(LocalDensity.current) { (textSize * (lineSpacing.coerceAtMost(1.3f) - 1f)).sp.toDp() }
            )
        ) {
            val activeRelTime = if (isActive) (effectivePlaybackPositionProvider() - entry.time).coerceAtLeast(0L) else 0L
            wordData.forEachIndexed { index, (wordText, startRelative, endRelative, hasTrailingSpace) ->
                val wordDuration = (endRelative - startRelative).coerceAtLeast(1L)
                val targetProgress = when {
                    !isActive && isPast -> 1f
                    !isActive -> 0f
                    activeRelTime >= endRelative -> 1f
                    activeRelTime < startRelative -> 0f
                    else -> (activeRelTime - startRelative).toFloat() / wordDuration
                }

                val progress by if (isActive) {
                    animateFloatAsState(
                        targetValue = targetProgress,
                        animationSpec = tween(durationMillis = 150, easing = androidx.compose.animation.core.LinearEasing),
                        label = "wordProgress"
                    )
                } else {
                    remember(targetProgress) { mutableFloatStateOf(targetProgress) }
                }

                val finalFontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Bold
                val fontFamily = appFontFamily
                val wordShadow = if (isActive && perfProfile.allowWordGlowShadow && progress > 0.01f) {
                    androidx.compose.ui.graphics.Shadow(
                        color = textColor.copy(alpha = 0.6f * progress),
                        offset = Offset.Zero,
                        blurRadius = (12f * progress).coerceAtLeast(0.1f)
                    )
                } else null

                val wordStyle = if (!isActive || progress <= 0f || progress >= 1f) {
                    TextStyle(
                        fontFamily = fontFamily,
                        color = if (progress >= 1f) textColor else textColor.copy(alpha = 0.45f),
                        fontWeight = finalFontWeight,
                        lineHeight = (textSize * lineSpacing.coerceAtMost(1.3f)).sp,
                        textAlign = agentTextAlign,
                        shadow = wordShadow
                    )
                } else {
                    TextStyle(
                        fontFamily = fontFamily,
                        brush = Brush.horizontalGradient(
                            0.0f to textColor,
                            (progress - 0.05f).coerceAtLeast(0f) to textColor,
                            (progress + 0.05f).coerceAtMost(1f) to textColor.copy(alpha = 0.45f),
                            1.0f to textColor.copy(alpha = 0.45f)
                        ),
                        fontWeight = finalFontWeight,
                        lineHeight = (textSize * lineSpacing.coerceAtMost(1.3f)).sp,
                        textAlign = agentTextAlign,
                        shadow = wordShadow
                    )
                }

                Text(
                    text = wordText,
                    fontSize = textSize.sp,
                    style = wordStyle
                )
                if (hasTrailingSpace) {
                    val spaceComplete = (!isActive && isPast) || (isActive && activeRelTime >= endRelative)
                    Text(
                        text = " ",
                        fontSize = textSize.sp,
                        color = textColor.copy(alpha = if (spaceComplete) 1f else 0.45f),
                        lineHeight = (textSize * lineSpacing.coerceAtMost(1.3f)).sp,
                        style = TextStyle(
                            fontFamily = fontFamily,
                            shadow = if (isActive && perfProfile.allowWordGlowShadow && spaceComplete) {
                                androidx.compose.ui.graphics.Shadow(
                                    color = textColor.copy(alpha = 0.3f),
                                    offset = Offset.Zero,
                                    blurRadius = 6f
                                )
                            } else null
                        )
                    )
                }
            }
        }

        
        if (showRomanized) {
            val romanizedText by entry.romanizedTextFlow.collectAsState()
            romanizedText?.let { romanized ->
                Text(
                    text = romanized,
                    fontSize = (textSize * 0.65f).sp,
                    color = textColor.copy(alpha = 0.6f),
                    textAlign = agentTextAlign,
                    fontWeight = FontWeight.SemiBold,

                    modifier = Modifier.padding(top = 2.dp).fillMaxWidth(),
                    lineHeight = (textSize * 0.65f * lineSpacing.coerceAtMost(1.3f)).sp
                )
            }
        }

        
        if (showTranslated) {
            val translatedText by entry.translatedTextFlow.collectAsState()
            translatedText?.let { translated ->
                Text(
                    text = translated,
                    fontSize = (textSize * 0.7f).sp,
                    color = textColor.copy(alpha = 0.8f),
                    textAlign = agentTextAlign,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(top = 4.dp).fillMaxWidth(),
                    lineHeight = (textSize * 0.7f * lineSpacing.coerceAtMost(1.3f)).sp
                )
            }
        }
    }
}
