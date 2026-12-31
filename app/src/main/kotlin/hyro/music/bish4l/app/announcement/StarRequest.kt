package hyro.music.bish4l.app.announcement

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hyro.music.bish4l.BuildConfig
import hyro.music.bish4l.R
import hyro.music.bish4l.app.updater.PopupAction
import hyro.music.bish4l.app.updater.PopupCard
import hyro.music.bish4l.app.updater.UpdateManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

const val GITHUB_PAGE_URL = "https://github.com/${BuildConfig.UPDATE_REPO}"

/** Whom to ask for a star, and when: people who are new, from their second day and after some songs, one time. */
internal object StarRule {
    const val SONGS = 5

    /** New is who installed the app, and didn't update it, by the time the app first asks itself this. */
    fun isNew(installedMs: Long, updatedMs: Long): Boolean = updatedMs - installedMs < 60_000

    fun isDue(installed: LocalDate, today: LocalDate, songs: Int): Boolean = today > installed && songs >= SONGS
}

/** One time "Star on GitHub" for new people. Counts as asked the moment it appears, however it is closed. */
object StarRequest {
    private val _showing = MutableStateFlow(false)
    val showing: StateFlow<Boolean> = _showing.asStateFlow()

    /** News waits for another start then: one pop-up is enough. */
    var askedThisStart = false
        private set

    suspend fun offer(context: Context, playedSongs: suspend () -> Int) {
        if (askedThisStart || Announcements.shownThisStart) return
        val prefs = context.getSharedPreferences("star_request", Context.MODE_PRIVATE)
        val info = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull() ?: return
        // The app for trying things out is never new and shouldn't need a day.
        val trial = context.packageName.endsWith(".debug")
        if (!prefs.contains(WANTED)) {
            prefs.edit().putBoolean(WANTED, trial || StarRule.isNew(info.firstInstallTime, info.lastUpdateTime)).apply()
        }
        if (!prefs.getBoolean(WANTED, false)) return
        val installed = Instant.ofEpochMilli(info.firstInstallTime).atZone(ZoneId.systemDefault()).toLocalDate()
        if (!StarRule.isDue(if (trial) LocalDate.MIN else installed, LocalDate.now(), playedSongs())) return
        // Written at once, so closing the app right away can't bring it back.
        prefs.edit().putBoolean(WANTED, false).commit()
        askedThisStart = true
        _showing.value = true
    }

    fun close() {
        _showing.value = false
    }

    private const val WANTED = "wanted"
}

@Composable
fun StarPopup() {
    if (!StarRequest.showing.collectAsState().value) return
    val context = LocalContext.current
    PopupCard(onClose = StarRequest::close) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(painterResource(R.drawable.star_outline), contentDescription = null, tint = Color.White, modifier = Modifier.size(34.dp))
            Text(
                stringResource(R.string.star_title), Modifier.padding(top = 12.dp),
                color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.star_text), Modifier.padding(top = 6.dp),
                color = Color.White, fontSize = 14.sp, lineHeight = 19.sp, textAlign = TextAlign.Center,
            )
        }
        PopupAction(stringResource(R.string.star_action), strong = true) {
            StarRequest.close()
            UpdateManager.openDownloadPage(context, GITHUB_PAGE_URL)
        }
        PopupAction(stringResource(R.string.onboarding_not_now), strong = false, StarRequest::close)
    }
}
