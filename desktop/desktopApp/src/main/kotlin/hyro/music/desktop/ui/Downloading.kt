package hyro.music.desktop.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import hyro.music.desktop.data.Collection
import hyro.music.desktop.data.Kind
import hyro.music.desktop.data.Track
import hyro.music.desktop.data.songCount
import hyro.music.desktop.download.DownloadState
import hyro.music.desktop.download.Downloads
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.ui.components.CircleBtn
import hyro.music.desktop.ui.components.Glyph
import hyro.music.desktop.ui.components.HyroIcons
import kotlin.math.roundToInt

// Downloading from menus and pages. Everything here is empty where the app is put together without downloads.

private fun AppState.download(downloads: Downloads, tracks: List<Track>, item: Collection? = null) {
    val new = downloads.add(tracks, item)
    say(if (new == 0) "Already downloaded" else "Downloading ${songCount(new)}")
}

private fun AppState.download(downloads: Downloads, item: Collection) {
    say("Finding the songs of ${item.title}")
    withAllTracks(item) { download(downloads, it, item) }
}

internal fun AppState.downloadMenu(track: Track): List<MenuEntry> {
    val downloads = downloads ?: return emptyList()
    return listOf(
        when (downloads.stateOf(track.id)) {
            DownloadState.NONE -> MenuEntry("Download", HyroIcons.Download) { download(downloads, listOf(track)) }
            DownloadState.FAILED -> MenuEntry("Try the download again", HyroIcons.Download) { download(downloads, listOf(track)) }
            DownloadState.WAITING, DownloadState.RUNNING -> MenuEntry("Cancel download", HyroIcons.Close) { downloads.cancel(setOf(track.id)) }
            DownloadState.DONE -> MenuEntry("Remove download", HyroIcons.Trash) { downloads.remove(setOf(track.id)); say("Download removed") }
        },
    )
}

/** For an album or playlist from the catalog. Artists have no end, so they can't be downloaded. */
internal fun AppState.downloadMenu(item: Collection): List<MenuEntry> {
    val downloads = downloads ?: return emptyList()
    if (item.kind == Kind.ARTIST) return emptyList()
    val list = downloads.list(item.id) ?: return listOf(MenuEntry("Download", HyroIcons.Download) { download(downloads, item) })
    val progress = downloads.progressOf(list.tracks)
    return listOfNotNull(
        when {
            progress.busy > 0 -> MenuEntry("Cancel download", HyroIcons.Close) { downloads.cancel(list.tracks.map { it.id }.toSet()) }
            !progress.complete -> MenuEntry("Download the rest", HyroIcons.Download) { download(downloads, item) }
            item.kind == Kind.PLAYLIST -> MenuEntry("Download new songs", HyroIcons.Download) { download(downloads, item) }
            else -> null
        },
        MenuEntry("Remove download", HyroIcons.Trash) { dialog = Dialog.RemoveDownloads(item.title, downloads.onlyIn(item), item) }.takeIf { progress.done > 0 },
    )
}

/** For songs that are kept in a list on this PC anyway: a playlist made here, or the liked songs. */
internal fun AppState.downloadMenu(name: String, tracks: List<Track>): List<MenuEntry> {
    val downloads = downloads ?: return emptyList()
    if (tracks.isEmpty()) return emptyList()
    val progress = downloads.progressOf(tracks)
    return listOfNotNull(
        when {
            progress.busy > 0 -> MenuEntry("Cancel download", HyroIcons.Close) { downloads.cancel(tracks.map { it.id }.toSet()) }
            progress.complete -> null
            else -> MenuEntry(if (progress.done > 0) "Download the rest" else "Download", HyroIcons.Download) { download(downloads, tracks) }
        },
        MenuEntry("Remove downloads", HyroIcons.Trash) { dialog = Dialog.RemoveDownloads(name, tracks.map { it.id }.toSet()) }.takeIf { progress.done > 0 },
    )
}

/** The round download button of a page: starts, shows how far it is and cancels, and says when everything is here. */
@Composable
internal fun DownloadBtn(app: AppState, title: String, tracks: List<Track>, item: Collection? = null) {
    val downloads = app.downloads ?: return
    if (tracks.isEmpty()) return
    val list = item?.let { downloads.list(it.id) }
    val songs = list?.tracks ?: tracks
    val progress = downloads.progressOf(songs)
    val ids = { songs.map { it.id }.toSet() }
    when {
        progress.busy > 0 -> {
            val percent = (progress.fraction * 100).roundToInt()
            Box(contentAlignment = Alignment.Center) {
                CircleBtn(HyroIcons.Close, "Downloading, $percent%. Click to cancel", { downloads.cancel(ids()) })
                Ring(progress.fraction, 32, 2f)
            }
        }
        progress.complete && (item == null || list != null) -> CircleBtn(HyroIcons.Downloaded, "Downloaded. Click to remove", {
            app.dialog = Dialog.RemoveDownloads(title, if (item != null) downloads.onlyIn(item) else ids(), item)
        })
        else -> CircleBtn(HyroIcons.Download, "Download $title", { if (item != null) app.download(downloads, item) else app.download(downloads, tracks) })
    }
}

/** A small sign next to a song: on this PC, on its way, or stuck. */
@Composable
internal fun DownloadMark(app: AppState, id: String) {
    val downloads = app.downloads ?: return
    val c = HyroTheme.colors
    when (downloads.stateOf(id)) {
        DownloadState.NONE -> {}
        DownloadState.DONE -> Glyph(HyroIcons.Downloaded, c.textSecondary, 14.dp)
        DownloadState.WAITING -> Glyph(HyroIcons.Clock, c.textSecondary, 13.dp)
        DownloadState.RUNNING -> Ring(downloads.fractionOf(id), 12, 1.6f)
        DownloadState.FAILED -> Glyph(HyroIcons.Alert, c.danger, 14.dp)
    }
}

@Composable
private fun Ring(fraction: Float, size: Int, line: Float) {
    val c = HyroTheme.colors
    CircularProgressIndicator({ fraction.coerceIn(0.03f, 1f) }, Modifier.size(size.dp), c.textPrimary, line.dp, c.borderStrong, gapSize = 0.dp)
}

/** "48 MB" or "1.2 GB". */
internal fun sizeText(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024)
    return if (mb < 1000) "${mb.roundToInt().coerceAtLeast(if (bytes > 0) 1 else 0)} MB" else "%.1f GB".format(java.util.Locale.ROOT, mb / 1024)
}
