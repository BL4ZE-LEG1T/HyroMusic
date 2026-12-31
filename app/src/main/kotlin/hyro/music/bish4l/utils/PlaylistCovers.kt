package hyro.music.bish4l.utils

import android.content.Context
import android.net.Uri
import hyro.music.bish4l.db.MusicDatabase
import kotlinx.coroutines.flow.first
import java.io.File
import java.io.FileNotFoundException

/** The pictures people choose for their playlists, in a folder that Android doesn't empty by itself. */
object PlaylistCovers {
    private fun folder(context: Context) = File(context.filesDir, "playlist_covers")

    /** Copies [picture] for this playlist, in place of its earlier one, and gives its new address. */
    fun keep(context: Context, playlistId: String, picture: Uri): String {
        val folder = folder(context).apply { mkdirs() }
        // A new name every time: the picture loader remembers pictures by their address.
        val file = File(folder, "${playlistId}_${System.currentTimeMillis()}.jpg")
        try {
            (context.contentResolver.openInputStream(picture) ?: throw FileNotFoundException()).use { from ->
                file.outputStream().use { from.copyTo(it) }
            }
        } catch (e: Exception) {
            file.delete()
            throw e
        }
        of(folder, playlistId).filter { it != file }.forEach { it.delete() }
        return Uri.fromFile(file).toString()
    }

    fun forget(context: Context, playlistId: String) = of(folder(context), playlistId).forEach { it.delete() }

    private fun of(folder: File, playlistId: String) =
        folder.listFiles { file -> file.name.startsWith("${playlistId}_") }.orEmpty().toList()

    /** Until 1.1.1 the pictures were among the temporary files. */
    suspend fun moveOld(context: Context, database: MusicDatabase) {
        for (playlist in database.playlistsByNameAsc().first().map { it.playlist }) {
            val old = playlist.thumbnailUrl?.takeIf { it.startsWith("content://${context.packageName}.") } ?: continue
            val cover = try {
                keep(context, playlist.id, Uri.parse(old))
            } catch (_: FileNotFoundException) {
                // Android removed it. The playlist shows its songs' pictures again.
                null
            } catch (_: Exception) {
                continue
            }
            database.withTransaction { update(playlist.copy(thumbnailUrl = cover)) }
        }
    }
}
