package hyro.music.bish4l.playback.video

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.innertube.video.isMusicVideoType
import hyro.music.bish4l.R
import hyro.music.bish4l.constants.MusicVideoQuality
import hyro.music.bish4l.constants.MusicVideoQualityKey
import hyro.music.bish4l.models.MediaMetadata
import hyro.music.bish4l.utils.rememberEnumPreference
import kotlinx.coroutines.delay

private const val ASK_NAME_AFTER_MS = 4_000L

private val BOX = Color.Black.copy(alpha = 0.38f)

private fun qualityName(quality: Int): String = when {
    quality >= 1080 -> "FullHD"
    quality >= 720 -> "HD"
    else -> "${quality}p"
}

/** The quality on screen, which opens the list of them, and the full-screen button. */
@Composable
fun MusicVideoButtons(
    state: VideoUiState,
    fullScreen: Boolean,
    onQuality: () -> Unit,
    onFullScreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        state.quality?.let { quality ->
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .height(32.dp)
                    .widthIn(min = 44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(BOX)
                    .clickable(onClickLabel = stringResource(R.string.music_video_quality), onClick = onQuality)
                    .padding(horizontal = 8.dp),
            ) {
                Text(qualityName(quality), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(BOX)
                .clickable(onClick = onFullScreen),
        ) {
            Icon(
                painterResource(if (fullScreen) R.drawable.fullscreen_exit else R.drawable.fullscreen),
                contentDescription = stringResource(if (fullScreen) R.string.music_video_exit_full_screen else R.string.music_video_full_screen),
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** Auto, then every quality this video has. The choice is the one in Settings, so it stays for the next video. */
@Composable
fun MusicVideoQualityList(onDismiss: () -> Unit) {
    val state by MusicVideoEngine.state.collectAsState()
    val (chosen, onChosenChange) = rememberEnumPreference(MusicVideoQualityKey, defaultValue = MusicVideoQuality.AUTO)
    val choices = MusicVideoQuality.entries.filter { it == MusicVideoQuality.AUTO || it.maxHeight in state.offered }
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
    ) {
        Text(
            stringResource(R.string.music_video_quality),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
        )
        choices.forEach { choice ->
            val height = choice.maxHeight
            val selected = choice == chosen
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(LocalContentColor.current.copy(alpha = if (selected) 0.16f else 0.06f))
                    .clickable {
                        onChosenChange(choice)
                        onDismiss()
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            ) {
                Text(
                    height?.let(::qualityName) ?: stringResource(R.string.music_video_quality_auto),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    height?.let { "${it}p" } ?: state.quality?.takeIf { selected }?.let { "${it}p" }.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalContentColor.current.copy(alpha = 0.7f),
                )
                Box(Modifier.padding(start = 12.dp).size(20.dp)) {
                    if (selected) Icon(painterResource(R.drawable.check), contentDescription = null)
                }
            }
        }
        Text(
            stringResource(R.string.music_video_quality_note),
            style = MaterialTheme.typography.bodySmall,
            color = LocalContentColor.current.copy(alpha = 0.7f),
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
        )
        Spacer(Modifier.height(8.dp))
    }
}

/** The channel behind a converted song's video, so a wrong match is easy to spot; null for anything else. */
@Composable
fun convertedVideoChannel(song: MediaMetadata?): String? {
    val from = song?.convertedFrom
    val names by VideoChannels.names.collectAsState()
    val videoId = song?.id?.takeIf { from != null && isMusicVideoType(song.musicVideoType) } ?: return null
    LaunchedEffect(videoId) {
        // Showing the picture brings the name along. Only without one is it asked for by itself.
        if (from?.channel == null) {
            delay(ASK_NAME_AFTER_MS)
            VideoChannels.find(videoId)
        }
    }
    return from?.channel ?: names[videoId]
}
