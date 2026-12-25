package hyro.music.desktop.account

/**
 * Decides when a song counts as played for the account's history: after 30 seconds of listening, as
 * in the Android app. Paused time doesn't count, and starting the song over counts as a new play.
 */
class PlayReporter(private val report: (trackId: String) -> Unit) {
    private var entry: Long? = null
    private var heard = 0L
    private var position = 0L
    private var reported = false

    /** Called about once a second with what is playing right now. */
    fun tick(entry: Long?, trackId: String?, playing: Boolean, positionMs: Long, elapsedMs: Long) {
        if (entry != this.entry || (reported && positionMs < 5_000 && position > positionMs)) {
            this.entry = entry
            heard = 0
            reported = false
        }
        position = positionMs
        if (!playing || trackId == null || reported) return
        heard += elapsedMs
        if (heard >= 30_000) {
            reported = true
            report(trackId)
        }
    }
}
