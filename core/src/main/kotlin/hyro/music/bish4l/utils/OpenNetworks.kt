package hyro.music.bish4l.utils

/**
 * The networks that are open right now; a phone often has two, Wi-Fi and mobile data. Each change
 * answers whether the phone is still connected.
 */
class OpenNetworks<N> {
    private val open = mutableSetOf<N>()

    fun opened(network: N): Boolean {
        open += network
        return true
    }

    fun closed(network: N): Boolean {
        open -= network
        return open.isNotEmpty()
    }
}
