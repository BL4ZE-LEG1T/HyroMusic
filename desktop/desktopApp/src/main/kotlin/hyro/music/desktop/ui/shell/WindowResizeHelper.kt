package hyro.music.desktop.ui.shell

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.sun.jna.Function
import com.sun.jna.Native
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.ptr.IntByReference
import java.awt.Cursor
import java.awt.Dimension
import java.awt.Frame
import java.awt.Point
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.Window
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import javax.swing.SwingUtilities

object WindowResizeHelper {
    private const val BORDER_DRAG_THICKNESS = 6
    private const val MIN_WIDTH = 1024
    private const val MIN_HEIGHT = 640

    /**
     * Configures the undecorated window for native Windows snap, taskbar-aware maximizing,
     * and smooth edge/corner resizing.
     */
    fun attach(window: Window) {
        window.minimumSize = Dimension(MIN_WIDTH, MIN_HEIGHT)

        // 1. Configure taskbar insets so maximizing never covers the Windows taskbar
        updateMaximizedBounds(window)

        // 2. Enable Windows Snap via native WS_THICKFRAME if on Windows
        showFrame(window, true)

        // 3. Attach AWT Mouse Listeners for edge and corner resizing
        val resizer = EdgeResizer(window)
        window.addMouseListener(resizer)
        window.addMouseMotionListener(resizer)
    }

    fun updateMaximizedBounds(window: Window) {
        try {
            val gc = window.graphicsConfiguration ?: return
            val insets = Toolkit.getDefaultToolkit().getScreenInsets(gc)
            val bounds = gc.bounds
            val maxBounds = Rectangle(
                0,
                0,
                bounds.width - insets.left - insets.right,
                bounds.height - insets.top - insets.bottom
            )
            if (window is Frame) {
                window.maximizedBounds = maxBounds
            }
        } catch (_: Throwable) {}
    }

    /**
     * Windows draws a thin frame above the content of a window that can snap, light by default.
     * Painting it in the title bar's [color] makes it disappear. Needs Windows 11; older versions
     * ignore the colors and only use the dark mode flag.
     */
    fun colorFrame(window: Window, color: Color, dark: Boolean) {
        try {
            if (System.getProperty("os.name")?.lowercase()?.contains("win") != true) return
            val hwnd = Native.getWindowPointer(window) ?: return
            val argb = color.toArgb()
            val bgr = (argb and 0xFF shl 16) or (argb and 0xFF00) or (argb shr 16 and 0xFF)
            val setAttribute = Function.getFunction("dwmapi", "DwmSetWindowAttribute")
            val immersiveDarkMode = 20
            val borderColor = 34
            val captionColor = 35
            for ((attribute, value) in listOf(immersiveDarkMode to if (dark) 1 else 0, borderColor to bgr, captionColor to bgr)) {
                setAttribute.invokeInt(arrayOf<Any>(hwnd, attribute, IntByReference(value), 4))
            }
        } catch (_: Throwable) {
            // Only cosmetic.
        }
    }

    /**
     * The frame lets a window be resized and snapped, and it is see-through. A window that fills the
     * screen would show what is behind it along every edge, so it goes without until it is smaller again.
     */
    fun showFrame(window: Window, shown: Boolean) {
        try {
            val osName = System.getProperty("os.name")?.lowercase() ?: ""
            if (!osName.contains("win")) return

            val hwndPtr = Native.getWindowPointer(window) ?: return
            val hwnd = WinDef.HWND(hwndPtr)
            val user32 = User32.INSTANCE

            val gwlStyle = -16
            val wsThickFrame = 0x00040000
            val currentStyle = user32.GetWindowLong(hwnd, gwlStyle)
            val wanted = if (shown) currentStyle or wsThickFrame else currentStyle and wsThickFrame.inv()
            if (wanted == currentStyle) return
            user32.SetWindowLong(hwnd, gwlStyle, wanted)
            // Windows measures the frame again only when it is told that it changed.
            val sameSizePlaceAndOrder = WinUser.SWP_NOSIZE or WinUser.SWP_NOMOVE or WinUser.SWP_NOZORDER or WinUser.SWP_NOACTIVATE
            user32.SetWindowPos(hwnd, null, 0, 0, 0, 0, sameSizePlaceAndOrder or WinUser.SWP_FRAMECHANGED)
        } catch (_: Throwable) {
            // Graceful fallback if JNA native access is restricted
        }
    }

    private class EdgeResizer(private val window: Window) : MouseAdapter() {
        private var dragDirection: Int = 0
        private var startPoint: Point? = null
        private var startBounds: Rectangle? = null

        companion object {
            private const val NONE = 0
            private const val LEFT = 1
            private const val RIGHT = 2
            private const val TOP = 4
            private const val BOTTOM = 8
            private const val TOP_LEFT = TOP or LEFT
            private const val TOP_RIGHT = TOP or RIGHT
            private const val BOTTOM_LEFT = BOTTOM or LEFT
            private const val BOTTOM_RIGHT = BOTTOM or RIGHT
        }

        private fun getDirection(p: Point): Int {
            if (window is Frame && window.extendedState == Frame.MAXIMIZED_BOTH) return NONE

            val w = window.width
            val h = window.height
            val b = BORDER_DRAG_THICKNESS

            var dir = NONE
            if (p.x in 0..b) dir = dir or LEFT
            else if (p.x in (w - b)..w) dir = dir or RIGHT

            if (p.y in 0..b) dir = dir or TOP
            else if (p.y in (h - b)..h) dir = dir or BOTTOM

            return dir
        }

        private fun cursorForDirection(dir: Int): Cursor = when (dir) {
            LEFT -> Cursor.getPredefinedCursor(Cursor.W_RESIZE_CURSOR)
            RIGHT -> Cursor.getPredefinedCursor(Cursor.E_RESIZE_CURSOR)
            TOP -> Cursor.getPredefinedCursor(Cursor.N_RESIZE_CURSOR)
            BOTTOM -> Cursor.getPredefinedCursor(Cursor.S_RESIZE_CURSOR)
            TOP_LEFT -> Cursor.getPredefinedCursor(Cursor.NW_RESIZE_CURSOR)
            TOP_RIGHT -> Cursor.getPredefinedCursor(Cursor.NE_RESIZE_CURSOR)
            BOTTOM_LEFT -> Cursor.getPredefinedCursor(Cursor.SW_RESIZE_CURSOR)
            BOTTOM_RIGHT -> Cursor.getPredefinedCursor(Cursor.SE_RESIZE_CURSOR)
            else -> Cursor.getDefaultCursor()
        }

        override fun mouseMoved(e: MouseEvent) {
            val dir = getDirection(e.point)
            window.cursor = cursorForDirection(dir)
        }

        override fun mousePressed(e: MouseEvent) {
            if (!SwingUtilities.isLeftMouseButton(e)) return
            val dir = getDirection(e.point)
            if (dir != NONE) {
                dragDirection = dir
                startPoint = e.locationOnScreen
                startBounds = window.bounds
            }
        }

        override fun mouseReleased(e: MouseEvent) {
            dragDirection = NONE
            startPoint = null
            startBounds = null
            window.cursor = Cursor.getDefaultCursor()
        }

        override fun mouseDragged(e: MouseEvent) {
            if (dragDirection == NONE) return
            val sp = startPoint ?: return
            val sb = startBounds ?: return

            val current = e.locationOnScreen
            val dx = current.x - sp.x
            val dy = current.y - sp.y

            var newX = sb.x
            var newY = sb.y
            var newW = sb.width
            var newH = sb.height

            if ((dragDirection and LEFT) != 0) {
                val proposedW = sb.width - dx
                if (proposedW >= MIN_WIDTH) {
                    newX = sb.x + dx
                    newW = proposedW
                }
            } else if ((dragDirection and RIGHT) != 0) {
                newW = (sb.width + dx).coerceAtLeast(MIN_WIDTH)
            }

            if ((dragDirection and TOP) != 0) {
                val proposedH = sb.height - dy
                if (proposedH >= MIN_HEIGHT) {
                    newY = sb.y + dy
                    newH = proposedH
                }
            } else if ((dragDirection and BOTTOM) != 0) {
                newH = (sb.height + dy).coerceAtLeast(MIN_HEIGHT)
            }

            window.setBounds(newX, newY, newW, newH)
            window.revalidate()
        }
    }
}

