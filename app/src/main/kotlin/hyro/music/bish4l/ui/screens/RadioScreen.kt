package hyro.music.bish4l.ui.screens

import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.music.innertube.models.PlaylistItem
import hyro.music.bish4l.LocalPlayerAwareWindowInsets
import hyro.music.bish4l.LocalPlayerConnection
import hyro.music.bish4l.R
import hyro.music.bish4l.db.entities.Song
import hyro.music.bish4l.models.toMediaMetadata
import hyro.music.bish4l.playback.queues.BlendedRadio
import hyro.music.bish4l.playback.queues.YouTubeQueue
import hyro.music.bish4l.ui.component.LocalMenuState
import hyro.music.bish4l.ui.component.ScrollToTopOnTabTap
import hyro.music.bish4l.ui.component.TabPageSide
import hyro.music.bish4l.ui.component.TabSectionTitle
import hyro.music.bish4l.ui.component.coverEdge
import hyro.music.bish4l.ui.component.coverPlaceholder
import hyro.music.bish4l.ui.component.frosted
import hyro.music.bish4l.ui.component.pageInk
import hyro.music.bish4l.ui.menu.SongMenu
import hyro.music.bish4l.ui.utils.resize
import hyro.music.bish4l.viewmodels.RadioArtist
import hyro.music.bish4l.viewmodels.RadioViewModel

private val CoverShape = RoundedCornerShape(14.dp)
/** Square below, where round corners would cut into the names. */
private val CardShape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)
private val CardWidth = 136.dp
private val ArtistSize = 104.dp

/** So many favourites are mixed into "Your radio" at a time, other ones each time. */
private const val BlendedSongs = 3

@Composable
fun RadioScreen(navController: NavController, viewModel: RadioViewModel = hiltViewModel()) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val context = LocalContext.current.applicationContext
    val lists by viewModel.lists.collectAsState()
    val mixes by viewModel.mixes.collectAsState()
    val starting by viewModel.starting.collectAsState()
    val listState = rememberLazyListState()
    ScrollToTopOnTabTap(navController, Screens.Radio.route, listState)

    // Read from the phone in a moment: nothing in between that would only flash up.
    val shown = lists ?: return
    LaunchedEffect(shown.artists) { viewModel.fetchMissingPictures(shown.artists) }
    LazyColumn(
        state = listState,
        contentPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues(),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (shown.isEmpty && mixes.isEmpty()) {
            item(key = "empty") { NoRadiosYet() }
        }
        if (shown.favourites.isNotEmpty()) {
            item(key = "yours") {
                val title = stringResource(R.string.your_radio)
                YourRadio(shown.favourites, title) {
                    val seeds = shown.favourites.shuffled().take(BlendedSongs).map { it.toMediaMetadata() }
                    playerConnection.playQueue(BlendedRadio(title, seeds))
                }
            }
        }
        if (shown.artists.isNotEmpty()) {
            item(key = "artists") {
                Column {
                    TabSectionTitle(stringResource(R.string.artist_radios))
                    CardsRow {
                        items(shown.artists, key = { it.key }) { artist ->
                            ArtistRadio(artist, isStarting = starting == artist.key) {
                                viewModel.findRadio(artist) { endpoint ->
                                    if (endpoint != null) playerConnection.playQueue(YouTubeQueue(endpoint))
                                    else Toast.makeText(context, R.string.radio_not_found, Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                }
            }
        }
        if (shown.songs.isNotEmpty()) {
            item(key = "songs") {
                Column {
                    TabSectionTitle(stringResource(R.string.song_radios))
                    CardsRow {
                        items(shown.songs, key = { it.id }) { song ->
                            SongRadio(song, navController) { playerConnection.playQueue(YouTubeQueue.radio(song.toMediaMetadata())) }
                        }
                    }
                }
            }
        }
        if (mixes.isNotEmpty()) {
            item(key = "mixes") {
                Column {
                    TabSectionTitle(stringResource(R.string.radio_mixes))
                    CardsRow {
                        items(mixes, key = { it.id }) { mix ->
                            MixCard(mix) {
                                val endpoint = mix.playEndpoint
                                if (endpoint != null) playerConnection.playQueue(YouTubeQueue(endpoint))
                                else navController.navigate("online_playlist/${mix.id}")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CardsRow(content: LazyListScope.() -> Unit) = LazyRow(
    contentPadding = PaddingValues(horizontal = TabPageSide),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
    content = content,
)

@Composable
private fun NoRadiosYet() {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 120.dp),
    ) {
        Icon(painterResource(R.drawable.tab_radio_outlined), null, tint = pageInk.copy(alpha = 0.6f), modifier = Modifier.size(48.dp))
        Text(stringResource(R.string.radio_empty), color = pageInk.copy(alpha = 0.7f), textAlign = TextAlign.Center)
    }
}

@Composable
private fun YourRadio(favourites: List<Song>, title: String, onPlay: () -> Unit) {
    val covers = remember(favourites) { favourites.mapNotNull { it.thumbnailUrl }.distinct().take(4) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .padding(horizontal = TabPageSide, vertical = 8.dp)
            .fillMaxWidth()
            .frosted(RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClick = onPlay)
            .padding(14.dp),
    ) {
        Column(
            Modifier.size(112.dp).clip(CoverShape).background(coverPlaceholder).border(1.dp, coverEdge, CoverShape),
        ) {
            if (covers.size == 4) {
                covers.chunked(2).forEach { pair ->
                    Row(Modifier.weight(1f)) { pair.forEach { Picture(it, Modifier.weight(1f).fillMaxSize()) } }
                }
            } else {
                covers.firstOrNull()?.let { Picture(it, Modifier.fillMaxSize()) }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, color = pageInk, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.your_radio_desc), color = pageInk.copy(alpha = 0.7f), fontSize = 14.sp, lineHeight = 19.sp)
        }
        Box(Modifier.size(48.dp).background(pageInk, CircleShape), contentAlignment = Alignment.Center) {
            Icon(
                painterResource(R.drawable.play),
                contentDescription = stringResource(R.string.play),
                tint = if (pageInk == Color.White) Color.Black else Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun Picture(url: String?, modifier: Modifier) = AsyncImage(
    model = url?.resize(544, 544),
    contentDescription = null,
    contentScale = ContentScale.Crop,
    modifier = modifier,
)

@Composable
private fun Cover(url: String?, size: Dp, shape: Shape, content: @Composable () -> Unit = {}) = Box(
    contentAlignment = Alignment.Center,
    modifier = Modifier.size(size).clip(shape).background(coverPlaceholder).border(1.dp, coverEdge, shape),
) {
    if (url != null) Picture(url, Modifier.fillMaxSize())
    content()
}

@Composable
private fun CardText(title: String, below: String?, centred: Boolean = false) {
    val align = if (centred) TextAlign.Center else TextAlign.Start
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text(title, color = pageInk, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, textAlign = align, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
        if (!below.isNullOrBlank()) {
            Text(below, color = pageInk.copy(alpha = 0.6f), fontSize = 13.sp, lineHeight = 17.sp, textAlign = align, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ArtistRadio(artist: RadioArtist, isStarting: Boolean, onClick: () -> Unit) {
    Column(Modifier.width(ArtistSize).clip(CardShape).clickable(role = Role.Button, onClick = onClick)) {
        Cover(artist.picture, ArtistSize, CircleShape) {
            if (artist.picture == null && !isStarting) {
                Text(artist.name.take(1).uppercase(), color = pageInk.copy(alpha = 0.7f), fontSize = 34.sp, fontWeight = FontWeight.SemiBold)
            }
            if (isStarting) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(26.dp))
                }
            }
        }
        CardText(artist.name, null, centred = true)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SongRadio(song: Song, navController: NavController, onClick: () -> Unit) {
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    Column(
        Modifier.width(CardWidth).clip(CardShape).combinedClickable(
            role = Role.Button,
            onClick = onClick,
            onLongClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                menuState.show { SongMenu(originalSong = song, navController = navController, onDismiss = menuState::dismiss) }
            },
        ),
    ) {
        Cover(song.thumbnailUrl, CardWidth, CoverShape)
        CardText(song.title, song.artists.joinToString { it.name })
    }
}

@Composable
private fun MixCard(mix: PlaylistItem, onClick: () -> Unit) {
    Column(Modifier.width(CardWidth).clip(CardShape).clickable(role = Role.Button, onClick = onClick)) {
        Cover(mix.thumbnail, CardWidth, CoverShape)
        CardText(mix.title, mix.author?.name)
    }
}
