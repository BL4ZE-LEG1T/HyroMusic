

package hyro.music.bish4l.ui.player
import hyro.music.bish4l.utils.isLocalMediaId

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import hyro.music.bish4l.ui.utils.LocalPerformanceProfile
import hyro.music.bish4l.ui.utils.PerformanceProfile
import hyro.music.bish4l.LocalListenTogetherManager
import hyro.music.bish4l.LocalPlayerConnection
import hyro.music.bish4l.R
import hyro.music.bish4l.constants.CropAlbumArtKey
import hyro.music.bish4l.constants.HidePlayerThumbnailKey
import hyro.music.bish4l.constants.PlayerBackgroundStyle
import hyro.music.bish4l.constants.PlayerBackgroundStyleKey
import hyro.music.bish4l.constants.PlayerHorizontalPadding
import hyro.music.bish4l.constants.SeekExtraSeconds
import hyro.music.bish4l.constants.SwipeThumbnailKey
import hyro.music.bish4l.constants.DEFAULT_SWIPE_THUMBNAIL
import hyro.music.bish4l.constants.ThumbnailCornerRadiusKey
import hyro.music.bish4l.constants.ThumbnailCornerRadius
import hyro.music.bish4l.listentogether.RoomRole
import hyro.music.bish4l.ui.component.CastButton
import hyro.music.bish4l.utils.rememberEnumPreference
import hyro.music.bish4l.constants.CanvasThumbnailAnimationKey
import hyro.music.bish4l.canvas.TidalCanvasProvider
import hyro.music.bish4l.canvas.CanvasArtwork
import hyro.music.bish4l.extensions.metadata
import hyro.music.bish4l.playback.video.MusicVideoButtons
import hyro.music.bish4l.playback.video.MusicVideoEngine
import hyro.music.bish4l.playback.video.MusicVideoQualityList
import hyro.music.bish4l.playback.video.MusicVideoSurface
import hyro.music.bish4l.playback.video.VIDEO_FADE_MS
import hyro.music.bish4l.ui.component.LocalHazeState
import hyro.music.bish4l.ui.component.LocalMenuState
import hyro.music.bish4l.ui.utils.resize
import hyro.music.bish4l.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import hyro.music.bish4l.applecanvas.AppleMusicCanvasProvider
import hyro.music.bish4l.echomusiccanvas.echomusicCanvasProvider
import java.util.Locale


@Immutable
data class ThumbnailDimensions(
    val itemWidth: Dp,
    val containerSize: Dp,
    val thumbnailSize: Dp,
    val cornerRadius: Dp
)


@Immutable
data class MediaItemsData(
    val items: List<MediaItem>,
    val currentIndex: Int
)


@Stable
private fun calculateThumbnailDimensions(
    containerWidth: Dp,
    containerHeight: Dp = containerWidth,
    horizontalPadding: Dp = 24.dp,
    cornerRadius: Dp = 20.dp,
    isLandscape: Boolean = false
): ThumbnailDimensions {
    val effectiveSize = if (isLandscape) {
        minOf(containerWidth, containerHeight) - (horizontalPadding * 2)
    } else {
        containerWidth - (horizontalPadding * 2)
    }
    return ThumbnailDimensions(
        itemWidth = containerWidth,
        containerSize = containerWidth,
        thumbnailSize = effectiveSize,
        cornerRadius = cornerRadius
    )
}


@Stable
private fun getMediaItems(
    player: Player,
    swipeThumbnail: Boolean
): MediaItemsData {
    val timeline = player.currentTimeline
    val currentIndex = player.currentMediaItemIndex
    val shuffleModeEnabled = player.shuffleModeEnabled
    
    val currentMediaItem = try {
        player.currentMediaItem
    } catch (e: Exception) { null }
    
    val previousMediaItem = if (swipeThumbnail && !timeline.isEmpty) {
        val previousIndex = timeline.getPreviousWindowIndex(
            currentIndex,
            Player.REPEAT_MODE_OFF,
            shuffleModeEnabled
        )
        if (previousIndex != C.INDEX_UNSET) {
            try { player.getMediaItemAt(previousIndex) } catch (e: Exception) { null }
        } else null
    } else null

    val nextMediaItem = if (swipeThumbnail && !timeline.isEmpty) {
        val nextIndex = timeline.getNextWindowIndex(
            currentIndex,
            Player.REPEAT_MODE_OFF,
            shuffleModeEnabled
        )
        if (nextIndex != C.INDEX_UNSET) {
            try { player.getMediaItemAt(nextIndex) } catch (e: Exception) { null }
        } else null
    } else null

    val items = listOfNotNull(previousMediaItem, currentMediaItem, nextMediaItem)
    val currentMediaIndex = items.indexOf(currentMediaItem)
    
    return MediaItemsData(items, currentMediaIndex)
}


@Stable
@Composable
private fun getTextColor(playerBackground: PlayerBackgroundStyle): Color {
    return when (playerBackground) {
        PlayerBackgroundStyle.DEFAULT -> MaterialTheme.colorScheme.onBackground
        PlayerBackgroundStyle.BLUR, PlayerBackgroundStyle.GRADIENT, PlayerBackgroundStyle.GLOW_ANIMATED, PlayerBackgroundStyle.APPLE_MUSIC, PlayerBackgroundStyle.LIVE_MESH -> Color.White
    }
}


object CanvasArtworkPlaybackCache {
    private const val defaultMaxSize = 256
    private val map = LinkedHashMap<String, CanvasArtwork>(defaultMaxSize, 0.75f, true)
    @Volatile private var maxSize = defaultMaxSize

    @Synchronized
    fun get(mediaId: String): CanvasArtwork? {
        if (maxSize <= 0) return null
        return map[mediaId]
    }

    @Synchronized
    fun put(mediaId: String, artwork: CanvasArtwork) {
        val limit = maxSize
        if (limit <= 0) return
        if (mediaId.isBlank()) return
        map[mediaId] = artwork
        while (map.size > limit) {
            val it = map.entries.iterator()
            if (it.hasNext()) {
                it.next()
                it.remove()
            }
        }
    }

    @Synchronized
    fun clear() {
        map.clear()
    }

    @Synchronized
    fun setMaxSize(value: Int) {
        maxSize = value.coerceAtLeast(0)
        if (maxSize == 0) {
            map.clear()
            return
        }
        while (map.size > maxSize) {
            val it = map.entries.iterator()
            if (it.hasNext()) {
                it.next()
                it.remove()
            } else {
                break
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Thumbnail(
    sliderPositionProvider: () -> Long?,
    modifier: Modifier = Modifier,
    isPlayerExpanded: () -> Boolean = { true },
    isLandscape: Boolean = false,
    isListenTogetherGuest: Boolean = false,
    onCardPositioned: ((LayoutCoordinates) -> Unit)? = null,
    isArtHidden: Boolean = false,
    headerAlpha: Float = 1f,
    onVideoFullScreen: () -> Unit = {},
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val context = LocalContext.current
    val layoutDirection = LocalLayoutDirection.current

    
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val error by playerConnection.error.collectAsState()
    val queueTitle by playerConnection.queueTitle.collectAsState()
    val canSkipPrevious by playerConnection.canSkipPrevious.collectAsState()
    val canSkipNext by playerConnection.canSkipNext.collectAsState()

    
    
    val swipeThumbnailPref by rememberPreference(SwipeThumbnailKey, DEFAULT_SWIPE_THUMBNAIL)
    val swipeThumbnail = swipeThumbnailPref && !isListenTogetherGuest
    val hidePlayerThumbnail by rememberPreference(HidePlayerThumbnailKey, false)
    val cropAlbumArt by rememberPreference(CropAlbumArtKey, false)
    val playerBackgroundPref by rememberEnumPreference(
        key = PlayerBackgroundStyleKey,
        defaultValue = PlayerBackgroundStyle.GLOW_ANIMATED
    )
    val isLocalMedia = mediaMetadata?.id?.isLocalMediaId() == true
    val playerBackground = playerBackgroundPref
    val thumbnailCornerRadius by rememberPreference(ThumbnailCornerRadiusKey, defaultValue = 3f)
    
    
    val textBackgroundColor = getTextColor(playerBackground)
    
    
    val thumbnailLazyGridState = rememberLazyGridState()
    
    
    val mediaItemsData by remember(
        playerConnection.player.currentMediaItemIndex,
        playerConnection.player.shuffleModeEnabled,
        swipeThumbnail,
        mediaMetadata
    ) {
        derivedStateOf {
            getMediaItems(playerConnection.player, swipeThumbnail)
        }
    }
    
    val perfProfile = LocalPerformanceProfile.current
    val mediaItems = mediaItemsData.items
    val currentMediaIndex = mediaItemsData.currentIndex

    
    val thumbnailSnapLayoutInfoProvider = remember(thumbnailLazyGridState) {
        ThumbnailSnapLayoutInfoProvider(
            lazyGridState = thumbnailLazyGridState,
            positionInLayout = { layoutSize, itemSize ->
                (layoutSize / 2f - itemSize / 2f)
            },
            velocityThreshold = 500f
        )
    }

    
    val currentItem by remember { derivedStateOf { thumbnailLazyGridState.firstVisibleItemIndex } }
    val itemScrollOffset by remember { derivedStateOf { thumbnailLazyGridState.firstVisibleItemScrollOffset } }

    
    LaunchedEffect(itemScrollOffset) {
        if (!thumbnailLazyGridState.isScrollInProgress || !swipeThumbnail || itemScrollOffset != 0 || currentMediaIndex < 0) return@LaunchedEffect

        if (currentItem > currentMediaIndex && canSkipNext) {
            playerConnection.seekToNext()
        } else if (currentItem < currentMediaIndex && canSkipPrevious) {
            playerConnection.seekToPrevious()
        }
    }

    
    LaunchedEffect(mediaMetadata, canSkipPrevious, canSkipNext) {
        val index = maxOf(0, currentMediaIndex)
        if (index >= 0 && index < mediaItems.size) {
            try {
                thumbnailLazyGridState.animateScrollToItem(index)
            } catch (e: Exception) {
                thumbnailLazyGridState.scrollToItem(index)
            }
        }
    }

    LaunchedEffect(playerConnection.player.currentMediaItemIndex) {
        val index = mediaItemsData.currentIndex
        if (index >= 0 && index != currentItem) {
            thumbnailLazyGridState.scrollToItem(index)
        }
    }

    
    LaunchedEffect(currentMediaIndex, mediaItems.size, perfProfile.queuePreloadCount, perfProfile.queuePreloadSizePx) {
        if (mediaItems.isEmpty() || currentMediaIndex < 0) return@LaunchedEffect
        val preloadStart = (currentMediaIndex - 1).coerceAtLeast(0)
        val preloadEnd = (currentMediaIndex + perfProfile.queuePreloadCount).coerceAtMost(mediaItems.lastIndex)
        val sizePx = perfProfile.queuePreloadSizePx
        for (i in preloadStart..preloadEnd) {
            val artworkUri = mediaItems[i].mediaMetadata.artworkUri?.toString()?.resize(sizePx, sizePx) ?: continue
            val request = ImageRequest.Builder(context)
                .data(artworkUri)
                .size(sizePx, sizePx)
                .crossfade(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build()
            SingletonImageLoader.get(context).enqueue(request)
        }
    }

    
    var showSeekEffect by remember { mutableStateOf(false) }
    var seekDirection by remember { mutableStateOf("") }

    Box(
        modifier = modifier
    ) {
        
        AnimatedVisibility(
            visible = error != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .padding(32.dp)
                .align(Alignment.Center),
        ) {
            error?.let { playbackError ->
                PlaybackError(
                    error = playbackError,
                    retry = playerConnection::retry,
                )
            }
        }

        
        val listenTogetherManager = LocalListenTogetherManager.current
        val listenTogetherRoleState = listenTogetherManager?.role?.collectAsState(initial = RoomRole.NONE)
        val role = listenTogetherRoleState?.value
        val isSessionActive = listenTogetherManager?.isInRoom == true && role != null && role != RoomRole.NONE

        val isAppleMusicPortrait = playerBackground == PlayerBackgroundStyle.APPLE_MUSIC && !isLandscape
        val showHeader = error == null && !isLandscape && (!isAppleMusicPortrait || isSessionActive)
        val showArtwork = error == null && !isAppleMusicPortrait

        AnimatedVisibility(
            visible = showHeader || showArtwork,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .fillMaxSize()
                .then(if (!isLandscape) Modifier.statusBarsPadding() else Modifier),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = if (isLandscape) Arrangement.Center else Arrangement.Top
            ) {
                if (showHeader) {
                    ThumbnailHeader(
                        queueTitle = queueTitle,
                        albumTitle = mediaMetadata?.album?.title,
                        textColor = textBackgroundColor,
                        modifier = Modifier.graphicsLayer { alpha = headerAlpha }
                    )
                }

                if (showArtwork) {
                    BoxWithConstraints(
                        contentAlignment = Alignment.Center,
                        modifier = if (isLandscape) {
                            Modifier.weight(1f, false)
                        } else {
                            Modifier.fillMaxSize()
                        }
                    ) {
                        val dimensions = remember(maxWidth, maxHeight, isLandscape) {
                            calculateThumbnailDimensions(
                                containerWidth = maxWidth,
                                containerHeight = maxHeight,
                                horizontalPadding = 24.dp,
                                cornerRadius = 20.dp,
                                isLandscape = isLandscape
                            )
                        }

                        val onSeekCallback = remember {
                            { direction: String, showEffect: Boolean ->
                                seekDirection = direction
                                showSeekEffect = showEffect
                            }
                        }

                        val isScrollEnabled by remember(swipeThumbnail) {
                            derivedStateOf { swipeThumbnail && isPlayerExpanded() }
                        }

                        LazyHorizontalGrid(
                            state = thumbnailLazyGridState,
                            rows = GridCells.Fixed(1),
                            flingBehavior = rememberSnapFlingBehavior(thumbnailSnapLayoutInfoProvider),
                            userScrollEnabled = isScrollEnabled,
                            modifier = if (isLandscape) {
                                Modifier.size(dimensions.thumbnailSize + (24.dp * 2))
                            } else {
                                Modifier.fillMaxSize()
                            }
                        ) {
                            items(
                                items = mediaItems,
                                key = { item -> 
                                    item.mediaId.ifEmpty { "unknown_${item.hashCode()}" }
                                }
                            ) { item ->
                                ThumbnailItem(
                                    item = item,
                                    dimensions = dimensions,
                                    hidePlayerThumbnail = hidePlayerThumbnail,
                                    cropAlbumArt = cropAlbumArt,
                                    textBackgroundColor = textBackgroundColor,
                                    layoutDirection = layoutDirection,
                                    onSeek = onSeekCallback,
                                    playerConnection = playerConnection,
                                    context = context,
                                    lazyGridState = thumbnailLazyGridState,
                                    isLandscape = isLandscape,
                                    isListenTogetherGuest = isListenTogetherGuest,
                                    currentMediaId = mediaMetadata?.id,
                                    currentMediaThumbnail = mediaMetadata?.thumbnailUrl,
                                    playerBackground = playerBackground,
                                    onCardPositioned = onCardPositioned,
                                    isArtHidden = isArtHidden,
                                    isArtCovered = isArtHidden || headerAlpha <= 0f,
                                    isPlayerExpanded = isPlayerExpanded,
                                    perfProfile = perfProfile,
                                    onVideoFullScreen = onVideoFullScreen,
                                )
                            }
                        }
                    }
                }
            }
        }

        
        LaunchedEffect(showSeekEffect) {
            if (showSeekEffect) {
                delay(1000)
                showSeekEffect = false
            }
        }

        AnimatedVisibility(
            visible = showSeekEffect,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            SeekEffectOverlay(seekDirection = seekDirection)
        }
    }
}


@Composable
private fun ThumbnailHeader(
    queueTitle: String?,
    albumTitle: String?,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    val listenTogetherManager = LocalListenTogetherManager.current
    val listenTogetherRoleState = listenTogetherManager?.role?.collectAsState(initial = RoomRole.NONE)
    val role = listenTogetherRoleState?.value
    val isSessionActive = listenTogetherManager?.isInRoom == true && role != null && role != RoomRole.NONE
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 48.dp)
        ) {
            if (isSessionActive) {
                Text(
                    text = if (role == RoomRole.HOST) "Hosting Listen Together" else "Listening Together",
                    style = MaterialTheme.typography.titleMedium,
                    color = textColor
                )
            }
            val playingFrom = albumTitle ?: queueTitle 
            androidx.compose.animation.AnimatedContent(
                targetState = playingFrom,
                transitionSpec = { androidx.compose.animation.fadeIn() togetherWith androidx.compose.animation.fadeOut() },
                label = "NowPlayingAnimation"
            ) { text ->
                if (!text.isNullOrBlank()) {
                    if (isSessionActive) {
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.now_playing_label).uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                letterSpacing = 1.2.sp,
                                color = textColor.copy(alpha = 0.65f)
                            ),
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = text,
                            style = MaterialTheme.typography.titleMedium,
                            color = textColor.copy(alpha = 0.8f),
                            maxLines = 1,
                            modifier = Modifier.basicMarquee()
                        )
                    }
                }
            }
        }


    }
}


@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ThumbnailItem(
    item: MediaItem,
    dimensions: ThumbnailDimensions,
    hidePlayerThumbnail: Boolean,
    cropAlbumArt: Boolean,
    textBackgroundColor: Color,
    layoutDirection: LayoutDirection,
    onSeek: (String, Boolean) -> Unit,
    playerConnection: hyro.music.bish4l.playback.PlayerConnection,
    context: android.content.Context,
    lazyGridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    isLandscape: Boolean = false,
    isListenTogetherGuest: Boolean = false,
    currentMediaId: String? = null,
    currentMediaThumbnail: String? = null,
    playerBackground: PlayerBackgroundStyle = PlayerBackgroundStyle.DEFAULT,
    onCardPositioned: ((LayoutCoordinates) -> Unit)? = null,
    isArtHidden: Boolean = false,
    isArtCovered: Boolean = isArtHidden,
    isPlayerExpanded: () -> Boolean = { true },
    perfProfile: PerformanceProfile = PerformanceProfile(),
    onVideoFullScreen: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val isCurrentItem = item.mediaId == currentMediaId

    val incrementalSeekSkipEnabled by rememberPreference(SeekExtraSeconds, defaultValue = false)
    var skipMultiplier by remember { mutableIntStateOf(1) }
    var lastTapTime by remember { mutableLongStateOf(0L) }

    val canvasThumbnailAnimation by rememberPreference(CanvasThumbnailAnimationKey, defaultValue = true)

    // A music video's own picture takes the artwork's place, and the looping clip's.
    val musicVideo by MusicVideoEngine.state.collectAsState()
    val hasMusicVideo = isCurrentItem && !hidePlayerThumbnail && musicVideo.expected && musicVideo.videoId == item.mediaId
    val videoVisible = hasMusicVideo && !isArtCovered && isPlayerExpanded()
    val videoShowing = videoVisible && musicVideo.showing
    val artworkAlpha by animateFloatAsState(
        targetValue = if (videoShowing) 0f else 1f,
        animationSpec = tween(VIDEO_FADE_MS),
        label = "artworkAlpha",
    )

    Box(
        modifier = modifier
            .then(
                if (isLandscape) {
                    Modifier.size(dimensions.thumbnailSize + (24.dp * 2))
                } else {
                    Modifier
                        .width(dimensions.itemWidth)
                        .fillMaxSize()
                }
            )
            .padding(horizontal = 24.dp)
            .graphicsLayer {
                val layoutInfo = lazyGridState.layoutInfo
                val itemKey = item.mediaId.ifEmpty { "unknown_${item.hashCode()}" }
                val visibleItem = layoutInfo.visibleItemsInfo.find { it.key == itemKey }
                if (visibleItem != null) {
                    val center = layoutInfo.viewportEndOffset / 2f
                    val itemCenter = visibleItem.offset.x + (visibleItem.size.width / 2f)
                    val distance = kotlin.math.abs(itemCenter - center)
                    val fraction = (distance / visibleItem.size.width.toFloat()).coerceIn(0f, 1f)
                    
                    val targetScale = androidx.compose.ui.util.lerp(1f, 0.85f, fraction)
                    scaleX = targetScale
                    scaleY = targetScale
                    alpha = androidx.compose.ui.util.lerp(1f, 0.3f, fraction)
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { offset ->
                        if (isListenTogetherGuest) return@detectTapGestures

                        val currentPosition = playerConnection.player.currentPosition
                        val duration = playerConnection.player.duration

                        val now = System.currentTimeMillis()
                        if (incrementalSeekSkipEnabled && now - lastTapTime < 1000) {
                            skipMultiplier++
                        } else {
                            skipMultiplier = 1
                        }
                        lastTapTime = now

                        val skipAmount = 5000 * skipMultiplier

                        val leftBound = size.width * 0.33f
                        val rightBound = size.width * 0.66f

                        val isLeftSide = (layoutDirection == LayoutDirection.Ltr && offset.x < leftBound) ||
                                (layoutDirection == LayoutDirection.Rtl && offset.x > rightBound)
                        val isRightSide = (layoutDirection == LayoutDirection.Ltr && offset.x > rightBound) ||
                                (layoutDirection == LayoutDirection.Rtl && offset.x < leftBound)

                        if (isLeftSide) {
                            playerConnection.seekTo((currentPosition - skipAmount).coerceAtLeast(0))
                            onSeek(context.getString(R.string.seek_backward_dynamic, skipAmount / 1000), true)
                        } else if (isRightSide) {
                            playerConnection.seekTo((currentPosition + skipAmount).coerceAtMost(duration))
                            onSeek(context.getString(R.string.seek_forward_dynamic, skipAmount / 1000), true)
                        } else {
                            if (playerConnection.player.playWhenReady) {
                                playerConnection.pause()
                            } else {
                                playerConnection.play()
                            }
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(dimensions.thumbnailSize)
                .shadow(
                    elevation = if (isArtHidden || videoShowing) 0.dp else 4.dp,
                    ambientColor = Color.Black.copy(alpha = 0.75f),
                    spotColor = Color.Black.copy(alpha = 0.75f),
                    shape = RoundedCornerShape(20.dp),
                    clip = false
                )
                .clip(RoundedCornerShape(20.dp))
                .onGloballyPositioned { coords ->
                    if (isCurrentItem) {
                        onCardPositioned?.invoke(coords)
                    }
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = if (isArtHidden) 0f else artworkAlpha
                    }
            ) {
            if (hidePlayerThumbnail) {
                HiddenThumbnailPlaceholder(textBackgroundColor = textBackgroundColor)
            } else {
                val artworkUriToUse = if (item.mediaId == currentMediaId && !currentMediaThumbnail.isNullOrBlank()) {
                    currentMediaThumbnail
                } else {
                    item.mediaMetadata.artworkUri?.toString()
                }

                val imageSizePx = perfProfile.queuePreloadSizePx
                ThumbnailImage(
                    artworkUri = artworkUriToUse?.resize(imageSizePx, imageSizePx),
                    cropArtwork = true,
                    imageSizePx = imageSizePx
                )
            }
            
            if (canvasThumbnailAnimation && !hasMusicVideo && !perfProfile.isPowerSave && !perfProfile.reduceMotion && item.mediaId == currentMediaId && playerBackground != PlayerBackgroundStyle.APPLE_MUSIC) {
                var canvasArtwork by remember(item.mediaId) { mutableStateOf<CanvasArtwork?>(null) }
                var canvasFetchInFlight by remember(item.mediaId) { mutableStateOf(false) }
                val storefront = remember {
                    val country = Locale.getDefault().country
                    if (country.length == 2) country.lowercase(Locale.ROOT) else "us"
                }

                LaunchedEffect(item.mediaId) {
                    CanvasArtworkPlaybackCache.get(item.mediaId)?.let { cached ->
                        canvasArtwork = cached
                        return@LaunchedEffect
                    }

                    if (canvasFetchInFlight) return@LaunchedEffect
                    canvasFetchInFlight = true

                    val fetched = withContext(Dispatchers.IO) {
                        val metadata = item.metadata
                        val albumName = (metadata?.album?.title ?: item.mediaMetadata.albumTitle)?.toString()
                        val duration = metadata?.duration
                        
                        val songTitleRaw = item.mediaMetadata.title?.toString() ?: ""
                        val artistNameRaw = item.mediaMetadata.artist?.toString() ?: ""
                        
                        val songTitle = normalizeCanvasSongTitle(songTitleRaw)
                        val artistName = normalizeCanvasArtistName(artistNameRaw)
                        
                        linkedSetOf(
                            songTitle to artistName,
                            songTitleRaw to artistName,
                            songTitle to artistNameRaw,
                            songTitleRaw to artistNameRaw,
                        ).filter { (s, a) -> s.isNotBlank() && a.isNotBlank() }
                            .firstNotNullOfOrNull { (s, a) ->
                                
                                
                                if (!albumName.isNullOrBlank()) {
                                    AppleMusicCanvasProvider.getByAlbumArtist(
                                        album = albumName,
                                        artist = a,
                                        storefront = storefront
                                    )?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }?.let { return@firstNotNullOfOrNull it }
                                }

                                echomusicCanvasProvider.getBySongArtist(
                                    song = s,
                                    artist = a
                                )?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }
                                    ?: TidalCanvasProvider.getBySongArtist(
                                        song = s,
                                        artist = a,
                                        album = albumName
                                    )?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }
                                    ?: AppleMusicCanvasProvider.getBySongArtist(
                                        song = s,
                                        artist = a,
                                        album = albumName,
                                        storefront = storefront
                                    )?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }
                            }
                    }
                    
                    
                    
                    val requestedArtist = item.mediaMetadata.artist?.toString() ?: ""
                    val requestedTitle = item.mediaMetadata.title?.toString() ?: ""
                    
                    val validated = fetched?.let { artwork ->
                        val resultArtist = artwork.artist
                        val resultName = artwork.name
                        
                        
                        val artistMatches = if (resultArtist != null && requestedArtist.isNotBlank()) {
                            val normalizedResult = normalizeCanvasArtistName(resultArtist)
                            val normalizedRequested = normalizeCanvasArtistName(requestedArtist)
                            resultArtist.contains(requestedArtist, ignoreCase = true) || 
                            requestedArtist.contains(resultArtist, ignoreCase = true) ||
                            normalizedResult.contains(normalizedRequested, ignoreCase = true) ||
                            normalizedRequested.contains(normalizedResult, ignoreCase = true)
                        } else true

                        
                        
                        
                        
                        val requestedAlbum = item.mediaMetadata.albumTitle?.toString() ?: ""
                        val canvasAlbumName = artwork.albumName
                        val canvasSongName = artwork.name

                        val titleMatches = when {
                            
                            canvasAlbumName != null && requestedAlbum.isNotBlank() -> {
                                val normalizedCanvasAlbum = normalizeCanvasSongTitle(canvasAlbumName)
                                val normalizedRequestedAlbum = normalizeCanvasSongTitle(requestedAlbum)
                                canvasAlbumName.contains(requestedAlbum, ignoreCase = true) ||
                                requestedAlbum.contains(canvasAlbumName, ignoreCase = true) ||
                                normalizedCanvasAlbum.contains(normalizedRequestedAlbum, ignoreCase = true) ||
                                normalizedRequestedAlbum.contains(normalizedCanvasAlbum, ignoreCase = true)
                            }
                            
                            canvasSongName != null && requestedTitle.isNotBlank() -> {
                                val normalizedCanvasSong = normalizeCanvasSongTitle(canvasSongName)
                                val normalizedRequestedTitle = normalizeCanvasSongTitle(requestedTitle)
                                val normalizedRequestedAlbum = if (requestedAlbum.isNotBlank()) normalizeCanvasSongTitle(requestedAlbum) else ""
                                canvasSongName.contains(requestedTitle, ignoreCase = true) ||
                                requestedTitle.contains(canvasSongName, ignoreCase = true) ||
                                normalizedCanvasSong.contains(normalizedRequestedTitle, ignoreCase = true) ||
                                normalizedRequestedTitle.contains(normalizedCanvasSong, ignoreCase = true) ||
                                (requestedAlbum.isNotBlank() && (
                                    canvasSongName.contains(requestedAlbum, ignoreCase = true) ||
                                    requestedAlbum.contains(canvasSongName, ignoreCase = true) ||
                                    normalizedCanvasSong.contains(normalizedRequestedAlbum, ignoreCase = true) ||
                                    normalizedRequestedAlbum.contains(normalizedCanvasSong, ignoreCase = true)
                                ))
                            }
                            
                            else -> true
                        }

                        if (artistMatches && titleMatches) {
                            artwork
                        } else {
                            null
                        }
                    }
                    
                    canvasArtwork = validated
                    if (validated != null) {
                        CanvasArtworkPlaybackCache.put(item.mediaId, validated)
                    }
                    canvasFetchInFlight = false
                }

                if (playerBackground != PlayerBackgroundStyle.APPLE_MUSIC) {
                    canvasArtwork?.let { artwork ->
                        CanvasArtworkPlayer(
                            primaryUrl = artwork.animated,
                            fallbackUrl = artwork.videoUrl,
                            isPlaying = isPlaying && !isArtHidden && isPlayerExpanded(),
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }

        if (hasMusicVideo) {
            MusicVideoSurface(
                state = musicVideo,
                visible = videoVisible,
                isPlaying = isPlaying,
                modifier = Modifier.size(dimensions.thumbnailSize),
            )
            if (videoShowing) {
                val menuState = LocalMenuState.current
                val hazeState = LocalHazeState.current
                Box(Modifier.size(dimensions.thumbnailSize), contentAlignment = Alignment.Center) {
                    // The picture's own shape, so the buttons sit in its corner.
                    Box(Modifier.aspectRatio(musicVideo.aspect.coerceIn(0.3f, 4f)).fillMaxSize()) {
                        MusicVideoButtons(
                            state = musicVideo,
                            fullScreen = false,
                            onQuality = { menuState.show(hazeState = hazeState) { MusicVideoQualityList(menuState::dismiss) } },
                            onFullScreen = onVideoFullScreen,
                            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                        )
                    }
                }
            }
        }
}
}


@Composable
private fun HiddenThumbnailPlaceholder(
    textBackgroundColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_stat_hyro),
            contentDescription = stringResource(R.string.hide_player_thumbnail),
            tint = textBackgroundColor.copy(alpha = 0.7f),
            modifier = Modifier.size(120.dp)
        )
    }
}


/**
 * The big cover on the player; [artworkUri] is already resized to [sizePx]. Whatever moves or
 * replaces that cover asks for it here too: the same address and size means it is already in
 * memory, so it is there from the first frame.
 */
internal fun coverRequest(context: android.content.Context, artworkUri: String?, sizePx: Int): ImageRequest =
    ImageRequest.Builder(context)
        .data(artworkUri)
        .size(sizePx, sizePx)
        .crossfade(false)
        .memoryCachePolicy(CachePolicy.ENABLED)
        .diskCachePolicy(CachePolicy.ENABLED)
        .networkCachePolicy(CachePolicy.ENABLED)
        .build()


@Composable
private fun ThumbnailImage(
    artworkUri: String?,
    cropArtwork: Boolean,
    imageSizePx: Int = 768,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        val context = LocalContext.current
        var currentUrl by remember(artworkUri) {
            mutableStateOf(artworkUri)
        }
        val imageRequest = remember(currentUrl, imageSizePx) {
            coverRequest(context, currentUrl, imageSizePx)
        }
        AsyncImage(
            model = imageRequest,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.Center,
            error = painterResource(R.drawable.hyro_logo),
            fallback = painterResource(R.drawable.hyro_logo),
            onError = {
                val url = currentUrl
                if (url != null && url.contains("maxresdefault.jpg")) {
                    currentUrl = url.replace("maxresdefault.jpg", "hqdefault.jpg")
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}


@Composable
private fun SeekEffectOverlay(
    seekDirection: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = seekDirection,
        color = Color.White,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
            .padding(8.dp)
    )
}

internal fun normalizeCanvasSongTitle(raw: String): String {
    val stripped =
        raw
            .replace(Regex("\\s*\\[[^]]*]"), "")
            .replace(
                Regex(
                    "\\s*\\((?:feat\\.?|ft\\.?|featuring|with)\\b[^)]*\\)",
                    RegexOption.IGNORE_CASE,
                ),
                "",
            )
            .replace(
                Regex(
                    "\\s*\\((?:official\\s*)?(?:music\\s*)?(?:video|mv|lyrics?|audio|visualizer|live|remaster(?:ed)?|version|edit|mix|remix)[^)]*\\)",
                    RegexOption.IGNORE_CASE,
                ),
                "",
            )
            .replace(
                Regex(
                    "\\s*-\\s*(?:official\\s*)?(?:music\\s*)?(?:video|mv|lyrics?|audio|visualizer|live|remaster(?:ed)?|version|edit|mix|remix)\\b.*$",
                    RegexOption.IGNORE_CASE,
                ),
                "",
            )
            .replace(Regex("\\s+"), " ")
            .trim()

    return stripped
        .trim('-')
        .replace(Regex("\\s+"), " ")
        .trim()
}

internal fun normalizeCanvasArtistName(raw: String): String {
    val first =
        raw
            .split(
                Regex(
                    "(?:\\s*,\\s*|\\s*&\\s*|\\s+×\\s+|\\s+x\\s+|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bfeaturing\\b|\\bwith\\b)",
                    RegexOption.IGNORE_CASE,
                ),
                limit = 2,
            ).firstOrNull().orEmpty()

    return first.replace(Regex("\\s+"), " ").trim()
}

internal fun splitAndNormalizeArtists(raw: String): List<String> {
    return raw.split(
        Regex(
            "(?:\\s*,\\s*|\\s*&\\s*|\\s+×\\s+|\\s+x\\s+|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bfeaturing\\b|\\bwith\\b)",
            RegexOption.IGNORE_CASE,
        )
    ).map { it.replace(Regex("\\s+"), " ").trim() }
     .filter { it.isNotEmpty() }
}


