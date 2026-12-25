package hyro.music.desktop.account

import com.sun.jna.CallbackReference
import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.Ole32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinReg
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.win32.StdCallLibrary
import java.io.File

/**
 * A plain Windows window showing web pages in WebView2, the browser component that comes with
 * Windows. It needs nothing installed or shipped, and unlike driving a separate browser it opens no
 * port that another program could read the session from.
 *
 * Everything happens on one thread that also runs the window's message loop, as WebView2 requires:
 * call [run] on a thread of its own. It returns when the window closes.
 */
internal class WebViewWindow(
    private val title: String,
    private val profile: File,
    private val startUrl: String,
    /** Called on the window's thread after each page load. */
    private val onPage: WebViewWindow.(url: String) -> Unit,
) {
    /** The component is missing or refused to start. */
    class Unavailable(message: String) : Exception(message)

    private interface Method2 : StdCallLibrary.StdCallCallback {
        fun invoke(self: Pointer?, a: Pointer?, b: Pointer?): Int
    }

    private interface Method1 : StdCallLibrary.StdCallCallback {
        fun invoke(self: Pointer?): Int
    }

    /** A COM callback object. Every WebView2 handler has the same shape: one Invoke with two arguments. */
    private class Handler(private val body: (Pointer?, Pointer?) -> Unit) {
        private val query = object : Method2 {
            override fun invoke(self: Pointer?, a: Pointer?, b: Pointer?): Int {
                b?.setPointer(0, self)
                return 0
            }
        }
        private val count = object : Method1 {
            override fun invoke(self: Pointer?) = 1
        }
        private val call = object : Method2 {
            override fun invoke(self: Pointer?, a: Pointer?, b: Pointer?): Int {
                runCatching { body(a, b) }
                return 0
            }
        }
        private val size = com.sun.jna.Native.POINTER_SIZE.toLong()
        private val table = Memory(size * 4).apply {
            listOf(query, count, count, call).forEachIndexed { i, method -> setPointer(size * i, CallbackReference.getFunctionPointer(method)) }
        }
        val pointer = Memory(size).apply { setPointer(0, table) }
    }

    // Keeps callbacks alive while native code may still call them.
    private val handlers = ArrayList<Handler>()
    private var window: WinDef.HWND? = null
    private var environment: Pointer? = null
    private var controller: Pointer? = null
    private var view: Pointer? = null
    private var failure: String? = null

    private fun handler(body: (Pointer?, Pointer?) -> Unit) = Handler(body).also { handlers += it }.pointer

    private fun Pointer.method(index: Int, vararg args: Any?): Int {
        val function = getPointer(0).getPointer(com.sun.jna.Native.POINTER_SIZE.toLong() * index)
        return Function.getFunction(function, Function.ALT_CONVENTION).invokeInt(arrayOf(this, *args))
    }

    fun run() {
        Ole32.INSTANCE.CoInitializeEx(null, Ole32.COINIT_APARTMENTTHREADED)
        try {
            open()
            val message = WinUser.MSG()
            while (User32.INSTANCE.GetMessage(message, null, 0, 0) > 0) {
                User32.INSTANCE.TranslateMessage(message)
                User32.INSTANCE.DispatchMessage(message)
            }
            failure?.let { throw Unavailable(it) }
        } finally {
            Ole32.INSTANCE.CoUninitialize()
        }
    }

    /** Safe to call from any thread. */
    fun close() {
        window?.let { User32.INSTANCE.PostMessage(it, WinUser.WM_CLOSE, WinDef.WPARAM(0), WinDef.LPARAM(0)) }
    }

    /** Runs [script] in the page and hands over its result as JSON. */
    fun evaluate(script: String, then: (String?) -> Unit) {
        view?.method(ExecuteScript, WString(script), handler { _, json -> then(json?.getWideString(0)) })
    }

    /** Cookies for [url], including the ones pages themselves can't see, as DevTools JSON. */
    fun cookies(url: String, then: (String?) -> Unit) {
        view?.method(CallDevTools, WString("Network.getCookies"), WString("""{"urls":["$url"]}"""), handler { _, json -> then(json?.getWideString(0)) })
    }

    private val procedure = WinUser.WindowProc { hwnd, message, wide, long ->
        when (message) {
            WinUser.WM_SIZE -> fit()
            WinUser.WM_CLOSE -> {
                controller?.method(ControllerClose)
                User32.INSTANCE.DestroyWindow(hwnd)
            }
            WinUser.WM_DESTROY -> User32.INSTANCE.PostQuitMessage(0)
            else -> return@WindowProc User32.INSTANCE.DefWindowProc(hwnd, message, wide, long)
        }
        WinDef.LRESULT(0)
    }

    private fun open() {
        val component = component() ?: throw Unavailable("WebView2 is not installed")
        val module = Kernel32.INSTANCE.GetModuleHandle(null)
        val name = "HyroWeb${System.nanoTime()}"
        val type = WinUser.WNDCLASSEX().apply {
            lpfnWndProc = procedure
            hInstance = module
            lpszClassName = name
        }
        User32.INSTANCE.RegisterClassEx(type)
        val scale = runCatching { Function.getFunction("user32", "GetDpiForSystem").invokeInt(emptyArray()) / 96f }.getOrDefault(1f)
        val width = (520 * scale).toInt()
        val height = (740 * scale).toInt().coerceAtMost(User32.INSTANCE.GetSystemMetrics(WinUser.SM_CYSCREEN) - 80)
        val hwnd = User32.INSTANCE.CreateWindowEx(
            0, name, title, WinUser.WS_OVERLAPPEDWINDOW,
            (User32.INSTANCE.GetSystemMetrics(WinUser.SM_CXSCREEN) - width) / 2,
            (User32.INSTANCE.GetSystemMetrics(WinUser.SM_CYSCREEN) - height) / 2,
            width, height, null, null, module, null,
        ) ?: throw Unavailable("Windows could not open the window")
        window = hwnd
        User32.INSTANCE.ShowWindow(hwnd, WinUser.SW_SHOW)
        User32.INSTANCE.SetForegroundWindow(hwnd)

        profile.mkdirs()
        // The same entry point Microsoft's own loader calls, so the loader doesn't have to be shipped.
        val started = NativeLibrary.getInstance(component.path).getFunction("CreateWebViewEnvironmentWithOptionsInternal").invokeInt(
            arrayOf(1, 0, WString(profile.path), null, handler { error, made -> if (check(error, made)) onEnvironment(hwnd, made!!) }),
        )
        if (started != 0) stop("WebView2 error ${Integer.toHexString(started)}")
    }

    private fun onEnvironment(hwnd: WinDef.HWND, made: Pointer) {
        made.method(AddRef)
        environment = made
        made.method(CreateController, hwnd, handler { error, control -> if (check(error, control)) onController(control!!) })
    }

    private fun onController(control: Pointer) {
        control.method(AddRef)
        controller = control
        val out = Memory(com.sun.jna.Native.POINTER_SIZE.toLong())
        control.method(GetView, out)
        val web = out.getPointer(0)
        view = web
        fit()
        web.method(OnNavigated, handler { _, _ -> address()?.let { onPage(it) } }, Memory(8))
        web.method(Navigate, WString(startUrl))
    }

    private fun address(): String? {
        val out = Memory(com.sun.jna.Native.POINTER_SIZE.toLong())
        if (view?.method(GetSource, out) != 0) return null
        val text = out.getPointer(0) ?: return null
        return text.getWideString(0).also { Ole32.INSTANCE.CoTaskMemFree(text) }
    }

    private fun fit() {
        val area = WinDef.RECT()
        User32.INSTANCE.GetClientRect(window ?: return, area)
        area.write()
        // 64-bit Windows passes this struct by reference.
        controller?.method(SetBounds, area.pointer)
    }

    private fun check(error: Pointer?, made: Pointer?): Boolean {
        if (made != null) return true
        stop("WebView2 error ${java.lang.Long.toHexString(Pointer.nativeValue(error))}")
        return false
    }

    private fun stop(reason: String) {
        failure = reason
        close()
    }

    companion object {
        // Positions in WebView2's published interface tables.
        private const val AddRef = 1
        private const val CreateController = 3
        private const val SetBounds = 6
        private const val ControllerClose = 24
        private const val GetView = 25
        private const val GetSource = 4
        private const val Navigate = 5
        private const val OnNavigated = 15
        private const val ExecuteScript = 29
        private const val CallDevTools = 36

        val supported: Boolean
            get() = System.getProperty("os.name").startsWith("Windows") && System.getProperty("os.arch") == "amd64"

        private fun component(): File? {
            val key = "Microsoft\\EdgeUpdate\\ClientState\\{F3017226-FE2A-4295-8BDF-00C3A9A7E4C5}"
            val places = listOf(
                WinReg.HKEY_LOCAL_MACHINE to "SOFTWARE\\WOW6432Node\\$key",
                WinReg.HKEY_LOCAL_MACHINE to "SOFTWARE\\$key",
                WinReg.HKEY_CURRENT_USER to "Software\\$key",
            )
            return places.firstNotNullOfOrNull { (root, path) ->
                runCatching { Advapi32Util.registryGetStringValue(root, path, "EBWebView") }.getOrNull()
                    ?.let { File(it, "EBWebView\\x64\\EmbeddedBrowserWebView.dll") }?.takeIf { it.exists() }
            }
        }
    }
}
