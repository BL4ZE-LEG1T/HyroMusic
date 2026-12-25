package hyro.music.bish4l.ui.menu

import android.widget.Toast
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.music.innertube.video.VideoChoices
import com.music.innertube.video.isMusicVideoType
import hyro.music.bish4l.LocalPlayerConnection
import hyro.music.bish4l.R
import hyro.music.bish4l.constants.ChosenMusicVideosKey
import hyro.music.bish4l.models.MediaMetadata
import hyro.music.bish4l.playback.video.MusicVideoEngine
import hyro.music.bish4l.playback.video.SongVersionSwitch
import hyro.music.bish4l.playback.video.canSwitchVersion
import hyro.music.bish4l.ui.component.LocalBottomSheetPageState
import hyro.music.bish4l.ui.component.LocalHazeState
import hyro.music.bish4l.ui.component.LocalMenuState
import hyro.music.bish4l.ui.component.Material3MenuGroup
import hyro.music.bish4l.ui.component.Material3MenuItemData
import hyro.music.bish4l.utils.isLocalMediaId
import hyro.music.bish4l.utils.rememberPreference
import kotlinx.coroutines.launch

/**
 * "Convert to audio" or "Convert to video" for the song playing now, with the ways to put a wrong
 * or missing video right; none for any other song.
 */
@Composable
fun songVersionMenuItems(song: MediaMetadata, onDismiss: () -> Unit): List<Material3MenuItemData> {
    val connection = LocalPlayerConnection.current ?: return emptyList()
    val playing by connection.mediaMetadata.collectAsState()
    val noVideo by SongVersionSwitch.noVideo.collectAsState()
    val (choices) = rememberPreference(ChosenMusicVideosKey, defaultValue = "")
    val isChosen = remember(choices, song.original.id) { song.original.id in VideoChoices.read(choices) }
    val app = LocalContext.current.applicationContext
    val menu = LocalMenuState.current
    val sheet = LocalBottomSheetPageState.current
    val haze = LocalHazeState.current
    val type = song.musicVideoType
    if (playing?.id != song.id || song.id.isLocalMediaId() || type?.contains("PODCAST") == true || !connection.canSwitchVersion()) return emptyList()

    val isVideo = isMusicVideoType(type)
    fun say(text: Int) = Toast.makeText(app, text, Toast.LENGTH_SHORT).show()
    fun sayIfHidden() {
        if (!MusicVideoEngine.isAllowedNow()) say(R.string.convert_video_blocked)
    }

    fun searchItem(close: () -> Unit) = item(R.string.convert_search_video, R.drawable.manage_search) {
        close()
        sheet.show {
            VideoSearchList(song.original) { video ->
                sheet.dismiss()
                connection.scope.launch {
                    // The song may have changed, or been converted, while the list was open.
                    val now = connection.mediaMetadata.value?.takeIf { it.original.id == song.original.id } ?: return@launch
                    if (SongVersionSwitch.choose(connection, now, video) == SongVersionSwitch.Result.SWITCHED) sayIfHidden()
                }
            }
        }
    }

    val convert = item(
        if (isVideo) R.string.convert_to_audio else R.string.convert_to_video,
        if (isVideo) R.drawable.music_note else R.drawable.slow_motion_video,
    ) {
        onDismiss()
        if (song.convertedFrom == null) say(if (isVideo) R.string.convert_finding_audio else R.string.convert_finding_video)
        // The connection's scope: the menu is gone before the answer comes.
        connection.scope.launch {
            when (SongVersionSwitch.switch(connection, song)) {
                SongVersionSwitch.Result.SWITCHED -> if (!isVideo) sayIfHidden()
                SongVersionSwitch.Result.NONE_FOUND -> when {
                    isVideo -> say(R.string.convert_no_audio)
                    menu.isVisible || connection.mediaMetadata.value?.id != song.id -> say(R.string.convert_no_video)
                    else -> menu.show(hazeState = haze) { Material3MenuGroup(listOf(noVideoItem, searchItem(menu::dismiss))) }
                }
                SongVersionSwitch.Result.FAILED -> say(R.string.convert_failed)
                SongVersionSwitch.Result.SONG_CHANGED -> Unit
            }
        }
    }

    return buildList {
        val isConvertedVideo = isVideo && song.convertedFrom != null
        if (!isVideo && song.convertedFrom == null && !isChosen && song.id in noVideo) add(noVideoItem) else add(convert)
        if (isConvertedVideo || noVideoItem in this) add(searchItem(onDismiss))
        if (isChosen) {
            add(
                item(R.string.convert_reset_video, R.drawable.refresh) {
                    onDismiss()
                    connection.scope.launch {
                        val now = connection.mediaMetadata.value?.takeIf { it.original.id == song.original.id } ?: song
                        SongVersionSwitch.reset(connection, now)
                        say(R.string.convert_reset_done)
                    }
                },
            )
        }
    }
}

private fun item(text: Int, icon: Int, onClick: (() -> Unit)?) = Material3MenuItemData(
    title = {
        val color = LocalContentColor.current
        Text(stringResource(text), color = if (onClick != null) color else color.copy(alpha = 0.45f))
    },
    icon = {
        val color = LocalContentColor.current
        Icon(
            painterResource(icon),
            contentDescription = null,
            tint = if (onClick != null) color else color.copy(alpha = 0.45f),
            modifier = Modifier.size(22.dp),
        )
    },
    onClick = onClick,
)

/** Can't be tapped. */
private val noVideoItem = item(R.string.convert_no_video, R.drawable.slow_motion_video, onClick = null)
