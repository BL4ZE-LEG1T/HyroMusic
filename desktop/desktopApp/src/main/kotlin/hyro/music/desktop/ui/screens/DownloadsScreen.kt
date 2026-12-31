package hyro.music.desktop.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import hyro.music.desktop.data.songCount
import hyro.music.desktop.data.summary
import hyro.music.desktop.download.DownloadedList
import hyro.music.desktop.download.Downloads
import hyro.music.desktop.theme.Corner
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.theme.Space
import hyro.music.desktop.ui.AppState
import hyro.music.desktop.ui.Dialog
import hyro.music.desktop.ui.LocalApp
import hyro.music.desktop.ui.MenuEntry
import hyro.music.desktop.ui.Route
import hyro.music.desktop.ui.components.Art
import hyro.music.desktop.ui.components.CardGap
import hyro.music.desktop.ui.components.CellRow
import hyro.music.desktop.ui.components.CoverCard
import hyro.music.desktop.ui.components.HyroIcons
import hyro.music.desktop.ui.components.Page
import hyro.music.desktop.ui.components.SectionHeader
import hyro.music.desktop.ui.components.Segmented
import hyro.music.desktop.ui.components.TextBtn
import hyro.music.desktop.ui.components.TrackRow
import hyro.music.desktop.ui.components.bleed
import hyro.music.desktop.ui.components.cardColumns
import hyro.music.desktop.ui.components.coverShadow
import hyro.music.desktop.ui.components.fallbackIcon
import hyro.music.desktop.ui.downloadMenu
import hyro.music.desktop.ui.shell.MoreButton
import hyro.music.desktop.ui.sizeText

/** Everything that plays without internet, and what is on its way. */
@Composable
fun DownloadedScreen() {
    val app = LocalApp.current
    val downloads = app.downloads ?: return
    val index = downloads.index
    var sort by rememberSaveable { mutableStateOf(Sort.RECENT) }
    val songs = remember(index.songs, sort) { index.songs.map { it.track }.let { if (sort == Sort.TITLE) it.sortedBy { t -> t.title.lowercase() } else it } }
    Page(
        "Downloaded",
        actions = {
            if (songs.isNotEmpty()) MoreButton(app, "More for your downloads", round = true) {
                listOf(MenuEntry("Remove all downloads", HyroIcons.Trash) { app.dialog = Dialog.RemoveDownloads(null, songs.map { it.id }.toSet()) })
            }
        },
    ) { width ->
        if (index.waiting.isNotEmpty()) item("progress") { Underway(downloads) }
        if (songs.isEmpty()) {
            if (index.waiting.isEmpty()) item {
                Nothing(HyroIcons.Download, "Nothing downloaded yet", "Right-click a song, album or playlist and choose Download. It then plays here without internet.", "Find songs", app::focusSearch)
            }
            return@Page
        }
        item("controls") {
            Row(Modifier.fillMaxWidth().padding(bottom = Space.l), verticalAlignment = Alignment.CenterVertically) {
                PlayAndShuffle("all downloads", songs)
                Spacer(Modifier.weight(1f))
                if (width > 640.dp) Text(
                    "${songs.summary()} · ${sizeText(downloads.bytes)}", Modifier.padding(end = Space.m), HyroTheme.colors.textSecondary, style = HyroTheme.type.caption,
                )
                Segmented(Sort.entries, sort, Sort::label, { sort = it }, segment = 72.dp)
            }
        }
        if (index.lists.isNotEmpty()) {
            val columns = cardColumns(width)
            item("lists") { SectionHeader("Albums and playlists") }
            itemsIndexed(index.lists.chunked(columns), key = { i, _ -> "lists $i" }) { _, cells ->
                CellRow(cells, columns, CardGap, Modifier.padding(bottom = Space.l)) { _, list -> ListCard(app, downloads, list, Modifier.weight(1f)) }
            }
            item("songs") { SectionHeader("Songs") }
        }
        itemsIndexed(songs, key = { _, t -> t.id }) { i, t ->
            TrackRow(t, { app.player.play(songs, i) }, Modifier.animateItem().bleed(), showAlbum = width > 700.dp, divider = i > 0, downloadMark = false)
        }
    }
}

@Composable
private fun ListCard(app: AppState, downloads: Downloads, list: DownloadedList, modifier: Modifier) {
    val progress = downloads.progressOf(list.tracks)
    val here = { list.tracks.filter { t -> downloads.index.songs.any { it.track.id == t.id } } }
    CoverCard(
        list.item.title, if (progress.complete) songCount(progress.total) else "${progress.done} of ${songCount(progress.total)}", modifier,
        menu = {
            listOf(
                MenuEntry("Play", HyroIcons.Play) { app.player.play(here()) },
                MenuEntry("Shuffle", HyroIcons.Shuffle) { app.player.playShuffled(here()) },
                null,
            ) + app.downloadMenu(list.item)
        },
        onPlay = { app.player.play(here()) }.takeIf { progress.done > 0 }, onClick = { app.go(Route.DownloadedList(list.item.id)) },
    ) { Art(list.item.thumb, 400, it.coverShadow(), Corner.card, list.item.fallbackIcon) }
}

/** What is being downloaded, and what went wrong. */
@Composable
private fun Underway(downloads: Downloads) {
    val c = HyroTheme.colors
    val pending = downloads.pending
    val failures = downloads.failures
    Column(
        Modifier.fillMaxWidth().padding(bottom = Space.l).clip(Corner.card).background(c.surface).border(1.dp, c.border, Corner.card).padding(horizontal = 18.dp, vertical = 14.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        if (pending.isNotEmpty()) {
            val now = downloads.runningNow
            Line("Downloading ${songCount(pending.size)}", now.joinToString(", ") { it.title }) {
                TextBtn("Cancel", { downloads.cancel(pending.map { it.id }.toSet()) }, label = "Cancel downloads")
            }
            // Songs waiting for their turn count as empty, so the line shows this moment's songs only.
            val fraction = if (now.isEmpty()) 0f else now.sumOf { downloads.fractionOf(it.id).toDouble() }.toFloat() / now.size
            Box(Modifier.fillMaxWidth().height(3.dp).clip(Corner.round).background(c.fill).drawBehind { drawRect(c.textPrimary, size = Size(size.width * fraction, size.height)) })
        }
        if (failures.isNotEmpty()) Line("${songCount(failures.size)} couldn't be downloaded", failures.joinToString(", ") { it.title }) {
            TextBtn("Dismiss", { downloads.cancel(failures.map { it.id }.toSet()) }, label = "Dismiss failed downloads")
            TextBtn("Try again", downloads::retry, primary = true)
        }
    }
}

@Composable
private fun Line(title: String, text: String, buttons: @Composable () -> Unit) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    Column(Modifier.weight(1f).padding(end = Space.m)) {
        Text(title, style = HyroTheme.type.headline, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(text, style = HyroTheme.type.caption, color = HyroTheme.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    buttons()
}
