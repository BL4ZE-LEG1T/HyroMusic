package hyro.music.bish4l.db.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/** What was found out about a song for mixing. All times in ms. Without a steady beat, [bpm] is null. */
@Entity(tableName = "song_mix_info")
data class SongMixInfoEntity(
    @PrimaryKey val songId: String,
    /** How it was measured; a better way later on measures again. */
    val version: Int,
    /** 0 when the song could be read but not used. */
    val durationMs: Double,
    val bpm: Float?,
    val headFirstBeatMs: Double?,
    val headBeatMs: Double?,
    val tailFirstBeatMs: Double?,
    val tailBeatMs: Double?,
    val soundStartMs: Double,
    val soundEndMs: Double,
    val bodyStartMs: Double,
    val bodyEndMs: Double,
    /** 0 = C ... 11 = B. */
    val keyPitchClass: Int?,
    val keyIsMinor: Boolean?,
)

/** Playlists with Mix switched on or off by hand. */
@Entity(
    tableName = "playlist_mix",
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class PlaylistMixEntity(
    @PrimaryKey val playlistId: String,
    @ColumnInfo(name = "enabled") val enabled: Boolean,
)

/** The picture of a song's sound for the mix editor: bass, mids and highs side by side, 50 times a second. */
@Entity(tableName = "song_wave")
class SongWaveEntity(
    @PrimaryKey val songId: String,
    val version: Int,
    @ColumnInfo(typeAffinity = ColumnInfo.BLOB) val wave: ByteArray,
)

/** A mix somebody made for two songs that follow each other in a playlist. Starts are in the songs' own time. */
@Entity(
    tableName = "playlist_song_mix",
    primaryKeys = ["playlistId", "firstSongId", "secondSongId"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class PlaylistSongMixEntity(
    val playlistId: String,
    val firstSongId: String,
    val secondSongId: String,
    val outStartMs: Double,
    val inStartMs: Double,
    val bars: Int,
    /** Name of the ready-made mix, or null for own lines. */
    val preset: String?,
    val lines: String,
)
