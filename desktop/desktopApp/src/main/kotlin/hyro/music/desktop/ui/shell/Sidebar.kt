package hyro.music.desktop.ui.shell

import hyro.music.desktop.ui.pickCover
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowScope
import androidx.compose.ui.window.WindowState
import hyro.music.desktop.data.Kind
import hyro.music.desktop.data.LocalPlaylist
import hyro.music.desktop.data.songCount
import hyro.music.desktop.theme.Corner
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.theme.LocalHyroColors
import hyro.music.desktop.theme.Space
import hyro.music.desktop.theme.onGlass
import hyro.music.desktop.ui.AppState
import hyro.music.desktop.ui.Dialog
import hyro.music.desktop.ui.LocalApp
import hyro.music.desktop.ui.MenuEntry
import hyro.music.desktop.ui.OpenMenu
import hyro.music.desktop.ui.Route
import hyro.music.desktop.ui.downloadMenu
import hyro.music.desktop.ui.components.Art
import hyro.music.desktop.ui.components.Glyph
import hyro.music.desktop.ui.components.HyroIcons
import hyro.music.desktop.ui.components.Tooltip
import hyro.music.desktop.ui.components.contextMenu
import hyro.music.desktop.ui.components.frostedPanel
import hyro.music.desktop.ui.components.pressScale
import hyro.music.desktop.ui.components.tap
import kotlin.math.roundToInt
import java.awt.Cursor

const val IconsOnly = 72
private const val MinWidth = 188
private const val MaxWidth = 360

/** Dragged under 150 the sidebar snaps to icons; between that and the minimum it stays readable. */
fun sidebarWidth(requested: Int): Int = if (requested < 150) IconsOnly else requested.coerceIn(MinWidth, MaxWidth)

private val RowHeight = 36.dp

fun AppState.localPlaylistMenu(playlist: LocalPlaylist): List<MenuEntry?> = listOf(
    MenuEntry("Play", HyroIcons.Play) { player.play(playlist.tracks) },
    MenuEntry("Shuffle", HyroIcons.Shuffle) { player.playShuffled(playlist.tracks) },
    MenuEntry("Add to queue", HyroIcons.Plus) {
        if (playlist.tracks.isNotEmpty()) {
            player.addToQueue(playlist.tracks)
            say("Added ${songCount(playlist.tracks.size)} to queue")
        }
    },
    null,
) + downloadMenu(playlist.name, playlist.tracks) + listOf(
    MenuEntry("Rename", HyroIcons.Edit) { dialog = Dialog.Rename(playlist.id, playlist.name) },
    MenuEntry(if (playlist.cover == null) "Add a picture" else "Change picture", HyroIcons.Picture) { pickCover(playlist.id) },
) + listOfNotNull(
    MenuEntry("Remove picture", HyroIcons.Close) { store.setCover(playlist.id, null) }.takeIf { playlist.cover != null },
    MenuEntry("Delete", HyroIcons.Trash) { dialog = Dialog.Delete(playlist.id, playlist.name, sync.active && playlist.remoteId != null) },
)

/** The floating glass sidebar. [width] is in dp; at [IconsOnly] the labels hide. */
@Composable
fun WindowScope.Sidebar(window: WindowState, width: Int, glass: Boolean, modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val c = HyroTheme.colors.onGlass()
    val settings = app.store.settings
    val library = app.store.library
    val compact = width == IconsOnly
    val density = LocalDensity.current
    Box(modifier.fillMaxHeight()) {
        CompositionLocalProvider(LocalHyroColors provides c, LocalContentColor provides c.textPrimary) {
            Column(
                // A layer of its own, so scrolling pages don't redraw the rows.
                Modifier.width(width.dp).fillMaxHeight().graphicsLayer {}.frostedPanel(glass, HyroTheme.colors, Corner.panelRadius, flat = if (c.isDark) Color(0xFF202021) else Color(0xFFF7F7F9))
                    // Clicks and wheel turns here never reach the covers underneath.
                    .pointerInput(Unit) { detectTapGestures {} }.clip(Corner.panel).padding(Space.sm),
            ) {
                DragSpace(window, Modifier.fillMaxWidth().height(44.dp)) { Brand(compact) }
                Link(app, Route.Search, "Search", HyroIcons.Search, compact)
                Link(app, Route.Home, "Home", HyroIcons.Home, compact)
                Link(app, Route.New, "New", HyroIcons.New, compact)
                Link(app, Route.Radio, "Radio", HyroIcons.Radio, compact)
                if (app.together?.available == true) Link(app, Route.Together, "Listen together", HyroIcons.Together, compact, badge = { BetaBadge() })
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    Fold("Library", settings.libraryFolded, compact, { app.store.updateSettings { it.copy(libraryFolded = !it.libraryFolded) } }) {
                        Link(app, Route.Library, "Recently added", HyroIcons.Clock, compact)
                        Link(app, Route.Artists, "Artists", HyroIcons.Person, compact)
                        Link(app, Route.Albums, "Albums", HyroIcons.Album, compact)
                        Link(app, Route.Songs, "Songs", HyroIcons.Note, compact)
                        Link(app, Route.Downloaded, "Downloaded", HyroIcons.Download, compact)
                    }
                    Fold("Playlists", settings.playlistsFolded, compact, { app.store.updateSettings { it.copy(playlistsFolded = !it.playlistsFolded) } }) {
                        Entry("New playlist", false, compact, { Glyph(HyroIcons.Plus, c.textPrimary) }) { app.dialog = Dialog.NewPlaylist() }
                        Link(app, Route.Playlists, "All playlists", HyroIcons.Playlist, compact)
                        Link(app, Route.Liked, "Liked songs", HyroIcons.Heart, compact) {
                            listOf(
                                MenuEntry("Play", HyroIcons.Play) { app.player.play(library.liked) },
                                MenuEntry("Shuffle", HyroIcons.Shuffle) { app.player.playShuffled(library.liked) },
                            )
                        }
                        library.playlists.forEach { p ->
                            val target = Route.LocalPlaylist(p.id)
                            key(p.id) {
                                Entry(p.name, app.nav.current.route == target, compact, { Thumb(app.store.coverOf(p) ?: p.tracks.firstOrNull()?.thumb) }, { app.localPlaylistMenu(p) }) { app.go(target) }
                            }
                        }
                        library.saved.filter { it.kind == Kind.PLAYLIST }.forEach { p ->
                            key(p.id) {
                                Entry(p.title, app.nav.current.route == Route.Playlist(p.id), compact, { Thumb(p.thumb) }, { app.menuFor(p) }) { app.open(p) }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(Space.s))
                Link(app, Route.Settings, "Settings", HyroIcons.Settings, compact)
                if (app.account.supported) AccountRow(app, compact)
            }
        }
        ResizeGrip(
            Modifier.align(Alignment.CenterEnd),
            onDrag = { px -> app.sidebarDrag = ((app.sidebarDrag ?: width) + (px / density.density).roundToInt()).coerceIn(60, MaxWidth + 40) },
            onDone = {
                val settled = sidebarWidth(app.sidebarDrag ?: width)
                app.store.updateSettings { it.copy(sidebarWidth = settled) }
                app.sidebarDrag = null
            },
            onStep = { direction ->
                // From icons-only, the next step up is the narrowest labelled width.
                val next = when {
                    compact && direction > 0 -> MinWidth
                    !compact && direction < 0 && width == MinWidth -> IconsOnly
                    else -> (width + direction * 16).coerceIn(IconsOnly, MaxWidth)
                }
                app.store.updateSettings { it.copy(sidebarWidth = next) }
            },
        )
    }
}

/** Picture and name of whoever is signed in, or the way to sign in. */
@Composable
private fun AccountRow(app: AppState, compact: Boolean) {
    val c = HyroTheme.colors
    val account = app.account
    val profile = account.profile
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val at = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val (title, note) = when {
        account.signingIn -> "Signing in" to "Click to cancel"
        profile == null -> "Sign in" to "Use your Google account"
        account.expired -> profile.name to "Sign in again"
        app.sync.running && app.sync.lastSync == null -> profile.name to "Syncing your library"
        else -> profile.name to profile.email
    }
    val click = {
        when {
            account.signingIn -> account.cancelSignIn()
            profile == null || account.expired -> account.signIn()
            else -> at[0]?.takeIf { it.isAttached }?.let {
                app.menu = OpenMenu(
                    it.localToRoot(Offset.Zero),
                    listOf(
                        MenuEntry("Account settings", HyroIcons.Settings) { app.go(Route.Settings) },
                        MenuEntry("Sign out", HyroIcons.Close) { app.dialog = Dialog.SignOut },
                    ),
                )
            } ?: Unit
        }
    }
    Tooltip(title.takeIf { compact }) {
        Row(
            Modifier.fillMaxWidth().height(52.dp).onPlaced { at[0] = it }.pressScale(source).clip(Corner.control)
                .background(if (hovered) c.hover else Color.Transparent)
                .tap(source, Corner.control, if (profile == null || account.signingIn) title else "Account: ${profile.name}", onClick = click)
                .padding(horizontal = if (compact) 0.dp else Space.s),
            if (compact) Arrangement.Center else Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
        ) {
            Box(Modifier.size(32.dp).background(c.fill, Corner.round), Alignment.Center) {
                when {
                    account.signingIn -> CircularProgressIndicator(Modifier.size(16.dp), color = c.textPrimary, strokeWidth = 2.dp)
                    profile?.avatar != null -> Art(profile.avatar, 120, Modifier.size(32.dp), Corner.round, HyroIcons.Person)
                    else -> Glyph(HyroIcons.Person, c.textPrimary, 18.dp)
                }
            }
            if (!compact) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = HyroTheme.type.headline, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (note != null) Text(note, style = HyroTheme.type.caption, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun Brand(compact: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(start = if (compact) 11.dp else 7.dp, top = 3.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
    ) {
        HyroLogo?.let { Image(it, null, Modifier.size(26.dp).clip(Corner.small), filterQuality = FilterQuality.Medium) }
        if (!compact) Text("Hyro Music", style = HyroTheme.type.headline, maxLines = 1, softWrap = false)
    }
}

/** A titled group that folds away. With icons only there is no room for the title, so a gap separates the groups. */
@Composable
private fun Fold(title: String, folded: Boolean, compact: Boolean, onToggle: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    if (compact) return Column(Modifier.padding(top = Space.m)) { content() }
    val c = HyroTheme.colors
    val motion = HyroTheme.motion
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val turn = animateFloatAsState(if (folded) 0f else 90f, motion.base())
    Row(
        Modifier.padding(top = Space.sm).fillMaxWidth().clip(Corner.small)
            .tap(source, Corner.small, if (folded) "Show $title" else "Hide $title", onClick = onToggle).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val ink = if (hovered) c.textPrimary else c.textSecondary.copy(alpha = 0.72f)
        Text(title, Modifier.weight(1f), ink, style = HyroTheme.type.footnote)
        Glyph(HyroIcons.Forward, ink, 14.dp, Modifier.graphicsLayer { rotationZ = turn.value })
    }
    AnimatedVisibility(!folded, enter = expandVertically(motion.base()) + fadeIn(motion.base()), exit = shrinkVertically(motion.base()) + fadeOut(motion.fast())) {
        Column { content() }
    }
}

@Composable
private fun Link(
    app: AppState, route: Route, label: String, icon: ImageVector, compact: Boolean, menu: (() -> List<MenuEntry?>)? = null,
    badge: (@Composable () -> Unit)? = null,
) = Entry(label, app.nav.current.route == route, compact, { Glyph(icon, HyroTheme.colors.textPrimary) }, menu, badge) { app.go(route) }

@Composable
private fun Thumb(url: String?) = Art(url, 120, Modifier.size(24.dp), Corner.tiny, HyroIcons.Playlist)

@Composable
private fun Entry(
    label: String, selected: Boolean, compact: Boolean, icon: @Composable () -> Unit, menu: (() -> List<MenuEntry?>)? = null,
    badge: (@Composable () -> Unit)? = null, onClick: () -> Unit,
) {
    val c = HyroTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val lit by animateFloatAsState(if (selected) 1f else 0f, HyroTheme.motion.fast())
    Tooltip(label.takeIf { compact }) {
        Row(
            Modifier.fillMaxWidth().height(RowHeight).then(if (menu != null) Modifier.contextMenu(menu) else Modifier).pressScale(source)
                .clip(Corner.control).background(if (hovered && !selected) c.hover else c.fill.copy(alpha = c.fill.alpha * lit))
                .semantics { this.selected = selected }
                .tap(source, Corner.control, label, onClick = onClick).padding(horizontal = if (compact) 0.dp else 10.dp),
            if (compact) Arrangement.Center else Arrangement.spacedBy(Space.sm), Alignment.CenterVertically,
        ) {
            Box(Modifier.size(24.dp), Alignment.Center) { icon() }
            if (!compact) {
                Text(
                    label, Modifier.weight(1f, fill = false), style = if (selected) HyroTheme.type.headline else HyroTheme.type.nav,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                badge?.invoke()
            }
        }
    }
}

@Composable
private fun ResizeGrip(modifier: Modifier, onDrag: (Float) -> Unit, onDone: () -> Unit, onStep: (Int) -> Unit) {
    val app = LocalApp.current
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val dragged by source.collectIsDraggedAsState()
    val focused by source.collectIsFocusedAsState()
    val visible by animateFloatAsState(if (hovered || dragged || focused) 1f else 0f, HyroTheme.motion.fast())
    Box(
        modifier.offset(x = 4.dp).width(8.dp).fillMaxHeight()
            .semantics { contentDescription = "Resize sidebar" }
            .pointerHoverIcon(PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR)))
            .hoverable(source)
            .onFocusChanged { app.arrowsTaken = it.isFocused }
            .onKeyEvent {
                val step = when (it.key) {
                    Key.DirectionLeft -> -1
                    Key.DirectionRight -> 1
                    else -> return@onKeyEvent false
                }
                if (it.type == KeyEventType.KeyDown) onStep(step)
                true
            }
            .focusable(interactionSource = source)
            .draggable(rememberDraggableState(onDrag), Orientation.Horizontal, interactionSource = source, onDragStopped = { onDone() }),
        Alignment.Center,
    ) {
        Box(Modifier.width(2.dp).fillMaxSize().graphicsLayer { alpha = visible }.background(HyroTheme.colors.textPrimary))
    }
}
