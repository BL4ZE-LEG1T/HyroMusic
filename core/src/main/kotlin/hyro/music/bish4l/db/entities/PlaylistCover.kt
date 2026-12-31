package hyro.music.bish4l.db.entities

import java.io.File
import java.net.URI

/** A playlist picture kept on this phone, not at YouTube. */
fun isPhoneCover(cover: String?) = cover != null && (cover.startsWith("file://") || cover.startsWith("content://"))

/** A picture someone chose for a playlist. The others YouTube makes itself from the songs. */
fun isChosenCover(cover: String?) = isPhoneCover(cover) || cover?.contains("studio_square_thumbnail") == true

/**
 * The picture a playlist has after a sync: [here] is the phone's, [there] is what YouTube sent.
 * YouTube keeps sending its own picture when it refused the chosen one or isn't ready with it yet.
 * With [keep] the phone's picture stays whatever YouTube sent.
 */
fun coverAfterSync(here: String?, there: String?, keep: Boolean = false): String? = when {
    here == null || isLost(here) -> there
    keep || isPhoneCover(here) && !isChosenCover(there) -> here
    else -> there
}

private fun isLost(cover: String) =
    cover.startsWith("file://") && runCatching { !File(URI(cover).path).exists() }.getOrDefault(false)
