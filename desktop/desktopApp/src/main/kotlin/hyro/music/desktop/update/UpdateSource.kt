package hyro.music.desktop.update

import kotlinx.serialization.Serializable
import java.io.File
import java.net.URI

/** The parts of update.json that the Windows app uses. The Android app reads other fields of the same file. */
@Serializable
data class UpdateFile(
    /** Kept apart from the Android version, so a release for phones only never looks like a new Windows app. */
    val windowsVersion: String? = null,
    val windowsUrl: String? = null,
    /** Notes for Windows only; without them [changelog] is shown. */
    val windowsChangelog: String? = null,
    val changelog: String = "",
)

data class Update(val version: Version, val url: URI, val notes: String, val size: Long)

/** Compared number by number, so 1.10.0 is newer than 1.9.0. */
data class Version(val major: Int, val minor: Int, val patch: Int) : Comparable<Version> {
    override fun compareTo(other: Version) = compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch })
    override fun toString() = "$major.$minor.$patch"

    companion object {
        private val Shape = Regex("""v?(\d{1,3})\.(\d{1,3})\.(\d{1,5})""")
        fun of(text: String?): Version? = Shape.matchEntire(text.orEmpty().trim())
            ?.let { m -> Version(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()) }
    }
}

/**
 * Where updates come from, and the only addresses that are ever opened for them: releases of one
 * GitHub repository of [Owner], over HTTPS, and the GitHub storage those redirect to.
 */
class UpdateSource private constructor(private val root: String, private val local: Boolean) {
    val updateFile: URI = URI("$root/releases/latest/download/update.json")

    /** True for a file attached to one of this repository's releases. */
    fun isReleaseFile(uri: URI, extension: String): Boolean {
        val rest = uri.toString().removePrefix("$root/releases/download/")
        return rest != uri.toString() && ReleaseFile.matches(rest) && rest.endsWith(extension)
    }

    /** The checksum list published next to [file]. */
    fun checksumsFor(file: URI): URI = file.resolve("checksums.txt")

    fun mayOpen(uri: URI): Boolean {
        if (".." in uri.path.orEmpty()) return false
        if (local) return uri.toString().startsWith("$root/")
        if (uri.scheme != "https" || uri.userInfo != null || uri.port != -1) return false
        val host = uri.host?.lowercase() ?: return false
        return uri.toString().startsWith("$root/releases/") || host.endsWith(".githubusercontent.com")
    }

    companion object {
        const val Owner = "BL4ZE-LEG1T"
        private const val Repository = "HyroMusic"
        const val Website = "https://www.hyromusic.xyz/"

        /** A tag and a file name: no further folders, dots that climb up, or parameters. */
        private val ReleaseFile = Regex("""[A-Za-z0-9][A-Za-z0-9._+-]*/[A-Za-z0-9][A-Za-z0-9._+-]*""")
        private val RepositoryName = Regex("""[A-Za-z0-9_-][A-Za-z0-9._-]*""")

        fun repository(name: String = Repository) = UpdateSource("https://github.com/$Owner/$name", false)

        /**
         * For trying out updates: a file named update-source.txt in the data folder with the name of
         * another repository of [Owner], such as HyroMusic-test. Anything else in it is ignored.
         */
        fun choose(dir: File, installed: Boolean = UpdateInstaller.installedApp() != null): UpdateSource {
            // For development: a server on this PC that answers with the same paths as GitHub.
            // The installed app only ever uses GitHub.
            if (!installed) System.getProperty("hyro.update.local")?.toIntOrNull()?.let { return onThisPc(it) }
            val name = runCatching { File(dir, "update-source.txt").readText().trim().removePrefix("$Owner/") }.getOrNull()
            return if (name != null && RepositoryName.matches(name)) repository(name) else repository()
        }

        internal fun onThisPc(port: Int) = UpdateSource("http://127.0.0.1:$port/$Owner/test", true)
    }

    val isTest: Boolean = root != "https://github.com/$Owner/$Repository"
    val name: String = root.substringAfterLast('/')
}

/** The SHA-256 of [name] in a list of "<sha256>  <file name>" lines. */
internal fun checksumOf(list: String, name: String): String? = list.lineSequence()
    .map { it.trim().split(Regex("""\s+\*?"""), limit = 2) }
    .firstOrNull { it.size == 2 && it[1] == name }
    ?.get(0)?.lowercase()?.takeIf { Regex("[0-9a-f]{64}").matches(it) }
