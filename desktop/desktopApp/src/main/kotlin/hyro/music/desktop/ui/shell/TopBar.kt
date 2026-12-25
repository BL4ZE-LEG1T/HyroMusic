package hyro.music.desktop.ui.shell

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowScope
import androidx.compose.ui.window.WindowState
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.theme.Space
import hyro.music.desktop.ui.AppState
import hyro.music.desktop.ui.LocalApp
import hyro.music.desktop.ui.Route
import hyro.music.desktop.ui.components.CircleBtn
import hyro.music.desktop.ui.components.Glyph
import hyro.music.desktop.ui.components.HyroIcons
import hyro.music.desktop.ui.components.frostedBar
import hyro.music.desktop.ui.components.tap
import org.jetbrains.skia.Image as SkiaImage

val TopBarHeight = 60.dp
private val WindowButtonWidth = 46.dp

val HyroLogo: ImageBitmap? by lazy {
    AppState::class.java.getResourceAsStream("/hyro_logo.png")
        ?.use { SkiaImage.makeFromEncoded(it.readBytes()).toComposeImageBitmap() }
}

private fun WindowState.toggleMaximize() {
    placement = if (placement == WindowPlacement.Maximized) WindowPlacement.Floating else WindowPlacement.Maximized
}

/** Empty space that moves the window when dragged and maximizes it on double-click. */
@Composable
fun WindowScope.DragSpace(window: WindowState, modifier: Modifier, content: @Composable () -> Unit = {}) {
    WindowDraggableArea(modifier.pointerInput(window) { detectTapGestures(onDoubleTap = { window.toggleMaximize() }) }, content)
}

/** Floats over the page: a round back button, and the page name once its large title has scrolled away. */
@Composable
fun WindowScope.TopBar(window: WindowState, start: Dp, end: Dp) {
    val app = LocalApp.current
    val c = HyroTheme.colors
    val motion = HyroTheme.motion
    val shade = animateFloatAsState(if (app.page.scrolled) 1f else 0f, motion.fast())
    val name = animateFloatAsState(if (app.page.titleGone) 1f else 0f, motion.base())
    Box(Modifier.fillMaxWidth().height(TopBarHeight)) {
        // Gradients are slow to draw without a graphics card, so the shade is plain there.
        if (app.glass.noGpu) Box(Modifier.fillMaxWidth().graphicsLayer { alpha = shade.value }.height(TopBarHeight).background(c.base))
        // Search blurs what passes under its own, taller header.
        else if (app.nav.current.route != Route.Search) Box(
            Modifier.fillMaxWidth().height(TopBarHeight + 18.dp).frostedBar(app.showsGlass, c, 18.dp) { shade.value },
        )
        DragSpace(window, Modifier.fillMaxSize())
        Text(
            app.page.name,
            Modifier.align(Alignment.Center).padding(start = start + 60.dp, end = end + WindowButtonWidth * 3).graphicsLayer {
                alpha = name.value
                translationY = (1f - name.value) * 8.dp.toPx()
            },
            style = HyroTheme.type.headline, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        CircleBtn(
            HyroIcons.Back, "Back", { app.nav.back() }, Modifier.align(Alignment.CenterStart).padding(start = start, top = 10.dp),
            enabled = app.nav.canGoBack, shortcut = "Alt + Left",
        )
        Row(
            Modifier.align(Alignment.CenterEnd).padding(end = max(end + Space.s, WindowButtonWidth * 3 + Space.s), top = 10.dp),
            Arrangement.spacedBy(Space.s),
        ) { app.page.actions(this) }
    }
}

@Composable
fun WindowButtons(window: WindowState, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier) {
        WindowButton(HyroIcons.Minimize, "Minimize") { window.isMinimized = true }
        val maximized = window.placement == WindowPlacement.Maximized
        WindowButton(if (maximized) HyroIcons.Restore else HyroIcons.Maximize, if (maximized) "Restore" else "Maximize") { window.toggleMaximize() }
        WindowButton(HyroIcons.Close, "Close", isClose = true, onClick = onClose)
    }
}

@Composable
private fun WindowButton(icon: ImageVector, label: String, isClose: Boolean = false, onClick: () -> Unit) {
    val c = HyroTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    Box(
        Modifier.size(WindowButtonWidth, 36.dp).background(if (!hovered) Color.Transparent else if (isClose) c.danger else c.hover)
            .tap(source, RectangleShape, label, onClick = onClick),
        Alignment.Center,
    ) { Glyph(icon, if (hovered && isClose) Color.White else c.textSecondary, 15.dp) }
}
