package hyro.music.bish4l.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dagger.hilt.android.EntryPointAccessors
import hyro.music.bish4l.LocalDatabase
import hyro.music.bish4l.LocalPlayerConnection
import hyro.music.bish4l.R
import hyro.music.bish4l.constants.PlayerHorizontalPadding
import hyro.music.bish4l.db.entities.LyricsEntity
import hyro.music.bish4l.lyrics.LyricsUtils.parseLyrics
import hyro.music.bish4l.models.MediaMetadata
import hyro.music.bish4l.ui.component.shimmer.ShimmerHost
import hyro.music.bish4l.ui.utils.LocalPerformanceProfile
import hyro.music.bish4l.ui.component.shimmer.TextPlaceholder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import java.text.BreakIterator

private data class LyricWordTiming(
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val addTrailingSpace: Boolean = false,
    val graphemes: List<String> = extractGraphemes(text),
)

@Composable
fun PlayerSyncedLyricsView(
    mediaMetadata: MediaMetadata?,
    positionProvider: () -> Long,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val perfProfile = LocalPerformanceProfile.current
    val currentLyrics by playerConnection.currentLyrics.collectAsState()
    val context = LocalContext.current
    val database = LocalDatabase.current
    val coroutineScope = rememberCoroutineScope()

    val song = mediaMetadata?.original
    LaunchedEffect(song?.id, currentLyrics) {
        if (song != null && currentLyrics == null) {
            delay(500)
            coroutineScope.launch(Dispatchers.IO) {
                try {
                    val existing = database.lyrics(song.id).firstOrNull()
                    if (existing != null) return@launch
                    val entryPoint = EntryPointAccessors.fromApplication(
                        context.applicationContext,
                        hyro.music.bish4l.di.LyricsHelperEntryPoint::class.java
                    )
                    val lyricsHelper = entryPoint.lyricsHelper()
                    val fetchedLyricsWithProvider = lyricsHelper.getLyrics(song)
                    database.query {
                        upsert(LyricsEntity(song.id, fetchedLyricsWithProvider.lyrics ?: "", fetchedLyricsWithProvider.providerName))
                    }
                } catch (e: Exception) {
                    // Ignore failures
                }
            }
        }
    }

    val lines = remember(currentLyrics) {
        val lyricsText = currentLyrics?.lyrics?.trim()
        if (lyricsText.isNullOrEmpty() || !lyricsText.startsWith("[")) return@remember emptyList()
        parseLyrics(lyricsText).filter { it.text.isNotBlank() }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PlayerHorizontalPadding),
        contentAlignment = Alignment.CenterStart
    ) {
        if (currentLyrics == null) {
            // Loading skeleton
            ShimmerHost(
                modifier = Modifier.fillMaxWidth()
            ) {
                TextPlaceholder(
                    height = 16.dp,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.fillMaxWidth(0.5f)
                )
            }
        } else if (lines.isEmpty()) {
            // No synced lyrics found - just empty state, show nothing
        } else {
            val rawPosition = playerConnection.songTime(positionProvider())
            val effectivePosition = if (perfProfile.isLowEnd) (rawPosition / 48L) * 48L else rawPosition
            val currentLineIndex = remember(effectivePosition, lines) {
                val index = lines.indexOfLast { it.time <= effectivePosition }
                if (index >= 0) index else 0
            }

            AnimatedContent(
                targetState = currentLineIndex,
                transitionSpec = {
                    (fadeIn(animationSpec = tween(220)) + slideInVertically(animationSpec = tween(220)) { height -> height / 2 }).togetherWith(
                        fadeOut(animationSpec = tween(180)) + slideOutVertically(animationSpec = tween(180)) { height -> -height / 2 }
                    ).using(SizeTransform(clip = false))
                },
                label = "SyncedLyrics"
            ) { targetIndex ->
                val entry = lines.getOrNull(targetIndex)
                if (entry != null) {
                    val wordTimings = remember(entry) {
                        val words = entry.words
                        if (!words.isNullOrEmpty()) {
                            val lineText = entry.text
                            var searchPos = 0
                            words.mapIndexed { idx, word ->
                                val wStart = (word.startTime * 1000).toLong()
                                val wEnd = (word.endTime * 1000).toLong().coerceAtLeast(wStart + 50L)
                                val alreadyEndsWithSpace = word.text.endsWith(" ") || word.text.endsWith("\t")
                                val addSpace = if (alreadyEndsWithSpace) {
                                    false
                                } else if (idx >= words.lastIndex) {
                                    false
                                } else if (lineText.isNotBlank()) {
                                    val cleanWord = word.text.trim()
                                    val matchIdx = lineText.indexOf(cleanWord, searchPos, ignoreCase = true)
                                    if (matchIdx != -1) {
                                        val nextPos = matchIdx + cleanWord.length
                                        searchPos = nextPos
                                        var checkPos = nextPos
                                        while (checkPos < lineText.length && (lineText[checkPos] == ',' || lineText[checkPos] == '.' || lineText[checkPos] == '!' || lineText[checkPos] == '?' || lineText[checkPos] == ';' || lineText[checkPos] == ':' || lineText[checkPos] == '"' || lineText[checkPos] == ')' || lineText[checkPos] == '”' || lineText[checkPos] == '’')) {
                                            checkPos++
                                        }
                                        checkPos < lineText.length && lineText[checkPos].isWhitespace()
                                    } else false
                                } else false
                                LyricWordTiming(word.text, wStart, wEnd, addTrailingSpace = addSpace)
                            }
                        } else {
                            val nextEntryTime = lines.getOrNull(targetIndex + 1)?.time
                            val lineDuration = if (nextEntryTime != null && nextEntryTime > entry.time) {
                                (nextEntryTime - entry.time).coerceAtMost(10000L)
                            } else {
                                4000L
                            }
                            val activeDuration = (lineDuration * 0.95).toLong().coerceAtLeast(300L)
                            val rawWords = entry.text.split(" ").filter { it.isNotEmpty() }
                            if (rawWords.isEmpty()) {
                                listOf(LyricWordTiming(entry.text, entry.time, entry.time + activeDuration, addTrailingSpace = false))
                            } else {
                                val totalChars = entry.text.length
                                var accumulatedTime = 0L
                                rawWords.mapIndexed { wordIndex, word ->
                                    val wordLength = word.length
                                    val includeSpace = wordIndex < rawWords.lastIndex
                                    val charCount = if (includeSpace) wordLength + 1 else wordLength
                                    val wordStart = entry.time + accumulatedTime
                                    val wordDur = if (totalChars > 0) (activeDuration * charCount.toFloat() / totalChars).toLong() else activeDuration
                                    val wordEnd = wordStart + wordDur
                                    accumulatedTime += wordDur
                                    LyricWordTiming(word, wordStart, wordEnd, addTrailingSpace = includeSpace)
                                }
                            }
                        }
                    }

                    val styledText = buildAnnotatedString {
                        wordTimings.forEachIndexed { wordIndex, timing ->
                            val wordDuration = (timing.endMs - timing.startMs).coerceAtLeast(1L)
                            when {
                                effectivePosition >= timing.endMs -> {
                                    withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.SemiBold)) {
                                        append(timing.text)
                                    }
                                }
                                effectivePosition < timing.startMs -> {
                                    withStyle(SpanStyle(color = Color.White.copy(alpha = 0.5f), fontWeight = FontWeight.Medium)) {
                                        append(timing.text)
                                    }
                                }
                                else -> {
                                    // Active word: character-level progress
                                    val graphemes = timing.graphemes
                                    val charDuration = if (graphemes.isNotEmpty()) wordDuration / graphemes.size else 0L
                                    graphemes.forEachIndexed { charIndex, grapheme ->
                                        val charStart = timing.startMs + (charIndex * charDuration)
                                        val charEnd = charStart + charDuration
                                        val charProgress = when {
                                            effectivePosition >= charEnd -> 1f
                                            effectivePosition < charStart -> 0f
                                            else -> {
                                                if (charDuration <= 0L) 1f
                                                else ((effectivePosition - charStart).toFloat() / charDuration).coerceIn(0f, 1f)
                                            }
                                        }
                                        val alpha = 0.5f + (0.5f * charProgress)
                                        withStyle(
                                            SpanStyle(
                                                color = Color.White.copy(alpha = alpha),
                                                fontWeight = if (charProgress >= 1f) FontWeight.SemiBold else FontWeight.Medium
                                            )
                                        ) {
                                            append(grapheme)
                                        }
                                    }
                                }
                            }
                            if (timing.addTrailingSpace) {
                                withStyle(
                                    SpanStyle(
                                        color = if (effectivePosition >= timing.endMs) Color.White else Color.White.copy(alpha = 0.5f),
                                        fontWeight = FontWeight.Medium
                                    )
                                ) {
                                    append(" ")
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                enabled = onClick != null,
                                onClick = { onClick?.invoke() }
                            )
                    ) {
                        Text(
                            text = styledText,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            painter = painterResource(R.drawable.chevron_right_px),
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.5f),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun extractGraphemes(text: String): List<String> {
    val iterator = BreakIterator.getCharacterInstance()
    iterator.setText(text)
    val list = ArrayList<String>(text.length.coerceAtLeast(1))
    var start = iterator.first()
    var end = iterator.next()
    while (end != BreakIterator.DONE) {
        list.add(text.substring(start, end))
        start = end
        end = iterator.next()
    }
    return list
}
