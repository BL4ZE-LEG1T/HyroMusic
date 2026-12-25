package hyro.music.bish4l.viewmodels

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

/** What [look] finds, looked up again every [everyMs], but only while something collects it. */
internal fun <T> whileWatched(scope: CoroutineScope, everyMs: Long, look: suspend () -> List<T>): StateFlow<List<T>> =
    flow {
        while (true) {
            emit(look())
            delay(everyMs)
        }
    }.flowOn(Dispatchers.IO).stateIn(scope, SharingStarted.WhileSubscribed(), emptyList())
