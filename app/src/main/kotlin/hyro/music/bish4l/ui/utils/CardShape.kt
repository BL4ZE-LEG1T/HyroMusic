package hyro.music.bish4l.ui.utils

import com.music.innertube.models.SongItem

const val VideoCardRatio = 16f / 9f

private val pictureSize = Regex("""=w(\d+)-h(\d+)""")

/**
 * How wide a card's picture is compared to its height: videos are wide, everything else is square.
 * Goes by the picture, because the home page doesn't say which of its songs are videos.
 */
fun cardRatio(item: Any): Float = pictureRatio((item as? SongItem)?.thumbnail)

/** The same for the address of a song's picture. */
fun pictureRatio(picture: String?): Float {
    if (picture == null) return 1f
    if ("i.ytimg.com" in picture) return VideoCardRatio
    val (width, height) = pictureSize.find(picture)?.destructured ?: return 1f
    return if (width.toFloat() > height.toFloat() * 1.3f) VideoCardRatio else 1f
}
