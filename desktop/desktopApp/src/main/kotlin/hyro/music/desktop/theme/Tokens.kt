package hyro.music.desktop.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/** Distances on an 8dp grid. [xs] and [sm] are the half steps for things that belong together. */
object Space {
    val xs = 4.dp
    val s = 8.dp
    val sm = 12.dp
    val m = 16.dp
    val l = 24.dp
    val xl = 32.dp
    val xxl = 40.dp
}

/** The bigger the thing, the rounder its corners. */
object Corner {
    /** Covers the size of an icon. */
    val tiny = RoundedCornerShape(6.dp)

    /** Small covers, text links. */
    val small = RoundedCornerShape(8.dp)

    /** Rows, buttons and fields. */
    val control = RoundedCornerShape(10.dp)

    /** Covers and tiles. */
    val card = RoundedCornerShape(14.dp)

    /** Menus, dialogs and small bars that float. */
    val popupRadius = 14.dp

    /** The floating sidebar and side panel. */
    val panelRadius = 20.dp
    val panel = RoundedCornerShape(panelRadius)
    val round = RoundedCornerShape(percent = 50)
    val none = RoundedCornerShape(0.dp)
}

object IconSize {
    val small = 16.dp
    val normal = 20.dp
    val large = 28.dp
}
