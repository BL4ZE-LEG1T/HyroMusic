package hyro.music.desktop.player.video

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.music.innertube.models.Artist
import com.music.innertube.pages.FoundVideo
import com.music.innertube.video.FoundVersions
import com.music.innertube.video.SongFacts
import com.music.innertube.video.SongVersion
import com.music.innertube.video.SongVersionFinder
import com.music.innertube.video.VideoChoices
import com.music.innertube.video.asVersion
import com.music.innertube.video.isMusicVideoType
import hyro.music.desktop.data.Track
import hyro.music.desktop.player.PlayerController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/**
 * Switches the playing song between its music video and its audio release, and remembers the videos
 * picked by hand in [file]. Main thread only.
 */
class SongVersions(
    private val player: PlayerController,
    private val file: File,
    /** What YouTube Music calls a song, when that is known. */
    private val typeOf: (Track) -> String?,
    private val findVideo: suspend (SongFacts) -> SongVersion? = { withContext(Dispatchers.IO) { SongVersionFinder.findVideo(it) } },
    private val findAudio: suspend (SongFacts) -> SongVersion? = { withContext(Dispatchers.IO) { SongVersionFinder.findAudio(it) } },
) {
    enum class Result { SWITCHED, NONE_FOUND, FAILED, SONG_CHANGED }

    private var stored by mutableStateOf(if (file.exists()) runCatching { file.readText() }.getOrNull() else null)

    private val found = FoundVersions()

    /** Songs saved without their kind that turned out to be videos themselves. */
    private var videosThemselves by mutableStateOf(emptyMap<String, String?>())

    private fun kindOf(track: Track): String? = typeOf(track)?.ifEmpty { null } ?: videosThemselves[track.id]

    /** Songs that surely have no video to find, so the menu can say so. */
    var noVideo by mutableStateOf(emptySet<String>())
        private set

    fun chosen(songId: String): FoundVideo? = VideoChoices.read(stored)[songId]

    /** Whether the playing song can be switched: not in a room, where everyone hears the same, and not a podcast. */
    fun canSwitch(track: Track): Boolean =
        player.current?.id == track.id && player.room == null && player.playing?.let(typeOf)?.contains("PODCAST") != true

    val playsVideo: Boolean get() = player.playing?.let { isMusicVideoType(kindOf(it)) } == true

    fun facts(track: Track) = SongFacts(
        track.id, track.title, track.artists.map { Artist(it.name, it.id) },
        // Some lists leave the length out; the player knows it.
        track.durationSec?.takeIf { it > 0 } ?: (player.engine.durationMs.value / 1000).toInt(),
        kindOf(track),
    )

    /** Plays the current song's other version, or the song itself again. */
    suspend fun switch(): Result {
        val song = player.current ?: return Result.SONG_CHANGED
        if (player.version != null) return play(song, null)
        val wantVideo = !playsVideo
        val facts = facts(song)
        val version = try {
            chosen(song.id)?.asVersion()?.takeIf { wantVideo } ?: found.get(song.id, wantVideo) ?: if (wantVideo) findVideo(facts) else findAudio(facts)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return Result.FAILED
        }
        if (version == null) {
            // Without its length no video is ever sure to be the right one: look again next time.
            if (wantVideo && facts.seconds > 0) noVideo = noVideo + song.id
            return Result.NONE_FOUND
        }
        found.keep(song.id, wantVideo, version)
        if (version.id == song.id) videosThemselves = videosThemselves + (song.id to version.type)
        return play(song, version)
    }

    /** Plays [video] for [song] now, and whenever it is converted from here on. */
    suspend fun choose(song: Track, video: FoundVideo): Result {
        keep(VideoChoices.with(stored, song.id, video))
        return play(song, video.asVersion())
    }

    /** Forgets the video chosen for [song], and stops playing it. */
    suspend fun reset(song: Track): Result {
        val chosen = chosen(song.id)
        keep(VideoChoices.without(stored, song.id))
        found.forget(song.id)
        noVideo = noVideo - song.id
        return if (player.current?.id == song.id && player.version?.id == chosen?.id && chosen != null) play(song, null) else Result.SWITCHED
    }

    private suspend fun play(song: Track, version: SongVersion?): Result = when {
        player.current?.id != song.id -> Result.SONG_CHANGED
        else -> try {
            // A song can turn out to be the video itself: nothing to convert.
            if (player.playVersion(version?.takeIf { it.id != song.id })) Result.SWITCHED else Result.SONG_CHANGED
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.FAILED
        }
    }

    private fun keep(text: String) {
        stored = text
        // Written beside it first, so a crash halfway can't leave half a list.
        runCatching {
            val new = File(file.path + ".new")
            new.writeText(text)
            Files.move(new.toPath(), file.toPath(), REPLACE_EXISTING)
        }
    }
}
