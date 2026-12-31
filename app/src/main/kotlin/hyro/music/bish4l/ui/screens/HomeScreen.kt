package hyro.music.bish4l.ui.screens
import hyro.music.bish4l.ui.component.coverPlaceholder
import hyro.music.bish4l.ui.component.coverEdge
import hyro.music.bish4l.ui.component.pageInk
import hyro.music.bish4l.ui.component.isLightPage
import hyro.music.bish4l.ui.component.clickableWithBounds
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import hyro.music.bish4l.ui.component.CoverBackdrop
import hyro.music.bish4l.ui.component.listenTogetherOffered
import hyro.music.bish4l.ui.component.BetaBadge
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import hyro.music.bish4l.constants.PureBlackKey
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import kotlinx.coroutines.launch


import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.LocalOverscrollFactory
import hyro.music.bish4l.ui.utils.rememberIosOverscrollFactory
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier

import kotlin.math.absoluteValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.crossfade
import coil3.request.ImageRequest
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint
import com.music.innertube.models.YTItem
import com.music.innertube.pages.NewMusicVideos
import com.music.innertube.utils.completed
import com.music.innertube.YouTube
import hyro.music.bish4l.constants.GridItemSize
import hyro.music.bish4l.constants.GridItemsSizeKey
import hyro.music.bish4l.constants.GridThumbnailHeight
import hyro.music.bish4l.constants.RandomizeHomeOrderKey
import hyro.music.bish4l.constants.ShowSpeedDialKey
import hyro.music.bish4l.constants.SmallGridThumbnailHeight
import hyro.music.bish4l.db.entities.Album
import hyro.music.bish4l.db.entities.Artist
import hyro.music.bish4l.db.entities.LocalItem
import hyro.music.bish4l.db.entities.Playlist
import hyro.music.bish4l.db.entities.PlaylistEntity
import hyro.music.bish4l.db.entities.PlaylistSongMap
import hyro.music.bish4l.db.entities.Song
import hyro.music.bish4l.LocalDatabase
import hyro.music.bish4l.LocalListenTogetherManager
import hyro.music.bish4l.LocalPlayerAwareWindowInsets
import hyro.music.bish4l.LocalPlayerConnection
import hyro.music.bish4l.constants.ListenTogetherInTopBarKey
import hyro.music.link.together.RoomPhase
import hyro.music.link.together.RoomState
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import hyro.music.bish4l.models.toMediaMetadata
import hyro.music.bish4l.playback.queues.YouTubeQueue
import hyro.music.bish4l.R
import hyro.music.bish4l.ui.component.ArtistCircle
import hyro.music.bish4l.ui.component.CardRow
import hyro.music.bish4l.ui.component.HeroCarousel
import hyro.music.bish4l.ui.component.HomeCardReferenceMaxWidth
import hyro.music.bish4l.ui.component.heroCardWidth
import hyro.music.bish4l.ui.component.homeCardReferenceWidth
import hyro.music.bish4l.ui.component.ListRow
import hyro.music.bish4l.ui.component.SectionHeader
import hyro.music.bish4l.ui.component.LocalBottomSheetPageState
import hyro.music.bish4l.ui.component.LocalMenuState
import hyro.music.bish4l.ui.component.shimmer.ShimmerHost
import com.valentinilk.shimmer.LocalShimmerTheme
import com.valentinilk.shimmer.defaultShimmerTheme
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.runtime.CompositionLocalProvider
import hyro.music.bish4l.ui.menu.AlbumMenu
import hyro.music.bish4l.ui.menu.PlaylistMenu
import hyro.music.bish4l.ui.menu.SongMenu
import hyro.music.bish4l.ui.menu.YouTubeAlbumMenu
import hyro.music.bish4l.ui.menu.YouTubeArtistMenu
import hyro.music.bish4l.ui.menu.YouTubePlaylistMenu
import hyro.music.bish4l.ui.menu.YouTubeSongMenu
import hyro.music.bish4l.ui.utils.SnapLayoutInfoProvider
import hyro.music.bish4l.ui.utils.HomeOrder
import hyro.music.bish4l.ui.utils.VideoCardRatio
import hyro.music.bish4l.ui.utils.accountHome
import hyro.music.bish4l.ui.utils.isCoversTitle
import hyro.music.bish4l.ui.utils.cardRatio
import hyro.music.bish4l.ui.utils.resize
import hyro.music.bish4l.utils.rememberEnumPreference
import hyro.music.bish4l.utils.rememberPreference
import hyro.music.bish4l.viewmodels.CommunityPlaylistItem
import hyro.music.bish4l.viewmodels.HomeViewModel
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import hyro.music.bish4l.viewmodels.DailyDiscoverItem
import hyro.music.bish4l.viewmodels.isHiddenHomeSection
import hyro.music.bish4l.viewmodels.isLivePerformanceSectionTitle
import hyro.music.bish4l.viewmodels.isValidAlbumArtUrl
import kotlinx.coroutines.coroutineScope


private fun NavController.navigateToPlaylistItem(playlist: PlaylistItem) {
    when (val playlistId = playlist.id.removePrefix("VL")) {
        "LM" -> navigate("auto_playlist/liked")
        "SE" -> navigate("auto_playlist/downloaded")
        else -> navigate("online_playlist/$playlistId")
    }
}

private const val SECTION_START = "section_start:"
private const val HEADER_ITEM = "section_listen_now_header"
private const val HERO_ITEM = "section_hero_carousel"

sealed class HomeSection(val id: String, val baseWeight: Int) {
    open val layoutType: com.music.innertube.models.SectionLayoutType = com.music.innertube.models.SectionLayoutType.HORIZONTAL_SQUARE_CARDS
    
    data object HeroCarousel : HomeSection("hero_carousel", 1000)
    /** One list of songs under the big card, for a signed-in listener. */
    data object TopList : HomeSection("top_list", 100)
    data object SpeedDial : HomeSection("speed_dial", 100)
    data object AiRecommendations : HomeSection("ai_recommendations", 95)
    data object KeepListening : HomeSection("keep_listening", 90) { override val layoutType = com.music.innertube.models.SectionLayoutType.COMPACT_LIST }
    data object SuggestedForYou : HomeSection("suggested_for_you", 85) { override val layoutType = com.music.innertube.models.SectionLayoutType.COMPACT_LIST }
    data object QuickPicks : HomeSection("quick_picks", 80) { override val layoutType = com.music.innertube.models.SectionLayoutType.COMPACT_LIST }
    data object DailyDiscover : HomeSection("daily_discover", 70)
    data object CoversAndRemixes : HomeSection("covers_and_remixes", 40) { override val layoutType = com.music.innertube.models.SectionLayoutType.COMPACT_LIST }
    data object TopArtists : HomeSection("top_artists", 35) { override val layoutType = com.music.innertube.models.SectionLayoutType.HORIZONTAL_CIRCLES }
    data object LivePerformances : HomeSection("live_performances", 25) { override val layoutType = com.music.innertube.models.SectionLayoutType.COMPACT_LIST }
    data class SimilarRecommendation(val index: Int) : HomeSection("similar_recommendation_$index", 10)
    /** [own]: one of Hyro's own rows for a signed-in listener, not one YouTube sent. */
    data class HomePageSection(val index: Int, val own: Boolean = false) :
        HomeSection(if (own) "own_section_$index" else "home_page_section_$index", 10)
    data object MoodAndGenres : HomeSection("mood_and_genres", 5)
    data object NewReleases : HomeSection("new_releases", 6)
    data object MusicVideos : HomeSection("music_videos", 6)
}

@Composable
fun CommunityPlaylistCard(
    item: CommunityPlaylistItem,
    onClick: () -> Unit,
    onSongClick: (SongItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current
    val scope = rememberCoroutineScope()
    val isDark = !isLightPage

    val containerColor = if (isDark) {
        MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    }

    val dbPlaylist by database.playlistByBrowseId(item.playlist.id).collectAsState(initial = null)
    val isBookmarked = dbPlaylist?.playlist?.bookmarkedAt != null

    Card(
        modifier = modifier
            .width(320.dp)
            .height(420.dp),
        colors = CardDefaults.cardColors(
            containerColor = containerColor
        ),
        shape = RoundedCornerShape(28.dp),
        onClick = onClick
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                
                Box(
                    modifier = Modifier
                        .size(100.dp)
                        .clip(RoundedCornerShape(12.dp))
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(modifier = Modifier.weight(1f)) {
                            AsyncImage(
                                model = item.songs.getOrNull(0)?.thumbnail?.resize(544, 544),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                            )
                            AsyncImage(
                                model = item.songs.getOrNull(1)?.thumbnail?.resize(544, 544),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                            )
                        }
                        Row(modifier = Modifier.weight(1f)) {
                            AsyncImage(
                                model = item.songs.getOrNull(2)?.thumbnail?.resize(544, 544),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                            )
                            AsyncImage(
                                model = item.songs.getOrNull(3)?.thumbnail?.resize(544, 544),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = item.playlist.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = item.playlist.author?.name ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 1
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 16.dp)
            ) {
                item.songs.take(3).forEach { song ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .combinedClickable(onClick = { onSongClick(song) }),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AsyncImage(
                            model = song.thumbnail.resize(544, 544),
                            contentDescription = null,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = song.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            Text(
                                text = song.artists.joinToString(", ") { it.name },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
            ) {
                IconButton(
                    onClick = {
                        item.playlist.playEndpoint?.let {
                            playerConnection?.playQueue(YouTubeQueue(it))
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_widget_play),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp)
                    )
                }

                IconButton(
                    onClick = {
                        item.playlist.radioEndpoint?.let {
                            playerConnection?.playQueue(YouTubeQueue(it))
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f), CircleShape)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.radio),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(24.dp)
                    )
                }

                IconButton(
                    onClick = {
                        scope.launch(Dispatchers.IO) {
                            if (dbPlaylist?.playlist == null) {
                                database.transaction {
                                    val playlistEntity = PlaylistEntity(
                                        name = item.playlist.title,
                                        browseId = item.playlist.id,
                                        thumbnailUrl = item.playlist.thumbnail,
                                        remoteSongCount = item.playlist.songCountText?.split(" ")?.firstOrNull()?.toIntOrNull(),
                                        playEndpointParams = item.playlist.playEndpoint?.params,
                                        shuffleEndpointParams = item.playlist.shuffleEndpoint?.params,
                                        radioEndpointParams = item.playlist.radioEndpoint?.params
                                    ).toggleLike()
                                    insert(playlistEntity)
                                    scope.launch(Dispatchers.IO) {
                                        item.songs.ifEmpty {
                                            YouTube.playlist(item.playlist.id).completed()
                                                .getOrNull()?.songs.orEmpty()
                                        }.map { it.toMediaMetadata() }
                                            .onEach(::insert)
                                            .mapIndexed { index, song ->
                                                PlaylistSongMap(
                                                    songId = song.id,
                                                    playlistId = playlistEntity.id,
                                                    position = index,
                                                    setVideoId = song.setVideoId
                                                )
                                            }
                                            .forEach(::insert)
                                    }
                                }
                            } else {
                                database.transaction {
                                    val currentPlaylist = dbPlaylist!!.playlist
                                    update(currentPlaylist.toggleLike())
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f), CircleShape)
                ) {
                    Icon(
                        painter = painterResource(if (isBookmarked) R.drawable.library_add_check else R.drawable.library_add),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeCard(
    item: Any,
    cardWidth: Dp,
    modifier: Modifier = Modifier,
    aspectRatio: Float = 1f,
    navController: NavController? = null,
    onClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val mediaMetadata by playerConnection?.mediaMetadata?.collectAsState() ?: remember { mutableStateOf(null) }

    val targetItem: Any = when (item) {
        is DailyDiscoverItem -> item.recommendation
        is CommunityPlaylistItem -> item.playlist
        else -> item
    }

    val title: String
    val artist: String
    val isExplicit: Boolean
    val defaultArtworkUrl: String?

    when (targetItem) {
        is SongItem -> {
            title = targetItem.title
            artist = targetItem.artists.joinToString(", ") { it.name }
            isExplicit = targetItem.explicit
            defaultArtworkUrl = targetItem.thumbnail
        }
        is AlbumItem -> {
            title = targetItem.title
            artist = targetItem.artists?.joinToString(", ") { it.name }.orEmpty()
            isExplicit = targetItem.explicit
            defaultArtworkUrl = targetItem.thumbnail
        }
        is PlaylistItem -> {
            title = targetItem.title
            artist = targetItem.author?.name.orEmpty()
            isExplicit = targetItem.explicit
            defaultArtworkUrl = targetItem.thumbnail
        }
        is ArtistItem -> {
            title = targetItem.title
            artist = ""
            isExplicit = false
            defaultArtworkUrl = targetItem.thumbnail
        }
        is Song -> {
            title = targetItem.title
            artist = targetItem.artists.joinToString(", ") { it.name }
            isExplicit = targetItem.song.explicit
            defaultArtworkUrl = targetItem.album?.thumbnailUrl ?: targetItem.thumbnailUrl
        }
        is Album -> {
            title = targetItem.title
            artist = targetItem.artists.joinToString(", ") { it.name }
            isExplicit = targetItem.album.explicit
            defaultArtworkUrl = targetItem.thumbnailUrl
        }
        is Playlist -> {
            title = targetItem.playlist.name
            artist = ""
            isExplicit = false
            defaultArtworkUrl = targetItem.thumbnails.firstOrNull()
        }
        else -> {
            title = ""
            artist = ""
            isExplicit = false
            defaultArtworkUrl = null
        }
    }

    // Prefer square album cover over video thumbnail where available (only for 1:1 square cards)
    val localSong by produceState<Song?>(initialValue = null, targetItem) {
        if (targetItem is SongItem && aspectRatio == 1f) {
            value = database.song(targetItem.id).firstOrNull()
        }
    }
    val artworkUrl = if (aspectRatio == 1f) (localSong?.album?.thumbnailUrl ?: defaultArtworkUrl) else defaultArtworkUrl

    val density = LocalDensity.current
    val targetPxWidth = with(density) { (cardWidth * 2).roundToPx().coerceAtLeast(544) }
    val targetPxHeight = with(density) { ((cardWidth / aspectRatio) * 2).roundToPx().coerceAtLeast(544) }
    val resizedUrl = remember(artworkUrl, targetPxWidth, targetPxHeight) {
        // Not every video has the biggest picture, so wide cards don't ask for it.
        if (aspectRatio > 1f) artworkUrl?.resize(544, 306) else artworkUrl?.resize(targetPxWidth, targetPxHeight)
    }

    val defaultClickHandler: () -> Unit = {
        when (targetItem) {
            is SongItem -> {
                playerConnection?.playQueue(
                    YouTubeQueue(
                        targetItem.endpoint ?: WatchEndpoint(videoId = targetItem.id),
                        targetItem.toMediaMetadata()
                    )
                )
            }
            is AlbumItem -> {
                navController?.navigate("album/${targetItem.id}")
            }
            is PlaylistItem -> {
                navController?.navigateToPlaylistItem(targetItem)
            }
            is ArtistItem -> {
                navController?.navigate("artist/${targetItem.id}")
            }
            is Song -> {
                if (targetItem.id == mediaMetadata?.id) {
                    playerConnection?.togglePlayPause()
                } else {
                    playerConnection?.playQueue(
                        YouTubeQueue(
                            WatchEndpoint(videoId = targetItem.id),
                            targetItem.toMediaMetadata()
                        )
                    )
                }
            }
            is Album -> {
                navController?.navigate("album/${targetItem.id}")
            }
            is Playlist -> {
                navController?.navigate("local_playlist/${targetItem.id}")
            }
        }
    }

    val defaultLongClickHandler: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        menuState.show {
            when (targetItem) {
                is SongItem -> {
                    if (navController != null) {
                        YouTubeSongMenu(
                            song = targetItem,
                            navController = navController,
                            onDismiss = menuState::dismiss
                        )
                    }
                }
                is AlbumItem -> {
                    if (navController != null) {
                        YouTubeAlbumMenu(
                            albumItem = targetItem,
                            navController = navController,
                            onDismiss = menuState::dismiss
                        )
                    }
                }
                is PlaylistItem -> {
                    YouTubePlaylistMenu(
                        playlist = targetItem,
                        coroutineScope = scope,
                        onDismiss = menuState::dismiss
                    )
                }
                is ArtistItem -> {
                    YouTubeArtistMenu(
                        artist = targetItem,
                        onDismiss = menuState::dismiss
                    )
                }
                is Song -> {
                    if (navController != null) {
                        SongMenu(
                            originalSong = targetItem,
                            navController = navController,
                            onDismiss = menuState::dismiss
                        )
                    }
                }
                is Album -> {
                    if (navController != null) {
                        AlbumMenu(
                            originalAlbum = targetItem,
                            navController = navController,
                            onDismiss = menuState::dismiss
                        )
                    }
                }
            }
        }
    }

    Column(
        modifier = modifier
            .width(cardWidth)
            .combinedClickable(
                onClick = onClick ?: defaultClickHandler,
                onLongClick = defaultLongClickHandler
            )
    ) {
        val isArtistCard = targetItem is ArtistItem
        val cardShape = if (isArtistCard) CircleShape else RoundedCornerShape(12.dp)
        // Artwork: 12.dp rounded corners (or CircleShape for artists), 0.5.dp border white 12% alpha, #1C1C1E placeholder with music note icon
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspectRatio)
                .clip(cardShape)
                .background(coverPlaceholder)
                .border(
                    width = 0.5.dp,
                    color = coverEdge,
                    shape = cardShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(if (isArtistCard) R.drawable.artist else R.drawable.music_note),
                contentDescription = null,
                tint = pageInk.copy(alpha = 0.35f),
                modifier = Modifier.size(28.dp)
            )

            if (!artworkUrl.isNullOrEmpty()) {
                val cardImgRequest = remember(resizedUrl, targetPxWidth, targetPxHeight) {
                    val wPx = targetPxWidth.coerceIn(200, 600)
                    val hPx = targetPxHeight.coerceIn(200, 600)
                    ImageRequest.Builder(context)
                        .data(resizedUrl)
                        .size(wPx, hPx)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = cardImgRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(cardShape)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Line 1: Title, 14sp, white, Medium weight, maxLines = 1, TextOverflow.Ellipsis, inline explicit badge
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (isArtistCard) Arrangement.Center else Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = pageInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = if (isArtistCard) TextAlign.Center else TextAlign.Start,
                modifier = if (isArtistCard) Modifier.fillMaxWidth() else Modifier.weight(1f, fill = false)
            )
            if (isExplicit) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    painter = painterResource(R.drawable.explicit),
                    contentDescription = null,
                    tint = pageInk.copy(alpha = 0.7f),
                    modifier = Modifier.size(13.dp)
                )
            }
        }

        if (!isArtistCard) {
            Spacer(modifier = Modifier.height(2.dp))

            // Line 2: Artist only, 14sp, white at 60% alpha, same weight (Medium), maxLines = 1, ellipsis
            Text(
                text = artist.ifEmpty { " " },
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = pageInk.copy(alpha = 0.60f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DailyDiscoverCard(
    dailyDiscover: hyro.music.bish4l.viewmodels.DailyDiscoverItem,
    onClick: () -> Unit,
    navController: NavController,
    modifier: Modifier = Modifier
) {
    HomeCard(
        item = dailyDiscover,
        cardWidth = 160.dp,
        modifier = modifier,
        navController = navController,
        onClick = onClick
    )
}


// --- Hero Album Rail Tunable Parameters & Feature Flags ---
private const val HERO_ENABLE_VINYL_RECORD = false
private const val HERO_ENABLE_SPIN_ANIMATION = false
private const val HERO_ENABLE_RULER = false
private const val HERO_ENABLE_AUTOPLAY = false
private const val HERO_ENABLE_CARD_INTERNAL_OVERLAYS = false

private const val HERO_FAN_SPREAD = 0.58f
private const val HERO_FAN_OUTER_STEP = 0.28f
private const val HERO_FAN_TURN = 22f
private const val HERO_FAN_DIM_MAX = 0.45f
private const val HERO_SPRING_DAMPING = 0.85f
private val HERO_SPRING_STIFFNESS = Spring.StiffnessMediumLow

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen(
    navController: NavController,
    snackbarHostState: SnackbarHostState,
    viewModel: HomeViewModel = hiltViewModel(),
    onAccountClick: ((androidx.compose.ui.geometry.Rect?) -> Unit)? = null,
) {
    val homeContext = LocalContext.current
    val menuState = LocalMenuState.current
    val bottomSheetPageState = LocalBottomSheetPageState.current
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val haptic = LocalHapticFeedback.current

    var showAccountDialog by remember { mutableStateOf(false) }
    var accountIcon by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    if (showAccountDialog) {
        SettingDialoge(
            onDismissRequest = { showAccountDialog = false },
            onNavigate = { route ->
                showAccountDialog = false
                navController.navigate(route)
            },
            homeViewModel = viewModel,
            anchor = accountIcon,
        )
    }

    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()

    // Cards are sized for a window at most HomeCardReferenceMaxWidth wide, so landscape
    // phones and tablets show more cards per row instead of scaling every card up.
    val windowWidth = LocalConfiguration.current.screenWidthDp.dp
    val screenWidth = homeCardReferenceWidth()
    val cardWidth = screenWidth * 0.40f
    val liveColumnWidth = screenWidth - 20.dp - 20.dp - 34.dp
    // Two columns on phones in portrait; wider windows add columns of about 180dp cards.
    val gridColumns = (((windowWidth - 40.dp + 12.dp) / (180.dp + 12.dp)).toInt()).coerceIn(2, 6)

    val quickPicks by viewModel.quickPicks.collectAsState()
    val livePerformances by viewModel.livePerformances.collectAsState()
    val coversAndRemixes by viewModel.coversAndRemixes.collectAsState()
    val heroSongs by viewModel.heroSongs.collectAsState()
    val aiRecommendedPlaylist by viewModel.aiRecommendedPlaylist.collectAsState()
    val keepListening by viewModel.keepListening.collectAsState()
    val heavyRotation by viewModel.heavyRotation.collectAsState()
    val suggestedForYou by viewModel.suggestedForYou.collectAsState()
    val topArtists by viewModel.topArtists.collectAsState()
    val similarRecommendations by viewModel.similarRecommendations.collectAsState()
    val homePage by viewModel.shownHomePage.collectAsState()
    val ownSections by viewModel.ownSections.collectAsState()
    val topList by viewModel.topList.collectAsState()
    val topListPending by viewModel.topListPending.collectAsState()
    val explorePage by viewModel.explorePage.collectAsState()
    val dailyDiscover by viewModel.dailyDiscover.collectAsState()
    val isLiveFallbackAllowed by viewModel.isLiveFallbackAllowed.collectAsState()
    val isLoggedIn by viewModel.isLoggedIn.collectAsState()

    val ytLiveSection = if (isLoggedIn) {
        homePage?.sections?.firstOrNull { isLivePerformanceSectionTitle(it.title) }
    } else null

    val ytLiveSongs = remember(ytLiveSection) {
        ytLiveSection?.items?.filterIsInstance<SongItem>().orEmpty()
    }

    val localLiveSongs = livePerformances.orEmpty()

    val effectiveLiveSongs = remember(isLoggedIn, ytLiveSongs, localLiveSongs, isLiveFallbackAllowed) {
        when {
            isLoggedIn && ytLiveSongs.isNotEmpty() -> ytLiveSongs
            !isLoggedIn && localLiveSongs.isNotEmpty() -> localLiveSongs
            isLoggedIn && isLiveFallbackAllowed && localLiveSongs.isNotEmpty() -> localLiveSongs
            else -> emptyList()
        }
    }

    val ytCoversSection = if (isLoggedIn) {
        homePage?.sections?.firstOrNull {
            val t = it.title.trim().lowercase()
            t.contains("covers and remixes") || t.contains("covers & remixes")
        }
    } else null

    val ytCoversSongs = remember(ytCoversSection) {
        ytCoversSection?.items?.filterIsInstance<SongItem>().orEmpty()
    }

    val effectiveCoversSongs = remember(coversAndRemixes, ytCoversSongs) {
        if (ytCoversSongs.isNotEmpty()) ytCoversSongs else coversAndRemixes.orEmpty()
    }

    val chunkedQuickPicks = remember(quickPicks) {
        quickPicks?.distinctBy { it.id }?.chunked(2)
    }
    val quickPicksSongItems = remember(quickPicks) {
        quickPicks?.map { s ->
            com.music.innertube.models.SongItem(
                id = s.id,
                title = s.title,
                artists = s.artists.map { com.music.innertube.models.Artist(it.name, it.id) },
                album = s.song.albumId?.let { com.music.innertube.models.Album(s.album?.title ?: "", it) },
                duration = s.song.duration,
                thumbnail = s.thumbnailUrl ?: ""
            )
        } ?: emptyList()
    }
    val filteredSuggestedForYou = remember(suggestedForYou) {
        (suggestedForYou ?: emptyList()).filterIsInstance<com.music.innertube.models.SongItem>()
    }
    val homePageSongs = remember(homePage) {
        homePage?.sections?.flatMap { it.items }?.filterIsInstance<com.music.innertube.models.SongItem>() ?: emptyList()
    }
    val chunkedMoodAndGenres = remember(explorePage) {
        explorePage?.moodAndGenres?.distinctBy { it.title }?.chunked(2)
    }

    val allLocalItems by viewModel.allLocalItems.collectAsState()
    val allYtItems by viewModel.allYtItems.collectAsState()
    val speedDialItems by viewModel.speedDialItems.collectAsState()
    val selectedChip by viewModel.selectedChip.collectAsState()

    val isLoading: Boolean by viewModel.isLoading.collectAsState()
    val isLoadingMore: Boolean by viewModel.isLoadingMore.collectAsState()
    val hasReachedEnd: Boolean by viewModel.hasReachedEnd.collectAsState()
    val loadMoreFailed: Boolean by viewModel.loadMoreFailed.collectAsState()
    val isMoodAndGenresLoading = isLoading && explorePage?.moodAndGenres == null

    val ink = pageInk
    val homeShimmerTheme = remember(ink) {
        defaultShimmerTheme.copy(
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = 1400,
                    easing = LinearEasing,
                ),
                repeatMode = RepeatMode.Restart,
            ),
            shaderColors = listOf(
                ink.copy(alpha = 0.08f),
                ink.copy(alpha = 0.14f),
                ink.copy(alpha = 0.08f),
            ),
        )
    }
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val isRandomizing by viewModel.isRandomizing.collectAsState()
    val pullRefreshState = rememberPullToRefreshState()

    val quickPicksLazyGridState = rememberLazyGridState()
    
    val accountName by viewModel.accountName.collectAsState()
    val accountImageUrl by viewModel.accountImageUrl.collectAsState()
    val (randomizeHomeOrder) = rememberPreference(RandomizeHomeOrderKey, true)
    val (showSpeedDial) = rememberPreference(ShowSpeedDialKey, true)

    val url = if (isLoggedIn) accountImageUrl else null

    val scope = rememberCoroutineScope()
    
    var randomizeJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    val lazylistState = rememberLazyListState()
    var ambientArtworkUrl by remember { mutableStateOf<String?>(null) }
    val gridItemSize by rememberEnumPreference(GridItemsSizeKey, GridItemSize.BIG)
    val currentGridHeight = if (gridItemSize == GridItemSize.BIG) GridThumbnailHeight else SmallGridThumbnailHeight
    val backStackEntry by navController.currentBackStackEntryAsState()
    val scrollToTop =
        backStackEntry?.savedStateHandle?.getStateFlow("scrollToTop", false)?.collectAsState()


    val randomSeed by rememberSaveable { mutableLongStateOf(System.currentTimeMillis()) }

    val foundInSettings = stringResource(R.string.found_in_settings_content)
    val forFansOfFormat = stringResource(R.string.daily_discover_for_fans_of)
    val dailyDiscoverTitle = stringResource(R.string.your_daily_discover)
    val newReleasesTitle = stringResource(R.string.new_release_albums)
    val musicVideosTitle = stringResource(R.string.music_videos).let { title ->
        // YouTube sends some accounts a row with this name too.
        if (homePage?.sections?.any { it.title.trim().equals(title, ignoreCase = true) } == true) stringResource(R.string.new_music_videos) else title
    }

    LaunchedEffect(scrollToTop?.value) {
        if (scrollToTop?.value == true) {
            lazylistState.animateScrollToItem(0)
            backStackEntry?.savedStateHandle?.set("scrollToTop", false)
        }
    }

    LaunchedEffect(isLoading, isRefreshing, isLoadingMore, hasReachedEnd, loadMoreFailed, homePage?.continuation) {
        if (isRefreshing || isLoadingMore || hasReachedEnd || loadMoreFailed) return@LaunchedEffect
        val continuation = homePage?.continuation ?: return@LaunchedEffect

        snapshotFlow {
            lazylistState.layoutInfo.visibleItemsInfo.any { it.key == "real_sections_end_marker" }
        }.collect { isEndMarkerVisible ->
            if (isEndMarkerVisible && !viewModel.isLoadingMore.value && !viewModel.hasReachedEnd.value && !viewModel.loadMoreFailed.value) {
                viewModel.loadMoreYouTubeItems(continuation)
            }
        }
    }

    NetworkReload(
        onReload = viewModel::refresh
    )

    if (selectedChip != null) {
        BackHandler(enabled = !menuState.isVisible && !bottomSheetPageState.isVisible && !showAccountDialog) {
            
            viewModel.toggleChip(selectedChip)
        }
    }

    val ytGridItem: @Composable (YTItem) -> Unit = { item ->
        HomeCard(
            item = item,
            cardWidth = cardWidth,
            navController = navController
        )
    }

    val homeOrder = rememberSaveable(selectedChip, randomizeHomeOrder, isLoggedIn, saver = HomeOrder.Saver) { HomeOrder() }
    LaunchedEffect(homeOrder) {
        snapshotFlow {
            lazylistState.layoutInfo.visibleItemsInfo.mapNotNull { item ->
                (item.key as? String)?.takeIf { it.startsWith(SECTION_START) }?.removePrefix(SECTION_START)
            }
        }.collect(homeOrder::saw)
    }
    LaunchedEffect(isRefreshing) {
        if (isRefreshing && lazylistState.firstVisibleItemIndex == 0) homeOrder.forget()
    }

    val homeSections = remember(
        homeOrder,
        speedDialItems,
        quickPicks,
        effectiveLiveSongs,
        effectiveCoversSongs,
        dailyDiscover,
        keepListening,
        heavyRotation,
        similarRecommendations,
        homePage?.sections,
        homePage?.continuation,
        ownSections,
        topList,
        topListPending,
        explorePage?.newReleaseAlbums,
        explorePage?.newMusicVideos,
        explorePage?.moodAndGenres,
        aiRecommendedPlaylist,
        suggestedForYou,
        topArtists,
        randomizeHomeOrder,
        randomSeed,
        showSpeedDial,
        isLoggedIn,
        isLoading,
        isRefreshing,
        isLoadingMore,
        hasReachedEnd
    ) {
        val list = mutableListOf<HomeSection>()
        // Sections that draw a row of the account's YouTube page.
        val inPlace = mutableSetOf<HomeSection>()

        // 1. Hero carousel first
        list.add(HomeSection.HeroCarousel)
        if (isLoggedIn && (topList != null || topListPending)) list.add(HomeSection.TopList)
        val coversOnTop = isLoggedIn && topList?.title?.let(::isCoversTitle) == true

        // 2. Suggested For You
        if (suggestedForYou?.isNotEmpty() == true || quickPicks?.isNotEmpty() == true || homePage?.sections?.any { it.items.any { item -> item is SongItem } } == true) {
            list.add(HomeSection.SuggestedForYou)
        }

        // 3. Speed Dial
        if (showSpeedDial && speedDialItems.isNotEmpty()) list.add(HomeSection.SpeedDial)

        // 4. AI Recommendations
        if (aiRecommendedPlaylist != null && aiRecommendedPlaylist!!.second.isNotEmpty()) list.add(HomeSection.AiRecommendations)

        // 5. Quick Picks
        if (quickPicks?.isNotEmpty() == true) list.add(HomeSection.QuickPicks)

        // 6. Keep Listening
        if (keepListening?.isNotEmpty() == true) list.add(HomeSection.KeepListening)

        // 7. New Releases
        if (explorePage?.newReleaseAlbums?.isNotEmpty() == true) list.add(HomeSection.NewReleases)

        // 8. YouTube Home Page Sections
        homePage?.sections?.forEachIndexed { i, section ->
            val titleLower = section.title.trim().lowercase()
            val browseId = section.endpoint?.browseId

            if (isLoggedIn) {
                val row = when {
                    section.title == topList?.title || (coversOnTop && isCoversTitle(section.title)) -> return@forEachIndexed
                    isHiddenHomeSection(titleLower, browseId) -> return@forEachIndexed
                    isLivePerformanceSectionTitle(section.title) -> HomeSection.LivePerformances.also { inPlace += it }
                    section === ytCoversSection && ytCoversSongs.isNotEmpty() -> HomeSection.CoversAndRemixes.also { inPlace += it }
                    else -> HomeSection.HomePageSection(i)
                }
                if (row !in list) list.add(row)
                return@forEachIndexed
            }

            // Dedicated sections handle Live performances and Covers & remixes
            if (isLivePerformanceSectionTitle(section.title)) return@forEachIndexed
            if (titleLower.contains("covers and remixes") || titleLower.contains("covers & remixes")) return@forEachIndexed

            if (isHiddenHomeSection(titleLower, browseId)) return@forEachIndexed

            if (browseId == "FEmusic_new_releases" || titleLower.contains("new release") || titleLower.contains("latest release")) return@forEachIndexed
            if (titleLower.contains("listen again") || titleLower.contains("recently played") || titleLower.contains("forgotten favorites")) return@forEachIndexed
            if (titleLower.contains("quick picks") || titleLower.contains("start radio")) return@forEachIndexed
            if (titleLower.contains("mixed for you") && aiRecommendedPlaylist != null && aiRecommendedPlaylist!!.second.isNotEmpty()) return@forEachIndexed

            list.add(HomeSection.HomePageSection(i))
        }

        if (isLoggedIn) ownSections.indices.forEach { list.add(HomeSection.HomePageSection(it, own = true)) }

        // 9. Similar Recommendations ("For Fans of...")
        val validSimilarRecs = similarRecommendations?.mapIndexedNotNull { idx, rec ->
            if (rec.items.size >= 3) idx else null
        } ?: emptyList()
        validSimilarRecs.forEach { idx ->
            list.add(HomeSection.SimilarRecommendation(idx))
        }

        // 10. Music videos
        if (explorePage?.newMusicVideos?.isNotEmpty() == true) {
            list.add(HomeSection.MusicVideos)
        }

        // 11. Covers and Remixes
        if (effectiveCoversSongs.isNotEmpty() && HomeSection.CoversAndRemixes !in list && !coversOnTop) {
            list.add(HomeSection.CoversAndRemixes)
        }

        // 12. Live Performances (ALWAYS AFTER Covers and remixes)
        if (effectiveLiveSongs.isNotEmpty() && HomeSection.LivePerformances !in list) {
            list.add(HomeSection.LivePerformances)
        }

        // 13. Top Artists
        if (topArtists?.isNotEmpty() == true) {
            list.add(HomeSection.TopArtists)
        }

        // 14. Daily Discover
        if (dailyDiscover?.isNotEmpty() == true) list.add(HomeSection.DailyDiscover)

        // 15. Mood & Genres
        if (explorePage?.moodAndGenres?.isNotEmpty() == true) list.add(HomeSection.MoodAndGenres)

        val wanted = if (isLoggedIn) {
            accountHome(
                sections = list,
                youTubeTitles = homePage?.sections.orEmpty().map { it.title },
                inPlace = inPlace,
                youTubeDone = if (homePage == null) !isLoading && !isRefreshing else hasReachedEnd || homePage?.continuation == null,
            )
        } else if (randomizeHomeOrder) {
            list.sortedByDescending { section ->
                val sectionRandom = kotlin.random.Random(randomSeed + section.id.hashCode())
                val base = when (section) {
                    HomeSection.HeroCarousel -> 1000000
                    HomeSection.SuggestedForYou -> 500000
                    HomeSection.QuickPicks -> 10000
                    HomeSection.DailyDiscover -> 500
                    HomeSection.KeepListening -> 300
                    is HomeSection.HomePageSection -> 100
                    else -> 100
                }
                val modifier = when (section) {
                    HomeSection.HeroCarousel,
                    HomeSection.SuggestedForYou,
                    HomeSection.QuickPicks -> 0
                    HomeSection.DailyDiscover -> sectionRandom.nextInt(-200, 400)
                    HomeSection.KeepListening -> sectionRandom.nextInt(-100, 400)
                    else -> sectionRandom.nextInt(-50, 50)
                }
                base + modifier
            }
        } else {
            list
        }
        val byId = wanted.associateBy { it.id }
        homeOrder.arrange(wanted.map { it.id }).mapNotNull(byId::get)
    }

    LaunchedEffect(quickPicks) {
        quickPicksLazyGridState.scrollToItem(0)
    }


    val homeLifecycleOwner = LocalLifecycleOwner.current
    val homeLifecycleState by homeLifecycleOwner.lifecycle.currentStateFlow.collectAsState()
    val isHomeTransitionRunning = homeLifecycleState != Lifecycle.State.RESUMED

    val iosOverscrollFactory = rememberIosOverscrollFactory(
        isTransitionRunning = { isHomeTransitionRunning }
    )

    DisposableEffect(Unit) {
        iosOverscrollFactory.reset()
        onDispose {
            iosOverscrollFactory.reset()
        }
    }

    CompositionLocalProvider(LocalOverscrollFactory provides iosOverscrollFactory) {
        PullToRefreshBox(
            state = pullRefreshState,
            isRefreshing = isRefreshing,
            onRefresh = viewModel::pullToRefresh,
        indicator = {
            PullToRefreshDefaults.LoadingIndicator(
                state = pullRefreshState,
                isRefreshing = isRefreshing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(WindowInsets.statusBars.asPaddingValues()),
            )
        }
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopStart
        ) {
            
            val effectiveArtworkUrl = remember(
                ambientArtworkUrl,
                heroSongs,
                coversAndRemixes,
                quickPicks,
                keepListening,
                homePage
            ) {
                ambientArtworkUrl?.takeIf { isValidAlbumArtUrl(it) }
                    ?: heroSongs.firstOrNull()?.thumbnail?.takeIf { isValidAlbumArtUrl(it) }
                    ?: coversAndRemixes?.mapNotNull { it.thumbnail }?.firstOrNull { isValidAlbumArtUrl(it) }
                    ?: quickPicks?.mapNotNull { it.thumbnailUrl }?.firstOrNull { isValidAlbumArtUrl(it) }
                    ?: keepListening?.mapNotNull { it.thumbnailUrl }?.firstOrNull { isValidAlbumArtUrl(it) }
                    ?: homePage?.sections?.flatMap { it.items }?.filterIsInstance<SongItem>()?.mapNotNull { it.thumbnail }?.firstOrNull { isValidAlbumArtUrl(it) }
            }

            val heroPagerState = rememberPagerState(pageCount = { heroSongs.size.coerceAtLeast(1) })
            val heroSpringSpec = remember {
                spring<Float>(
                    dampingRatio = HERO_SPRING_DAMPING,
                    stiffness = HERO_SPRING_STIFFNESS
                )
            }
            val heroFlingBehavior = PagerDefaults.flingBehavior(
                state = heroPagerState,
                snapAnimationSpec = heroSpringSpec,
                pagerSnapDistance = PagerSnapDistance.atMost(1)
            )

            if (HERO_ENABLE_AUTOPLAY) {
                LaunchedEffect(heroPagerState, heroSongs.size) {
                    while (true) {
                        kotlinx.coroutines.delay(4000)
                        if (!heroPagerState.isScrollInProgress && heroSongs.size > 1) {
                            val nextPage = (heroPagerState.currentPage + 1) % heroSongs.size
                            heroPagerState.animateScrollToPage(nextPage, animationSpec = heroSpringSpec)
                        }
                    }
                }
            }

            LaunchedEffect(heroPagerState.currentPage, heroSongs) {
                val currentThumb = heroSongs.getOrNull(heroPagerState.currentPage)?.thumbnail
                ambientArtworkUrl = currentThumb?.takeIf { isValidAlbumArtUrl(it) }
            }

            HomeBackdrop(
                // The song in the player, playing or paused. Without one, the big card's songs.
                covers = mediaMetadata?.thumbnailUrl?.takeIf { it.isNotBlank() }?.let { listOf(it) }
                    ?: heroSongs.map { song -> song.thumbnail.takeIf { isValidAlbumArtUrl(it) } }.ifEmpty { listOf(effectiveArtworkUrl) },
                heroPagerState = heroPagerState,
                listState = lazylistState,
            )

            // Wide windows keep the phone-sized row width and fit more columns.
            val horizontalLazyGridItemWidth = if (maxWidth > HomeCardReferenceMaxWidth) {
                HomeCardReferenceMaxWidth * 0.9f
            } else {
                maxWidth * 0.9f
            }
            val horizontalLazyGridItemWidthFactor = horizontalLazyGridItemWidth / maxWidth
            val quickPicksSnapLayoutInfoProvider = remember(quickPicksLazyGridState) {
                SnapLayoutInfoProvider(
                    lazyGridState = quickPicksLazyGridState,
                    positionInLayout = { layoutSize, itemSize ->
                        (layoutSize * horizontalLazyGridItemWidthFactor / 2f - itemSize / 2f)
                    }
                )
            }

            val playerAwarePadding = LocalPlayerAwareWindowInsets.current.asPaddingValues()
            val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            val homeContentPadding = remember(playerAwarePadding, statusBarTop) {
                PaddingValues(
                    top = statusBarTop,
                    bottom = playerAwarePadding.calculateBottomPadding(),
                    start = playerAwarePadding.calculateStartPadding(LayoutDirection.Ltr),
                    end = playerAwarePadding.calculateEndPadding(LayoutDirection.Ltr)
                )
            }

            val formattedAccountPhotoUrl = remember(accountImageUrl) {
                val accountUrl = accountImageUrl
                if (accountUrl.isNullOrBlank()) null
                else if (accountUrl.contains("googleusercontent.com") || accountUrl.contains("ggpht.com")) {
                    if (accountUrl.contains("=")) {
                        accountUrl.replace(Regex("=s\\d+.*$|=w\\d+.*$"), "=s96-c")
                    } else {
                        "${accountUrl}=s96-c"
                    }
                } else {
                    accountUrl
                }
            }
            val accountImageRequest = remember(formattedAccountPhotoUrl, homeContext) {
                if (formattedAccountPhotoUrl != null) {
                    ImageRequest.Builder(homeContext)
                        .data(formattedAccountPhotoUrl)
                        .crossfade(true)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .size(96, 96)
                        .build()
                } else {
                    null
                }
            }

            LazyColumn(
                state = lazylistState,
                contentPadding = homeContentPadding
            ) {
                // Section 1: "Listen Now" header with profile avatar button
                item(key = HEADER_ITEM) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .padding(top = 8.dp, bottom = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = stringResource(R.string.listen_now),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 34.sp,
                                    letterSpacing = (-0.8).sp
                                ),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.picked_for_you),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Normal
                                ),
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.70f)
                            )
                        }

                        val listenTogetherManager = LocalListenTogetherManager.current
                        val (listenTogetherInTopBar) = rememberPreference(ListenTogetherInTopBarKey, defaultValue = true)
                        val roomState by listenTogetherManager?.roomState?.collectAsState()
                            ?: remember { mutableStateOf(RoomState()) }
                        val isInListenTogetherRoom = roomState.phase == RoomPhase.IN_ROOM || roomState.phase == RoomPhase.WAITING
                        val pendingHostCount = if (roomState.isHost) roomState.requests.size + roomState.suggestions.size else 0

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (listenTogetherManager != null && listenTogetherInTopBar && listenTogetherOffered()) {
                                BadgedBox(
                                    badge = {
                                        if (isInListenTogetherRoom) {
                                            Badge(
                                                containerColor = MaterialTheme.colorScheme.primary,
                                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                            ) {
                                                if (pendingHostCount > 0) {
                                                    Text(pendingHostCount.toString())
                                                }
                                            }
                                        }
                                    },
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                navController.navigate("listen_together?tab=0") {
                                                    launchSingleTop = true
                                                }
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isInListenTogetherRoom) MaterialTheme.colorScheme.primaryContainer
                                                    else MaterialTheme.colorScheme.surfaceVariant,
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                painter = painterResource(
                                                    if (isInListenTogetherRoom) R.drawable.group_filled
                                                    else R.drawable.group_outlined,
                                                ),
                                                contentDescription = stringResource(R.string.listen_together),
                                                tint = if (isInListenTogetherRoom) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                modifier = Modifier.size(22.dp),
                                            )
                                        }
                                        BetaBadge(Modifier.align(Alignment.BottomCenter), fontSize = 8.sp)
                                    }
                                }
                            }

                            // Profile avatar button at the right end of the "Listen Now" row
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .clickableWithBounds { icon ->
                                        onAccountClick?.invoke(icon) ?: run {
                                            accountIcon = icon
                                            showAccountDialog = true
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (accountImageRequest != null) {
                                        AsyncImage(
                                            model = accountImageRequest,
                                            contentDescription = stringResource(R.string.account),
                                            error = painterResource(R.drawable.account),
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(CircleShape),
                                        )
                                    } else {
                                        Icon(
                                            painter = painterResource(R.drawable.account),
                                            contentDescription = stringResource(R.string.account),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                val isInitialLoading = (isLoading && homeSections.size <= 1) || homeSections.isEmpty()

                if (isInitialLoading) {
                    item(key = "initial_home_skeleton") {
                        CompositionLocalProvider(LocalShimmerTheme provides homeShimmerTheme) {
                            ShimmerHost(modifier = Modifier.fillMaxWidth()) {
                                HomeHeroCarouselSkeleton()
                                Spacer(modifier = Modifier.height(24.dp))
                                HomeCardSectionSkeleton(cardWidth = cardWidth)
                                HomeListSectionSkeleton()
                            }
                        }
                    }
                } else {
                    val processedTitles = mutableSetOf<String>()
                    fun songList(id: String, title: String, songs: List<SongItem>) = pagedSongSection(
                        sectionId = id,
                        title = title,
                        songs = songs,
                        onSongClick = { song ->
                            playerConnection.playQueue(
                                YouTubeQueue(song.endpoint ?: WatchEndpoint(videoId = song.id), song.toMediaMetadata())
                            )
                        },
                        onSongLongClick = { song ->
                            menuState.show {
                                hyro.music.bish4l.ui.menu.YouTubeSongMenu(
                                    song = song,
                                    navController = navController,
                                    onDismiss = menuState::dismiss,
                                    hideExtras = true
                                )
                            }
                        }
                    )

                    homeSections.forEach { section ->
                    // Takes no room; tells how far down the listener has been. The hero is always on top.
                    if (section != HomeSection.HeroCarousel) item(key = SECTION_START + section.id) {}
                    when (section) {
                        is HomeSection.HeroCarousel -> {
                            item(key = HERO_ITEM) {
                                if (heroSongs.isEmpty()) {
                                    HomeHeroCarouselSkeleton()
                                } else {
                                    HeroCarousel(
                                        songs = heroSongs,
                                        isCarouselVisible = lazylistState.firstVisibleItemIndex == 0,
                                        onSongClick = { song ->
                                            playerConnection.playQueue(
                                                YouTubeQueue(
                                                    song.endpoint ?: WatchEndpoint(videoId = song.id),
                                                    song.toMediaMetadata()
                                                )
                                            )
                                        }
                                    )
                                }
                                Spacer(modifier = Modifier.height(24.dp))
                            }
                        }
                        HomeSection.TopList -> {
                            val songs = topList?.items?.filterIsInstance<SongItem>().orEmpty()
                            if (songs.isEmpty()) {
                                item(key = "top_list_skeleton") {
                                    CompositionLocalProvider(LocalShimmerTheme provides homeShimmerTheme) {
                                        ShimmerHost(modifier = Modifier.fillMaxWidth()) { HomeListSectionSkeleton() }
                                    }
                                }
                            } else {
                                // Named after the list, so the next one starts at its first page.
                                songList("top_list_${topList?.title}", topList?.title.orEmpty(), songs)
                            }
                        }
                        is HomeSection.HomePageSection -> {
                            val rows = if (section.own) ownSections else homePage?.sections
                            val sectionData = rows?.getOrNull(section.index) ?: return@forEach
                            val isLive = isLivePerformanceSectionTitle(sectionData.title)
                            val isCovers = sectionData.title.trim().lowercase().let { it.contains("covers and remixes") || it.contains("covers & remixes") }
                            if (isLive || isCovers) return@forEach
                            if (isHiddenHomeSection(sectionData.title, sectionData.endpoint?.browseId)) return@forEach
                            if (processedTitles.contains(sectionData.title)) return@forEach
                            processedTitles.add(sectionData.title)

                            when {
                                sectionData.layoutType == com.music.innertube.models.SectionLayoutType.COMPACT_LIST || isLive -> {
                                    songList(section.id, sectionData.title, sectionData.items.filterIsInstance<SongItem>())
                                }
                                sectionData.layoutType == com.music.innertube.models.SectionLayoutType.HORIZONTAL_CIRCLES -> {
                                    horizontalCirclesRow(section.id, sectionData.title, sectionData.items, itemWidth = 100.dp) { item ->
                                        val ytItem = item as? com.music.innertube.models.YTItem
                                        if (ytItem != null) {
                                            ytGridItem(ytItem)
                                        }
                                    }
                                }
                                sectionData.layoutType == com.music.innertube.models.SectionLayoutType.WIDE_BANNER -> {
                                    wideBannerSection(section.id, sectionData.title, sectionData.items.firstOrNull()) { item ->
                                        val ytItem = item as? com.music.innertube.models.YTItem
                                        if (ytItem != null) {
                                            ytGridItem(ytItem)
                                        }
                                    }
                                }
                                else -> {
                                    val endpoint = sectionData.endpoint
                                    horizontalSquareCardsRow(
                                        sectionId = section.id,
                                        title = sectionData.title,
                                        items = sectionData.items,
                                        itemWidth = cardWidth,
                                        // As tall as the square cards, so a mixed row lines up.
                                        widthOf = { cardWidth * cardRatio(it) },
                                        onMoreClick = endpoint?.let { ep ->
                                            { navController.navigate("youtube_browse/${ep.browseId}?params=${ep.params}") }
                                        }
                                    ) { item ->
                                        val ratio = cardRatio(item)
                                        HomeCard(
                                            item = item,
                                            cardWidth = cardWidth * ratio,
                                            aspectRatio = ratio,
                                            navController = navController
                                        )
                                    }
                                }
                            }
                        }

                        HomeSection.QuickPicks -> {
                            quickPicks?.takeIf { it.isNotEmpty() }?.let { _ ->
                                item(key = "quick_picks_title") {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Spacer(modifier = Modifier.height(48.dp))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 20.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = stringResource(R.string.quick_picks),
                                                style = MaterialTheme.typography.titleLarge.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    color = pageInk
                                                )
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(14.dp))
                                    }
                                }
                                val quickPickCardWidth = (windowWidth - 40.dp - 12.dp * (gridColumns - 1)) / gridColumns
                                val displayRows = (chunkedQuickPicks ?: emptyList()).flatten()
                                    .take(gridColumns * 3)
                                    .chunked(gridColumns)
                                displayRows.forEachIndexed { rIndex, rowItems ->
                                    item(key = "quick_picks_row_$rIndex") {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 20.dp)
                                                .padding(bottom = if (rIndex < displayRows.size - 1) 16.dp else 0.dp),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            rowItems.forEach { song ->
                                                Box(modifier = Modifier.weight(1f)) {
                                                    HomeCard(
                                                        item = song,
                                                        cardWidth = quickPickCardWidth,
                                                        modifier = Modifier.fillMaxWidth(),
                                                        navController = navController,
                                                        onClick = {
                                                            if (song.id == mediaMetadata?.id) {
                                                                playerConnection.togglePlayPause()
                                                            } else {
                                                                playerConnection.playQueue(
                                                                    YouTubeQueue.radio(song.toMediaMetadata())
                                                                )
                                                            }
                                                        }
                                                    )
                                                }
                                            }
                                            repeat(gridColumns - rowItems.size) { Spacer(modifier = Modifier.weight(1f)) }
                                        }
                                    }
                                }
                            }
                        }

                        HomeSection.KeepListening -> {
                            keepListening?.takeIf { it.isNotEmpty() }?.let { items ->
                                horizontalSquareCardsRow(
                                    sectionId = "keep_listening",
                                    title = "Keep Listening",
                                    items = items,
                                    itemWidth = cardWidth
                                ) { item ->
                                    HomeCard(
                                        item = item,
                                        cardWidth = cardWidth,
                                        navController = navController
                                    )
                                }
                            }
                        }

                        HomeSection.SuggestedForYou -> {
                            val items: List<com.music.innertube.models.SongItem> = filteredSuggestedForYou
                                .ifEmpty { quickPicksSongItems }
                                .ifEmpty { homePageSongs }
                            if (items.isNotEmpty()) {
                                item(key = "suggested_for_you_title") {
                                    SectionHeader(
                                        title = "Suggested For You"
                                    )
                                }
                                val displayItems = items.take(4)
                                displayItems.forEachIndexed { index, song ->
                                    item(key = "suggested_for_you_${song.id}_$index") {
                                        ListRow(
                                            title = song.title,
                                            artist = song.artists.joinToString(", ") { it.name },
                                            thumbnailUrl = song.thumbnail,
                                            showDivider = index < displayItems.size - 1,
                                            onClick = {
                                                playerConnection.playQueue(
                                                    YouTubeQueue(
                                                        song.endpoint ?: WatchEndpoint(videoId = song.id),
                                                        song.toMediaMetadata()
                                                    )
                                                )
                                            },
                                            onLongClick = {
                                                menuState.show {
                                                    hyro.music.bish4l.ui.menu.YouTubeSongMenu(
                                                        song = song,
                                                        navController = navController,
                                                        onDismiss = menuState::dismiss,
                                                        hideExtras = true
                                                    )
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        is HomeSection.SimilarRecommendation -> {
                            val rec = similarRecommendations?.getOrNull(section.index)
                            val recItems = rec?.items ?: emptyList()
                            if (rec != null && recItems.size >= 3) {
                                val title = when (val t = rec.title) {
                                    is hyro.music.bish4l.db.entities.Artist -> String.format(forFansOfFormat, t.artist.name)
                                    is hyro.music.bish4l.db.entities.Song -> "Similar to ${t.title}"
                                    is hyro.music.bish4l.db.entities.Album -> "Similar to ${t.title}"
                                    else -> "Recommended"
                                }
                                item(key = "similar_recommendation_${section.index}") {
                                    CardRow(
                                        title = title,
                                        items = recItems,
                                        cardWidth = cardWidth,
                                        onItemClick = { item ->
                                            when (item) {
                                                is SongItem -> playerConnection.playQueue(YouTubeQueue(item.endpoint ?: WatchEndpoint(videoId = item.id), item.toMediaMetadata()))
                                                is AlbumItem -> navController.navigate("album/${item.id}")
                                                is PlaylistItem -> navController.navigateToPlaylistItem(item)
                                                is ArtistItem -> navController.navigate("artist/${item.id}")
                                                is Song -> playerConnection.playQueue(YouTubeQueue(WatchEndpoint(videoId = item.id), item.toMediaMetadata()))
                                                is Album -> navController.navigate("album/${item.id}")
                                                is Playlist -> navController.navigate("local_playlist/${item.id}")
                                            }
                                        },
                                        onItemLongClick = { item ->
                                            menuState.show {
                                                when (item) {
                                                    is SongItem -> hyro.music.bish4l.ui.menu.YouTubeSongMenu(
                                                        song = item,
                                                        navController = navController,
                                                        onDismiss = menuState::dismiss
                                                    )
                                                    is AlbumItem -> hyro.music.bish4l.ui.menu.YouTubeAlbumMenu(
                                                        albumItem = item,
                                                        navController = navController,
                                                        onDismiss = menuState::dismiss
                                                    )
                                                    is PlaylistItem -> hyro.music.bish4l.ui.menu.YouTubePlaylistMenu(
                                                        playlist = item,
                                                        coroutineScope = scope,
                                                        onDismiss = menuState::dismiss
                                                    )
                                                    is ArtistItem -> hyro.music.bish4l.ui.menu.YouTubeArtistMenu(
                                                        artist = item,
                                                        onDismiss = menuState::dismiss
                                                    )
                                                    is Song -> hyro.music.bish4l.ui.menu.SongMenu(
                                                        originalSong = item,
                                                        navController = navController,
                                                        onDismiss = menuState::dismiss
                                                    )
                                                    is Album -> hyro.music.bish4l.ui.menu.AlbumMenu(
                                                        originalAlbum = item,
                                                        navController = navController,
                                                        onDismiss = menuState::dismiss
                                                    )
                                                    is Playlist -> hyro.music.bish4l.ui.menu.PlaylistMenu(
                                                        playlist = item,
                                                        coroutineScope = scope,
                                                        onDismiss = menuState::dismiss
                                                    )
                                                    else -> {}
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                        HomeSection.DailyDiscover -> {
                            dailyDiscover?.takeIf { it.isNotEmpty() }?.let { items ->
                                horizontalSquareCardsRow(
                                    sectionId = "daily_discover",
                                    title = dailyDiscoverTitle,
                                    items = items,
                                    itemWidth = cardWidth
                                ) { item ->
                                    HomeCard(
                                        item = item,
                                        cardWidth = cardWidth,
                                        navController = navController
                                    )
                                }
                            }
                        }

                        HomeSection.NewReleases -> {
                            explorePage?.newReleaseAlbums?.takeIf { it.isNotEmpty() }?.let { albums ->
                                horizontalSquareCardsRow(
                                    sectionId = "new_releases",
                                    title = newReleasesTitle,
                                    items = albums,
                                    itemWidth = cardWidth
                                ) { item ->
                                    HomeCard(
                                        item = item,
                                        cardWidth = cardWidth,
                                        navController = navController
                                    )
                                }
                            }
                        }


                        HomeSection.MusicVideos -> {
                            explorePage?.newMusicVideos?.takeIf { it.isNotEmpty() }?.let { videos ->
                                horizontalSquareCardsRow(
                                    sectionId = "music_videos",
                                    title = musicVideosTitle,
                                    items = videos,
                                    itemWidth = cardWidth * VideoCardRatio,
                                    onMoreClick = { navController.navigate("youtube_browse/${NewMusicVideos.BROWSE_ID}") }
                                ) { item ->
                                    HomeCard(
                                        item = item,
                                        cardWidth = cardWidth * VideoCardRatio,
                                        aspectRatio = VideoCardRatio,
                                        navController = navController
                                    )
                                }
                            }
                        }

                        HomeSection.AiRecommendations -> {
                            aiRecommendedPlaylist?.second?.takeIf { it.isNotEmpty() }?.let { songs ->
                                horizontalSquareCardsRow(
                                    sectionId = "ai_recommendations",
                                    title = "Recommended by AI",
                                    items = songs,
                                    itemWidth = cardWidth
                                ) { item ->
                                    HomeCard(
                                        item = item,
                                        cardWidth = cardWidth,
                                        navController = navController
                                    )
                                }
                            }
                        }
                        HomeSection.CoversAndRemixes -> {
                            if (effectiveCoversSongs.isNotEmpty()) {
                                pagedSongSection(
                                    sectionId = "covers_and_remixes",
                                    title = "Covers and remixes",
                                    songs = effectiveCoversSongs,
                                    onSongClick = { song ->
                                        playerConnection.playQueue(
                                            YouTubeQueue(
                                                song.endpoint ?: WatchEndpoint(videoId = song.id),
                                                song.toMediaMetadata()
                                            )
                                        )
                                    },
                                    onSongLongClick = { song ->
                                        menuState.show {
                                            hyro.music.bish4l.ui.menu.YouTubeSongMenu(
                                                song = song,
                                                navController = navController,
                                                onDismiss = menuState::dismiss,
                                                hideExtras = true
                                            )
                                        }
                                    }
                                )
                            }
                        }
                        HomeSection.LivePerformances -> {
                            if (effectiveLiveSongs.isNotEmpty()) {
                                pagedSongSection(
                                    sectionId = "live_performances",
                                    title = "Live performances",
                                    songs = effectiveLiveSongs,
                                    onSongClick = { song ->
                                        playerConnection.playQueue(
                                            YouTubeQueue(
                                                song.endpoint ?: WatchEndpoint(videoId = song.id),
                                                song.toMediaMetadata()
                                            )
                                        )
                                    },
                                    onSongLongClick = { song ->
                                        menuState.show {
                                            hyro.music.bish4l.ui.menu.YouTubeSongMenu(
                                                song = song,
                                                navController = navController,
                                                onDismiss = menuState::dismiss,
                                                hideExtras = true
                                            )
                                        }
                                    }
                                )
                            }
                        }
                        HomeSection.TopArtists -> {
                            val artistsList: List<com.music.innertube.models.ArtistItem> = topArtists.orEmpty().distinctBy { it.id }
                            if (artistsList.isNotEmpty()) {
                                item(key = "top_artists_section") {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        SectionHeader(title = "Artists")
                                        LazyRow(
                                            modifier = Modifier.fillMaxWidth(),
                                            contentPadding = PaddingValues(horizontal = 20.dp),
                                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                                        ) {
                                            items(
                                                items = artistsList,
                                                key = { it.id }
                                            ) { artistItem ->
                                                ArtistCircle(
                                                    name = artistItem.title,
                                                    thumbnailUrl = artistItem.thumbnail,
                                                    onClick = { navController.navigate("artist/${artistItem.id}") }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        HomeSection.MoodAndGenres -> {
                            explorePage?.moodAndGenres?.takeIf { it.isNotEmpty() }?.let { _ ->
                                item(key = "mood_and_genres_title") {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Spacer(modifier = Modifier.height(48.dp))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 20.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = stringResource(R.string.mood_and_genres),
                                                style = MaterialTheme.typography.titleLarge.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    color = pageInk
                                                )
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(14.dp))
                                    }
                                }
                                // Six moods: two columns on phones in portrait, three on wider windows.
                                val moodColumns = if (gridColumns >= 3) 3 else 2
                                val chunked = (chunkedMoodAndGenres ?: emptyList()).flatten().take(6).chunked(moodColumns)
                                chunked.take(3).forEachIndexed { rIndex, rowItems ->
                                    item(key = "mood_row_$rIndex") {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 20.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            rowItems.forEach { mood ->
                                                MoodAndGenresButton(
                                                    title = mood.title,
                                                    onClick = { navController.navigate("youtube_browse/${mood.endpoint.browseId}?params=${mood.endpoint.params}") },
                                                    modifier = Modifier.weight(1f).height(56.dp)
                                                )
                                            }
                                            repeat(moodColumns - rowItems.size) { Spacer(modifier = Modifier.weight(1f)) }
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                           // Skip rendering repetitive/minor rows to maintain the clean editorial constraint
                        }
                    }
                }

                item(key = "real_sections_end_marker") {
                    Spacer(modifier = Modifier.height(1.dp))
                }

                if (isLoadingMore || (isLoading && !isInitialLoading)) {
                    item(key = "loading_more_card_skeleton") {
                        CompositionLocalProvider(LocalShimmerTheme provides homeShimmerTheme) {
                            ShimmerHost(modifier = Modifier.fillMaxWidth()) {
                                HomeCardSectionSkeleton(cardWidth = cardWidth)
                            }
                        }
                    }
                }

                if (loadMoreFailed && !isLoadingMore) {
                    item(key = "load_more_retry_row") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.retryLoadMore() }
                                .padding(vertical = 24.dp, horizontal = 20.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.sync),
                                contentDescription = null,
                                tint = pageInk.copy(alpha = 0.6f),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Couldn't load more. Tap to retry",
                                style = MaterialTheme.typography.bodyMedium,
                                color = pageInk.copy(alpha = 0.6f)
                            )
                        }
                    }
                }

                if ((hasReachedEnd || homePage?.continuation == null) && !isLoading && !isLoadingMore && !loadMoreFailed && homeSections.isNotEmpty()) {
                    item(key = "end_of_feed_footer") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 36.dp, bottom = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "You're all caught up",
                                style = MaterialTheme.typography.bodyMedium,
                                color = pageInk.copy(alpha = 0.45f)
                            )
                        }
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(130.dp))
                }
            }
        }

        }
    }
    }
}






/**
 * General helper to compute card width for horizontal scrolling rows where the next card peeks in by 34.dp.
 * Formula: cardWidth(visibleCards) = (screenWidth - 20.dp - 34.dp - 12.dp * visibleCards) / visibleCards
 */
fun peekCardWidth(screenWidth: Dp, visibleCards: Int = 1): Dp =
    (screenWidth - 20.dp - 34.dp - (12.dp * visibleCards)) / visibleCards

fun cardWidth(screenWidth: Dp, visibleCards: Int = 1): Dp =
    peekCardWidth(screenWidth, visibleCards)

@Composable
fun cardWidth(visibleCards: Int = 1): Dp {
    return peekCardWidth(homeCardReferenceWidth(), visibleCards)
}

fun LazyListScope.horizontalCardsRow(
    sectionId: String,
    title: String,
    items: List<Any>,
    itemWidth: Dp,
    widthOf: (Any) -> Dp = { itemWidth },
    onMoreClick: (() -> Unit)? = null,
    content: @Composable (Int, Any) -> Unit
) {
    if (items.isEmpty()) return

    item(key = "${sectionId}_header") {
        Column(modifier = Modifier.fillMaxWidth()) {
            Spacer(modifier = Modifier.height(48.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = onMoreClick != null) { onMoreClick?.invoke() }
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = pageInk
                    )
                )
                if (onMoreClick != null) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        painter = painterResource(R.drawable.chevron_right_px),
                        contentDescription = null,
                        tint = pageInk.copy(alpha = 0.5f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
    }

    item(key = "${sectionId}_list") {
        val lazyListState = rememberLazyListState()
        LazyRow(
            state = lazyListState,
            flingBehavior = rememberSnapFlingBehavior(lazyListState),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(
                count = items.size,
                key = { index ->
                    (items[index] as? YTItem)?.id
                        ?: (items[index] as? LocalItem)?.id
                        ?: "${sectionId}_$index"
                },
                contentType = { _ -> "home_card" }
            ) { index ->
                Box(modifier = Modifier.width(widthOf(items[index]))) {
                    content(index, items[index])
                }
            }
        }
    }
}

fun LazyListScope.horizontalCardsRow(
    sectionId: String,
    title: String,
    items: List<Any>,
    itemWidth: Dp,
    onMoreClick: (() -> Unit)? = null,
    content: @Composable (Any) -> Unit
) = horizontalCardsRow(sectionId, title, items, itemWidth, onMoreClick = onMoreClick) { _, item -> content(item) }

fun LazyListScope.horizontalSquareCardsRow(
    sectionId: String,
    title: String,
    items: List<Any>,
    itemWidth: Dp,
    widthOf: (Any) -> Dp = { itemWidth },
    onMoreClick: (() -> Unit)? = null,
    content: @Composable (Any) -> Unit
) = horizontalCardsRow(sectionId, title, items, itemWidth, widthOf, onMoreClick) { _, item -> content(item) }

fun androidx.compose.foundation.lazy.LazyListScope.pagedSongSection(
    sectionId: String,
    title: String,
    songs: List<SongItem>,
    onSongClick: (SongItem) -> Unit,
    onSongLongClick: (SongItem) -> Unit
) {
    if (songs.isEmpty()) return

    item(key = "${sectionId}_header") {
        SectionHeader(title = title)
    }

    item(key = "${sectionId}_paged_list") {
        val pageWidth = homeCardReferenceWidth() - 60.dp
        val lazyListState = rememberLazyListState()
        val pages = remember(songs) { songs.chunked(4).take(4) }

        LazyRow(
            state = lazyListState,
            flingBehavior = rememberSnapFlingBehavior(lazyListState),
            contentPadding = PaddingValues(start = 20.dp, end = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(
                items = pages,
                key = { pageIndex, pageSongs ->
                    "${sectionId}_page_${pageIndex}_${pageSongs.firstOrNull()?.id ?: pageIndex}"
                }
            ) { pageIndex, pageSongs ->
                Column(
                    modifier = Modifier.width(pageWidth)
                ) {
                    pageSongs.forEachIndexed { rowIndex, song ->
                        ListRow(
                            title = song.title,
                            artist = song.artists.joinToString(", ") { it.name },
                            thumbnailUrl = song.thumbnail,
                            showDivider = rowIndex < pageSongs.size - 1,
                            horizontalPadding = 0.dp,
                            onClick = { onSongClick(song) },
                            onLongClick = { onSongLongClick(song) },
                            onMoreClick = { onSongLongClick(song) }
                        )
                    }
                }
            }
        }
    }
}

fun androidx.compose.foundation.lazy.LazyListScope.wideBannerSection(
    sectionId: String,
    title: String,
    item: Any?,
    content: @androidx.compose.runtime.Composable (Any) -> Unit
) {
    if (item == null) return
    item(key = "${sectionId}_title") {
        Column(modifier = Modifier.fillMaxWidth()) {
            Spacer(modifier = Modifier.height(48.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = pageInk
                    )
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
    item(key = "${sectionId}_banner") {
        Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            content(item)
        }
    }
}

fun androidx.compose.foundation.lazy.LazyListScope.horizontalCirclesRow(
    sectionId: String,
    title: String,
    items: List<Any>,
    itemWidth: androidx.compose.ui.unit.Dp,
    content: @androidx.compose.runtime.Composable (Any) -> Unit
) {
    item(key = "${sectionId}_title") {
        Column(modifier = Modifier.fillMaxWidth()) {
            Spacer(modifier = Modifier.height(48.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = pageInk
                    )
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
    item(key = "${sectionId}_list") {
        val lazyListState = rememberLazyListState()
        LazyRow(
            state = lazyListState,
            flingBehavior = rememberSnapFlingBehavior(lazyListState),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(items.size, key = { index -> items[index].hashCode() }, contentType = { _ -> "home_card" }) { index ->
                Box(modifier = Modifier.width(itemWidth)) {
                    content(items[index])
                }
            }
        }
    }
}

@Composable
fun LivePerformanceRow(
    song: SongItem,
    onClick: () -> Unit,
    onMenuClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val thumbPx = with(density) { (53.dp * 2).roundToPx() }
    val resizedThumbUrl = remember(song.thumbnail, thumbPx) {
        song.thumbnail.resize(thumbPx, thumbPx)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(65.dp)
            .clickable { onClick() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(53.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(coverPlaceholder)
                .border(
                    width = 0.5.dp,
                    color = coverEdge,
                    shape = RoundedCornerShape(6.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.music_note),
                contentDescription = null,
                tint = pageInk.copy(alpha = 0.35f),
                modifier = Modifier.size(20.dp)
            )
            if (!song.thumbnail.isNullOrEmpty()) {
                val liveRowRequest = remember(resizedThumbUrl, thumbPx) {
                    ImageRequest.Builder(context)
                        .data(resizedThumbUrl)
                        .size(thumbPx.coerceIn(96, 192), thumbPx.coerceIn(96, 192))
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = liveRowRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 4.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = song.title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = pageInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (song.explicit) {
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        painter = painterResource(R.drawable.explicit),
                        contentDescription = null,
                        tint = pageInk.copy(alpha = 0.7f),
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = song.artists.joinToString(", ") { it.name }.ifEmpty { " " },
                fontSize = 14.sp,
                fontWeight = FontWeight.Normal,
                color = pageInk.copy(alpha = 0.60f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }

        IconButton(
            onClick = onMenuClick,
            modifier = Modifier.size(48.dp)
        ) {
            Icon(
                painter = painterResource(R.drawable.more_vert),
                contentDescription = null,
                tint = pageInk.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}


@Composable
fun HomeHeroCarouselSkeleton() {
    val configuration = LocalConfiguration.current
    val screenWidth = configuration.screenWidthDp.dp
    val cardWidth = heroCardWidth()

    Column(modifier = Modifier.fillMaxWidth()) {
        androidx.compose.foundation.pager.HorizontalPager(
            state = androidx.compose.foundation.pager.rememberPagerState(initialPage = 0, pageCount = { 1 }),
            contentPadding = PaddingValues(horizontal = 20.dp),
            pageSpacing = 12.dp,
            userScrollEnabled = false,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .width(cardWidth)
                    .aspectRatio(7f / 6f)
                    .clip(RoundedCornerShape(28.dp))
                    .background(pageInk.copy(alpha = 0.08f))
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(20.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(60.dp)
                            .height(12.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(pageInk.copy(alpha = 0.08f))
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .width(180.dp)
                            .height(26.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(pageInk.copy(alpha = 0.10f))
                    )
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .width(110.dp)
                            .height(16.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(pageInk.copy(alpha = 0.08f))
                    )
                }
            }
        }
    }
}

@Composable
fun HomeCardSectionSkeleton(cardWidth: Dp) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Spacer(modifier = Modifier.height(48.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(width = 160.dp, height = 22.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(pageInk.copy(alpha = 0.08f))
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState(), enabled = false)
                .padding(start = 20.dp, end = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            repeat(4) {
                Column(modifier = Modifier.width(cardWidth)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(pageInk.copy(alpha = 0.08f))
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Box(
                        modifier = Modifier
                            .size(width = 120.dp, height = 14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(pageInk.copy(alpha = 0.08f))
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Box(
                        modifier = Modifier
                            .size(width = 90.dp, height = 12.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(pageInk.copy(alpha = 0.08f))
                    )
                }
            }
        }
    }
}

@Composable
fun HomeListSectionSkeleton() {
    Column(modifier = Modifier.fillMaxWidth()) {
        Spacer(modifier = Modifier.height(48.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(width = 160.dp, height = 22.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(pageInk.copy(alpha = 0.08f))
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            repeat(4) { idx ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(65.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(53.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(pageInk.copy(alpha = 0.08f))
                    )

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 4.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 140.dp, height = 16.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(pageInk.copy(alpha = 0.08f))
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Box(
                            modifier = Modifier
                                .size(width = 90.dp, height = 13.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(pageInk.copy(alpha = 0.08f))
                        )
                    }
                }

                if (idx < 3) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 65.dp)
                            .height(0.5.dp)
                            .background(pageInk.copy(alpha = 0.05f))
                    )
                }
            }
        }
    }
}
/** One backdrop for the playing song, or one for each song on the big card. Ready as soon as the first one is. */
private class HeroBackdrops(size: Int) {
    val pictures = mutableStateListOf<ImageBitmap?>().apply { repeat(size) { add(null) } }
}

/**
 * The colors of the playing song's cover behind the page's title and the big card, in the desktop's
 * look. They are gone where the card ends and scroll away with it. With several [covers], one for
 * each song on the card, they turn into the next song's as it is swiped.
 */
@Composable
private fun HomeBackdrop(
    covers: List<String?>,
    heroPagerState: androidx.compose.foundation.pager.PagerState,
    listState: androidx.compose.foundation.lazy.LazyListState,
) {
    val context = LocalContext.current
    // The title's height, for when it has scrolled off and the card hasn't.
    val headerSize = remember { intArrayOf(0) }
    val (pureBlack) = rememberPreference(PureBlackKey, defaultValue = true)
    val background = MaterialTheme.colorScheme.background
    val page = if (pureBlack && background.luminance() < 0.5f) Color.Black else background
    // The last backdrops stay until the next ones are ready, so neither a refresh nor a song change fades through nothing.
    var shown by remember { mutableStateOf<HeroBackdrops?>(null) }
    LaunchedEffect(covers, page) {
        val next = HeroBackdrops(covers.size)
        val first = heroPagerState.currentPage.coerceIn(0, (covers.size - 1).coerceAtLeast(0))
        covers.indices.sortedBy { (it - first).absoluteValue }.forEach { i ->
            next.pictures[i] = covers[i]?.let { CoverBackdrop.load(context, it, page) } ?: return@forEach
            shown = next
        }
    }
    Crossfade(shown, Modifier.fillMaxSize(), tween(600), label = "homeBackdrop") { backdrops ->
        if (backdrops != null) Spacer(
            Modifier.fillMaxSize().drawBehind {
                val layout = listState.layoutInfo
                layout.visibleItemsInfo.firstOrNull { it.key == HEADER_ITEM }?.let { headerSize[0] = it.size }
                val hero = layout.visibleItemsInfo.firstOrNull { it.key == HERO_ITEM } ?: return@drawBehind
                val height = layout.beforeContentPadding + headerSize[0] + hero.size
                val top = IntOffset(0, hero.offset - layout.viewportStartOffset + hero.size - height)
                val pictures = backdrops.pictures
                val offset = heroPagerState.currentPageOffsetFraction
                val current = heroPagerState.currentPage.coerceIn(0, pictures.lastIndex)
                val beside = (current + if (offset < 0f) -1 else 1).coerceIn(0, pictures.lastIndex)
                val size = IntSize(size.width.toInt(), height)
                (pictures[current] ?: pictures.firstNotNullOfOrNull { it })?.let { drawImage(it, dstOffset = top, dstSize = size) }
                if (offset != 0f && beside != current) pictures[beside]?.let { drawImage(it, dstOffset = top, dstSize = size, alpha = offset.absoluteValue.coerceIn(0f, 1f)) }
            },
        )
    }
}
