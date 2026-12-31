package hyro.music.bish4l.ui.menu

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.music.innertube.YouTube
import com.music.innertube.pages.FoundVideo
import com.music.innertube.video.VideoChoices
import hyro.music.bish4l.R
import hyro.music.bish4l.constants.ChosenMusicVideosKey
import hyro.music.bish4l.models.MediaMetadata
import hyro.music.bish4l.playback.video.facts
import hyro.music.bish4l.utils.makeTimeString
import hyro.music.bish4l.utils.rememberPreference

/** YouTube's search results for [song], to pick its video from by hand. */
@Composable
fun VideoSearchList(song: MediaMetadata, onPick: (FoundVideo) -> Unit) {
    val focus = LocalFocusManager.current
    val (choices) = rememberPreference(ChosenMusicVideosKey, defaultValue = "")
    val chosenId = remember(choices) { VideoChoices.read(choices)[song.id]?.id }
    var text by remember { mutableStateOf(song.facts().searchText) }
    var asked by remember { mutableStateOf(text) }
    var attempt by remember { mutableIntStateOf(0) }
    var found by remember { mutableStateOf<Result<List<FoundVideo>>?>(null) }
    LaunchedEffect(asked, attempt) {
        found = null
        found = YouTube.searchVideos(asked)
    }
    fun search() {
        focus.clearFocus()
        if (text.isBlank()) return
        asked = text.trim()
        attempt++
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.convert_search_video), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            trailingIcon = {
                IconButton(::search) { Icon(painterResource(R.drawable.search), stringResource(R.string.search)) }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { search() }),
            modifier = Modifier.fillMaxWidth(),
        )
        val result = found
        val videos = result?.getOrNull().orEmpty().filter { it.id != song.id }.distinctBy { it.id }
        when {
            result == null -> Message { CircularProgressIndicator() }
            result.isFailure -> Message { Text(stringResource(R.string.convert_failed)) }
            videos.isEmpty() -> Message { Text(stringResource(R.string.no_results_found)) }
            else -> LazyColumn(Modifier.weight(1f, fill = false)) {
                items(videos, key = { it.id }) { video -> VideoRow(video, video.id == chosenId) { onPick(video) } }
            }
        }
    }
}

@Composable
private fun Message(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun VideoRow(video: FoundVideo, chosen: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
    ) {
        Box(Modifier.width(120.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
            AsyncImage(video.thumbnail, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            Text(
                makeTimeString(video.seconds * 1000L),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.75f))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(video.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                video.channel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (chosen) Icon(painterResource(R.drawable.check), contentDescription = stringResource(R.string.convert_chosen_video))
    }
}
