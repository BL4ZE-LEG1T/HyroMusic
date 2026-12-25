package hyro.music.bish4l.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import hyro.music.bish4l.R

val bbhBartle = FontFamily(
    Font(R.font.bbh_bartle_regular, FontWeight.Normal)
)

/** The website's title font, with the same weight and width as its "Hyro Music". */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
val bricolageGrotesque = FontFamily(
    Font(
        R.font.bricolage_grotesque,
        weight = FontWeight.ExtraBold,
        variationSettings = androidx.compose.ui.text.font.FontVariation.Settings(
            androidx.compose.ui.text.font.FontVariation.weight(740),
            androidx.compose.ui.text.font.FontVariation.width(78f),
            androidx.compose.ui.text.font.FontVariation.Setting("opsz", 96f)
        )
    )
)
