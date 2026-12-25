package hyro.music.bish4l.playback.video

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import com.music.innertube.video.pieceLength
import java.io.IOException

/**
 * Reads a file of known length in bounded requests. Unlike `ChunkingDataSource`, which the sound
 * uses, a broken connection is an error here and never looks like the end of the file.
 */
@OptIn(UnstableApi::class)
class PieceDataSource(
    private val upstream: DataSource,
    private val totalLength: Long,
    private val piece: Long = 1_048_576L,
) : DataSource {
    private var spec: DataSpec? = null
    private var position = 0L
    private var end = 0L
    private var pieceLeft = 0L
    private var upstreamOpen = false

    override fun addTransferListener(transferListener: TransferListener) = upstream.addTransferListener(transferListener)

    override fun open(dataSpec: DataSpec): Long {
        spec = dataSpec
        position = dataSpec.position
        end = if (dataSpec.length == C.LENGTH_UNSET.toLong()) totalLength else minOf(totalLength, position + dataSpec.length)
        openNextPiece()
        return (end - position).coerceAtLeast(0L)
    }

    private fun openNextPiece() {
        closeUpstream()
        val length = pieceLength(position, end, piece)
        if (length == 0L) return
        val current = spec ?: throw IOException("Not open")
        upstreamOpen = true
        upstream.open(current.buildUpon().setPosition(position).setLength(length).build())
        pieceLeft = length
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (position >= end) return C.RESULT_END_OF_INPUT
        if (pieceLeft == 0L) openNextPiece()
        val read = upstream.read(buffer, offset, minOf(length.toLong(), pieceLeft).toInt())
        if (read == C.RESULT_END_OF_INPUT) throw IOException("The video stopped arriving partway through")
        position += read
        pieceLeft -= read
        return read
    }

    override fun getUri(): Uri? = spec?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        pieceLeft = 0L
        closeUpstream()
    }

    private fun closeUpstream() {
        if (!upstreamOpen) return
        upstreamOpen = false
        upstream.close()
    }
}
