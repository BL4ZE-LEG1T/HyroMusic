package hyro.music.bish4l.ui.component

import hyro.music.bish4l.ui.theme.appFontFamily
import android.animation.ValueAnimator
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hyro.music.bish4l.lyrics.LyricsEntry
import hyro.music.bish4l.ui.utils.LocalPerformanceProfile
import hyro.music.bish4l.lyrics.WordTimestamp
import kotlinx.coroutines.Job
import kotlin.math.max
import kotlin.math.min

private const val BetterLyricsInactiveAlpha = 0.3f
private const val BetterLyricsMaxWordDurationMs = 2_000L
private const val BetterLyricsMinWordDurationMs = 80L

internal class BetterLyricsLineMotion {
    val translationY = Animatable(0f)
    var animation: Job? = null
    var velocity = 0f
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BetterLyricsLine(
    entry: LyricsEntry,
    nextEntryTime: Long?,
    effectivePlaybackPosition: () -> Long,
    isSynced: Boolean,
    isActive: Boolean,
    textSize: Float,
    lineSpacing: Float,
    isSelected: Boolean,
    isSelectionModeActive: Boolean,
    motion: BetterLyricsLineMotion,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val perfProfile = LocalPerformanceProfile.current
    val reducedMotion = remember(perfProfile.reduceMotion) {
        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !ValueAnimator.areAnimatorsEnabled()) || perfProfile.reduceMotion
    }
    val targetScale = if (reducedMotion || !isSynced) 1f else if (isActive) 1f else 0.95f
    val scale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = tween(durationMillis = 166),
        label = "better_lyrics_line_scale",
    )
    val text = remember(entry.text, entry.words) {
        if (entry.text.isNotBlank() || entry.words.isNullOrEmpty()) {
            entry.text
        } else {
            entry.words.orEmpty().joinToString(" ") { it.text }
        }
    }
    val textMeasurer = rememberTextMeasurer()
    val accent = Color.White
    val betterTextSize = max(textSize, 30f)
    val fontFamily = appFontFamily
    val textStyle = remember(accent, betterTextSize, lineSpacing, fontFamily) {
        TextStyle(
            fontFamily = fontFamily,
            color = accent,
            fontSize = betterTextSize.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = (betterTextSize * lineSpacing.coerceAtMost(1.3f)).sp,
            textAlign = TextAlign.Left,
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .background(
                if (isSelected && isSelectionModeActive) {
                    androidx.compose.material3.MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                } else {
                    Color.Transparent
                },
                shape = RoundedCornerShape(8.dp),
            )
            .padding(horizontal = 24.dp, vertical = (8 * lineSpacing).dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationY = motion.translationY.value
                transformOrigin = TransformOrigin(0f, 0.5f)
            },
    ) {
        val layout = remember(text, constraints.maxWidth, textStyle) {
            textMeasurer.measure(
                text = AnnotatedString(text),
                style = textStyle,
                constraints = Constraints(maxWidth = constraints.maxWidth),
            )
        }
        val ranges = remember(text, entry.words, entry.time, nextEntryTime, layout) {
            buildBetterLyricsWordRanges(
                text = text,
                words = entry.words,
                lineStartTime = entry.time,
                nextLineTime = nextEntryTime,
            )
        }
        val geometry = remember(ranges, layout, textMeasurer, textStyle, constraints.maxWidth) {
            buildBetterLyricsWordGeometry(
                ranges = ranges,
                text = text,
                layout = layout,
                textMeasurer = textMeasurer,
                textStyle = textStyle,
                maxWidth = constraints.maxWidth,
            )
        }
        val wordSynced = isSynced && !entry.words.isNullOrEmpty()
        val textHeight = with(androidx.compose.ui.platform.LocalDensity.current) {
            layout.size.height.toDp()
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(textHeight),
        ) {
            val position = if (isActive) {
                effectivePlaybackPosition() + if (wordSynced) 150L else 115L
            } else {
                0L
            }
            val baseAlpha = if (isSynced) BetterLyricsInactiveAlpha else 1f
            drawText(
                textLayoutResult = layout,
                color = accent.copy(alpha = baseAlpha),
            )

            if (!isSynced || !isActive) return@Canvas

            geometry.forEach { word ->
                val timing = ranges[word.wordIndex]
                val progress: Float
                val glowRadius: Float
                val glowAlpha: Float
                if (wordSynced) {
                    val start = timing.startTimeMs
                    val duration = timing.durationMs
                    progress = ((position - (start - duration * 0.1f)) / (duration * 1.6f))
                        .coerceIn(0f, 1f)
                    val glowDuration = max((duration * 1.2f).toLong(), 1_200L)
                    if (position < start) {
                        glowRadius = 0f
                        glowAlpha = 0f
                    } else {
                        val glowProgress = ((position - start).toFloat() / glowDuration).coerceIn(0f, 1f)
                        glowRadius = 12f * (1f - glowProgress)
                        glowAlpha = 0.5f * (1f - glowProgress)
                    }
                } else {
                    val fadeStart = entry.time + word.wordIndex * 50L
                    progress = ((position - fadeStart).toFloat() / 330f).coerceIn(0f, 1f)
                    glowRadius = 0f
                    glowAlpha = 0f
                }
                if (progress <= 0f) return@forEach

                val wobble = if (wordSynced && !reducedMotion) {
                    wobbleAt(
                        position - timing.startTimeMs,
                        with(drawContext.density) { betterTextSize.sp.toPx() },
                    )
                } else {
                    BetterLyricsWobble(1f, 0f)
                }
                val shadow = if (perfProfile.allowWordGlowShadow && glowRadius > 0f && glowAlpha > 0f) {
                    Shadow(
                        color = accent.copy(alpha = glowAlpha),
                        blurRadius = with(drawContext.density) { glowRadius.dp.toPx() },
                    )
                } else {
                    null
                }

                if (wordSynced && shadow != null) {
                    val glowPadding = shadow.blurRadius * 2f
                    withWordTransform(word.bounds, wobble.scaleX, wobble.translationX) {
                        translate(left = word.origin.x, top = word.origin.y) {
                            clipRect(
                                left = word.localBounds.left - glowPadding,
                                top = word.localBounds.top - glowPadding,
                                right = word.localBounds.right + glowPadding,
                                bottom = word.localBounds.bottom + glowPadding,
                            ) {
                                drawText(
                                    textLayoutResult = word.layout,
                                    topLeft = Offset.Zero,
                                    color = accent.copy(alpha = 0.03f),
                                    shadow = shadow,
                                )
                            }
                        }
                    }
                }

                withWordTransform(word.bounds, wobble.scaleX, wobble.translationX) {
                    translate(left = word.origin.x, top = word.origin.y) {
                        if (!wordSynced) {
                            clipRect(
                                left = word.localBounds.left,
                                top = word.localBounds.top,
                                right = word.localBounds.right,
                                bottom = word.localBounds.bottom,
                            ) {
                                drawText(
                                    textLayoutResult = word.layout,
                                    topLeft = Offset.Zero,
                                    color = accent.copy(alpha = progress),
                                    shadow = shadow,
                                )
                            }
                        } else {
                            if (progress < 1f) {
                                drawWordWipe(word.layout, word.localBounds, progress, accent)
                            } else {
                                clipRect(
                                    left = word.localBounds.left,
                                    top = word.localBounds.top,
                                    right = word.localBounds.right,
                                    bottom = word.localBounds.bottom,
                                ) {
                                    drawText(
                                        textLayoutResult = word.layout,
                                        topLeft = Offset.Zero,
                                        color = accent,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class BetterLyricsWordRange(
    val startOffset: Int,
    val endOffset: Int,
    val startTimeMs: Long,
    val durationMs: Long,
)

private data class BetterLyricsWordGeometry(
    val wordIndex: Int,
    val bounds: Rect,
    val layout: TextLayoutResult,
    val origin: Offset,
    val localBounds: Rect,
)

private data class BetterLyricsWobble(
    val scaleX: Float,
    val translationX: Float,
)

private fun buildBetterLyricsWordRanges(
    text: String,
    words: List<WordTimestamp>?,
    lineStartTime: Long,
    nextLineTime: Long?,
): List<BetterLyricsWordRange> {
    val wordTexts = words?.takeIf { it.isNotEmpty() }?.map { it.text.trim() }
        ?: Regex("\\S+").findAll(text).map { it.value }.toList()
    var searchFrom = 0
    return wordTexts.mapIndexedNotNull { index, wordText ->
        val start = text.indexOf(wordText, searchFrom).takeIf { it >= 0 } ?: return@mapIndexedNotNull null
        val end = start + wordText.length
        searchFrom = end
        val timestamp = words?.getOrNull(index)
        val timestampStart = timestamp?.startTime?.toMillisOrNull()
        val startTime = timestampStart ?: lineStartTime + index * 50L
        val explicitEnd = timestamp?.endTime?.toMillisOrNull()
        val followingStart = words?.getOrNull(index + 1)?.startTime?.toMillisOrNull()
        val inferredEnd = sequenceOf(followingStart, nextLineTime)
            .filterNotNull()
            .firstOrNull { it > startTime && it - startTime <= BetterLyricsMaxWordDurationMs }
        val rawDuration = when {
            explicitEnd != null && explicitEnd > startTime -> explicitEnd - startTime
            inferredEnd != null -> inferredEnd - startTime
            else -> 400L
        }
        BetterLyricsWordRange(
            startOffset = start,
            endOffset = end,
            startTimeMs = startTime,
            durationMs = rawDuration.coerceIn(
                BetterLyricsMinWordDurationMs,
                BetterLyricsMaxWordDurationMs,
            ),
        )
    }
}

private fun Double.toMillisOrNull(): Long? {
    if (!isFinite() || this < 0.0 || this > Long.MAX_VALUE / 1_000.0) return null
    return (this * 1_000.0).toLong()
}

private fun buildBetterLyricsWordGeometry(
    ranges: List<BetterLyricsWordRange>,
    text: String,
    layout: TextLayoutResult,
    textMeasurer: androidx.compose.ui.text.TextMeasurer,
    textStyle: TextStyle,
    maxWidth: Int,
): List<BetterLyricsWordGeometry> = buildList {
    ranges.forEachIndexed { wordIndex, word ->
        val lineBounds = mutableMapOf<Int, Rect>()
        val lineStartOffsets = mutableMapOf<Int, Int>()
        val lineEndOffsets = mutableMapOf<Int, Int>()
        for (offset in word.startOffset until min(word.endOffset, layout.layoutInput.text.length)) {
            val line = layout.getLineForOffset(offset)
            val rect = layout.getBoundingBox(offset)
            val previous = lineBounds[line]
            lineBounds[line] = if (previous == null) {
                rect
            } else {
                Rect(
                    left = minOf(previous.left, rect.left),
                    top = minOf(previous.top, rect.top),
                    right = maxOf(previous.right, rect.right),
                    bottom = maxOf(previous.bottom, rect.bottom),
                )
            }
            lineStartOffsets[line] = minOf(lineStartOffsets[line] ?: offset, offset)
            lineEndOffsets[line] = maxOf(lineEndOffsets[line] ?: offset + 1, offset + 1)
        }
        lineBounds.forEach { (lineIndex, bounds) ->
            if (bounds.width > 0f && bounds.height > 0f) {
                val start = lineStartOffsets.getValue(lineIndex)
                val end = lineEndOffsets.getValue(lineIndex)
                val wordLayout = textMeasurer.measure(
                    text = AnnotatedString(text.substring(start, end)),
                    style = textStyle,
                    constraints = Constraints(maxWidth = maxWidth),
                )
                var localBounds: Rect? = null
                for (offset in 0 until wordLayout.layoutInput.text.length) {
                    val charBounds = wordLayout.getBoundingBox(offset)
                    localBounds = localBounds?.let { previous ->
                        Rect(
                            left = minOf(previous.left, charBounds.left),
                            top = minOf(previous.top, charBounds.top),
                            right = maxOf(previous.right, charBounds.right),
                            bottom = maxOf(previous.bottom, charBounds.bottom),
                        )
                    } ?: charBounds
                }
                val segmentBounds = localBounds ?: return@forEach
                add(
                    BetterLyricsWordGeometry(
                        wordIndex = wordIndex,
                        bounds = bounds,
                        layout = wordLayout,
                        origin = Offset(
                            x = bounds.left - segmentBounds.left,
                            y = layout.getLineTop(lineIndex) - wordLayout.getLineTop(0),
                        ),
                        localBounds = segmentBounds,
                    )
                )
            }
        }
    }
}

private fun wobbleAt(elapsedMs: Long, fontSizePx: Float): BetterLyricsWobble {
    if (elapsedMs < 0L || elapsedMs >= 1_000L) return BetterLyricsWobble(1f, 0f)
    val progress = elapsedMs / 1_000f
    val peak = 0.125f
    val settle = 0.75f
    val amount = when {
        progress < peak -> progress / peak
        progress < settle -> 1f - (progress - peak) / (settle - peak)
        else -> 0f
    }.coerceIn(0f, 1f)
    return BetterLyricsWobble(
        scaleX = 1f + 0.025f * amount,
        translationX = fontSizePx * 0.05f * amount,
    )
}

private fun DrawScope.withWordTransform(
    bounds: Rect,
    scaleX: Float,
    translationX: Float,
    draw: DrawScope.() -> Unit,
) {
    scale(
        scaleX = scaleX,
        scaleY = 1f,
        pivot = androidx.compose.ui.geometry.Offset(bounds.center.x, bounds.center.y),
    ) {
        translate(left = translationX) {
            draw()
        }
    }
}

private fun DrawScope.drawWordWipe(
    layout: TextLayoutResult,
    bounds: Rect,
    progress: Float,
    accent: Color,
) {
    val direction = layout.getParagraphDirection(0)
    val rtl = direction == ResolvedTextDirection.Rtl
    val edgeX = if (rtl) {
        bounds.right - bounds.width * progress
    } else {
        bounds.left + bounds.width * progress
    }
    val featherPx = 8.dp.toPx()
    if (progress >= 1f) {
        clipRect(bounds.left, bounds.top, bounds.right, bounds.bottom) {
            drawText(layout, color = accent)
        }
        return
    }
    val solidRight = if (rtl) bounds.right else edgeX - featherPx
    val solidLeft = if (rtl) edgeX + featherPx else bounds.left
    if (solidRight > solidLeft) {
        clipRect(solidLeft, bounds.top, solidRight, bounds.bottom) {
            drawText(layout, color = accent)
        }
    }
    val featherLeft = if (rtl) edgeX else edgeX - featherPx
    val featherRight = if (rtl) edgeX + featherPx else edgeX
    if (featherRight > featherLeft) {
        val brush = if (rtl) {
            Brush.horizontalGradient(
                colors = listOf(accent, accent.copy(alpha = 0f)),
                startX = featherLeft,
                endX = featherRight,
            )
        } else {
            Brush.horizontalGradient(
                colors = listOf(accent.copy(alpha = 0f), accent),
                startX = featherLeft,
                endX = featherRight,
            )
        }
        clipRect(featherLeft, bounds.top, featherRight, bounds.bottom) {
            drawText(layout, brush = brush)
        }
    }
}
