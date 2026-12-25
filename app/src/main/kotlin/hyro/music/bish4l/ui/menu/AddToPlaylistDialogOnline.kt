

package hyro.music.bish4l.ui.menu

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import hyro.music.bish4l.ui.component.FrostedCardDialog
import hyro.music.bish4l.ui.component.PlaylistThumbnail
import hyro.music.bish4l.ui.component.TranslucentSortChip

import hyro.music.bish4l.models.toSongEntity


import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import hyro.music.bish4l.utils.listItemShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.music.innertube.YouTube
import com.music.innertube.models.SongItem
import hyro.music.bish4l.LocalDatabase
import hyro.music.bish4l.R
import hyro.music.bish4l.constants.AddToPlaylistSortDescendingKey
import hyro.music.bish4l.constants.AddToPlaylistSortTypeKey
import hyro.music.bish4l.constants.ListThumbnailSize
import hyro.music.bish4l.constants.PlaylistSortType
import hyro.music.bish4l.db.entities.Playlist
import hyro.music.bish4l.db.entities.Song
import hyro.music.bish4l.models.ItemsPage
import hyro.music.bish4l.models.toMediaMetadata
import hyro.music.bish4l.ui.component.CreatePlaylistDialog
import hyro.music.bish4l.ui.component.DefaultDialog
import hyro.music.bish4l.ui.component.ListDialog
import hyro.music.bish4l.ui.component.ListItem
import hyro.music.bish4l.ui.component.PlaylistListItem
import hyro.music.bish4l.ui.component.SortHeader
import hyro.music.bish4l.utils.rememberEnumPreference
import hyro.music.bish4l.utils.rememberPreference
import hyro.music.bish4l.utils.reportException
import hyro.music.bish4l.viewmodels.PlaylistsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

@Composable
fun AddToPlaylistDialogOnline(
    isVisible: Boolean,
    allowSyncing: Boolean = true,
    initialTextFieldValue: String? = null,
    songs: SnapshotStateList<Song>, 
    onDismiss: () -> Unit,
    onProgressStart: (Boolean) -> Unit,
    onPercentageChange: (Int) -> Unit,
    viewModel: PlaylistsViewModel = hiltViewModel()
) {
    val database = LocalDatabase.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val viewStateMap = remember { mutableStateMapOf<String, ItemsPage?>() }
    val (sortType, onSortTypeChange) = rememberEnumPreference(
        AddToPlaylistSortTypeKey,
        PlaylistSortType.NAME
    )
    val (sortDescending, onSortDescendingChange) = rememberPreference(
        AddToPlaylistSortDescendingKey,
        false
    )
    val playlists by viewModel.allPlaylists.collectAsState()

    var showCreatePlaylistDialog by rememberSaveable {
        mutableStateOf(false)
    }

    var showDuplicateDialog by remember {
        mutableStateOf(false)
    }
    var selectedPlaylist by remember {
        mutableStateOf<Playlist?>(null)
    }
    val songIds by remember {
        mutableStateOf<List<String>?>(null) 
    }
    val duplicates by remember {
        mutableStateOf(emptyList<String>())
    }
    var searchQuery by rememberSaveable {
        mutableStateOf("")
    }
    val filteredPlaylists = remember(playlists, searchQuery) {
        if (searchQuery.isBlank()) {
            playlists
        } else {
            playlists.filter { it.playlist.name.contains(searchQuery, ignoreCase = true) }
        }
    }

    if (isVisible) {
        FrostedCardDialog(
            onDismiss = onDismiss,
            cardWidthFraction = 0.85f,
        ) {
            // Create playlist row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { showCreatePlaylistDialog = true }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.add),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Text(
                    text = stringResource(R.string.create_playlist),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White
                    )
                )
            }

            HorizontalDivider(
                color = Color.White.copy(alpha = 0.08f),
                thickness = 0.5.dp,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
            )

            // Search field
            if (playlists.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                        .height(38.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(
                            width = 0.5.dp,
                            color = Color.White.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(50)
                        )
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(R.drawable.search),
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = stringResource(R.string.search),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 14.sp,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 14.sp,
                                color = Color.White
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.close),
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.6f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Sort control
            if (playlists.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                ) {
                    TranslucentSortChip(
                        sortType = sortType,
                        sortDescending = sortDescending,
                        onSortTypeChange = onSortTypeChange,
                        onSortDescendingChange = onSortDescendingChange,
                        sortTypeText = { sortType ->
                            when (sortType) {
                                PlaylistSortType.CREATE_DATE -> R.string.sort_by_create_date
                                PlaylistSortType.NAME -> R.string.sort_by_name
                                PlaylistSortType.SONG_COUNT -> R.string.sort_by_song_count
                                PlaylistSortType.LAST_UPDATED -> R.string.sort_by_last_updated
                            }
                        }
                    )
                }

                HorizontalDivider(
                    color = Color.White.copy(alpha = 0.08f),
                    thickness = 0.5.dp,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                )
            }

            // Playlists list
            val configuration = LocalConfiguration.current
            val maxListHeight = configuration.screenHeightDp.dp * 0.58f

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxListHeight)
            ) {
                if (filteredPlaylists.isEmpty() && searchQuery.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.no_results_found),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                itemsIndexed(filteredPlaylists) { index, playlist ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                selectedPlaylist = playlist
                                coroutineScope.launch(Dispatchers.IO) {
                                    onDismiss()
                                    val songsTot = songs.count().toDouble()
                                    var songsIdx = 0.toDouble()
                                    onProgressStart(true)
                                    songs.reversed().forEach { song ->
                                        var allArtists = ""
                                        song.artists.forEach { artist ->
                                            allArtists += " ${URLDecoder.decode(artist.name, StandardCharsets.UTF_8.toString())}"
                                        }
                                        val query = "${song.title} - $allArtists"

                                        coroutineScope.launch {
                                            try {
                                                YouTube.search(query, YouTube.SearchFilter.FILTER_SONG)
                                                    .onSuccess { result ->
                                                        val items = result.items.distinctBy { it.id }
                                                        if (items.isNotEmpty()) {
                                                            viewStateMap[YouTube.SearchFilter.FILTER_SONG.value] =
                                                                ItemsPage(items, result.continuation)
                                                            val itemsPage = viewStateMap.entries.firstOrNull()?.value
                                                            val firstSong = itemsPage?.items?.firstOrNull() as? SongItem
                                                            if (firstSong != null) {
                                                                val firstSongMedia = firstSong.toMediaMetadata()
                                                                val ids = listOf(firstSong.id)
                                                                withContext(Dispatchers.IO) {
                                                                    try {
                                                                        database.insert(firstSongMedia)
                                                                    } catch (e: Exception) {
                                                                        Timber.tag("Exception inserting song in database:")
                                                                            .e(e.toString())
                                                                    }
                                                                    database.addSongToPlaylist(playlist, ids)
                                                                }
                                                            }
                                                            viewStateMap.clear()
                                                        }
                                                        songsIdx += 1
                                                    }
                                                    .onFailure {
                                                        reportException(it)
                                                        songsIdx += 1
                                                    }

                                                if (songsIdx.toInt() == songsTot.toInt() - 1) {
                                                    onProgressStart(false)
                                                    withContext(Dispatchers.Main) {
                                                        Toast.makeText(context, context.getString(R.string.added_to_playlist, playlist.playlist.name), Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                                onPercentageChange(((songsIdx / songsTot) * 100).toInt())

                                            } catch (e: Exception) {
                                                Timber.tag("ERROR").v(e.toString())
                                            }
                                        }
                                    }
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlaylistThumbnail(
                            thumbnails = playlist.thumbnails,
                            size = 40.dp,
                            shape = RoundedCornerShape(8.dp),
                            placeHolder = {
                                val painter = when (playlist.playlist.name) {
                                    stringResource(R.string.liked) -> R.drawable.favorite_border
                                    stringResource(R.string.offline) -> R.drawable.offline
                                    stringResource(R.string.cached_playlist) -> R.drawable.cached
                                    stringResource(R.string.uploaded_playlist) -> R.drawable.backup
                                    else -> R.drawable.ic_stat_hyro
                                }
                                Icon(
                                    painter = painterResource(painter),
                                    contentDescription = null,
                                    tint = LocalContentColor.current.copy(alpha = 0.7f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        )

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = playlist.playlist.name,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = Color.White
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            val remoteCount = playlist.playlist.remoteSongCount
                            val songCountText = if (playlist.songCount == 0 && remoteCount != null) {
                                pluralStringResource(R.plurals.n_song, remoteCount, remoteCount)
                            } else {
                                pluralStringResource(R.plurals.n_song, playlist.songCount, playlist.songCount)
                            }
                            Text(
                                text = songCountText,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.sp,
                                    color = Color.White.copy(alpha = 0.72f)
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                coroutineScope.launch(Dispatchers.IO) {
                                    onDismiss()
                                    val songsTot = songs.count().toDouble()
                                    var songsIdx = 0.toDouble()
                                    onProgressStart(true)
                                    songs.reversed().forEach { song ->
                                        var allArtists = ""
                                        song.artists.forEach { artist ->
                                            allArtists += " ${URLDecoder.decode(artist.name, StandardCharsets.UTF_8.toString())}"
                                        }
                                        val query = "${song.title} - $allArtists"

                                        coroutineScope.launch {
                                            try {
                                                YouTube.search(query, YouTube.SearchFilter.FILTER_SONG)
                                                    .onSuccess { result ->
                                                        val items = result.items.distinctBy { it.id }
                                                        if (items.isNotEmpty()) {
                                                            viewStateMap[YouTube.SearchFilter.FILTER_SONG.value] =
                                                                ItemsPage(items, result.continuation)
                                                            val itemsPage = viewStateMap.entries.firstOrNull()?.value
                                                            val firstSong = itemsPage?.items?.firstOrNull() as? SongItem
                                                            if (firstSong != null) {
                                                                val firstSongMedia = firstSong.toMediaMetadata()
                                                                val firstSongEnt = firstSong.toMediaMetadata().toSongEntity()
                                                                withContext(Dispatchers.IO) {
                                                                    try {
                                                                        database.insert(firstSongMedia)
                                                                        database.query {
                                                                            update(firstSongEnt.toggleLike())
                                                                        }
                                                                    } catch (e: Exception) {
                                                                        Timber.tag("Exception inserting song in database:")
                                                                            .e(e.toString())
                                                                    }
                                                                }
                                                            }
                                                            viewStateMap.clear()
                                                        }
                                                        songsIdx += 1
                                                    }
                                                    .onFailure {
                                                        reportException(it)
                                                        songsIdx += 1
                                                    }

                                                if (songsIdx.toInt() == songsTot.toInt() - 1) {
                                                    onProgressStart(false)
                                                    withContext(Dispatchers.Main) {
                                                        Toast.makeText(context, context.getString(R.string.added_to_playlist, context.getString(R.string.liked_songs)), Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                                onPercentageChange(((songsIdx / songsTot) * 100).toInt())

                                            } catch (e: Exception) {
                                                Timber.tag("ERROR").v(e.toString())
                                            }
                                        }
                                    }
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.favorite),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.liked_songs),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                item {
                    Text(
                        text = stringResource(R.string.playlist_add_local_to_synced_note),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.72f)
                        ),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }

    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreatePlaylistDialog = false },
            initialTextFieldValue = initialTextFieldValue,
            allowSyncing = allowSyncing
        )
    }

    
    if (showDuplicateDialog) {
        DefaultDialog(
            title = { Text(stringResource(R.string.duplicates)) },
            buttons = {
                TextButton(
                    onClick = {
                        showDuplicateDialog = false
                        onDismiss()
                        database.transaction {
                            addSongToPlaylist(
                                selectedPlaylist!!,
                                songIds!!.filter {
                                    !duplicates.contains(it)
                                }
                            )
                        }
                        Toast.makeText(context, context.getString(R.string.added_to_playlist, selectedPlaylist!!.playlist.name), Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text(stringResource(R.string.skip_duplicates))
                }

                TextButton(
                    onClick = {
                        showDuplicateDialog = false
                        onDismiss()
                        database.transaction {
                            addSongToPlaylist(selectedPlaylist!!, songIds!!)
                        }
                        Toast.makeText(context, context.getString(R.string.added_to_playlist, selectedPlaylist!!.playlist.name), Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text(stringResource(R.string.add_anyway))
                }

                TextButton(
                    onClick = {
                        showDuplicateDialog = false
                    }
                ) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
            onDismiss = {
                showDuplicateDialog = false
            }
        ) {
            Text(
                text = if (duplicates.size == 1) {
                    stringResource(R.string.duplicates_description_single)
                } else {
                    stringResource(R.string.duplicates_description_multiple, duplicates.size)
                },
                textAlign = TextAlign.Start,
                modifier = Modifier.align(Alignment.Start)
            )
        }
    }
}
