package hyro.music.desktop.player.video

import com.music.innertube.video.Connection
import com.sun.jna.Function
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.Guid
import com.sun.jna.platform.win32.Ole32
import com.sun.jna.platform.win32.WTypes
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What Windows says this PC's connection costs, as shown by "Metered connection" in its settings. */
object Metered {
    private const val NLM_CONNECTION_COST_UNRESTRICTED = 0x1

    /** Only what Windows calls unrestricted is free to use; anything else, or no answer, counts as metered. */
    internal fun connectionOf(cost: Int?): Connection =
        if (cost != null && cost and NLM_CONNECTION_COST_UNRESTRICTED != 0) Connection.UNMETERED else Connection.METERED

    suspend fun check(): Connection = withContext(Dispatchers.IO) { connectionOf(runCatching { cost() }.getOrNull()) }

    /** INetworkCostManager.GetCost for the whole PC; null when Windows doesn't answer. */
    private fun cost(): Int? {
        val started = Ole32.INSTANCE.CoInitializeEx(null, Ole32.COINIT_MULTITHREADED)
        try {
            val made = PointerByReference()
            val result = Ole32.INSTANCE.CoCreateInstance(
                Guid.CLSID("{DCB00C01-570F-4A9B-8D69-199FDBA5723B}"), null, WTypes.CLSCTX_ALL,
                Guid.IID("{DCB00008-570F-4A9B-8D69-199FDBA5723B}"), made,
            )
            val manager = made.value
            if (result.toInt() < 0 || manager == null) return null
            try {
                val cost = IntByReference()
                return if (manager.call(3, cost, null) >= 0) cost.value else null
            } finally {
                manager.call(2)
            }
        } finally {
            if (started.toInt() >= 0) Ole32.INSTANCE.CoUninitialize()
        }
    }

    /** Calls function [slot] of a Windows object. */
    private fun Pointer.call(slot: Int, vararg args: Any?): Int =
        Function.getFunction(getPointer(0).getPointer(slot * 8L), Function.ALT_CONVENTION).invokeInt(arrayOf(this, *args))
}
