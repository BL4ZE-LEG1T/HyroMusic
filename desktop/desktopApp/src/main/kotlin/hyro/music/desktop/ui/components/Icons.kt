package hyro.music.desktop.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** One icon set on a 24-unit grid with the same line weight, replacing the old emoji and glyphs. */
object HyroIcons {
    private fun circle(x: Number, y: Number, r: Number): String {
        val (cx, cy, cr) = listOf(x.toFloat(), y.toFloat(), r.toFloat())
        return "M${cx - cr} ${cy}a$cr $cr 0 1 0 ${cr * 2} 0a$cr $cr 0 1 0 ${-cr * 2} 0"
    }

    private fun icon(name: String, path: String, filled: Boolean = false): Lazy<ImageVector> = lazy {
        val ink = SolidColor(Color.Black)
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
            pathData = addPathNodes(path),
            fill = if (filled) ink else null,
            stroke = if (filled) null else ink,
            strokeLineWidth = 1.6f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()
    }

    /** [grow] makes a shape with much room around it as large as the other icons. [edge] rounds its corners. */
    private fun phoneIcon(name: String, path: String, grow: Float = 1f, edge: Float = 0f): Lazy<ImageVector> = lazy {
        val ink = SolidColor(Color.Black)
        ImageVector.Builder(name, 24.dp, 24.dp, 960f, 960f)
            .addGroup(scaleX = grow, scaleY = grow, pivotX = 480f, pivotY = 480f)
            .addPath(
                pathData = addPathNodes(path), fill = ink, stroke = if (edge > 0) ink else null, strokeLineWidth = edge,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
            )
            .clearGroup().build()
    }

    private const val HeartPath =
        "M12 20s-7.5-4.6-7.5-10A4.2 4.2 0 0 1 12 7.3 4.2 4.2 0 0 1 19.5 10c0 5.4-7.5 10-7.5 10z"
    private const val Speaker = "M4 9.5v5h3.5L12 18.5v-13L7.5 9.5z"

    val Home by icon("home", "M4 11l8-7 8 7v8a1 1 0 0 1-1 1h-4v-6H9v6H5a1 1 0 0 1-1-1z")
    val Search by icon("search", circle(11, 11, 6.5) + "M16 16l4.5 4.5")
    val Library by icon("library", "M5 4v16M10 4v16M15 4.6l4.6 15")
    val Playlist by icon("playlist", "M4 6h16M4 12h10M4 18h8M18.1 18.5V12l2.9 1" + circle(16.4, 18.7, 1.7))
    val Settings by icon("settings", "M4 7h9.4M18.600 7H20M4 17h1.4M10.600 17H20" + circle(16, 7, 2.6) + circle(8, 17, 2.6))
    val Plus by icon("plus", "M12 5v14M5 12h14")
    val Close by icon("close", "M6 6l12 12M18 6L6 18")
    val Minimize by icon("minimize", "M6 12h12")
    val Maximize by icon("maximize", "M7 6h10a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H7a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1z")
    val Restore by icon("restore", "M6 9h8a1 1 0 0 1 1 1v8a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1v-8a1 1 0 0 1 1-1zM9 5h9a1 1 0 0 1 1 1v9")

    // The same shapes as in the phone's player, drawn on its 960-unit grid.
    val Play by phoneIcon("play", "M320 687L320 273Q320 256 332 244.5Q344 233 360 233Q365 233 370.5 234.5Q376 236 381 239L707 446Q716 452 720.5 461Q725 470 725 480Q725 490 720.5 499Q716 508 707 514L381 721Q376 724 370.5 725.5Q365 727 360 727Q344 727 332 715.5Q320 704 320 687Z", grow = 1.22f)
    val Pause by phoneIcon("pause", "M595 720Q562 720 538.5 696.5Q515 673 515 640L515 320Q515 287 538.5 263.5Q562 240 595 240Q628 240 651.5 263.5Q675 287 675 320L675 640Q675 673 651.5 696.5Q628 720 595 720ZM365 720Q332 720 308.5 696.5Q285 673 285 640L285 320Q285 287 308.5 263.5Q332 240 365 240Q398 240 421.5 263.5Q445 287 445 320L445 640Q445 673 421.5 696.5Q398 720 365 720Z", grow = 1.22f)
    val Next by phoneIcon("next", "M85.93 732.51L85.93 227.49L455.49 480ZM505.18 732.51L505.18 227.49L874.74 480Z", edge = 60f)
    val Previous by phoneIcon("previous", "M872.74 732.51L503.18 480L872.74 227.49ZM456.82 732.51L87.26 480L456.82 227.49Z", edge = 60f)

    val Shuffle by icon("shuffle", "M3 7h3.5c5 0 6 10 11 10H21M3 17h3.5c1.800 0 3-1.300 4-3M13.500 9.500c1-1.500 2.200-2.500 4-2.500H21M18.500 4.500L21 7l-2.500 2.500M18.500 14.500L21 17l-2.500 2.500")
    private const val RepeatPath = "M4 12V9a3 3 0 0 1 3-3h12M16.500 3.500L19 6l-2.500 2.500M20 12v3a3 3 0 0 1-3 3H5M7.500 20.500L5 18l2.500-2.500"
    val Repeat by icon("repeat", RepeatPath)
    val RepeatOne by icon("repeat one", RepeatPath + "M11 11l1.400-1v4.500")
    val Heart by icon("heart", HeartPath)
    val HeartFilled by icon("heart filled", HeartPath, true)
    val Lyrics by icon("lyrics", "M5 5h14a1 1 0 0 1 1 1v9.500a1 1 0 0 1-1 1h-7l-4 3.500v-3.500H5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1zM8 9h8M8 12.500h5")
    val Queue by icon("queue", "M4 6h16M4 11h16M4 16h9")
    val New by icon("new", "M5 5h14a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1zM8 9.500h8M8 13.500h5")
    val Download by icon("download", "M12 4v11M7.500 10.500L12 15l4.500-4.500M5 19.500h14")
    val Downloaded by icon("downloaded", circle(12, 12, 8.5) + "M12 7.500v8M8.700 12.300L12 15.600l3.300-3.300")
    val Forward by icon("forward", "M9.500 6l6 6-6 6")
    val Volume by icon("volume", Speaker + "M15.500 9a4.200 4.200 0 0 1 0 6M18 6.500a7.800 7.800 0 0 1 0 11")
    val Muted by icon("muted", Speaker + "M16 9.500l5 5M21 9.500l-5 5")
    val MiniPlayer by icon("mini player", "M5 5h14a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1zM12.500 12h4.500v3.500h-4.500z")
    val Expand by icon("expand", "M14 5h5v5M19 5l-6 6M10 19H5v-5M5 19l6-6")
    val Shrink by icon("shrink", "M19 10h-5V5M14 10l6-6M5 14h5v5M10 14l-6 6")
    val ChevronDown by icon("chevron down", "M6 9.500l6 6 6-6")
    val Back by icon("back", "M14.500 6l-6 6 6 6")
    val Radio by icon("radio", circle(12, 12, 2) + "M8 16a5.600 5.600 0 0 1 0-8M16 8a5.600 5.600 0 0 1 0 8M5 19a10 10 0 0 1 0-14M19 5a10 10 0 0 1 0 14")
    val Together by icon("together", circle(9, 9, 3) + "M3.500 19c.5-3.200 2.700-5 5.500-5s5 1.800 5.500 5" + circle(16.500, 8, 2.500) + "M15.800 13.200c2.600-.2 4.600 1.400 5 4.800")
    val Person by icon("person", circle(12, 8.5, 3.7) + "M5 20c.6-4 3.400-6 7-6s6.400 2 7 6")
    val Album by icon("album", circle(12, 12, 8) + circle(12, 12, 2))
    val More by icon("more", circle(6, 12, 1.6) + circle(12, 12, 1.6) + circle(18, 12, 1.6), true)
    val Edit by icon("edit", "M5 19l.8-3.800L16 5l3 3L8.800 18.200zM13.800 7.200l3 3")
    val Trash by icon("trash", "M5 7h14M9.500 7V5h5v2M7 7l.8 12h8.400L17 7M10.500 11v4.500M13.500 11v4.500")
    /** Keeps the place of an icon, next to entries that have one. */
    val Blank by icon("blank", "M0 0")
    val Check by icon("check", "M5.500 12.500l4 4 9-9")
    val Clock by icon("clock", circle(12, 12, 8) + "M12 7.500V12l3 2")
    val Note by icon("note", "M10 17V6l9-2v11" + circle(7.5, 17, 2.5) + circle(16.5, 15, 2.5))
    val Alert by icon("alert", circle(12, 12, 8) + "M12 8v5M12 16v.01")
    val Refresh by icon("refresh", "M19 12a7 7 0 1 1-2.100-5M19.500 4v4.200h-4.200")
    val Globe by icon("globe", circle(12, 12, 8) + "M4 12h16M12 4c2.600 2.300 3.800 5 3.800 8s-1.200 5.700-3.800 8c-2.600-2.300-3.800-5-3.800-8s1.200-5.700 3.800-8")
    val Letters by icon("letters", "M6.500 15.500L11.500 4.500l5 11M8.300 11.700h6.400M5 19.500h14")
    val Picture by icon("picture", "M5 5h14a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1zM4.500 17l4.500-5 3.500 3.800 2.500-2.600 4.500 4.600" + circle(15.5, 9.2, 1.3))
    val Link by icon("link", "M10 14a4 4 0 0 0 5.700 0l3-3a4 4 0 0 0-5.700-5.700l-1 1M14 10a4 4 0 0 0-5.700 0l-3 3A4 4 0 0 0 11 18.700l1-1")
}
