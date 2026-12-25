package hyro.music.bish4l.app.updater

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * When to show "Please update Hyro Music": this version is older than the oldest one Remote
 * Config still supports ("min_supported_version"), or a Listen Together server said this
 * version is too old to join its rooms.
 */
object UpdatePrompt {
    enum class Reason { OUTDATED, LISTEN_TOGETHER }

    private val _requested = MutableStateFlow<Reason?>(null)
    val requested: StateFlow<Reason?> = _requested.asStateFlow()

    /** The Listen Together server answered "update_required". */
    fun requestForListenTogether() {
        _requested.value = Reason.LISTEN_TOGETHER
    }

    fun dismiss() {
        _requested.value = null
    }

    /**
     * True when the installed version is older than [minimum]: a version code ("163") or a version
     * name ("1.2.0"). A blank or unreadable [minimum] never asks for an update.
     */
    fun isBelow(minimum: String, versionCode: Int, versionName: String): Boolean {
        val wanted = minimum.trim()
        if (wanted.isEmpty()) return false
        wanted.toIntOrNull()?.let { return versionCode < it }
        val need = parts(wanted) ?: return false
        val have = parts(versionName) ?: return false
        for (i in 0 until maxOf(need.size, have.size)) {
            val a = have.getOrElse(i) { 0 }
            val b = need.getOrElse(i) { 0 }
            if (a != b) return a < b
        }
        return false
    }

    /** "1.2.0" or "v1.2.0-beta" as [1, 2, 0]; null when it has no numbers. */
    private fun parts(version: String): List<Int>? =
        Regex("""\d+(\.\d+)*""").find(version)?.value?.split('.')?.map { it.toInt() }
}
