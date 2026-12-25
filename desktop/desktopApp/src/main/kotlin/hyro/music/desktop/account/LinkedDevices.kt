package hyro.music.desktop.account

import hyro.music.link.DeviceState
import hyro.music.link.PlayingState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import hyro.music.link.LinkRelay
import hyro.music.link.LinkedDevice
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** The device group as this computer uses it: [LinkRelay] in the app, a stand-in in tests. */
interface GroupRelay {
    suspend fun me(): String
    suspend fun join(group: String, session: String, name: String)
    suspend fun devices(group: String): List<LinkedDevice>?
    suspend fun stillLinked(group: String): Boolean?
    suspend fun removeDevice(group: String, device: String)
    suspend fun touch(group: String)
    suspend fun markLibrary(group: String)
    suspend fun publishPlaying(group: String, playing: PlayingState, took: String?)
    suspend fun states(group: String): List<DeviceState>?
}

fun LinkRelay.forGroup(): GroupRelay = object : GroupRelay {
    override suspend fun me() = this@forGroup.me()
    override suspend fun join(group: String, session: String, name: String) = this@forGroup.join(group, session, name, "computer")
    override suspend fun devices(group: String) = this@forGroup.devices(group)
    override suspend fun stillLinked(group: String) = this@forGroup.stillLinked(group)
    override suspend fun removeDevice(group: String, device: String) = this@forGroup.removeDevice(group, device)
    override suspend fun touch(group: String) = this@forGroup.touch(group)
    override suspend fun markLibrary(group: String) = this@forGroup.markLibrary(group)
    override suspend fun publishPlaying(group: String, playing: PlayingState, took: String?) = this@forGroup.publishPlaying(group, playing, took)
    override suspend fun states(group: String) = this@forGroup.states(group)
}

/**
 * "Linked devices": the phone that logged this computer in, and every other device in its group.
 * Any of them can log any other out. This computer asks once a minute (and when its window comes
 * to the front) whether it is still in the group; once it isn't, it signs out here.
 *
 * Only a definite answer counts: being offline changes nothing, and if this computer's anonymous
 * identity was lost, the group is simply forgotten without signing out.
 */
class LinkedDevices(
    private val relay: GroupRelay?,
    private val scope: CoroutineScope,
    /** Which group this computer joined, and as which identity: "group identity". */
    private val file: File,
    /** This computer's name in the list. */
    val name: String,
    private val checkEvery: Long = 60_000,
) {
    /** Told when another device logged this one out. */
    var onRemoved: () -> Unit = {}

    /** Runs after each check that found this computer still in the group. */
    var onChecked: suspend () -> Unit = {}

    var group by mutableStateOf<String?>(null)
        private set
    var devices by mutableStateOf<List<LinkedDevice>?>(null)
        private set
    var me by mutableStateOf<String?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private val lock = Mutex()
    private var lastCheck = 0L
    private var lastTouch = 0L
    private var watching: Job? = null

    val available: Boolean get() = relay != null

    init {
        val saved = runCatching { file.readText().trim().split(' ') }.getOrNull()?.takeIf { it.size == 2 }
        if (saved != null && relay != null) {
            group = saved[0]
            me = saved[1]
            watch()
        }
    }

    /** Joins the phone's group with the invite it left for [session]. */
    suspend fun join(newGroup: String, session: String) {
        val relay = relay ?: return
        relay.join(newGroup, session, name)
        val id = relay.me()
        withContext(Dispatchers.IO) { runCatching { file.parentFile?.mkdirs(); file.writeText("$newGroup $id") } }
        group = newGroup
        me = id
        lastTouch = System.currentTimeMillis()
        refresh()
        watch()
    }

    fun refresh() {
        val relay = relay ?: return
        val current = group ?: return
        scope.launch {
            loading = true
            try {
                val found = relay.devices(current)
                if (found == null) verify(force = true) else {
                    devices = found.sortedWith(compareByDescending<LinkedDevice> { it.id == me }.thenByDescending { it.seen ?: 0 })
                    error = null
                }
            } catch (e: Exception) {
                error = "Couldn't load your devices. Check your internet connection."
            } finally {
                loading = false
            }
        }
    }

    /** Logs [device] out. True once it's done. */
    suspend fun remove(device: String): Boolean {
        val relay = relay ?: return false
        val current = group ?: return false
        return try {
            relay.removeDevice(current, device)
            devices = devices?.filterNot { it.id == device }
            true
        } catch (e: Exception) {
            error = "Couldn't log that device out. Check your internet connection and try again."
            false
        }
    }

    /** This computer signed out by itself: it leaves the group too. */
    fun leave() {
        val relay = relay
        val current = group ?: return
        val id = me
        forget()
        if (relay != null && id != null) scope.launch { runCatching { relay.removeDevice(current, id) } }
    }

    /** The window came to the front: check soon rather than waiting for the minute. */
    fun onFocus() {
        if (group != null && System.currentTimeMillis() - lastCheck > 10_000) scope.launch { verify(force = false) }
    }

    private fun watch() {
        watching?.cancel()
        watching = scope.launch {
            while (group != null) {
                verify(force = false)
                delay(checkEvery)
            }
        }
    }

    private suspend fun verify(force: Boolean): Unit = lock.withLock {
        val relay = relay ?: return
        val current = group ?: return
        val now = System.currentTimeMillis()
        if (!force && now - lastCheck < 5_000) return
        lastCheck = now
        val id = runCatching { relay.me() }.getOrNull() ?: return
        if (id != me) {
            // A new anonymous identity can't speak for the old one: forget the group, stay signed in.
            forget()
            return
        }
        when (relay.stillLinked(current)) {
            false -> {
                forget()
                onRemoved()
            }
            true -> {
                if (now - lastTouch > TouchEvery) runCatching { relay.touch(current) }.onSuccess { lastTouch = now }
                // Names for "continue from …".
                if (devices == null) runCatching { relay.devices(current) }.getOrNull()?.let { devices = it }
                runCatching { onChecked() }
            }
            null -> Unit
        }
    }

    private fun forget() {
        group = null
        devices = null
        me = null
        watching?.cancel()
        runCatching { file.delete() }
    }

    companion object {
        /** "Last active" is updated at most this often. */
        const val TouchEvery = 15 * 60_000L

        /** The Windows computer name, as Windows shows it. */
        fun computerName(): String = System.getenv("COMPUTERNAME")?.takeIf { it.isNotBlank() } ?: "Windows PC"
    }
}
