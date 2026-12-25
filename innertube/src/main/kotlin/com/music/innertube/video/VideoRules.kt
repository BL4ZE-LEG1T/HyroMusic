package com.music.innertube.video

/** When a music video's picture may load. */
enum class MusicVideoMode {
    ALWAYS,
    WIFI_ONLY,
    OFF,
}

/** The highest picture height used; [AUTO] depends on the connection. */
enum class MusicVideoQuality(val maxHeight: Int?) {
    AUTO(null),
    P1080(1080),
    P720(720),
    P480(480),
    P360(360),
    P240(240),
    P144(144),
}

/** What the device's connection costs. Anything not known to be free counts as [METERED]. */
enum class Connection { UNMETERED, METERED, NONE }

/**
 * Only Wi-Fi or cable that the phone doesn't mark as metered is [Connection.UNMETERED]. A hotspot
 * is usually metered, and a VPN over mobile data still reports the mobile connection under it.
 */
fun classifyConnection(
    hasInternet: Boolean,
    wifi: Boolean,
    ethernet: Boolean,
    cellular: Boolean,
    notMetered: Boolean,
): Connection = when {
    !hasInternet -> Connection.NONE
    notMetered && !cellular && (wifi || ethernet) -> Connection.UNMETERED
    else -> Connection.METERED
}

data class VideoConditions(
    val isMusicVideo: Boolean,
    val appOnScreen: Boolean,
    val pictureVisible: Boolean,
    val mode: MusicVideoMode,
    val quality: MusicVideoQuality,
    val connection: Connection,
    val dataSaver: Boolean,
    val casting: Boolean,
)

sealed interface VideoDecision {
    /** Play, at most [maxHeight] tall. */
    data class Play(val maxHeight: Int) : VideoDecision

    /** Covered for a moment: pause now, unload soon. */
    data object Hide : VideoDecision

    /** Not allowed: unload now, because a paused player keeps downloading. */
    data object Stop : VideoDecision
}

private const val AUTO_HEIGHT = 1080
private const val METERED_HEIGHT = 480

fun decideVideo(c: VideoConditions): VideoDecision {
    val allowedHere = when (c.connection) {
        Connection.NONE -> false
        Connection.UNMETERED -> c.mode != MusicVideoMode.OFF
        Connection.METERED -> c.mode == MusicVideoMode.ALWAYS
    }
    if (!allowedHere || !c.isMusicVideo || !c.appOnScreen || c.dataSaver || c.casting) return VideoDecision.Stop
    if (!c.pictureVisible) return VideoDecision.Hide
    // A quality someone chose is theirs to spend data on; only Auto holds back.
    return VideoDecision.Play(c.quality.maxHeight ?: if (c.connection == Connection.METERED) METERED_HEIGHT else AUTO_HEIGHT)
}

private val MUSIC_VIDEO_TYPES = setOf(
    "MUSIC_VIDEO_TYPE_OMV",
    "MUSIC_VIDEO_TYPE_UGC",
    "MUSIC_VIDEO_TYPE_OFFICIAL_SOURCE_MUSIC",
)

/** Whether a song of this YouTube Music type has a picture: not songs, uploads or podcasts. */
fun isMusicVideoType(type: String?): Boolean = type in MUSIC_VIDEO_TYPES

/**
 * Whether what YouTube Music offers for a song can be its video. Zee Music and T-Series file their
 * official videos as podcasts, so this goes by what surely has no picture.
 */
fun canBeSongsVideo(type: String?): Boolean = type != null && type != "MUSIC_VIDEO_TYPE_ATV"
