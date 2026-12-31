package hyro.music.bish4l.playback

import android.net.Uri
import androidx.media3.common.ParserException
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import java.io.IOException

/**
 * YouTube can stop accepting a song's link long before it runs out, for example after the phone
 * changes to another network. Then the link is dropped and the song is opened once more, with a new one.
 *
 * The new link can lead to another file of the song. The player can't go on in the middle of that one, so
 * it gets an error that makes it prepare the song again from where it was.
 *
 * @param refused gets the song and its refused link, and drops it; false when a new one won't help
 */
class FreshLinkDataSource(
    private val source: DataSource,
    private val refused: (String, String) -> Boolean,
) : DataSource {
    private var key: String? = null
    private var refusedLink: String? = null

    override fun open(dataSpec: DataSpec): Long {
        key = dataSpec.key
        val length = try {
            source.open(dataSpec)
        } catch (e: IOException) {
            if (!dropLink(e)) throw e
            runCatching { source.close() }
            source.open(dataSpec)
        }
        if (dataSpec.position > 0 && isAnotherFile()) {
            runCatching { source.close() }
            throw ParserException.createForMalformedContainer("The new link leads to another file of the song", null)
        }
        return length
    }

    private fun isAnotherFile(): Boolean {
        val before = refusedLink?.let(::streamFileLength) ?: return false
        val now = source.uri?.toString()?.let(::streamFileLength) ?: return false
        return before != now
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = try {
        source.read(buffer, offset, length)
    } catch (e: IOException) {
        // Whoever reads opens the song again from here, and gets the new link then.
        dropLink(e)
        throw e
    }

    private fun dropLink(error: IOException): Boolean {
        val key = key ?: return false
        val refusal = generateSequence<Throwable>(error) { it.cause }.take(8)
            .firstNotNullOfOrNull { it as? HttpDataSource.InvalidResponseCodeException } ?: return false
        if (refusal.responseCode !in REFUSED) return false
        val link = refusal.dataSpec.uri.toString()
        refusedLink = link
        return refused(key, link)
    }

    override fun getUri(): Uri? = source.uri
    override fun getResponseHeaders(): Map<String, List<String>> = source.responseHeaders
    override fun addTransferListener(transferListener: TransferListener) = source.addTransferListener(transferListener)
    override fun close() = source.close()

    private companion object {
        val REFUSED = setOf(403, 404, 410)
    }
}
