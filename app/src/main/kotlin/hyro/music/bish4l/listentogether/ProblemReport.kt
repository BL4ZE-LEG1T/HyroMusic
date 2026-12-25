package hyro.music.bish4l.listentogether

import android.net.Uri
import android.os.Build
import hyro.music.bish4l.BuildConfig
import hyro.music.bish4l.utils.ErrorReporter

/**
 * "Report a problem" for Listen Together. Holds the app version, the phone and Android version,
 * how the room stands in numbers, and the latest log entries in their report form. Never names,
 * room codes, songs, account data, cookies or room tokens.
 */
class ProblemReport(private val details: Map<String, String>, private val log: List<String>, private val roomCode: String? = null) {

    /** The person's own words, without the room code or an invite link they may have pasted. */
    internal fun clean(text: String): String {
        val noInvites = ErrorReporter.scrub(text).replace(invite, "$1<room>")
        return if (roomCode.isNullOrEmpty()) noInvites else noInvites.replace(roomCode, "<room>", ignoreCase = true)
    }

    /** Sends the report through Crashlytics. False when this build has no Firebase. */
    fun send(whatHappened: String): Boolean = ErrorReporter.userReport(
        kind = "listen_together",
        message = clean(whatHappened),
        keys = details + log.joinToString("\n").chunked(KEY_CHARS).takeLast(LOG_KEYS).mapIndexed { i, part -> "lt_log_${i + 1}" to part },
    )

    /** A new GitHub issue with everything filled in, for the person to read before posting it. */
    fun issueUrl(whatHappened: String): Uri {
        val body = buildString {
            appendLine("**What happened**")
            appendLine(clean(whatHappened).trim().take(1_500).ifEmpty { "(describe it here)" })
            appendLine()
            appendLine("**Details**")
            details.forEach { (name, value) -> appendLine("- ${name.removePrefix("lt_")}: $value") }
            appendLine()
            appendLine("**Listen Together log**")
            appendLine("```")
            // Links have a length limit, and the newest entries matter most.
            appendLine(log.takeLast(ISSUE_LOG_LINES).joinToString("\n").takeLast(2_000))
            appendLine("```")
        }
        return Uri.parse(IssuesPage).buildUpon().appendPath("new")
            .appendQueryParameter("title", "Listen Together (beta): ")
            .appendQueryParameter("body", body)
            .build()
    }

    companion object {
        /** The public repository; the source repository's issues aren't open to everyone. */
        const val IssuesPage = "https://github.com/BL4ZE-LEG1T/HyroMusic/issues"
        private val invite = Regex("""(/join/|://room/)[\w-]+""", RegexOption.IGNORE_CASE)
        private const val KEY_CHARS = 1_000
        private const val LOG_KEYS = 6
        private const val LOG_LINES = 80
        private const val ISSUE_LOG_LINES = 25

        fun collect(manager: ListenTogetherManager?): ProblemReport {
            val room = manager?.roomState?.value
            val details = buildMap {
                put("app_version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                put("flavor", if (BuildConfig.CAST_AVAILABLE) "gms" else "foss")
                put("device", "${Build.MANUFACTURER} ${Build.MODEL}")
                put("android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                if (room != null) {
                    put("lt_phase", room.phase.name)
                    put("lt_connected", room.connected.toString())
                    put("lt_role", if (room.isHost) "host" else "guest")
                    put("lt_members", "${room.members.size} of ${room.maxMembers}")
                    put("lt_host_only", room.hostOnlyControl.toString())
                    put("lt_playing", room.playback.isPlaying.toString())
                    put("lt_state", "seq ${room.playback.seq}, song ${room.playback.queueIndex + 1} of ${room.playback.queueLength}")
                    put("lt_paused_here", manager.localPauses.value.joinToString { it.name.lowercase() }.ifEmpty { "no" })
                    room.ending?.let { put("lt_ended", it.reason) }
                }
            }
            val log = manager?.logs?.value.orEmpty().takeLast(LOG_LINES).map { "${it.timestamp} ${it.level.name.first()} ${ErrorReporter.scrub(it.report)}" }
            return ProblemReport(details, log, room?.code)
        }
    }
}
