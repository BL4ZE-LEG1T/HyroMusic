

package hyro.music.bish4l.ui.screens.search

import hyro.music.bish4l.ui.component.SongRowThumbnail
import hyro.music.bish4l.ui.component.pageInk
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import hyro.music.bish4l.LocalDatabase
import hyro.music.bish4l.LocalPlayerAwareWindowInsets
import hyro.music.bish4l.LocalPlayerConnection
import hyro.music.bish4l.R
import hyro.music.bish4l.models.toMediaMetadata
import hyro.music.bish4l.playback.queues.YouTubeQueue
import hyro.music.bish4l.ui.component.LocalMenuState
import hyro.music.bish4l.ui.component.YouTubeListItem
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import hyro.music.bish4l.ui.menu.YouTubeAlbumMenu
import hyro.music.bish4l.ui.menu.YouTubeArtistMenu
import hyro.music.bish4l.ui.menu.YouTubePlaylistMenu
import hyro.music.bish4l.ui.menu.YouTubeSongMenu
import hyro.music.bish4l.viewmodels.OnlineSearchSuggestionViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.drop
import androidx.compose.ui.text.withStyle
import org.json.JSONObject
import hyro.music.bish4l.constants.PauseSearchHistoryKey
import hyro.music.bish4l.utils.rememberPreference
import hyro.music.bish4l.ui.component.ListItem
import hyro.music.bish4l.ui.component.ItemThumbnail
import com.music.innertube.models.WatchEndpoint
import com.music.innertube.models.Artist
import com.music.innertube.models.YTItem
import hyro.music.bish4l.db.entities.SearchHistory
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class, ExperimentalMaterial3Api::class, FlowPreview::class)
@Composable
fun OnlineSearchScreen(
    query: String,
    onQueryChange: (TextFieldValue) -> Unit,
    navController: NavController,
    onSearch: (String) -> Unit,
    onDismiss: () -> Unit,
    pureBlack: Boolean,
    viewModel: OnlineSearchSuggestionViewModel = hiltViewModel(),
) {
    val database = LocalDatabase.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val menuState = LocalMenuState.current
    val playerConnection = LocalPlayerConnection.current ?: return

    val scope = rememberCoroutineScope()
    val pauseSearchHistory by rememberPreference(PauseSearchHistoryKey, defaultValue = false)

    val haptic = LocalHapticFeedback.current
    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()

    val coroutineScope = rememberCoroutineScope()
    val viewState by viewModel.viewState.collectAsState()

    val lazyListState = rememberLazyListState()

    LaunchedEffect(Unit) {
        snapshotFlow { lazyListState.firstVisibleItemScrollOffset }
            .drop(1)
            .collect {
                keyboardController?.hide()
            }
    }

    LaunchedEffect(query) {
        viewModel.query.value = query
    }

    LazyColumn(
        state = lazyListState,
        contentPadding = LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom).asPaddingValues(),
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (viewState.history.isNotEmpty()) {
            item(key = "history_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp).padding(top = 16.dp, bottom = 8.dp)
                        .animateItem(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Recent searches",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = pageInk
                    )
                    Text(
                        text = "Clear",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = pageInk.copy(alpha = 0.7f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable {
                                coroutineScope.launch(Dispatchers.IO) {
                                    database.query {
                                        clearSearchHistory()
                                    }
                                }
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }
        }

        itemsIndexed(viewState.history, key = { _, it -> "history_${it.id}_${it.query}" }) { index, history ->
            val parsedItem = parseSearchHistoryItem(history.query)
            if (parsedItem != null) {
                val isItemActive = when (parsedItem) {
                    is SongItem -> mediaMetadata?.id == parsedItem.id
                    is AlbumItem -> mediaMetadata?.album?.id == parsedItem.id
                    else -> false
                }
                val subtitleText: String? = when (parsedItem) {
                    is AlbumItem -> listOfNotNull("Album", parsedItem.artists?.joinToString { it.name }.takeIf { !it.isNullOrBlank() }, parsedItem.year?.toString()).joinToString(" • ")
                    is SongItem -> parsedItem.artists.joinToString { it.name }
                    is ArtistItem -> "Artist"
                    else -> null
                }
                val itemThumbnail: @Composable () -> Unit = {
                    if (parsedItem is SongItem) {
                        SongRowThumbnail(
                            thumbnailUrl = parsedItem.thumbnail,
                            isActive = isItemActive,
                            isPlaying = isPlaying,
                            size = 52.dp,
                            shape = RoundedCornerShape(8.dp),
                        )
                    } else {
                        ItemThumbnail(
                            thumbnailUrl = parsedItem.thumbnail,
                            isActive = isItemActive,
                            isPlaying = isPlaying,
                            shape = if (parsedItem is ArtistItem) CircleShape else RoundedCornerShape(8.dp),
                            modifier = Modifier.size(52.dp)
                        )
                    }
                }
                val itemTrailing: @Composable RowScope.() -> Unit = {
                    IconButton(
                        onClick = {
                            coroutineScope.launch(Dispatchers.IO) {
                                database.query {
                                    delete(history)
                                }
                            }
                        }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.close),
                            contentDescription = null,
                            tint = pageInk.copy(alpha = 0.6f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                ListItem(
                    title = parsedItem.title,
                    subtitle = subtitleText,
                    thumbnailContent = itemThumbnail,
                    trailingContent = itemTrailing,
                    isActive = false,
                    drawHighlight = false,
                    color = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            when (parsedItem) {
                                is SongItem -> {
                                    playerConnection.playQueue(
                                        YouTubeQueue(
                                            WatchEndpoint(videoId = parsedItem.id),
                                            parsedItem.toMediaMetadata()
                                        )
                                    )
                                    onDismiss()
                                }
                                is AlbumItem -> {
                                    navController.navigate("album/${parsedItem.id}")
                                    onDismiss()
                                }
                                is ArtistItem -> {
                                    navController.navigate("artist/${parsedItem.id}")
                                    onDismiss()
                                }
                                else -> {}
                            }
                        }
                        .animateItem()
                )
            } else {
                val historyThumbnail: @Composable () -> Unit = {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(pageInk.copy(alpha = 0.08f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.history),
                            contentDescription = null,
                            tint = pageInk.copy(alpha = 0.5f),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                val historyTrailing: @Composable RowScope.() -> Unit = {
                    IconButton(
                        onClick = {
                            coroutineScope.launch(Dispatchers.IO) {
                                database.query {
                                    delete(history)
                                }
                            }
                        }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.close),
                            contentDescription = null,
                            tint = pageInk.copy(alpha = 0.6f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                ListItem(
                    title = history.query,
                    subtitle = null as String?,
                    thumbnailContent = historyThumbnail,
                    trailingContent = historyTrailing,
                    color = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onSearch(history.query)
                            onDismiss()
                        }
                        .animateItem()
                )
            }
        }

        if (viewState.history.isNotEmpty() && viewState.suggestions.isNotEmpty()) {
            item(key = "history_suggestion_spacer") {
                Spacer(modifier = Modifier.height(16.dp).animateItem())
            }
        }

        itemsIndexed(viewState.suggestions, key = { _, it -> "suggestion_$it" }) { index, suggestionQuery ->
            SuggestionItem(
                suggestionText = suggestionQuery,
                typedQuery = query,
                online = true,
                shape = RectangleShape,
                onClick = {
                    onSearch(suggestionQuery)
                    onDismiss()
                },
                onFillTextField = {
                    onQueryChange(TextFieldValue(suggestionQuery, TextRange(suggestionQuery.length)))
                },
                modifier = Modifier.animateItem(),
                pureBlack = pureBlack
            )
        }

        if (viewState.suggestions.isNotEmpty() && viewState.items.isNotEmpty()) {
            item(key = "suggestions_results_divider") {
                HorizontalDivider(
                    color = pageInk.copy(alpha = 0.12f),
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .animateItem()
                )
            }
        }

        itemsIndexed(viewState.items, key = { _, it -> "item_${it.id}" }) { index, item ->
            YouTubeListItem(
                item = item,
                isActive = when (item) {
                    is SongItem -> mediaMetadata?.id == item.id
                    is AlbumItem -> mediaMetadata?.album?.id == item.id
                    else -> false
                },
                isPlaying = isPlaying,
                shape = RectangleShape,
                color = Color.Transparent,
                drawHighlight = false,
                trailingContent = {
                    IconButton(
                        onClick = {
                            menuState.show {
                                when (item) {
                                    is SongItem -> YouTubeSongMenu(
                                        song = item,
                                        navController = navController,
                                        onDismiss = {
                                            menuState.dismiss()
                                            onDismiss()
                                        }
                                    )
                                    is AlbumItem -> YouTubeAlbumMenu(
                                        albumItem = item,
                                        navController = navController,
                                        onDismiss = {
                                            menuState.dismiss()
                                            onDismiss()
                                        }
                                    )
                                    is ArtistItem -> YouTubeArtistMenu(
                                        artist = item,
                                        onDismiss = {
                                            menuState.dismiss()
                                            onDismiss()
                                        }
                                    )
                                    is PlaylistItem -> YouTubePlaylistMenu(
                                        playlist = item,
                                        coroutineScope = scope,
                                        onDismiss = {
                                            menuState.dismiss()
                                            onDismiss()
                                        }
                                    )
                                }
                            }
                        }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.more_vert),
                            contentDescription = null
                        )
                    }
                },
                modifier = Modifier
                    .combinedClickable(
                        onClick = {
                            if (!pauseSearchHistory) {
                                scope.launch(Dispatchers.IO) {
                                    database.query {
                                        insert(SearchHistory(query = item.toSearchHistoryJson()))
                                    }
                                }
                            }
                            when (item) {
                                is SongItem -> {
                                    if (item.id == mediaMetadata?.id) {
                                        playerConnection.togglePlayPause()
                                    } else {
                                        playerConnection.playQueue(
                                            YouTubeQueue.radio(item.toMediaMetadata())
                                        )
                                        onDismiss()
                                    }
                                }
                                is AlbumItem -> {
                                    navController.navigate("album/${item.id}")
                                    onDismiss()
                                }
                                is ArtistItem -> {
                                    navController.navigate("artist/${item.id}")
                                    onDismiss()
                                }
                                is PlaylistItem -> {
                                    navController.navigate("online_playlist/${item.id}")
                                    onDismiss()
                                }
                            }
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuState.show {
                                when (item) {
                                    is SongItem -> YouTubeSongMenu(
                                        song = item,
                                        navController = navController,
                                        onDismiss = {
                                            menuState.dismiss()
                                            onDismiss()
                                        }
                                    )
                                    is AlbumItem -> YouTubeAlbumMenu(
                                        albumItem = item,
                                        navController = navController,
                                        onDismiss = {
                                            menuState.dismiss()
                                            onDismiss()
                                        }
                                    )
                                    is ArtistItem -> YouTubeArtistMenu(
                                        artist = item,
                                        onDismiss = {
                                            menuState.dismiss()
                                            onDismiss()
                                        }
                                    )
                                    is PlaylistItem -> YouTubePlaylistMenu(
                                        playlist = item,
                                        coroutineScope = coroutineScope,
                                        onDismiss = {
                                            menuState.dismiss()
                                            onDismiss()
                                        }
                                    )
                                }
                            }
                        }
                    )
                    .animateItem()
            )
        }
    }
}

@Composable
fun SuggestionItem(
    modifier: Modifier = Modifier,
    suggestionText: String,
    typedQuery: String,
    online: Boolean,
    shape: Shape = RectangleShape,
    onClick: () -> Unit,
    onDelete: () -> Unit = {},
    onFillTextField: () -> Unit,
    pureBlack: Boolean = true
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp)
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal)),
    ) {
        Icon(
            painterResource(if (online) R.drawable.search else R.drawable.history),
            contentDescription = null,
            tint = pageInk.copy(alpha = 0.7f),
            modifier = Modifier.padding(end = 16.dp).size(20.dp)
        )

        val textToShow = if (suggestionText.startsWith(typedQuery, ignoreCase = true) && typedQuery.isNotEmpty()) {
            androidx.compose.ui.text.buildAnnotatedString {
                append(suggestionText.substring(0, typedQuery.length))
                withStyle(style = androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(suggestionText.substring(typedQuery.length))
                }
            }
        } else {
            androidx.compose.ui.text.buildAnnotatedString { append(suggestionText) }
        }

        Text(
            text = textToShow,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        if (!online) {
            IconButton(
                onClick = onDelete,
                modifier = Modifier.alpha(0.5f),
            ) {
                Icon(
                    painter = painterResource(R.drawable.close),
                    contentDescription = null,
                )
            }
        }

        IconButton(
            onClick = onFillTextField,
            modifier = Modifier.alpha(0.5f),
        ) {
            Icon(
                painter = painterResource(R.drawable.arrow_top_left),
                contentDescription = null,
            )
        }
    }
}


fun YTItem.toSearchHistoryJson(): String {
    val obj = JSONObject()
    when (this) {
        is SongItem -> {
            obj.put("kind", "song")
            obj.put("id", id)
            obj.put("title", title)
            obj.put("artist", artists.joinToString { it.name })
            obj.put("thumb", thumbnail)
            obj.put("explicit", explicit)
        }
        is AlbumItem -> {
            obj.put("kind", "album")
            obj.put("id", id)
            obj.put("title", title)
            obj.put("artist", artists?.joinToString { it.name } ?: "")
            obj.put("year", year?.toString() ?: "")
            obj.put("thumb", thumbnail)
            obj.put("explicit", explicit)
        }
        is ArtistItem -> {
            obj.put("kind", "artist")
            obj.put("id", id)
            obj.put("title", title)
            obj.put("thumb", thumbnail ?: "")
        }
        else -> {
            obj.put("kind", "item")
            obj.put("id", id)
            obj.put("title", title)
            obj.put("thumb", thumbnail ?: "")
        }
    }
    return obj.toString()
}

fun parseSearchHistoryItem(query: String): YTItem? {
    val q = query.trim()
    if (!q.startsWith("{") || !q.endsWith("}")) return null
    return try {
        val obj = JSONObject(q)
        when (obj.optString("kind")) {
            "song" -> SongItem(
                id = obj.getString("id"),
                title = obj.getString("title"),
                artists = listOf(Artist(name = obj.optString("artist"), id = null)),
                thumbnail = obj.optString("thumb"),
                explicit = obj.optBoolean("explicit", false)
            )
            "album" -> AlbumItem(
                browseId = obj.getString("id"),
                playlistId = obj.getString("id"),
                title = obj.getString("title"),
                artists = listOf(Artist(name = obj.optString("artist"), id = null)),
                year = obj.optString("year").toIntOrNull(),
                thumbnail = obj.optString("thumb"),
                explicit = obj.optBoolean("explicit", false)
            )
            "artist" -> ArtistItem(
                id = obj.getString("id"),
                title = obj.getString("title"),
                thumbnail = obj.optString("thumb").takeIf { it.isNotBlank() },
                shuffleEndpoint = null,
                radioEndpoint = null
            )
            else -> null
        }
    } catch (e: Exception) {
        null
    }
}
