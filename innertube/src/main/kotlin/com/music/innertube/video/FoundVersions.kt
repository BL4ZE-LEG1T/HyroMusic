package com.music.innertube.video

/** The other versions found since the app was opened, so converting back and forth asks YouTube once. */
class FoundVersions {
    private val found = HashMap<Pair<String, Boolean>, SongVersion>()

    fun get(songId: String, video: Boolean): SongVersion? = found[songId to video]

    fun keep(songId: String, video: Boolean, version: SongVersion) {
        // A song that turned out to be the video itself has no other version to go back to here.
        if (version.id != songId) found[songId to video] = version
    }

    fun forget(songId: String) {
        found -= songId to true
        found -= songId to false
    }
}
