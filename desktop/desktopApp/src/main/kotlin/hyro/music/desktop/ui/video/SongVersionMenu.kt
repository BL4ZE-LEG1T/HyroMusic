package hyro.music.desktop.ui.video

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.innertube.YouTube
import com.music.innertube.pages.FoundVideo
import com.music.innertube.video.isMusicVideoType
import hyro.music.desktop.data.Track
import hyro.music.desktop.data.formatTime
import hyro.music.desktop.player.video.SongVersions
import hyro.music.desktop.player.video.SongVersions.Result
import hyro.music.desktop.theme.Corner
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.ui.AppState
import hyro.music.desktop.ui.Dialog
import hyro.music.desktop.ui.MenuEntry
import hyro.music.desktop.ui.OpenMenu
import hyro.music.desktop.ui.components.Art
import hyro.music.desktop.ui.components.Glyph
import hyro.music.desktop.ui.components.HyroIcons
import hyro.music.desktop.ui.components.TextBtn
import hyro.music.desktop.ui.components.TextInput
import hyro.music.desktop.ui.components.tap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Can't be clicked. */
private fun noVideoEntry() = MenuEntry("No video version found for this song", HyroIcons.Picture, enabled = false) {}

private fun searchEntry(app: AppState, track: Track) =
    MenuEntry("Search video manually", HyroIcons.Search) { app.dialog = Dialog.FindVideo(track) }

/**
 * "Convert to audio" or "Convert to video" for the song playing now, with the ways to put a wrong
 * or missing video right; nothing for any other song.
 */
internal fun versionMenu(app: AppState, scope: CoroutineScope, track: Track): List<MenuEntry> {
    val versions = app.versions?.takeIf { it.canSwitch(track) } ?: return emptyList()
    val isVideo = versions.playsVideo
    val isConverted = app.player.version != null
    val isChosen = versions.chosen(track.id) != null
    val hasNone = !isVideo && !isConverted && !isChosen && track.id in versions.noVideo
    return buildList {
        if (hasNone) add(noVideoEntry())
        else add(
            MenuEntry(if (isVideo) "Convert to audio" else "Convert to video", if (isVideo) HyroIcons.Note else HyroIcons.Picture) {
                if (!isConverted) app.say(if (isVideo) "Finding the audio version…" else "Finding the video…")
                scope.launch { tell(app, versions.switch(), track, wantedVideo = !isVideo) }
            },
        )
        if (hasNone || (isVideo && isConverted)) add(searchEntry(app, track))
        if (isChosen) add(
            MenuEntry("Reset chosen video", HyroIcons.Refresh) {
                scope.launch {
                    if (versions.reset(track) == Result.FAILED) app.say(Unreachable) else app.say("Hyro will look for the video itself again")
                }
            },
        )
    }
}

private const val Unreachable = "Couldn't reach YouTube. Try again."

private suspend fun tell(app: AppState, result: Result, track: Track, wantedVideo: Boolean) {
    when (result) {
        Result.SWITCHED -> if (wantedVideo && app.video?.isAllowedNow() == false) app.say("Your Video setting hides video on this connection")
        Result.NONE_FOUND -> when {
            !wantedVideo -> app.say("No audio version found for this video")
            // The way on, where the click was, unless the person is busy with something else by now.
            app.menu == null && app.dialog == null && !app.typing && app.player.current?.id == track.id ->
                app.menu = OpenMenu(app.menuPlace, listOf(noVideoEntry(), searchEntry(app, track)))
            else -> app.say("No video version found for this song")
        }
        Result.FAILED -> app.say(Unreachable)
        Result.SONG_CHANGED -> Unit
    }
}

/** Whose upload a converted song's video is. */
@Composable
internal fun VideoFrom(app: AppState, track: Track, modifier: Modifier = Modifier) {
    val version = app.player.version?.takeIf { isMusicVideoType(it.type) && app.player.current?.id == track.id } ?: return
    // YouTube's own pair only names the artist; who uploaded it comes with the picture.
    val channel = version.channel ?: app.video?.state?.takeIf { it.videoId == version.id }?.channel ?: return
    Text(
        "Video from $channel", modifier, style = HyroTheme.type.caption, color = HyroTheme.colors.textSecondary,
        maxLines = 1, overflow = TextOverflow.Ellipsis,
    )
}

/** YouTube's search results for [track], to pick its video from by hand. */
@Composable
internal fun FindVideo(app: AppState, scope: CoroutineScope, versions: SongVersions, track: Track, close: () -> Unit) {
    val c = HyroTheme.colors
    val first = remember { versions.facts(track).searchText }
    var text by remember { mutableStateOf(TextFieldValue(first, TextRange(0, first.length))) }
    var asked by remember { mutableStateOf(first) }
    var attempt by remember { mutableIntStateOf(0) }
    var found by remember { mutableStateOf<kotlin.Result<List<FoundVideo>>?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(asked, attempt) {
        found = null
        found = YouTube.searchVideos(asked)
    }
    val search = {
        if (text.text.isNotBlank()) {
            asked = text.text.trim()
            attempt++
        }
    }
    Text("Search video manually", style = HyroTheme.type.title)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        TextInput(
            text, { if (it.text.length <= 200) text = it }, "Search YouTube",
            Modifier.weight(1f).background(c.raised, Corner.control).border(1.dp, c.textPrimary, Corner.control)
                .padding(horizontal = 12.dp, vertical = 10.dp).focusRequester(focus).onPreviewKeyEvent {
                    if (it.key != Key.Enter || it.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    search()
                    true
                },
        )
        TextBtn("Search", search, primary = true, enabled = text.text.isNotBlank())
    }
    val videos = found?.getOrNull().orEmpty().filter { it.id != track.id }.distinctBy { it.id }
    // Keeps its height, so the window doesn't jump between a search and its results.
    Box(Modifier.fillMaxWidth().height(380.dp), Alignment.Center) {
        val note = when {
            found == null -> "Searching…"
            found?.isFailure == true -> Unreachable
            videos.isEmpty() -> "No results found"
            else -> null
        }
        if (note != null) Text(note, style = HyroTheme.type.body, color = c.textSecondary)
        else LazyColumn(Modifier.fillMaxSize()) {
            items(videos, key = { it.id }) { video ->
                VideoRow(video, video.id == versions.chosen(track.id)?.id) {
                    close()
                    scope.launch { tell(app, versions.choose(track, video), track, wantedVideo = true) }
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.End) { TextBtn("Cancel", close) }
}

@Composable
private fun VideoRow(video: FoundVideo, chosen: Boolean, onClick: () -> Unit) {
    val c = HyroTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Row(
        Modifier.fillMaxWidth().clip(Corner.control).background(if (hovered) c.hover else Color.Transparent)
            .tap(source, Corner.control, "${video.title}, ${video.channel}", onClick = onClick).padding(7.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.width(128.dp).aspectRatio(16f / 9f)) {
            Art(video.thumbnail, 320, Modifier.fillMaxSize(), fallback = HyroIcons.Picture)
            Text(
                formatTime(video.seconds * 1000L),
                Modifier.align(Alignment.BottomEnd).padding(4.dp).background(Color.Black.copy(alpha = 0.75f), Corner.small).padding(horizontal = 5.dp, vertical = 1.dp),
                Color.White, style = HyroTheme.type.footnote,
            )
        }
        Column(Modifier.weight(1f)) {
            Text(video.title, style = HyroTheme.type.headline, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(video.channel, style = HyroTheme.type.caption, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (chosen) Glyph(HyroIcons.Check, c.textPrimary, 18.dp)
    }
}
