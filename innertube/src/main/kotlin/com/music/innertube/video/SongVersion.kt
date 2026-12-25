package com.music.innertube.video

import com.music.innertube.models.Artist
import com.music.innertube.models.SongItem
import com.music.innertube.pages.Counterpart.Segment
import com.music.innertube.pages.FoundVideo
import java.text.Normalizer
import kotlin.math.abs

/** Kept back from the end, so a longer version doesn't skip straight to the next song. */
private const val TAIL_MS = 5_000L

/**
 * Where the moment at [positionMs] falls in the other version. Between shared parts, such as a
 * video's spoken intro, it is where the music next starts.
 */
fun matchingPosition(positionMs: Long, segments: List<Segment>, otherDurationMs: Long): Long {
    val shared = segments.sortedBy { it.fromMs }
    for (part in shared) {
        if (positionMs < part.fromMs) return part.toMs
        if (positionMs < part.fromMs + part.lengthMs) return part.toMs + positionMs - part.fromMs
    }
    shared.lastOrNull()?.let { return it.toMs + it.lengthMs }
    return if (otherDurationMs > TAIL_MS) minOf(positionMs, otherDurationMs - TAIL_MS) else positionMs
}

/** The moment in the original song, which its lyrics are timed to, when a version sharing [shared] with it is at [playingMs]. */
fun songTime(playingMs: Long, shared: List<Segment>): Long =
    if (shared.isEmpty()) playingMs else matchingPosition(playingMs, shared.map(Segment::reversed), 0)

/** The other way round: where that version has the original song's [songMs]. */
fun playingTime(songMs: Long, shared: List<Segment>): Long = if (shared.isEmpty()) songMs else matchingPosition(songMs, shared, 0)

/** What is known of a song or video to find its other version by. */
data class SongFacts(
    val id: String,
    val title: String,
    val artists: List<Artist>,
    /** 0 when unknown. */
    val seconds: Int,
    /** What YouTube Music calls it, or null when that was never kept. */
    val type: String? = null,
) {
    val searchText: String get() = "$title ${artists.firstOrNull()?.name.orEmpty()}".trim()
}

/**
 * What can play in place of a song: its video, or a video's song.
 *
 * @property channel who really uploaded it, unless YouTube Music paired the two itself.
 * @property segments the parts both share, from the song to this version.
 */
data class SongVersion(
    val id: String,
    val type: String?,
    val seconds: Int,
    val channel: String? = null,
    val segments: List<Segment> = emptyList(),
)

private val BRACKETS = Regex("""\([^)]*\)|\[[^]]*]""")
private val FEATURING = Regex("""\b(feat|ft)\b.*""")
private val SEPARATORS = Regex("""\s[-\u2013\u2014~]\s|[|:\uFF5C]""")
private val APOSTROPHES = Regex("""['\u2019\u2018`]""")
private val NOT_LETTERS = Regex("""[^\p{L}\p{M}\p{N}]+""")
private val ACCENTS = Regex("""[\u0300-\u036F]""")
private val DIGITS = Regex("""\d+""")

/** Small letters without accents or the fancy lettering some uploads use. */
private fun fold(text: String): String = Normalizer.normalize(
    Normalizer.normalize(text, Normalizer.Form.NFKD).replace(ACCENTS, ""), Normalizer.Form.NFC,
).lowercase().replace(APOSTROPHES, "")

private fun words(folded: String) = folded.replace(NOT_LETTERS, " ").trim()

private fun plain(title: String) = words(fold(title).replace(BRACKETS, " ").replace(FEATURING, " "))

/** Words that mean a different recording. */
private val RECORDING = Regex(
    """\b(remix|live( ?stream)?|cover|karaoke|instrumental|acoustic|unplugged|reprise|slowed|reverb|lo-?fi|sped up|nightcore|bass boosted|8d|""" +
        """mashup|medley|jukebox|demo|reaction|tutorial|concert|extended|teaser|trailer|promo|making of|behind the scenes|fan-?made)\b""",
)

/** The right song, but words on a screen in place of its video. */
private val LYRICS = Regex("""\b(lyrics?|lyrical)\b""")

private fun recording(title: String) = RECORDING.findAll(fold(title)).map { it.value.replace("-", "") }.toSet()

/** What brackets hold on any upload of the same recording. */
private val USUAL = Regex(
    """\b(official|video|audio|lyrics?|lyrical|visuali[sz]er|full|song|music|hd|hq|4k|8k|uhd|explicit|clean|mv|m/v|remaster(ed)?|from|feat|ft|with|prod|original|(album|single) version|ost|soundtrack)\b""",
)

/** Brackets that name a recording of its own, such as "(Taylor's Version)", also when only the song has them. */
private val VERSION = Regex("""\b(version|mix|remix|edit|session|take|duet|part|pt)\b""")

private fun unusualBrackets(title: String): Set<String> =
    BRACKETS.findAll(fold(title)).map { it.value }.filterNot { USUAL.containsMatchIn(it) }.map(::words).filter { it.isNotEmpty() }.toSet()

/** Whether two titles can be the same recording: nothing in the video's that the song's doesn't explain. */
private fun sameRecording(song: String, video: String): Boolean {
    if (recording(song) != recording(video)) return false
    val songs = unusualBrackets(song)
    val videos = unusualBrackets(video)
    return songs.containsAll(videos) && (songs - videos).none { VERSION.containsMatchIn(it) }
}

private fun alike(a: String, b: String): Double {
    if (a.isEmpty() || b.isEmpty()) return 0.0
    if (a == b) return 1.0
    // "Part 1" and "Part 2" look alike and aren't.
    if (DIGITS.findAll(a).map { it.value }.toList() != DIGITS.findAll(b).map { it.value }.toList()) return 0.0
    val pairsA = a.windowed(2).toSet()
    val pairsB = b.windowed(2).toSet()
    if (pairsA.isEmpty() || pairsB.isEmpty()) return 0.0
    return 2.0 * pairsA.count { it in pairsB } / (pairsA.size + pairsB.size)
}

/** Room for another spelling, as in "Raatan" and "Raataan", but not for another word. */
private const val SAME_TITLE = 0.88

private val FILLER = Regex("""\b(official|music|video|audio|full|song|hd|hq|4k|8k|uhd|60fps|mv|lyrics?|lyrical)\b""")

/**
 * How well a song's title fits one part of a video's, as in "Artist - Song | Film | Official
 * Video". Merely holding it isn't enough: "Fallen Star" holds "Fallen".
 */
private fun titleMatch(song: String, video: String, artists: List<String>): Double {
    val wanted = plain(song)
    val parts = fold(video).replace(BRACKETS, " ").split(SEPARATORS)
    val names = artists.map { words(fold(it)) }.filter { it.isNotEmpty() }
    return (parts + parts.joinToString(" ")).flatMap { part ->
        val text = words(part.replace(FEATURING, " "))
        val bare = words(names.fold(" ${text.replace(FILLER, " ")} ") { left, name -> left.replace(" $name ", " ") })
        listOf(text, bare)
    }.maxOf { alike(wanted, it) }
}

/** A video may open and close with more than the song, and hardly be shorter. */
private fun lengthFits(songSec: Int, videoSec: Int): Boolean {
    if (songSec <= 0 || videoSec <= 0) return false
    val longer = videoSec - songSec
    return longer <= maxOf(60, songSec * 35 / 100) && -longer <= maxOf(15, songSec / 10)
}

private fun key(name: String) = words(fold(name)).replace(" ", "")

/** Labels that post their singers' official videos under their own name. Only with YouTube's tick beside it. */
private val LABELS = listOf(
    "T-Series", "T-Series Apna Punjab", "T-Series Tamil", "T-Series Telugu", "T-Series Bhakti Sagar",
    "Zee Music Company", "Zee Music Classic", "Zee Music South", "Zee Music Marathi",
    "Sony Music India", "SonyMusicIndiaVEVO", "Sony Music South", "SonyMusicSouthVEVO",
    "Tips Official", "Tips Punjabi", "YRF", "Saregama Music", "Speed Records", "Times Music", "Eros Now Music", "Eros Universe",
    "Universal Music India", "Warner Music India", "Desi Music Factory", "Jjust Music", "White Hill Music", "Geet MP3", "Play DMF",
    "Aditya Music", "Aditya Music Tamil", "Think Music India", "Lahari Music", "Divo Music", "Panorama Music", "Salim Sulaiman Music",
    "Shemaroo Filmi Gaane", "Rajshri",
).map(::key).toSet()

private fun isArtistsChannel(video: FoundVideo, song: SongFacts): Boolean {
    if (song.artists.any { it.id != null && it.id == video.channelId }) return true
    val channel = key(video.channel)
    return song.artists.map { key(it.name) }.filter { it.isNotEmpty() }.any { artist ->
        channel == artist + "topic" || (video.verified && channel in setOf(artist, artist + "vevo", artist + "official", "official$artist"))
    }
}

/** Labels shorten names, as in "Jubin, Asees", so one whole word of a name will do. */
private fun namesArtist(title: String, artists: List<String>): Boolean {
    val text = " ${words(fold(title))} "
    return artists.map { words(fold(it)) }.any { name ->
        name.isNotEmpty() && (" $name " in text || name.split(" ").any { it.length >= 4 && " $it " in text })
    }
}

/**
 * The search results that are surely [song]'s video: from its artist's own channel or a known
 * label's, with its title and about its length. A wrong song is worse than none.
 */
fun confidentVideos(song: SongFacts, found: List<FoundVideo>): List<FoundVideo> {
    val artists = song.artists.map { it.name }
    val hasLyrics = LYRICS.containsMatchIn(fold(song.title))
    return found.filter { video ->
        (isArtistsChannel(video, song) || (video.verified && key(video.channel) in LABELS && namesArtist(video.title, artists))) &&
            (hasLyrics || !LYRICS.containsMatchIn(fold(video.title))) &&
            sameRecording(song.title, video.title) &&
            lengthFits(song.seconds, video.seconds) &&
            titleMatch(song.title, video.title, artists) >= SAME_TITLE
    }
}

/**
 * The song called [title] by [artist], such as a recognized one, among search results. Those are
 * sorted by the listener's taste too, so the first may be another song. Null when none surely is it.
 */
fun namedSong(title: String, artist: String, found: List<SongItem>): SongItem? {
    val wantedArtist = " ${words(fold(artist))} "
    val wantedRecording = recording(title)
    fun isByArtist(item: SongItem) = wantedArtist.isBlank() || item.artists.any {
        val name = " ${words(fold(it.name))} "
        name.isNotBlank() && (name in wantedArtist || wantedArtist in name || key(it.name) == key(artist))
    }
    fun fit(item: SongItem) = titleMatch(title, item.title, item.artists.map { it.name })
    return found.filter { isByArtist(it) && fit(it) >= SAME_TITLE && wantedRecording.containsAll(recording(it.title)) }
        // Of equals the first stays, so YouTube's own order decides.
        .maxWithOrNull(compareBy({ sameRecording(title, it.title) }, { !it.isVideoSong }, { fit(it) }))
}

private val STILL = Regex("""\baudio\b""")
private val OTHER_CUT = Regex("""\bversion\b""")

/**
 * The best of [confidentVideos]. [types] is what YouTube Music calls each one: a song's own upload
 * looks like a video in a search, but only shows its cover.
 */
fun bestVideo(song: SongFacts, videos: List<FoundVideo>, types: Map<String, String?>): FoundVideo? =
    videos.filter { canBeSongsVideo(types[it.id]) }.maxWithOrNull(
        compareBy(
            { types[it.id] == "MUSIC_VIDEO_TYPE_OMV" },
            { !STILL.containsMatchIn(fold(it.title)) },
            { !OTHER_CUT.containsMatchIn(fold(it.title)) },
            { -abs(it.seconds - song.seconds) },
        ),
    )

/** The song [video] plays, among YouTube Music's own songs, or null when none surely is. */
fun bestAudio(video: SongFacts, found: List<SongItem>): SongItem? {
    val uploaders = video.artists.map { key(it.name) }.filter { it.isNotEmpty() }
    val byLabel = uploaders.any { it in LABELS }
    fun isNamed(artist: String) =
        if (byLabel) namesArtist(video.title, listOf(artist)) else " ${words(fold(artist))} " in " ${words(fold(video.title))} "
    fun titleMatch(item: SongItem) = titleMatch(item.title, video.title, item.artists.map { it.name } + video.artists.map { it.name })
    return found.filter { item ->
        !item.isVideoSong &&
            item.artists.any { key(it.name) in uploaders || isNamed(it.name) } &&
            sameRecording(item.title, video.title) &&
            lengthFits(item.duration ?: 0, video.seconds) &&
            titleMatch(item) >= SAME_TITLE
    }.maxWithOrNull(compareBy({ titleMatch(it) }, { -abs((it.duration ?: 0) - video.seconds) }))
}
