package hyro.music.bish4l.app.announcement

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import hyro.music.bish4l.R
import hyro.music.bish4l.app.updater.PopupAction
import hyro.music.bish4l.app.updater.PopupCard
import hyro.music.bish4l.app.updater.UpdateManager
import hyro.music.bish4l.app.updater.popupTextHeight

private val CardWidth = 300.dp
private val PictureHeight = CardWidth / 1.6f

/** The news [Announcements] has to show, on the same card as "Software Update". */
@Composable
fun AnnouncementPopup() {
    val news = Announcements.showing.collectAsState().value ?: return
    val context = LocalContext.current
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    var pictureFailed by remember(news.id) { mutableStateOf(false) }
    // On a phone held sideways the words need the room.
    val picture = news.image.isNotEmpty() && !pictureFailed && screenHeight >= 560.dp
    PopupCard(onClose = Announcements::close, width = if (picture) CardWidth else 270.dp) {
        if (picture) {
            AsyncImage(
                model = news.image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { pictureFailed = true },
                modifier = Modifier.fillMaxWidth().height(PictureHeight).background(Color.White.copy(alpha = 0.06f)),
            )
        }
        Column(Modifier.padding(horizontal = 16.dp, vertical = 19.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                news.title,
                color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            )
            Column(Modifier.padding(top = 6.dp).heightIn(max = if (picture) (screenHeight - 290.dp - PictureHeight).coerceIn(72.dp, 220.dp) else popupTextHeight()).verticalScroll(rememberScrollState())) {
                Text(
                    news.text, Modifier.fillMaxWidth(),
                    color = Color.White, fontSize = 14.sp, lineHeight = 19.sp, textAlign = TextAlign.Center,
                )
            }
        }
        if (news.button.isNotEmpty()) {
            PopupAction(news.button, strong = true) {
                Announcements.close()
                UpdateManager.openDownloadPage(context, news.link)
            }
        }
        PopupAction(stringResource(R.string.close), strong = news.button.isEmpty(), Announcements::close)
    }
}
