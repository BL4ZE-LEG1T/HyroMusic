package hyro.music.bish4l.app.announcement

import android.content.Context
import hyro.music.bish4l.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.net.URI
import java.time.LocalDate

/**
 * News for everyone, published in Firebase Remote Config as the JSON parameter "announcement"
 * (docs/announcements.md says how). [until] is the last day it may appear, like "2027-01-31".
 */
@Serializable
data class Announcement(
    /** Each phone shows an id one time, so news needs a new one. */
    val id: String = "",
    val title: String = "",
    val text: String = "",
    val button: String = "",
    val link: String = "",
    /** The address of a picture above the title, 16:10. The pop-up does without it when it can't load. */
    val image: String = "",
    val until: String = "",
) {
    companion object {
        private val format = Json { ignoreUnknownKeys = true }

        /** Null when there is nothing to show today, or something important is missing or wrong. */
        fun parse(json: String, today: LocalDate): Announcement? {
            if (json.isBlank()) return null
            val news = runCatching { format.decodeFromString<Announcement>(json) }.getOrNull() ?: return null
            val lastDay = runCatching { LocalDate.parse(news.until.trim()) }.getOrNull() ?: return null
            if (news.id.isBlank() || news.title.isBlank() || news.text.isBlank() || today > lastDay) return null
            val link = news.link.trim().takeIf(::isSafe).orEmpty()
            return news.copy(
                id = news.id.trim(), title = news.title.trim(), text = news.text.trim(),
                // A button that leads nowhere is left out; Close is always there.
                button = news.button.trim().takeIf { link.isNotEmpty() }.orEmpty(),
                link = link,
                image = news.image.trim().takeIf(::isSafe).orEmpty(),
            )
        }

        private fun isSafe(link: String): Boolean = runCatching {
            URI(link).run { scheme.equals("https", ignoreCase = true) && !host.isNullOrBlank() && userInfo == null }
        }.getOrDefault(false)
    }
}

/** Shows each announcement one time: it counts as seen the moment it appears, however it is closed. */
internal class OneTimeNews(private val seen: () -> Set<String>, private val remember: (Set<String>) -> Unit) {
    private val _showing = MutableStateFlow<Announcement?>(null)
    val showing: StateFlow<Announcement?> = _showing.asStateFlow()

    fun offer(json: String, today: LocalDate) {
        if (_showing.value != null) return
        val news = Announcement.parse(json, today) ?: return
        val before = seen()
        if (news.id in before) return
        remember(before + news.id)
        _showing.value = news
    }

    fun close() {
        _showing.value = null
    }
}

object Announcements {
    private lateinit var app: Context
    private val prefs by lazy { app.getSharedPreferences("announcements", Context.MODE_PRIVATE) }
    private val news = OneTimeNews(
        seen = { prefs.getStringSet("seen", null).orEmpty() },
        // Written at once, so closing the app right away can't bring it back.
        remember = { prefs.edit().putStringSet("seen", it).commit() },
    )

    /** Kept outside the screen, so turning the phone doesn't close it. */
    val showing: StateFlow<Announcement?> = news.showing

    var shownThisStart = false
        private set

    fun offer(context: Context, json: String) {
        app = context.applicationContext
        news.offer(trial(app) ?: json, LocalDate.now())
        if (showing.value != null) shownThisStart = true
    }

    fun close() = news.close()

    /** Debug builds can try an announcement from a file, without publishing it. */
    private fun trial(context: Context): String? =
        if (BuildConfig.DEBUG) runCatching { File(context.filesDir, "announcement-test.json").readText() }.getOrNull() else null
}
