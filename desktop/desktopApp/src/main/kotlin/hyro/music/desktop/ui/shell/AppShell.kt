@file:OptIn(ExperimentalComposeUiApi::class)

package hyro.music.desktop.ui.shell

import hyro.music.desktop.ui.screens.TogetherScreen
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowScope
import androidx.compose.ui.window.WindowState
import hyro.music.desktop.theme.HyroMotion
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.theme.Space
import hyro.music.desktop.ui.AppState
import hyro.music.desktop.ui.Edges
import hyro.music.desktop.ui.LocalApp
import hyro.music.desktop.ui.LocalWindowEdges
import hyro.music.desktop.ui.Route
import hyro.music.desktop.ui.components.GlowEngine
import hyro.music.desktop.ui.components.GlowImage
import hyro.music.desktop.ui.components.LocalGlow
import hyro.music.desktop.ui.components.PageMargin
import hyro.music.desktop.ui.components.SharedGlow
import hyro.music.desktop.ui.video.FullVideo
import hyro.music.desktop.ui.screens.AlbumScreen
import hyro.music.desktop.ui.screens.AlbumsScreen
import hyro.music.desktop.ui.screens.ArtistScreen
import hyro.music.desktop.ui.screens.ArtistsScreen
import hyro.music.desktop.ui.screens.DownloadedListScreen
import hyro.music.desktop.ui.screens.DownloadedScreen
import hyro.music.desktop.ui.screens.HistoryScreen
import hyro.music.desktop.ui.screens.HomeScreen
import hyro.music.desktop.ui.screens.ItemsScreen
import hyro.music.desktop.ui.screens.LikedScreen
import hyro.music.desktop.ui.screens.LocalPlaylistScreen
import hyro.music.desktop.ui.screens.MoodScreen
import hyro.music.desktop.ui.screens.NewScreen
import hyro.music.desktop.ui.screens.PlaylistScreen
import hyro.music.desktop.ui.screens.PlaylistsScreen
import hyro.music.desktop.ui.screens.RadioScreen
import hyro.music.desktop.ui.screens.RecentlyAddedScreen
import hyro.music.desktop.ui.screens.SearchScreen
import hyro.music.desktop.ui.screens.SettingsScreen
import hyro.music.desktop.ui.screens.SongsScreen

/** Below this the window is too narrow for a labelled sidebar. */
private val RoomForLabels = 900.dp

/** The whole window: pages run edge to edge, and everything else floats above them. */
@Composable
fun WindowScope.HyroApp(app: AppState, window: WindowState, onClose: () -> Unit) {
    val systemReduced = remember { HyroMotion.systemPrefersReduced() }
    val settings = app.store.settings
    HyroTheme(settings.theme, settings.reduceMotion ?: systemReduced) {
        val c = HyroTheme.colors
        var miniArt by remember { mutableStateOf<LayoutCoordinates?>(null) }
        val lastArt = remember { arrayOf(Rect.Zero) }
        val composeWindow = this.window as? ComposeWindow
        LaunchedEffect(Unit) {
            // Known only once the first frame has been drawn.
            withFrameNanos {}
            app.glass.noGpu = composeWindow?.renderApi?.name?.startsWith("SOFTWARE") == true
        }
        BoxWithConstraints(Modifier.fillMaxSize().background(c.base).mouseNavigation(app)) {
            val windowWidth = maxWidth
            // Back from the phone, perhaps with something new in the account.
            val focused = LocalWindowInfo.current.isWindowFocused
            LaunchedEffect(focused) {
                if (focused) {
                    app.sync.refresh()
                    app.linked?.onFocus()
                }
            }
            val narrow = maxWidth <= 1200.dp
            SideEffect { app.isNarrow = narrow }
            val glass = app.showsGlass
            val sidebar = if (maxWidth < RoomForLabels) IconsOnly else sidebarWidth(app.sidebarDrag ?: settings.sidebarWidth)
            val panel = if (maxWidth >= 1900.dp) 400.dp else 340.dp
            val sides = Edges(Space.sm + sidebar.dp, if (app.panelOpen && !narrow) panel + Space.sm else 0.dp)
            val glow = remember { SharedGlow() }
            CompositionLocalProvider(LocalApp provides app, LocalWindowEdges provides sides, LocalGlow provides glow) {
                GlowEngine(glow, window)
                Box(Modifier.fillMaxSize().unless { app.videoCovers }) {
                    Box(Modifier.fillMaxSize().unless { app.nowPlayingCovers }) {
                        PageGlow(app)
                        AlbumWash(app)
                        key(app.account.generation) { Pages(app) }
                        TopBar(window, sides.start + PageMargin, sides.end)
                        Panel(app.panelOpen, Modifier.align(Alignment.TopEnd).padding(end = Space.sm, top = 44.dp, bottom = Space.sm).width(panel))
                        Sidebar(window, sidebar, glass, Modifier.padding(start = Space.sm, top = Space.sm, bottom = Space.sm))
                        PlayerPill(windowWidth, sides, glass) { miniArt = it }
                    }
                    NowPlaying(window) {
                        // The small cover is gone while Now Playing is open, so remember where it was.
                        miniArt?.takeIf { it.isAttached }?.let { lastArt[0] = it.boundsInRoot() }
                        lastArt[0]
                    }
                    WindowButtons(window, onClose, Modifier.align(Alignment.TopEnd))
                }
                FillScreen(window, app.videoFull && app.player.current != null)
                FullVideo()
                Overlays()
            }
        }
    }
}

/** Skips drawing while something opaque is in front, above all the glass, which would blur unseen pages. */
private fun Modifier.unless(covered: () -> Boolean) = drawWithContent { if (!covered()) drawContent() }

/**
 * The current song's glow behind every page. It stays put while pages scroll over it, and melts
 * into the page color lower down. Fine steps and dithering keep that fade free of bands.
 */
@Composable
private fun PageGlow(app: AppState) {
    // Large pictures are the slowest thing to draw without a graphics card.
    if (app.glass.noGpu) return
    val c = HyroTheme.colors
    val shown = animateFloatAsState(if (app.pillShown) 1f else 0f, tween(if (HyroTheme.motion.reduced) 0 else 600))
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = shown.value }.drawWithCache {
            val base = c.base.toArgb()
            fun ink(alpha: Float) = (base and 0xFFFFFF) or ((alpha * 255).toInt() shl 24)
            val melt = org.jetbrains.skia.Paint().apply {
                isDither = true
                shader = org.jetbrains.skia.Shader.makeLinearGradient(
                    0f, 0f, 0f, size.height,
                    intArrayOf(ink(PageGlowTop), ink(0.42f), ink(0.66f), ink(0.86f), ink(1f)), floatArrayOf(0f, 0.22f, 0.45f, 0.68f, 0.9f),
                )
            }
            val all = org.jetbrains.skia.Rect.makeWH(size.width, size.height)
            onDrawWithContent {
                drawContent()
                drawContext.canvas.nativeCanvas.drawRect(all, melt)
            }
        },
    ) { GlowImage(Modifier.fillMaxSize()) }
}

/** How much of the page color covers the glow at the very top. */
private const val PageGlowTop = 0.3f

@Composable
private fun Panel(open: Boolean, modifier: Modifier) {
    val motion = HyroTheme.motion
    AnimatedVisibility(
        open, modifier.fillMaxHeight(),
        // Slides only: inside a fading layer the glass would have nothing behind it to blur.
        enter = slideInHorizontally(motion.base()) { it + it / 8 },
        exit = slideOutHorizontally(motion.fast()) { it + it / 8 },
    ) { SidePanel(Modifier.fillMaxSize()) }
}

/** Page changes fade and rise a little. Each page keeps its scroll position for going back. */
@Composable
private fun Pages(app: AppState) {
    val motion = HyroTheme.motion
    val saved = rememberSaveableStateHolder()
    val entry = app.nav.current
    val known = remember { HashSet<Int>() }
    LaunchedEffect(entry) {
        known += entry.uid
        val alive = app.nav.uids
        known.filter { it !in alive }.forEach { saved.removeState(it); known -= it }
    }
    AnimatedContent(
        entry, Modifier.fillMaxSize(), contentKey = { it.uid },
        transitionSpec = {
            fadeIn(motion.base()) + slideInVertically(motion.base()) { it / 60 } togetherWith fadeOut(motion.fast())
        },
    ) { (uid, route) ->
        saved.SaveableStateProvider(uid) {
            when (route) {
                Route.Home -> HomeScreen()
                Route.Search -> SearchScreen()
                Route.Library -> RecentlyAddedScreen()
                Route.Playlists -> PlaylistsScreen()
                Route.New -> NewScreen()
                Route.Radio -> RadioScreen()
                Route.Artists -> ArtistsScreen()
                Route.Albums -> AlbumsScreen()
                Route.Songs -> SongsScreen()
                Route.Downloaded -> DownloadedScreen()
                is Route.DownloadedList -> DownloadedListScreen(route.id)
                Route.Settings -> SettingsScreen()
                Route.Together -> TogetherScreen()
                Route.Liked -> LikedScreen()
                Route.History -> HistoryScreen()
                is Route.Album -> AlbumScreen(route.id)
                is Route.Artist -> ArtistScreen(route.id)
                is Route.Playlist -> PlaylistScreen(route.id)
                is Route.LocalPlaylist -> LocalPlaylistScreen(route.id)
                is Route.Items -> ItemsScreen(route.section)
                is Route.MoodPage -> MoodScreen(route.mood)
            }
        }
    }
}

/** Side buttons on the mouse go back and forward, and clicking anywhere leaves the search field. */
@Composable
private fun Modifier.mouseNavigation(app: AppState): Modifier {
    val focus = LocalFocusManager.current
    return onPointerEvent(PointerEventType.Press, PointerEventPass.Initial) { event ->
        when (event.button) {
            PointerButton.Back -> { app.expanded = false; app.nav.back() }
            PointerButton.Forward -> app.nav.forward()
            else -> {
                val inField = app.searchField?.takeIf { it.isAttached }?.boundsInRoot()?.contains(event.changes.first().position) == true
                if ((app.typing && !inField && app.dialog == null) || app.arrowsTaken) focus.clearFocus()
            }
        }
    }
}
