package hyro.music.bish4l.utils

import coil3.ImageLoader
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * The threads pictures are fetched on. By default Coil takes them from [Dispatchers.IO], which has 64 for the whole
 * app. When a connection stalls, a page full of pictures holds all of them, and the player and every setting wait too:
 * the app freezes. A limited view of [Dispatchers.IO] has threads of its own on top of those 64.
 */
val pictureLane: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(24)

fun ImageLoader.Builder.onPictureLane() = fetcherCoroutineContext(pictureLane)
