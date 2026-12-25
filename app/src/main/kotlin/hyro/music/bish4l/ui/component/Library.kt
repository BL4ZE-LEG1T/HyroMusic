

package hyro.music.bish4l.ui.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.roundToInt
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.WatchEndpoint
import hyro.music.bish4l.R
import hyro.music.bish4l.constants.CropAlbumArtKey
import hyro.music.bish4l.constants.LibraryViewType
import hyro.music.bish4l.db.entities.Album
import hyro.music.bish4l.db.entities.Artist
import hyro.music.bish4l.db.entities.Playlist
import hyro.music.bish4l.ui.menu.AlbumMenu
import hyro.music.bish4l.ui.menu.ArtistMenu
import hyro.music.bish4l.ui.menu.PlaylistMenu
import hyro.music.bish4l.ui.menu.YouTubePlaylistMenu
import hyro.music.bish4l.ui.utils.resize
import hyro.music.bish4l.utils.rememberPreference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
fun LibraryArtistListItem(
    navController: NavController,
    menuState: MenuState,
    coroutineScope: CoroutineScope,
    artist: Artist,
    modifier: Modifier = Modifier
) = ArtistListItem(
    artist = artist,
    trailingContent = {
        androidx.compose.material3.IconButton(
            onClick = {
                menuState.show {
                    ArtistMenu(
                        originalArtist = artist,
                        coroutineScope = coroutineScope,
                        onDismiss = menuState::dismiss
                    )
                }
            }
        ) {
            Icon(
                painter = painterResource(R.drawable.more_vert),
                contentDescription = null
            )
        }
    },
    modifier = modifier
        .fillMaxWidth()
        .clickable {
            navController.navigate("artist/${artist.id}")
        }
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryArtistGridItem(
    navController: NavController,
    menuState: MenuState,
    coroutineScope: CoroutineScope,
    artist: Artist,
    modifier: Modifier = Modifier
) = ArtistGridItem(
    artist = artist,
    fillMaxWidth = true,
    modifier = modifier
        .fillMaxWidth()
        .combinedClickable(
            onClick = {
                navController.navigate("artist/${artist.id}")
            },
            onLongClick = {
                menuState.show {
                    ArtistMenu(
                        originalArtist = artist,
                        coroutineScope = coroutineScope,
                        onDismiss = menuState::dismiss
                    )
                }
            }
        )
)

@Composable
fun LibraryAlbumListItem(
    modifier: Modifier = Modifier,
    navController: NavController,
    menuState: MenuState,
    album: Album,
    isActive: Boolean = false,
    isPlaying: Boolean = false
) = AlbumListItem(
    album = album,
    isActive = isActive,
    isPlaying = isPlaying,
    trailingContent = {
        androidx.compose.material3.IconButton(
            onClick = {
                menuState.show {
                    AlbumMenu(
                        originalAlbum = album,
                        navController = navController,
                        onDismiss = menuState::dismiss
                    )
                }
            }
        ) {
            Icon(
                painter = painterResource(R.drawable.more_vert),
                contentDescription = null
            )
        }
    },
    modifier = modifier
        .fillMaxWidth()
        .clickable {
            navController.navigate("album/${album.id}")
        }
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryAlbumGridItem(
    modifier: Modifier = Modifier,
    navController: NavController,
    menuState: MenuState,
    coroutineScope: CoroutineScope,
    album: Album,
    isActive: Boolean = false,
    isPlaying: Boolean = false
) = AlbumGridItem(
    album = album,
    isActive = isActive,
    isPlaying = isPlaying,
    coroutineScope = coroutineScope,
    fillMaxWidth = true,
    modifier = modifier
        .fillMaxWidth()
        .combinedClickable(
            onClick = {
                navController.navigate("album/${album.id}")
            },
            onLongClick = {
                menuState.show {
                    AlbumMenu(
                        originalAlbum = album,
                        navController = navController,
                        onDismiss = menuState::dismiss
                    )
                }
            }
        )
)

class DynamicCornerShape(private val cornerRadiusPxProvider: () -> Float) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val r = cornerRadiusPxProvider().coerceAtLeast(0f)
        return Outline.Rounded(
            RoundRect(
                left = 0f,
                top = 0f,
                right = size.width,
                bottom = size.height,
                cornerRadius = CornerRadius(r, r)
            )
        )
    }
}

@Composable
fun SpotifyPlaylistCover(
    thumbnails: List<String>,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
    showBorder: Boolean = true,
) {
    val cropAlbumArt by rememberPreference(CropAlbumArtKey, false)
    val validThumbnails = remember(thumbnails) { thumbnails.filter { it.isNotBlank() } }
    val context = LocalContext.current

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .clip(shape)
            .background(coverPlaceholder)
            .then(
                if (showBorder) {
                    Modifier.border(
                        width = 0.5.dp,
                        color = coverEdge,
                        shape = shape
                    )
                } else {
                    Modifier
                }
            )
    ) {
        Icon(
            painter = painterResource(R.drawable.music_note),
            contentDescription = null,
            tint = pageInk.copy(alpha = 0.6f),
            modifier = Modifier.fillMaxSize(0.45f)
        )

        when {
            validThumbnails.isEmpty() -> {
                // Shows the dark placeholder (#1C1C1E) with the music-note icon
            }
            validThumbnails.size == 1 -> {
                val resizedUrl = remember(validThumbnails) { validThumbnails[0].resize(544, 544) }
                val request = remember(resizedUrl, context) {
                    ImageRequest.Builder(context)
                        .data(resizedUrl)
                        .size(544, 544)
                        .memoryCacheKey(resizedUrl)
                        .diskCacheKey(resizedUrl)
                        .crossfade(false)
                        .memoryCachePolicy(coil3.request.CachePolicy.ENABLED)
                        .diskCachePolicy(coil3.request.CachePolicy.ENABLED)
                        .networkCachePolicy(coil3.request.CachePolicy.ENABLED)
                        .build()
                }
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = if (cropAlbumArt) ContentScale.Crop else ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                val thumb0 = validThumbnails.getOrNull(0)
                val thumb1 = validThumbnails.getOrNull(1)
                val thumb2 = validThumbnails.getOrNull(2) ?: thumb0
                val thumb3 = validThumbnails.getOrNull(3) ?: thumb1

                val req0 = remember(thumb0, context) {
                    val url = thumb0?.resize(544, 544)
                    ImageRequest.Builder(context).data(url).size(272, 272).memoryCacheKey(url).diskCacheKey(url).crossfade(false).build()
                }
                val req1 = remember(thumb1, context) {
                    val url = thumb1?.resize(544, 544)
                    ImageRequest.Builder(context).data(url).size(272, 272).memoryCacheKey(url).diskCacheKey(url).crossfade(false).build()
                }
                val req2 = remember(thumb2, context) {
                    val url = thumb2?.resize(544, 544)
                    ImageRequest.Builder(context).data(url).size(272, 272).memoryCacheKey(url).diskCacheKey(url).crossfade(false).build()
                }
                val req3 = remember(thumb3, context) {
                    val url = thumb3?.resize(544, 544)
                    ImageRequest.Builder(context).data(url).size(272, 272).memoryCacheKey(url).diskCacheKey(url).crossfade(false).build()
                }

                Column(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.weight(1f)) {
                        AsyncImage(
                            model = req0,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        AsyncImage(
                            model = req1,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                    Row(modifier = Modifier.weight(1f)) {
                        AsyncImage(
                            model = req2,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        AsyncImage(
                            model = req3,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            }
        }
    }
}

val PlaylistMorphEasing = CubicBezierEasing(0.26f, 0.0f, 0.16f, 1.0f)
const val PlaylistMorphDurationMs = 620

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

private fun smoothstep(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

private fun coverSizeFactor(p: Float): Float = 1f - (1f - p) * (1f - p)

private fun coverXFactor(p: Float): Float = smoothstep(p / 0.72f)

/**
 * Written while a row is measured and read while it is drawn. These are states because a row can be
 * drawn before its first measuring; it has to be drawn again with the real sizes.
 */
private class PairLayoutMetrics {
    var totalWidthPx by mutableIntStateOf(0)
    var colWidthPx by mutableIntStateOf(0)
    var gridCoverSizePx by mutableIntStateOf(1)
    var paddingHorizontalPx by mutableIntStateOf(0)
    var paddingVerticalGridPx by mutableIntStateOf(0)
    var coverGapPx by mutableIntStateOf(0)
    var listRowHeightPx by mutableIntStateOf(0)
    var listCoverSizePx by mutableIntStateOf(0)
    var cornerGridPx by mutableFloatStateOf(0f)
    var cornerListPx by mutableFloatStateOf(0f)
    var borderStrokePx by mutableFloatStateOf(1f)
    var isRtl by mutableStateOf(false)
}

@Composable
fun PlaylistViewToggle(
    viewType: LibraryViewType,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val pressScale = remember { Animatable(1f) }

    IconButton(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            coroutineScope.launch {
                pressScale.animateTo(
                    targetValue = 0.92f,
                    animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f)
                )
                pressScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.85f, stiffness = 260f)
                )
            }
            onToggle()
        },
        modifier = modifier
            .size(48.dp)
            .graphicsLayer {
                scaleX = pressScale.value
                scaleY = pressScale.value
            }
    ) {
        AnimatedContent(
            targetState = viewType,
            transitionSpec = {
                val enter = fadeIn(
                    animationSpec = tween(durationMillis = 420, easing = PlaylistMorphEasing)
                ) + scaleIn(
                    initialScale = 0.82f,
                    animationSpec = tween(durationMillis = 460, easing = PlaylistMorphEasing)
                )
                val exit = fadeOut(
                    animationSpec = tween(durationMillis = 280, easing = PlaylistMorphEasing)
                ) + scaleOut(
                    targetScale = 0.82f,
                    animationSpec = tween(durationMillis = 320, easing = PlaylistMorphEasing)
                )
                enter togetherWith exit
            },
            label = "PlaylistToggleIcon"
        ) { targetType ->
            val isList = targetType == LibraryViewType.LIST
            val rotation by animateFloatAsState(
                targetValue = if (isList) 90f else 0f,
                animationSpec = tween(durationMillis = 480, easing = PlaylistMorphEasing),
                label = "ToggleRotation"
            )
            Icon(
                painter = painterResource(
                    if (isList) R.drawable.grid_view else R.drawable.list
                ),
                contentDescription = stringResource(
                    if (isList) R.string.switch_to_grid_view else R.string.switch_to_list_view
                ),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .size(24.dp)
                    .graphicsLayer {
                        rotationZ = rotation
                    }
            )
        }
    }
}

@Composable
private fun rememberPlaylistSubtitle(playlist: Playlist): String {
    val remoteCount = playlist.playlist.remoteSongCount
    return if (playlist.songCount == 0 && remoteCount != null) {
        pluralStringResource(R.plurals.n_song, remoteCount, remoteCount)
    } else {
        pluralStringResource(R.plurals.n_song, playlist.songCount, playlist.songCount)
    }
}

private fun navigateToPlaylist(navController: NavController, playlist: Playlist) {
    if (!playlist.playlist.isEditable && playlist.songCount == 0 && playlist.playlist.remoteSongCount != 0) {
        navController.navigate("online_playlist/${playlist.playlist.browseId}")
    } else {
        navController.navigate("local_playlist/${playlist.id}")
    }
}

private fun openPlaylistMenu(
    menuState: MenuState,
    coroutineScope: CoroutineScope,
    playlist: Playlist
) {
    menuState.show {
        if (playlist.playlist.isEditable || playlist.songCount != 0) {
            PlaylistMenu(
                playlist = playlist,
                coroutineScope = coroutineScope,
                onDismiss = menuState::dismiss
            )
        } else {
            playlist.playlist.browseId?.let { browseId ->
                YouTubePlaylistMenu(
                    playlist = PlaylistItem(
                        id = browseId,
                        title = playlist.playlist.name,
                        author = null,
                        songCountText = null,
                        thumbnail = playlist.thumbnails.getOrNull(0) ?: "",
                        playEndpoint = WatchEndpoint(
                            playlistId = browseId,
                            params = playlist.playlist.playEndpointParams
                        ),
                        shuffleEndpoint = WatchEndpoint(
                            playlistId = browseId,
                            params = playlist.playlist.shuffleEndpointParams
                        ),
                        radioEndpoint = WatchEndpoint(
                            playlistId = "RDAMPL$browseId",
                            params = playlist.playlist.radioEndpointParams
                        ),
                        isEditable = false
                    ),
                    coroutineScope = coroutineScope,
                    onDismiss = menuState::dismiss
                )
            }
        }
    }
}

@Composable
private fun PlaylistTextBlock(
    playlist: Playlist,
    subtitleText: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (playlist.playlist.isPinned) {
                Icon(
                    painter = painterResource(R.drawable.ic_push_pin),
                    contentDescription = null,
                    tint = pageInk.copy(alpha = 0.7f),
                    modifier = Modifier
                        .size(14.dp)
                        .padding(end = 4.dp)
                )
            }
            Text(
                text = playlist.playlist.name,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = pageInk
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = subtitleText,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 14.sp,
                color = pageInk.copy(alpha = 0.6f)
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PairCoverTile(
    thumbnails: List<String>,
    listProgress: State<Float>,
    metrics: PairLayoutMetrics,
    isRightCard: Boolean,
    layoutIdTag: String,
) {
    val edge = coverEdge
    val coverShape = remember(metrics, listProgress) {
        DynamicCornerShape {
            val p = listProgress.value.coerceIn(0f, 1f)
            val tSizeY = coverSizeFactor(p)
            val minScale = metrics.listCoverSizePx.toFloat() / metrics.gridCoverSizePx.coerceAtLeast(1).toFloat()
            val currentScale = lerpFloat(1f, minScale, tSizeY).coerceAtLeast(0.05f)
            val visualCorner = lerpFloat(metrics.cornerGridPx, metrics.cornerListPx, tSizeY)
            visualCorner / currentScale
        }
    }

    Box(
        modifier = Modifier
            .layoutId(layoutIdTag)
            .graphicsLayer {
                val p = listProgress.value.coerceIn(0f, 1f)
                val tSizeY = coverSizeFactor(p)
                val tX = coverXFactor(p)
                val minScale = metrics.listCoverSizePx.toFloat() / metrics.gridCoverSizePx.coerceAtLeast(1).toFloat()
                val currentScale = lerpFloat(1f, minScale, tSizeY).coerceAtLeast(0.05f)
                val scaledW = metrics.gridCoverSizePx * currentScale

                val listLeftInset = metrics.paddingHorizontalPx.toFloat()
                val xLtr = if (isRightCard) {
                    lerpFloat((metrics.colWidthPx + metrics.paddingHorizontalPx).toFloat(), listLeftInset, tX)
                } else {
                    listLeftInset
                }
                translationX = if (metrics.isRtl) {
                    metrics.totalWidthPx - xLtr - scaledW
                } else {
                    xLtr
                }

                val listCoverY = if (isRightCard) {
                    metrics.listRowHeightPx + (metrics.listRowHeightPx - metrics.listCoverSizePx) / 2f
                } else {
                    (metrics.listRowHeightPx - metrics.listCoverSizePx) / 2f
                }
                translationY = lerpFloat(metrics.paddingVerticalGridPx.toFloat(), listCoverY, tSizeY)

                scaleX = currentScale
                scaleY = currentScale
                transformOrigin = TransformOrigin(0f, 0f)
                shape = coverShape
                clip = true
            }
            .drawWithContent {
                drawContent()
                val p = listProgress.value.coerceIn(0f, 1f)
                val tSizeY = coverSizeFactor(p)
                val minScale = metrics.listCoverSizePx.toFloat() / metrics.gridCoverSizePx.coerceAtLeast(1).toFloat()
                val currentScale = lerpFloat(1f, minScale, tSizeY).coerceAtLeast(0.05f)
                val visualCorner = lerpFloat(metrics.cornerGridPx, metrics.cornerListPx, tSizeY)
                val strokeW = (metrics.borderStrokePx / currentScale).coerceAtLeast(0.5f)
                val inset = strokeW / 2f
                val corner = (visualCorner / currentScale - inset).coerceAtLeast(0f)
                drawRoundRect(
                    color = edge,
                    topLeft = Offset(inset, inset),
                    size = Size(
                        (size.width - strokeW).coerceAtLeast(0f),
                        (size.height - strokeW).coerceAtLeast(0f)
                    ),
                    cornerRadius = CornerRadius(corner, corner),
                    style = Stroke(width = strokeW)
                )
            }
    ) {
        SpotifyPlaylistCover(
            thumbnails = thumbnails,
            modifier = Modifier.fillMaxSize(),
            shape = RectangleShape,
            showBorder = false
        )
    }
}

@Composable
private fun PairMenuButtonSlot(
    layoutIdTag: String,
    isList: Boolean,
    listProgress: State<Float>,
    onMenuClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .layoutId(layoutIdTag)
            .graphicsLayer {
                val p = listProgress.value.coerceIn(0f, 1f)
                val alphaSmooth = smoothstep((p - 0.72f) / 0.28f)
                alpha = alphaSmooth
                val s = 0.85f + 0.15f * alphaSmooth
                scaleX = s
                scaleY = s
            }
    ) {
        IconButton(
            onClick = onMenuClick,
            enabled = isList,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.more_vert),
                contentDescription = null,
                tint = pageInk.copy(alpha = 0.7f)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AnimatedLibraryPlaylistPair(
    navController: NavController,
    menuState: MenuState,
    coroutineScope: CoroutineScope,
    leftPlaylist: Playlist,
    rightPlaylist: Playlist?,
    isList: Boolean,
    listProgress: State<Float>,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val layoutDirection = LocalLayoutDirection.current
    val metrics = remember { PairLayoutMetrics() }

    val leftSubtitle = rememberPlaylistSubtitle(leftPlaylist)
    val rightSubtitle = rightPlaylist?.let { rememberPlaylistSubtitle(it) } ?: ""

    Layout(
        content = {
            // Interactive row/card hitboxes (bottom layer)
            Box(
                modifier = Modifier
                    .layoutId("leftClick")
                    .clip(RoundedCornerShape(10.dp))
                    .combinedClickable(
                        onClick = { navigateToPlaylist(navController, leftPlaylist) },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            openPlaylistMenu(menuState, coroutineScope, leftPlaylist)
                        }
                    )
            )
            if (rightPlaylist != null) {
                Box(
                    modifier = Modifier
                        .layoutId("rightClick")
                        .clip(RoundedCornerShape(10.dp))
                        .combinedClickable(
                            onClick = { navigateToPlaylist(navController, rightPlaylist) },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                openPlaylistMenu(menuState, coroutineScope, rightPlaylist)
                            }
                        )
                )
            }

            // Grid-only captions (tuck smoothly under covers while fading out)
            PlaylistTextBlock(
                playlist = leftPlaylist,
                subtitleText = leftSubtitle,
                modifier = Modifier
                    .layoutId("leftGridText")
                    .graphicsLayer {
                        val p = listProgress.value.coerceIn(0f, 1f)
                        val fade = smoothstep(1f - p / 0.24f)
                        alpha = fade
                        val tSizeY = coverSizeFactor(p)
                        val minScale = metrics.listCoverSizePx.toFloat() / metrics.gridCoverSizePx.coerceAtLeast(1).toFloat()
                        val scaledCoverSize = metrics.gridCoverSizePx * lerpFloat(1f, minScale, tSizeY).coerceAtLeast(0.05f)
                        val listCoverY = (metrics.listRowHeightPx - metrics.listCoverSizePx) / 2f
                        val coverY = lerpFloat(metrics.paddingVerticalGridPx.toFloat(), listCoverY, tSizeY)
                        val restTextY = (metrics.paddingVerticalGridPx + metrics.gridCoverSizePx + metrics.coverGapPx).toFloat()
                        val targetTextY = coverY + scaledCoverSize + metrics.coverGapPx * fade
                        translationX = 0f
                        translationY = targetTextY - restTextY
                    }
            )
            if (rightPlaylist != null) {
                PlaylistTextBlock(
                    playlist = rightPlaylist,
                    subtitleText = rightSubtitle,
                    modifier = Modifier
                        .layoutId("rightGridText")
                        .graphicsLayer {
                            val p = listProgress.value.coerceIn(0f, 1f)
                            val fade = smoothstep(1f - p / 0.24f)
                            alpha = fade
                            val tSizeY = coverSizeFactor(p)
                            val tX = coverXFactor(p)
                            val minScale = metrics.listCoverSizePx.toFloat() / metrics.gridCoverSizePx.coerceAtLeast(1).toFloat()
                            val scaledCoverSize = metrics.gridCoverSizePx * lerpFloat(1f, minScale, tSizeY).coerceAtLeast(0.05f)
                            val listCoverY = metrics.listRowHeightPx + (metrics.listRowHeightPx - metrics.listCoverSizePx) / 2f
                            val coverY = lerpFloat(metrics.paddingVerticalGridPx.toFloat(), listCoverY, tSizeY)
                            val restTextY = (metrics.paddingVerticalGridPx + metrics.gridCoverSizePx + metrics.coverGapPx).toFloat()
                            val targetTextY = coverY + scaledCoverSize + metrics.coverGapPx * fade
                            val restXLtr = (metrics.colWidthPx + metrics.paddingHorizontalPx).toFloat()
                            val currentXLtr = lerpFloat(restXLtr, metrics.paddingHorizontalPx.toFloat(), tX)
                            val rtlSign = if (metrics.isRtl) -1f else 1f
                            translationX = rtlSign * (currentXLtr - restXLtr)
                            translationY = targetTextY - restTextY
                        }
                )
            }

            // Covers (measured once at gridCoverSizePx, GPU-transformed smoothly via graphicsLayer)
            PairCoverTile(
                thumbnails = leftPlaylist.thumbnails,
                listProgress = listProgress,
                metrics = metrics,
                isRightCard = false,
                layoutIdTag = "leftCover"
            )
            if (rightPlaylist != null) {
                PairCoverTile(
                    thumbnails = rightPlaylist.thumbnails,
                    listProgress = listProgress,
                    metrics = metrics,
                    isRightCard = true,
                    layoutIdTag = "rightCover"
                )
            }

            // List-only captions (right of covers, appear only after covers clear the text slot)
            PlaylistTextBlock(
                playlist = leftPlaylist,
                subtitleText = leftSubtitle,
                modifier = Modifier
                    .layoutId("leftListText")
                    .graphicsLayer {
                        val p = listProgress.value.coerceIn(0f, 1f)
                        val reveal = smoothstep((p - 0.72f) / 0.28f)
                        alpha = reveal
                        val tSizeY = coverSizeFactor(p)
                        val minScale = metrics.listCoverSizePx.toFloat() / metrics.gridCoverSizePx.coerceAtLeast(1).toFloat()
                        val scaledW = metrics.gridCoverSizePx * lerpFloat(1f, minScale, tSizeY).coerceAtLeast(0.05f)
                        val coverRightEdge = metrics.paddingHorizontalPx.toFloat() + scaledW
                        val listTextStartX = (metrics.paddingHorizontalPx + metrics.listCoverSizePx + metrics.coverGapPx).toFloat()
                        val safePush = (coverRightEdge + metrics.coverGapPx - listTextStartX).coerceAtLeast(0f)
                        val dir = if (metrics.isRtl) -1f else 1f
                        translationX = dir * (safePush + 10.dp.toPx() * (1f - reveal))
                    }
            )
            if (rightPlaylist != null) {
                PlaylistTextBlock(
                    playlist = rightPlaylist,
                    subtitleText = rightSubtitle,
                    modifier = Modifier
                        .layoutId("rightListText")
                        .graphicsLayer {
                            val p = listProgress.value.coerceIn(0f, 1f)
                            val reveal = smoothstep((p - 0.72f) / 0.28f)
                            alpha = reveal
                            val tSizeY = coverSizeFactor(p)
                            val tX = coverXFactor(p)
                            val minScale = metrics.listCoverSizePx.toFloat() / metrics.gridCoverSizePx.coerceAtLeast(1).toFloat()
                            val scaledW = metrics.gridCoverSizePx * lerpFloat(1f, minScale, tSizeY).coerceAtLeast(0.05f)
                            val coverXLtr = lerpFloat(
                                (metrics.colWidthPx + metrics.paddingHorizontalPx).toFloat(),
                                metrics.paddingHorizontalPx.toFloat(),
                                tX
                            )
                            val coverRightEdge = coverXLtr + scaledW
                            val listTextStartX = (metrics.paddingHorizontalPx + metrics.listCoverSizePx + metrics.coverGapPx).toFloat()
                            val safePush = (coverRightEdge + metrics.coverGapPx - listTextStartX).coerceAtLeast(0f)
                            val dir = if (metrics.isRtl) -1f else 1f
                            translationX = dir * (safePush + 10.dp.toPx() * (1f - reveal))
                        }
                )
            }

            // Trailing 3-dot buttons (anchored strictly to final list-row trailing slots; never placed in Grid)
            PairMenuButtonSlot(
                layoutIdTag = "leftMenu",
                isList = isList,
                listProgress = listProgress,
                onMenuClick = { openPlaylistMenu(menuState, coroutineScope, leftPlaylist) }
            )
            if (rightPlaylist != null) {
                PairMenuButtonSlot(
                    layoutIdTag = "rightMenu",
                    isList = isList,
                    listProgress = listProgress,
                    onMenuClick = { openPlaylistMenu(menuState, coroutineScope, rightPlaylist) }
                )
            }
        },
        modifier = modifier.fillMaxWidth()
    ) { measurables, constraints ->
        val totalWidth = constraints.maxWidth
        val colWidthPx = totalWidth / 2
        val paddingHorizontalPx = 12.dp.roundToPx()
        val paddingVerticalGridPx = 12.dp.roundToPx()
        val coverGapPx = 12.dp.roundToPx()
        val listRowHeightPx = 76.dp.roundToPx()
        val listCoverSizePx = 64.dp.roundToPx()
        val menuSizePx = 48.dp.roundToPx()
        val gridCoverSizePx = (colWidthPx - paddingHorizontalPx * 2).coerceAtLeast(1)

        metrics.totalWidthPx = totalWidth
        metrics.colWidthPx = colWidthPx
        metrics.gridCoverSizePx = gridCoverSizePx
        metrics.paddingHorizontalPx = paddingHorizontalPx
        metrics.paddingVerticalGridPx = paddingVerticalGridPx
        metrics.coverGapPx = coverGapPx
        metrics.listRowHeightPx = listRowHeightPx
        metrics.listCoverSizePx = listCoverSizePx
        metrics.cornerGridPx = 12.dp.toPx()
        metrics.cornerListPx = 8.dp.toPx()
        metrics.borderStrokePx = 0.5.dp.toPx()
        metrics.isRtl = layoutDirection == LayoutDirection.Rtl

        val listTextWidthPx = (totalWidth - paddingHorizontalPx - listCoverSizePx - coverGapPx - menuSizePx - paddingHorizontalPx).coerceAtLeast(1)
        val gridTextConstraints = Constraints(minWidth = 0, maxWidth = gridCoverSizePx, minHeight = 0, maxHeight = Constraints.Infinity)
        val listTextConstraints = Constraints(minWidth = 0, maxWidth = listTextWidthPx, minHeight = 0, maxHeight = Constraints.Infinity)
        val fixedCoverConstraints = Constraints.fixed(gridCoverSizePx, gridCoverSizePx)
        val fixedMenuConstraints = Constraints.fixed(menuSizePx, menuSizePx)

        val leftCoverPlaceable = measurables.first { it.layoutId == "leftCover" }.measure(fixedCoverConstraints)
        val rightCoverPlaceable = measurables.firstOrNull { it.layoutId == "rightCover" }?.measure(fixedCoverConstraints)

        val leftGridTextPlaceable = measurables.first { it.layoutId == "leftGridText" }.measure(gridTextConstraints)
        val rightGridTextPlaceable = measurables.firstOrNull { it.layoutId == "rightGridText" }?.measure(gridTextConstraints)

        val leftListTextPlaceable = measurables.first { it.layoutId == "leftListText" }.measure(listTextConstraints)
        val rightListTextPlaceable = measurables.firstOrNull { it.layoutId == "rightListText" }?.measure(listTextConstraints)

        val leftMenuPlaceable = measurables.first { it.layoutId == "leftMenu" }.measure(fixedMenuConstraints)
        val rightMenuPlaceable = measurables.firstOrNull { it.layoutId == "rightMenu" }?.measure(fixedMenuConstraints)

        val maxGridTextHeight = maxOf(leftGridTextPlaceable.height, rightGridTextPlaceable?.height ?: 0)
        val gridHeightPx = paddingVerticalGridPx + gridCoverSizePx + coverGapPx + maxGridTextHeight + paddingVerticalGridPx
        val listTotalHeightPx = if (rightPlaylist != null) listRowHeightPx * 2 else listRowHeightPx

        val p = listProgress.value.coerceIn(0f, 1f)
        val pairHeightPx = lerpFloat(gridHeightPx.toFloat(), listTotalHeightPx.toFloat(), p).roundToInt().coerceAtLeast(1)

        val useListHitboxes = p >= 0.5f
        val leftClickPlaceable = measurables.first { it.layoutId == "leftClick" }.measure(
            if (useListHitboxes) {
                Constraints.fixed(totalWidth, listRowHeightPx)
            } else {
                Constraints.fixed(colWidthPx, pairHeightPx)
            }
        )
        val rightClickPlaceable = measurables.firstOrNull { it.layoutId == "rightClick" }?.measure(
            if (useListHitboxes) {
                Constraints.fixed(totalWidth, listRowHeightPx)
            } else {
                Constraints.fixed((totalWidth - colWidthPx).coerceAtLeast(1), pairHeightPx)
            }
        )

        layout(totalWidth, pairHeightPx) {
            if (useListHitboxes) {
                leftClickPlaceable.placeRelative(0, 0)
                rightClickPlaceable?.placeRelative(0, listRowHeightPx)
            } else {
                leftClickPlaceable.placeRelative(0, 0)
                rightClickPlaceable?.placeRelative(colWidthPx, 0)
            }

            if (p < 0.26f) {
                val gridTextY = paddingVerticalGridPx + gridCoverSizePx + coverGapPx
                leftGridTextPlaceable.placeRelative(paddingHorizontalPx, gridTextY)
                rightGridTextPlaceable?.placeRelative(colWidthPx + paddingHorizontalPx, gridTextY)
            }

            leftCoverPlaceable.place(0, 0)
            rightCoverPlaceable?.place(0, 0)

            if (p > 0.70f) {
                val listTextX = paddingHorizontalPx + listCoverSizePx + coverGapPx
                leftListTextPlaceable.placeRelative(
                    x = listTextX,
                    y = (listRowHeightPx - leftListTextPlaceable.height) / 2
                )
                rightListTextPlaceable?.placeRelative(
                    x = listTextX,
                    y = listRowHeightPx + (listRowHeightPx - rightListTextPlaceable.height) / 2
                )
            }

            if (p > 0.68f) {
                val menuX = totalWidth - paddingHorizontalPx - menuSizePx
                leftMenuPlaceable.placeRelative(
                    x = menuX,
                    y = (listRowHeightPx - menuSizePx) / 2
                )
                rightMenuPlaceable?.placeRelative(
                    x = menuX,
                    y = listRowHeightPx + (listRowHeightPx - menuSizePx) / 2
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AnimatedLibraryPlaylistItem(
    navController: NavController,
    menuState: MenuState,
    coroutineScope: CoroutineScope,
    playlist: Playlist,
    isList: Boolean,
    modifier: Modifier = Modifier,
    lookaheadScope: LookaheadScope? = null,
    gridCoverSizePx: Int = 0,
    itemIndex: Int = 0,
) {
    val haptic = LocalHapticFeedback.current
    val morphProgressState = animateFloatAsState(
        targetValue = if (isList) 1f else 0f,
        animationSpec = tween(durationMillis = PlaylistMorphDurationMs, easing = PlaylistMorphEasing),
        label = "PlaylistItemMorphProgress"
    )
    val subtitleText = rememberPlaylistSubtitle(playlist)
    val onClick = { navigateToPlaylist(navController, playlist) }
    val onLongClick = {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        openPlaylistMenu(menuState, coroutineScope, playlist)
    }
    val onMenuClick = { openPlaylistMenu(menuState, coroutineScope, playlist) }

    val density = LocalDensity.current
    val resolvedCornerShape = remember(density) {
        DynamicCornerShape {
            val p = morphProgressState.value.coerceIn(0f, 1f)
            with(density) { lerpFloat(12.dp.toPx(), 8.dp.toPx(), p) }
        }
    }

    Layout(
        content = {
            Box(
                modifier = Modifier.layoutId("cover")
            ) {
                SpotifyPlaylistCover(
                    thumbnails = playlist.thumbnails,
                    modifier = Modifier.fillMaxSize(),
                    shape = resolvedCornerShape
                )
            }

            PlaylistTextBlock(
                playlist = playlist,
                subtitleText = subtitleText,
                modifier = Modifier.layoutId("text")
            )

            Box(
                modifier = Modifier
                    .layoutId("menu")
                    .graphicsLayer {
                        val p = morphProgressState.value.coerceIn(0f, 1f)
                        val menuAlpha = smoothstep((p - 0.72f) / 0.28f)
                        alpha = menuAlpha
                        val s = 0.85f + 0.15f * menuAlpha
                        scaleX = s
                        scaleY = s
                    }
            ) {
                IconButton(
                    onClick = onMenuClick,
                    enabled = isList,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.more_vert),
                        contentDescription = null,
                        tint = pageInk.copy(alpha = 0.7f)
                    )
                }
            }
        },
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) { measurables, constraints ->
        val paddingHorizontalPx = 12.dp.roundToPx()
        val coverGapPx = 12.dp.roundToPx()
        val totalWidth = constraints.maxWidth
        val p = morphProgressState.value.coerceIn(0f, 1f)

        val coverMeasurable = measurables.first { it.layoutId == "cover" }
        val textMeasurable = measurables.first { it.layoutId == "text" }
        val menuMeasurable = measurables.first { it.layoutId == "menu" }

        if (isList) {
            val listHeightPx = 76.dp.roundToPx()
            val listCoverSizePx = 64.dp.roundToPx()
            val menuSizePx = 48.dp.roundToPx()

            val coverPlaceable = coverMeasurable.measure(
                Constraints.fixed(listCoverSizePx, listCoverSizePx)
            )
            val menuPlaceable = menuMeasurable.measure(
                Constraints.fixed(menuSizePx, menuSizePx)
            )

            val listTextWidthPx = (totalWidth - paddingHorizontalPx - listCoverSizePx - coverGapPx - menuSizePx - paddingHorizontalPx).coerceAtLeast(1)
            val textPlaceable = textMeasurable.measure(
                Constraints(minWidth = 0, maxWidth = listTextWidthPx, minHeight = 0, maxHeight = Constraints.Infinity)
            )

            layout(totalWidth, listHeightPx) {
                val coverY = (listHeightPx - listCoverSizePx) / 2
                coverPlaceable.placeRelative(paddingHorizontalPx, coverY)

                val textX = paddingHorizontalPx + listCoverSizePx + coverGapPx
                val textY = (listHeightPx - textPlaceable.height) / 2
                textPlaceable.placeRelative(textX, textY)

                if (p > 0.68f) {
                    val menuX = totalWidth - paddingHorizontalPx - menuSizePx
                    val menuY = (listHeightPx - menuSizePx) / 2
                    menuPlaceable.placeRelative(menuX, menuY)
                }
            }
        } else {
            val paddingVerticalGridPx = 12.dp.roundToPx()
            val resolvedGridCoverSizePx = (totalWidth - (paddingHorizontalPx * 2)).coerceAtLeast(1)

            val coverPlaceable = coverMeasurable.measure(
                Constraints.fixed(resolvedGridCoverSizePx, resolvedGridCoverSizePx)
            )

            val textPlaceable = textMeasurable.measure(
                Constraints(minWidth = 0, maxWidth = resolvedGridCoverSizePx, minHeight = 0, maxHeight = Constraints.Infinity)
            )

            val menuSizePx = 48.dp.roundToPx()
            menuMeasurable.measure(Constraints.fixed(menuSizePx, menuSizePx))

            val gridHeightPx = paddingVerticalGridPx + resolvedGridCoverSizePx + coverGapPx + textPlaceable.height + paddingVerticalGridPx

            layout(totalWidth, gridHeightPx) {
                coverPlaceable.placeRelative(paddingHorizontalPx, paddingVerticalGridPx)

                val textY = paddingVerticalGridPx + resolvedGridCoverSizePx + coverGapPx
                textPlaceable.placeRelative(paddingHorizontalPx, textY)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryPlaylistListItem(
    navController: NavController,
    menuState: MenuState,
    coroutineScope: CoroutineScope,
    playlist: Playlist,
    modifier: Modifier = Modifier
) {
    AnimatedLibraryPlaylistItem(
        navController = navController,
        menuState = menuState,
        coroutineScope = coroutineScope,
        playlist = playlist,
        isList = true,
        itemIndex = 0,
        modifier = modifier
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryPlaylistGridItem(
    navController: NavController,
    menuState: MenuState,
    coroutineScope: CoroutineScope,
    playlist: Playlist,
    modifier: Modifier = Modifier
) {
    AnimatedLibraryPlaylistItem(
        navController = navController,
        menuState = menuState,
        coroutineScope = coroutineScope,
        playlist = playlist,
        isList = false,
        itemIndex = 0,
        modifier = modifier
    )
}
