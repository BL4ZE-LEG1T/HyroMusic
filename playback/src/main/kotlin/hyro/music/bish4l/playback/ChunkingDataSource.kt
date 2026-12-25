package hyro.music.bish4l.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException
import androidx.media3.datasource.TransferListener
import java.io.IOException

/**
 * Downloads a song in bounded requests.
 *
 * It must report the song's real length: Media3 doesn't save a stream of unknown length, and it
 * remembers the point where a stream ends as the song's length. So once the length is known, a
 * connection that stays broken is an error and never looks like the end of the song.
 */
class ChunkingDataSource(
    private val upstream: DataSource,
    private val firstChunkSize: Long = 512 * 1024L,
    private val subsequentChunkSize: Long = 1024 * 1024L
) : DataSource {

    constructor(upstream: DataSource, chunkSize: Long) : this(upstream, chunkSize, chunkSize)

    private var dataSpec: DataSpec? = null
    private var bytesToRead: Long = C.LENGTH_UNSET.toLong()
    private var bytesReadTotal: Long = 0
    private var isOpened = false

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        this.dataSpec = dataSpec
        this.bytesReadTotal = 0
        this.bytesToRead = dataSpec.length
        this.isOpened = true

        openNextChunk()

        songLength()?.let { total ->
            val left = (total - dataSpec.position).coerceAtLeast(0L)
            bytesToRead = if (lengthIsKnown()) minOf(bytesToRead, left) else left
        }

        return bytesToRead
    }

    private fun lengthIsKnown() = bytesToRead != C.LENGTH_UNSET.toLong()

    /** The whole song's length, from an answer such as `Content-Range: bytes 0-524287/4615494`. */
    private fun songLength(): Long? =
        upstream.responseHeaders.entries
            .firstOrNull { it.key.equals("Content-Range", ignoreCase = true) }
            ?.value?.firstOrNull()
            ?.substringAfterLast('/')
            ?.toLongOrNull()

    private fun openNextChunk() {
        val currentDataSpec = this.dataSpec ?: throw IOException("DataSpec is null")
        val position = currentDataSpec.position + bytesReadTotal
        val activeChunkSize = if (bytesReadTotal == 0L) firstChunkSize else subsequentChunkSize

        val length = if (bytesToRead == C.LENGTH_UNSET.toLong()) {
            activeChunkSize
        } else {
            val remaining = bytesToRead - bytesReadTotal
            if (remaining <= 0L) return
            minOf(activeChunkSize, remaining)
        }

        val chunkDataSpec = currentDataSpec.buildUpon()
            .setPosition(position)
            .setLength(length)
            .build()

        upstream.open(chunkDataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, readLength: Int): Int {
        if (!isOpened) return C.RESULT_END_OF_INPUT
        if (bytesToRead != C.LENGTH_UNSET.toLong() && bytesReadTotal >= bytesToRead) {
            return C.RESULT_END_OF_INPUT
        }

        val bytes = try {
            upstream.read(buffer, offset, readLength)
        } catch (e: Exception) {
            -1
        }
        
        if (bytes == C.RESULT_END_OF_INPUT || bytes == -1) {
            upstream.close()
            try {
                openNextChunk()
            } catch (e: InvalidResponseCodeException) {
                if (e.responseCode == 416 && !lengthIsKnown()) {
                    return C.RESULT_END_OF_INPUT
                }
                throw e
            } catch (e: androidx.media3.datasource.DataSourceException) {
                if (e.reason == androidx.media3.datasource.DataSourceException.POSITION_OUT_OF_RANGE && !lengthIsKnown()) {
                    return C.RESULT_END_OF_INPUT
                }
                throw e
            }
            return try {
                val newBytes = upstream.read(buffer, offset, readLength)
                if (newBytes == C.RESULT_END_OF_INPUT || newBytes == -1) {
                    if (lengthIsKnown()) throw IOException("The song stopped arriving partway through")
                    C.RESULT_END_OF_INPUT
                } else {
                    bytesReadTotal += newBytes
                    newBytes
                }
            } catch (e: Exception) {
                if (lengthIsKnown()) throw e
                C.RESULT_END_OF_INPUT
            }
        }
        bytesReadTotal += bytes
        return bytes
    }

    override fun getUri(): Uri? = upstream.uri

    override fun close() {
        isOpened = false
        upstream.close()
    }
}

class ChunkingDataSourceFactory(
    private val upstreamFactory: DataSource.Factory,
    private val firstChunkSize: Long = 512 * 1024L,
    private val subsequentChunkSize: Long = 1024 * 1024L
) : DataSource.Factory {
    constructor(upstreamFactory: DataSource.Factory, chunkSize: Long) : this(upstreamFactory, chunkSize, chunkSize)

    override fun createDataSource(): DataSource {
        return ChunkingDataSource(upstreamFactory.createDataSource(), firstChunkSize, subsequentChunkSize)
    }
}
