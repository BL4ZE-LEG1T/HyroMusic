package hyro.music.bish4l.viewmodels

import hyro.music.bish4l.db.entities.Artist
import hyro.music.bish4l.db.entities.Song
import hyro.music.bish4l.ui.screens.onboarding.normalizeArtistName

/** An artist whose radio can be started. [id] is null for one picked at the start, whose page isn't known yet. */
data class RadioArtist(val id: String?, val name: String, val picture: String?) {
    val key: String get() = id ?: "picked:$name"
}

/** What the Radio page offers, all from what is already on the phone. */
data class RadioLists(
    /** The songs "Your radio" is mixed from. */
    val favourites: List<Song>,
    val artists: List<RadioArtist>,
    val songs: List<Song>,
) {
    val isEmpty get() = favourites.isEmpty() && artists.isEmpty() && songs.isEmpty()
}

private const val MaxFavourites = 20
private const val MaxCards = 12

/** The most played artists come first, then followed ones, then those picked at the start. */
fun radioLists(
    mostPlayed: List<Song>,
    recent: List<Song>,
    topArtists: List<Artist>,
    followed: List<Artist>,
    picked: Set<String>,
    hideExplicit: Boolean = false,
): RadioLists {
    // YouTube knows nothing about files from the phone or uploads, so it has no radio for them.
    fun List<Song>.withRadio() =
        filter { !it.song.isLocal && !it.song.isUploaded && !(hideExplicit && it.song.explicit) }.distinctBy { it.id }

    val known = (topArtists.sortedByDescending { it.timeListened ?: 0 } + followed)
        .filter { it.artist.isYouTubeArtist && !it.artist.isPrivatelyOwnedArtist && !it.artist.isLocal }
        .map { RadioArtist(it.id, it.artist.name, it.artist.thumbnailUrl) }
    val artists = (known + picked.sorted().map { RadioArtist(null, it, null) })
        .distinctBy { it.key }
        .distinctBy { artistKey(it.name) }
        .take(MaxCards)

    return RadioLists(mostPlayed.withRadio().take(MaxFavourites), artists, recent.withRadio().take(MaxCards))
}

/** [normalizeArtistName] leaves nothing of a name in another script. */
internal fun artistKey(name: String) = normalizeArtistName(name).ifEmpty { name.trim().lowercase() }
