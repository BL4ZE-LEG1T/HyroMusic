package com.music.innertube.video

import com.music.innertube.models.response.PlayerResponse.StreamingData.Format

/** 10-bit profiles: HDR pictures, which look washed out on a phone that can't show them. */
private val HDR = Regex("""vp0?9\.0?2|av01\.\d+\.\d+[MH]\.(10|12)""")

/** The best picture-only stream of at most [maxHeight], or null when there is none worth showing. */
fun pickVideoFormat(formats: List<Format>, maxHeight: Int, av1Hardware: Boolean): Format? =
    formats.filter { it.isPlayable(av1Hardware) && it.quality() <= maxHeight }
        .maxWithOrNull(compareBy({ it.quality() }, { it.codecRank(av1Hardware) }, { it.bitrate }))

/** The qualities this video can be watched in here, best first. */
fun offeredQualities(formats: List<Format>, av1Hardware: Boolean): List<Int> =
    formats.filter { it.isPlayable(av1Hardware) }.map { it.quality() }.distinct().sortedDescending()

/**
 * What YouTube calls this quality, as in the 1080 of "1080p60": a wide film picture is still
 * 1080p at 804 lines. Without a label, the short side, so a vertical 480p video counts as 480p.
 */
fun Format.quality(): Int =
    qualityLabel?.takeWhile { it.isDigit() }?.toIntOrNull() ?: minOf(width ?: 0, height ?: 0)

private fun Format.isPlayable(av1Hardware: Boolean): Boolean {
    val width = width ?: return false
    val height = height ?: return false
    return width > 0 && height > 0 &&
        !url.isNullOrEmpty() && (contentLength ?: 0L) > 0L &&
        // A square "video" is a song's cover held still.
        width.toFloat() / height !in 0.9f..1.1f &&
        !HDR.containsMatchIn(mimeType) &&
        codecRank(av1Hardware) > 0
}

/** H.264 decodes everywhere, VP9 almost everywhere, AV1 only where there is hardware for it. */
private fun Format.codecRank(av1Hardware: Boolean): Int = when {
    "avc1" in mimeType -> 3
    "vp9" in mimeType || "vp09" in mimeType -> 2
    "av01" in mimeType && av1Hardware -> 1
    else -> 0
}

/** How much to ask for next: YouTube refuses open-ended requests partway through some files. */
fun pieceLength(position: Long, end: Long, piece: Long): Long = minOf(piece, end - position).coerceAtLeast(0L)
