/**
 * vivimusic Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package hyro.music.bish4l.ui.player

import android.content.Context
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import androidx.compose.ui.platform.LocalContext
import hyro.music.bish4l.LocalListenTogetherManager
import hyro.music.bish4l.LocalPlayerConnection
import hyro.music.bish4l.R
import hyro.music.bish4l.constants.SwipeSensitivityKey
import hyro.music.bish4l.constants.SwipeThumbnailKey
import hyro.music.bish4l.constants.DEFAULT_SWIPE_THUMBNAIL
import hyro.music.bish4l.extensions.metadata
import hyro.music.bish4l.utils.rememberPreference
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf

private fun miniPlayerArt(context: Context, url: String?) =
    ImageRequest.Builder(context)
        .data(url)
        .size(128, 128)
        .crossfade(false)
        .build()

/**
 * Compact now playing controls docked inside the floating tab bar, mirroring the
 * iOS 26 Apple Music accessory: a wide pill above the tabs when the bar is
 * expanded, and a slim strip between the tab pill and the search tab when inline.
 *
 * Swiping the artwork/title area horizontally changes the song, honoring the same
 * swipe preferences and thresholds as [MiniPlayer]. Tapping the row invokes
 * [onClick] (which opens the full player).
 */
@Composable
fun FloatingMiniPlayer(
    isInline: Boolean,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val mediaMetadata by playerConnection.mediaMetadata.collectAsStateWithLifecycle()
    val isPlaying by playerConnection.isPlaying.collectAsStateWithLifecycle()
    val playbackState by playerConnection.playbackState.collectAsStateWithLifecycle()
    val isPreparing by playerConnection.isPreparing.collectAsStateWithLifecycle()

    val swipeSensitivity by rememberPreference(SwipeSensitivityKey, 0.73f)
    val swipeThumbnailPref by rememberPreference(SwipeThumbnailKey, DEFAULT_SWIPE_THUMBNAIL)
    val listenTogetherManager = LocalListenTogetherManager.current
    val isListenTogetherGuest by listenTogetherManager?.guestPlaybackRestricted?.collectAsState(initial = false)
        ?: remember { mutableStateOf(false) }
    val isMuted by playerConnection.isMuted.collectAsStateWithLifecycle()
    val swipeEnabled = swipeThumbnailPref && !isListenTogetherGuest

    val context = LocalContext.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val coroutineScope = rememberCoroutineScope()
    val swipe = remember { MiniPlayerSwipe(coroutineScope) }

    val artSize = if (isInline) 32.dp else 44.dp
    val artCornerRadius = if (isInline) 8.dp else 10.dp
    val controlSize = if (isInline) 32.dp else 40.dp

    // iOS 26 style press response: the whole glass pill grows slightly while touched.
    val pressInteractionSource = remember { MutableInteractionSource() }
    val isPressed by pressInteractionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 1.04f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "accessoryPressScale",
    )

    // Same structure as MiniPlayer: the drag detector sits on the outermost
    // container so the whole accessory is swipeable, and the entire content row
    // slides with the drag.
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .then(modifier)
            .clipToBounds()
            .then(
                if (swipeEnabled) {
                    Modifier.pointerInput(playerConnection, isRtl) {
                        with(swipe) {
                            detect(
                                isRtl = isRtl,
                                sensitivity = { swipeSensitivity },
                                hasNext = { playerConnection.player.nextMediaItemIndex != -1 },
                                hasPrevious = { playerConnection.player.previousMediaItemIndex != -1 },
                                onStart = {
                                    val player = playerConnection.player
                                    for (index in listOf(player.nextMediaItemIndex, player.previousMediaItemIndex)) {
                                        if (index == -1) continue
                                        val art = player.getMediaItemAt(index).metadata?.thumbnailUrl ?: continue
                                        SingletonImageLoader.get(context).enqueue(miniPlayerArt(context, art))
                                    }
                                },
                                change = { to ->
                                    when (to) {
                                        SwipeTo.NEXT -> playerConnection.seekToNext()
                                        SwipeTo.PREVIOUS -> playerConnection.seekToPrevious()
                                    }
                                },
                            )
                        }
                    }
                } else {
                    Modifier
                }
            ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                // A layer of its own: the blur of the bar isn't drawn again for every step.
                .graphicsLayer { translationX = swipe.offset }
                .clickable(
                    interactionSource = pressInteractionSource,
                    indication = null,
                    onClick = onClick,
                )
                .padding(
                    horizontal = if (isInline) 8.dp else 12.dp,
                    vertical = if (isInline) 4.dp else 8.dp,
                ),
        ) {
            val artUrl = mediaMetadata?.thumbnailUrl
            val artRequest = remember(artUrl) {
                miniPlayerArt(context, artUrl)
            }
            AsyncImage(
                model = artRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(artSize)
                    .clip(RoundedCornerShape(artCornerRadius)),
            )

            Spacer(Modifier.width(if (isInline) 8.dp else 12.dp))

            if (isInline) {
                Text(
                    text = mediaMetadata?.title.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = mediaMetadata?.title.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = mediaMetadata?.artists?.joinToString { it.name }.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            IconButton(
                onClick = {
                    if (isListenTogetherGuest) {
                        playerConnection.toggleMute()
                    } else {
                        playerConnection.togglePlayPause()
                    }
                },
                modifier = Modifier.size(controlSize),
            ) {
                if (playbackState == androidx.media3.common.Player.STATE_BUFFERING || isPreparing) {
                    androidx.compose.material3.CircularProgressIndicator(
                        color = contentColor,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(if (isInline) 18.dp else 22.dp)
                    )
                } else {
                    Icon(
                        painter = painterResource(
                            if (isListenTogetherGuest) {
                                if (isMuted) R.drawable.volume_off else R.drawable.volume_up
                            } else if (isPlaying) {
                                R.drawable.pause_applemusic
                            } else {
                                R.drawable.play_applemusic
                            }
                        ),
                        contentDescription = null,
                        tint = contentColor,
                        // The play and pause drawings only fill half of their frame.
                        modifier = Modifier.size(if (isListenTogetherGuest) 24.dp else 36.dp),
                    )
                }
            }

            if (!isInline) {
                IconButton(
                    enabled = !isListenTogetherGuest,
                    onClick = { playerConnection.seekToNext() },
                    modifier = Modifier.size(controlSize),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.apple_skip_next),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = if (!isListenTogetherGuest) contentColor else contentColor.copy(alpha = 0.38f),
                    )
                }
            }
        }
    }
}

