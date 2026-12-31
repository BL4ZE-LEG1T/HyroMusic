package hyro.music.bish4l.playback

/**
 * Whether silence is skipped now. Not while songs are mixed: skipping moves the beats, so that no mix
 * could be lined up, and a mix leaves out the silence between two songs anyway.
 */
internal fun skipsSilence(wanted: Boolean, playlistMix: Boolean, crossfade: Boolean, automix: Boolean): Boolean =
    wanted && !playlistMix && !(crossfade && automix)
