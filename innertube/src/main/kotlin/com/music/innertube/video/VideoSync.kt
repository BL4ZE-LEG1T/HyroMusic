package com.music.innertube.video

import kotlin.math.abs

/*
 * Keeping a silent picture in time with the sound. The method and its values are adapted from
 * BitChord's MusicVideoPlayer.kt (https://github.com/kushagrasinghx/BitChord, GPL-3.0),
 * by Kushagra Singh and BitChord contributors.
 */

sealed interface SyncStep {
    /** Play the picture at this speed. */
    data class Speed(val value: Float) : SyncStep

    /** Jump the picture here. */
    data class Seek(val positionMs: Long) : SyncStep

    /** Keep the picture still this long, for the sound to catch up. Unlike a jump, it downloads nothing. */
    data class Hold(val forMs: Long) : SyncStep

    data object Wait : SyncStep
}

data class SyncInput(
    val soundMs: Long,
    val pictureMs: Long,
    val soundPlaying: Boolean,
    val soundSpeed: Float,
    val pictureReady: Boolean,
    val pictureEnded: Boolean,
    val pictureDurationMs: Long,
    val sinceSeekMs: Long,
    /** How long a jump takes to land, so the picture is aimed that far ahead. */
    val seekLeadMs: Long,
)

private const val IGNORE_MS = 25L
private const val JUMP_MS = 450L
private const val JUMP_COOLDOWN_MS = 1_500L
private const val HOLD_UP_TO_MS = 2_000L
private const val BUFFERED_LEAD_MS = 150L
private const val BUFFER_MARGIN_MS = 1_000L
private const val PAUSED_IGNORE_MS = 40L
private const val PAUSED_COOLDOWN_MS = 120L
private const val END_MS = 1_000L
private const val MAX_NUDGE = 0.1f

/** What the picture should do now. The sound is the only clock and is never touched. */
fun syncStep(i: SyncInput): SyncStep {
    if (i.pictureEnded) {
        // The sound went back, by a seek or repeat: the picture has to be started again.
        val soundIsBack = i.soundMs < i.pictureDurationMs - END_MS
        return if (soundIsBack && i.sinceSeekMs > JUMP_COOLDOWN_MS) SyncStep.Seek(i.soundMs + i.seekLeadMs) else SyncStep.Wait
    }
    if (!i.pictureReady) return SyncStep.Wait
    val ahead = i.pictureMs - i.soundMs
    if (!i.soundPlaying) {
        return if (abs(ahead) > PAUSED_IGNORE_MS && i.sinceSeekMs > PAUSED_COOLDOWN_MS) SyncStep.Seek(i.soundMs) else SyncStep.Wait
    }
    if (ahead in JUMP_MS + 1..HOLD_UP_TO_MS) return SyncStep.Hold((ahead / i.soundSpeed).toLong())
    if (abs(ahead) > JUMP_MS) {
        return if (i.sinceSeekMs > JUMP_COOLDOWN_MS) SyncStep.Seek(i.soundMs + i.seekLeadMs) else SyncStep.Wait
    }
    val nudge = if (abs(ahead) > IGNORE_MS) (-ahead / 1000f).coerceIn(-MAX_NUDGE, MAX_NUDGE) else 0f
    return SyncStep.Speed(i.soundSpeed * (1f + nudge))
}

/** How far ahead of the sound to aim a jump: one into what is already downloaded lands almost at once. */
fun seekLead(soundMs: Long, bufferedMs: Long, downloadLeadMs: Long): Long =
    if (bufferedMs - soundMs > BUFFER_MARGIN_MS) BUFFERED_LEAD_MS else downloadLeadMs

/** Tells a slow answer for an earlier song from the one being waited for. */
class LoadTickets {
    private var current = 0
    fun next(): Int = ++current
    fun isCurrent(ticket: Int): Boolean = ticket == current
}
