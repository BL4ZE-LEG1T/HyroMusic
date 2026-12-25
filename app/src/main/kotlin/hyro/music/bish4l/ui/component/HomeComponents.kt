package hyro.music.bish4l.ui.component

import hyro.music.bish4l.ui.utils.pictureRatio
import android.os.Build
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import hyro.music.bish4l.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import hyro.music.bish4l.ui.utils.LocalPerformanceProfile
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Size
import hyro.music.bish4l.ui.utils.resize
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import com.music.innertube.models.YTItem
import hyro.music.bish4l.db.entities.Album
import hyro.music.bish4l.db.entities.Playlist
import hyro.music.bish4l.db.entities.Song
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * SectionHeader: Bold, 22 sp with optional "See all" link on the right, matching Home card sections.
 */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    onSeeAllClick: (() -> Unit)? = null
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() <= 0.5f
    val titleColor = if (isDark) Color.White else MaterialTheme.colorScheme.onSurface

    Column(modifier = modifier.fillMaxWidth()) {
        Spacer(modifier = Modifier.height(48.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (onSeeAllClick != null) {
                Text(
                    text = "See all",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onSeeAllClick() }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
    }
}

/**
 * ListRow: Flat row, 62 dp tall, 46 dp cover with 8 dp radius and subtle Apple-style outline,
 * title (16 sp, medium) over artist (14 sp, muted), three-dots button, and thin divider.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ListRow(
    title: String,
    artist: String,
    thumbnailUrl: String?,
    showDivider: Boolean = true,
    horizontalPadding: Dp = 20.dp,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onMoreClick: (() -> Unit)? = onLongClick,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val isDark = MaterialTheme.colorScheme.surface.luminance() <= 0.5f
    val thumbShape = RoundedCornerShape(8.dp)
    val thumbContainerColor = if (isDark) Color(0xFF1C1C1E) else MaterialTheme.colorScheme.surfaceVariant
    val thumbBorderColor = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)
    val primaryTextColor = if (isDark) Color.White else MaterialTheme.colorScheme.onSurface

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onLongClick?.invoke()
                    }
                )
                .padding(horizontal = horizontalPadding),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val context = LocalContext.current
            val highResThumb = remember(thumbnailUrl) {
                thumbnailUrl?.resize(544, 544)
            }
            val imageRequest = remember(highResThumb) {
                ImageRequest.Builder(context)
                    .data(highResThumb)
                    .crossfade(false)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .size(160, 160)
                    .build()
            }
            // As high as the others, but wide when the song is a video.
            val coverRatio = remember(thumbnailUrl) { pictureRatio(thumbnailUrl) }
            Box(
                modifier = Modifier
                    .size(width = 46.dp * coverRatio, height = 46.dp)
                    .clip(thumbShape)
                    .background(thumbContainerColor)
                    .border(
                        width = 0.5.dp,
                        color = thumbBorderColor,
                        shape = thumbShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.music_note),
                    contentDescription = null,
                    tint = primaryTextColor.copy(alpha = 0.35f),
                    modifier = Modifier.size(18.dp)
                )
                if (!thumbnailUrl.isNullOrEmpty()) {
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(thumbShape)
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (artist.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = artist,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (onMoreClick != null) {
                IconButton(
                    onClick = onMoreClick,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = stringResource(R.string.more_options),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = horizontalPadding + 46.dp + 14.dp, end = horizontalPadding),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                thickness = 0.6.dp
            )
        }
    }
}

/**
 * CardRow: Apple-style square covers matching HomeCard dimensions (screenWidth * 0.40f),
 * 12 dp radius, subtle 0.5 dp outline border, 20 dp horizontal padding, and snap scrolling.
 * Hides completely if items.size < 3.
 */
@Composable
fun CardRow(
    title: String,
    items: List<Any>,
    onItemClick: (Any) -> Unit,
    onItemLongClick: ((Any) -> Unit)? = null,
    onSeeAllClick: (() -> Unit)? = null,
    cardWidth: Dp = homeCardReferenceWidth() * 0.40f,
    modifier: Modifier = Modifier
) {
    if (items.size < 3) return

    val lazyListState = rememberLazyListState()

    Column(modifier = modifier.fillMaxWidth()) {
        SectionHeader(
            title = title,
            onSeeAllClick = onSeeAllClick
        )
        LazyRow(
            state = lazyListState,
            flingBehavior = rememberSnapFlingBehavior(lazyListState),
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(
                items = items,
                key = { item ->
                    when (item) {
                        is YTItem -> item.id
                        is Song -> item.id
                        is Album -> item.id
                        is Playlist -> item.id
                        else -> item.hashCode()
                    }
                },
                contentType = { "home_card" }
            ) { item ->
                val itemTitle = when (item) {
                    is SongItem -> item.title
                    is AlbumItem -> item.title
                    is PlaylistItem -> item.title
                    is ArtistItem -> item.title
                    is Song -> item.title
                    is Album -> item.title
                    is Playlist -> item.playlist.name
                    else -> ""
                }
                val itemSubtitle = when (item) {
                    is SongItem -> item.artists.joinToString(", ") { it.name }
                    is AlbumItem -> item.artists?.joinToString(", ") { it.name }.orEmpty()
                    is PlaylistItem -> item.author?.name.orEmpty()
                    is ArtistItem -> ""
                    is Song -> item.artists.joinToString(", ") { it.name }
                    is Album -> item.artists.joinToString(", ") { it.name }
                    is Playlist -> ""
                    else -> ""
                }
                val isExplicit = when (item) {
                    is SongItem -> item.explicit
                    is AlbumItem -> item.explicit
                    is PlaylistItem -> item.explicit
                    is Song -> item.song.explicit
                    is Album -> item.album.explicit
                    else -> false
                }
                val isArtist = item is ArtistItem
                val thumbUrl = when (item) {
                    is SongItem -> item.thumbnail
                    is AlbumItem -> item.thumbnail
                    is PlaylistItem -> item.thumbnail
                    is ArtistItem -> item.thumbnail
                    is Song -> item.album?.thumbnailUrl ?: item.thumbnailUrl
                    is Album -> item.thumbnailUrl
                    is Playlist -> item.songThumbnails.firstOrNull()
                    else -> null
                }

                CardRowItem(
                    title = itemTitle,
                    subtitle = itemSubtitle,
                    thumbnailUrl = thumbUrl,
                    isExplicit = isExplicit,
                    isArtist = isArtist,
                    cardWidth = cardWidth,
                    onClick = { onItemClick(item) },
                    onLongClick = onItemLongClick?.let { { it(item) } }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CardRowItem(
    title: String,
    thumbnailUrl: String?,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    subtitle: String = "",
    isExplicit: Boolean = false,
    isArtist: Boolean = false,
    cardWidth: Dp = homeCardReferenceWidth() * 0.40f,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val isDark = MaterialTheme.colorScheme.surface.luminance() <= 0.5f
    val cardShape = RoundedCornerShape(12.dp)
    val containerColor = if (isDark) Color(0xFF1C1C1E) else MaterialTheme.colorScheme.surfaceVariant
    val borderColor = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)
    val primaryTextColor = if (isDark) Color.White else MaterialTheme.colorScheme.onSurface

    val context = LocalContext.current
    val density = LocalDensity.current
    val targetPx = with(density) { (cardWidth * 2).roundToPx().coerceAtLeast(544) }
    val highResThumb = remember(thumbnailUrl, targetPx) {
        thumbnailUrl?.resize(targetPx, targetPx)
    }
    val imageRequest = remember(highResThumb, targetPx) {
        val boundedPx = targetPx.coerceIn(256, 600)
        ImageRequest.Builder(context)
            .data(highResThumb)
            .crossfade(false)
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .size(boundedPx, boundedPx)
            .build()
    }

    Column(
        modifier = modifier
            .width(cardWidth)
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick?.invoke()
                }
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(cardShape)
                .background(containerColor)
                .border(
                    width = 0.5.dp,
                    color = borderColor,
                    shape = cardShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(if (isArtist) R.drawable.artist else R.drawable.music_note),
                contentDescription = null,
                tint = primaryTextColor.copy(alpha = 0.35f),
                modifier = Modifier.size(28.dp)
            )
            if (!thumbnailUrl.isNullOrEmpty()) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(cardShape)
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = primaryTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (isExplicit) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    painter = painterResource(R.drawable.explicit),
                    contentDescription = null,
                    tint = primaryTextColor.copy(alpha = 0.7f),
                    modifier = Modifier.size(13.dp)
                )
            }
        }
        if (!isArtist) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle.ifEmpty { " " },
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = primaryTextColor.copy(alpha = 0.60f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * ArtistCircle: 72 dp circle with subtle Apple-style outline and centered name below (1 line ellipsized).
 */
@Composable
fun ArtistCircle(
    name: String,
    thumbnailUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() <= 0.5f
    val containerColor = if (isDark) Color(0xFF1C1C1E) else MaterialTheme.colorScheme.surfaceVariant
    val borderColor = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)
    val primaryTextColor = if (isDark) Color.White else MaterialTheme.colorScheme.onSurface

    Column(
        modifier = modifier
            .width(84.dp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val context = LocalContext.current
        val highResThumb = remember(thumbnailUrl) {
            thumbnailUrl?.resize(544, 544)
        }
        val imageRequest = remember(highResThumb) {
            ImageRequest.Builder(context)
                .data(highResThumb)
                .crossfade(false)
                .diskCachePolicy(CachePolicy.ENABLED)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .size(192, 192)
                .build()
        }
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(containerColor)
                .border(
                    width = 0.5.dp,
                    color = borderColor,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.artist),
                contentDescription = null,
                tint = primaryTextColor.copy(alpha = 0.35f),
                modifier = Modifier.size(24.dp)
            )
            if (!thumbnailUrl.isNullOrEmpty()) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = name,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = primaryTextColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp)
        )
    }
}

/**
 * Home cards are sized for a window at most this wide (a large phone). Wider windows
 * (phone landscape, tablets) keep these card sizes and fit more cards per row, instead
 * of scaling every card with the window width.
 */
val HomeCardReferenceMaxWidth = 480.dp

/**
 * Width home cards are sized for: the window's shorter side, capped at
 * [HomeCardReferenceMaxWidth]. A phone rotated to landscape therefore sizes cards exactly
 * as in portrait.
 */
@Composable
fun homeCardReferenceWidth(): Dp {
    val configuration = LocalConfiguration.current
    return minOf(configuration.screenWidthDp, configuration.screenHeightDp).dp
        .coerceAtMost(HomeCardReferenceMaxWidth)
}

/**
 * Hero carousel card width. Phones in portrait keep the window width minus margins; wide
 * or short windows are capped so the 7:6 card stays within 60% of the window height and
 * neighbouring cards show beside it.
 */
@Composable
fun heroCardWidth(): Dp {
    val configuration = LocalConfiguration.current
    val byWidth = configuration.screenWidthDp.dp.coerceAtMost(HomeCardReferenceMaxWidth) - 40.dp
    val byHeight = configuration.screenHeightDp.dp * 0.6f * (7f / 6f)
    return minOf(byWidth, byHeight)
}

/**
 * HeroCarousel: Auto-sliding horizontal pager with visible peeking cards,
 * continuous scale/blur/alpha distance interpolation, and active card caption.
 */
@Composable
fun HeroCarousel(
    songs: List<SongItem>,
    isCarouselVisible: Boolean,
    onSongClick: (SongItem) -> Unit,
    modifier: Modifier = Modifier
) {
    if (songs.isEmpty()) return

    val configuration = LocalConfiguration.current
    val screenWidth = configuration.screenWidthDp.dp
    val cardWidth = heroCardWidth()
    // Narrow windows: one card fills the pager (unchanged). Wide windows: fixed-width cards
    // sit side by side.
    val isWideHero = cardWidth < screenWidth - 40.dp
    val heroPageSize = if (isWideHero) PageSize.Fixed(cardWidth) else PageSize.Fill
    val cardCornerRadius = 28.dp
    val cardGap = 12.dp

    val pagerState = rememberPagerState(pageCount = { songs.size })
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    // Check system reduce motion setting
    val reduceMotion = remember(context) {
        try {
            val resolver = context.contentResolver
            val animScale = android.provider.Settings.Global.getFloat(
                resolver,
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            val transScale = android.provider.Settings.Global.getFloat(
                resolver,
                android.provider.Settings.Global.TRANSITION_ANIMATION_SCALE,
                1f
            )
            animScale == 0f || transScale == 0f
        } catch (e: Exception) {
            false
        }
    }

    // Lifecycle check for pausing when backgrounded
    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember { mutableStateOf(true) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isResumed = (event == Lifecycle.Event.ON_RESUME)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Track user touch to pause auto-advance for ~7 seconds
    var lastUserTouchTime by remember { mutableLongStateOf(0L) }
    LaunchedEffect(pagerState.isScrollInProgress) {
        if (pagerState.isScrollInProgress) {
            lastUserTouchTime = System.currentTimeMillis()
        }
    }

    // Smooth ease-out animation curve
    val easeOutSpec = remember {
        tween<Float>(
            durationMillis = 800,
            easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
        )
    }

    // Auto-advance loop: ~3.6s, bounces at ends, pauses 7s after interaction
    var autoAdvanceForward by remember { mutableStateOf(true) }
    LaunchedEffect(songs.size, isResumed, isCarouselVisible, reduceMotion) {
        if (reduceMotion || songs.size <= 1) return@LaunchedEffect
        while (isActive) {
            delay(3600L)
            if (!isResumed || !isCarouselVisible) continue

            val timeSinceTouch = System.currentTimeMillis() - lastUserTouchTime
            if (timeSinceTouch < 7000L) {
                delay(7000L - timeSinceTouch)
                continue
            }
            if (pagerState.isScrollInProgress) continue

            val current = pagerState.currentPage
            val target = if (autoAdvanceForward) {
                if (current >= songs.size - 1) {
                    autoAdvanceForward = false
                    (current - 1).coerceAtLeast(0)
                } else {
                    current + 1
                }
            } else {
                if (current <= 0) {
                    autoAdvanceForward = true
                    (current + 1).coerceAtMost(songs.size - 1)
                } else {
                    current - 1
                }
            }

            if (target in 0 until songs.size) {
                pagerState.animateScrollToPage(target, animationSpec = easeOutSpec)
            }
        }
    }

    val glassBorderBrush = remember {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.35f),
                Color.White.copy(alpha = 0.05f)
            ),
            start = Offset.Zero,
            end = Offset.Infinite
        )
    }

    val cardShape = remember(cardCornerRadius) { RoundedCornerShape(cardCornerRadius) }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 20.dp),
            pageSize = heroPageSize,
            pageSpacing = cardGap,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            val song = songs.getOrNull(page) ?: return@HorizontalPager

            val perfProfile = LocalPerformanceProfile.current
            val heroImgPx = if (perfProfile.isLowEnd) 512 else 720
            val highResThumbnail = remember(song.thumbnail, heroImgPx) {
                song.thumbnail.resize(1200, 1200)
            }
            val imageRequest = remember(highResThumbnail, heroImgPx) {
                ImageRequest.Builder(context)
                    .data(highResThumbnail)
                    .size(heroImgPx, heroImgPx)
                    .crossfade(false)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .build()
            }

            Box(
                modifier = Modifier
                    .width(cardWidth)
                    .aspectRatio(7f / 6f)
                    .graphicsLayer {
                        val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                        val absOffset = kotlin.math.abs(pageOffset)

                        // Wide windows show neighbouring cards in full, so they stay flat and sharp.
                        if (!reduceMotion && !isWideHero) {
                            val scale = when {
                                absOffset <= 1f -> androidx.compose.ui.util.lerp(1.0f, 0.88f, absOffset)
                                else -> androidx.compose.ui.util.lerp(0.88f, 0.80f, (absOffset - 1f).coerceAtMost(1f))
                            }
                            scaleX = scale
                            scaleY = scale

                            rotationY = (-pageOffset.coerceIn(-1.5f, 1.5f) * 12f)
                            cameraDistance = 12f * density
                        }
                        shape = cardShape
                        clip = true
                    }
                    .clip(cardShape)
                    .background(Color(0xFF0B0B0D), cardShape)
                    .drawWithContent {
                        drawContent()

                        val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                        val absOffset = kotlin.math.abs(pageOffset).coerceIn(0f, 1f)
                        if (absOffset > 0.01f && !reduceMotion && perfProfile.tier == DeviceTier.HIGH) {
                            val sheenAlpha = (absOffset * 0.18f).coerceIn(0f, 0.18f)
                            val bandWidth = size.width * 0.35f
                            val shiftX = pageOffset * size.width * 0.8f
                            val centerX = size.width / 2f + shiftX

                            val tanAngle = 0.577f
                            val startX = centerX - bandWidth / 2f
                            val endX = centerX + bandWidth / 2f
                            val dy = size.height * tanAngle

                            val sheenBrush = Brush.linearGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0f),
                                    Color.White.copy(alpha = sheenAlpha),
                                    Color.White.copy(alpha = 0f)
                                ),
                                start = Offset(startX, 0f),
                                end = Offset(endX, dy)
                            )
                            drawRect(brush = sheenBrush)
                        }
                    }
                    .border(
                        width = 1.dp,
                        brush = glassBorderBrush,
                        shape = cardShape
                    )
                    .clickable {
                        if (pagerState.currentPage == page) {
                            onSongClick(song)
                        } else {
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(page, animationSpec = easeOutSpec)
                            }
                        }
                    }
            ) {
                // 1. Artwork Image layer: scaled 1.06 so blurred edge pixels never show inside card
                AsyncImage(
                    model = imageRequest,
                    contentDescription = song.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                            val absOffset = kotlin.math.abs(pageOffset)

                            scaleX = 1.06f
                            scaleY = 1.06f

                            if (perfProfile.allowSwipeBlurEffect && !reduceMotion && !isWideHero && absOffset >= 0.02f) {
                                val clampedOffset = absOffset.coerceAtMost(1f)
                                val ramp = clampedOffset * clampedOffset * (3f - 2f * clampedOffset)
                                val blurPx = (ramp * 10f) * density
                                if (blurPx >= 0.5f) {
                                    renderEffect = BlurEffect(blurPx, blurPx, TileMode.Clamp)
                                } else {
                                    renderEffect = null
                                }
                            } else {
                                renderEffect = null
                            }
                        }
                )

                // 2. Dim overlay layer: smoothstep ramp up to 0.35 alpha black
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                            val absOffset = kotlin.math.abs(pageOffset)
                            if (!reduceMotion && !isWideHero && absOffset >= 0.02f) {
                                val clampedOffset = absOffset.coerceAtMost(1f)
                                val ramp = clampedOffset * clampedOffset * (3f - 2f * clampedOffset)
                                alpha = (ramp * 0.35f).coerceIn(0f, 0.35f)
                            } else {
                                alpha = 0f
                            }
                        }
                        .background(Color.Black)
                )

                // 3. Bottom scrim: gradient transparent to black ~70% alpha over lower ~48% of card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.48f)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.70f)
                                )
                            )
                        )
                )

                // 4. Bottom-left overlaid text with 20dp padding, fades with page offset
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 20.dp)
                        .graphicsLayer {
                            val pageOffset = (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                            val absOffset = kotlin.math.abs(pageOffset)
                            this.alpha = if (isWideHero) 1f else (1f - absOffset * 2f).coerceIn(0f, 1f)
                        }
                ) {
                    Text(
                        text = stringResource(R.string.featured_label).uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 2.sp
                        ),
                        color = Color.White.copy(alpha = 0.70f),
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = song.title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.5).sp,
                            lineHeight = 32.sp
                        ),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = song.artists.joinToString(", ") { it.name },
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Normal
                        ),
                        color = Color.White.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

