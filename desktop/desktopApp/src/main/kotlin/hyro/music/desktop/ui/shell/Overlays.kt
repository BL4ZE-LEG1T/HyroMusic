@file:OptIn(ExperimentalComposeUiApi::class)

package hyro.music.desktop.ui.shell

import hyro.music.desktop.ui.CropPicture
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import hyro.music.desktop.account.Handoff
import hyro.music.desktop.data.Track
import hyro.music.desktop.data.formatTime
import hyro.music.desktop.data.songCount
import hyro.music.desktop.theme.Corner
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.theme.LocalHyroColors
import hyro.music.desktop.theme.onGlass
import hyro.music.desktop.ui.AppState
import hyro.music.desktop.ui.Dialog
import hyro.music.desktop.ui.LocalApp
import hyro.music.desktop.ui.MenuEntry
import hyro.music.desktop.ui.OpenMenu
import hyro.music.desktop.ui.Route
import hyro.music.desktop.ui.components.Art
import hyro.music.desktop.ui.components.Glyph
import hyro.music.desktop.ui.components.HyroIcons
import hyro.music.desktop.ui.components.TextBtn
import hyro.music.desktop.ui.components.TextInput
import hyro.music.desktop.ui.components.frostedPanel
import hyro.music.desktop.ui.components.tap
import hyro.music.desktop.ui.lyrics.ShareLyrics
import hyro.music.desktop.ui.video.FindVideo
import kotlinx.coroutines.launch

/** Presses that the menu or dialog in front has not already taken. */
private fun Modifier.onPressOutside(action: () -> Unit) = onPointerEvent(PointerEventType.Press) { event ->
    if (event.changes.none { it.isConsumed }) action()
    event.changes.forEach { it.consume() }
}

/** Menu, dialogs and short messages, drawn above everything else. */
@Composable
fun Overlays() {
    val app = LocalApp.current
    app.menu?.let { key(it) { Menu(app, it) } }
    app.dialog?.let { key(it) { DialogHost({ app.dialog = null }, when (it) { is Dialog.ShareLyrics -> 720.dp; is Dialog.FindVideo -> 580.dp; Dialog.Update -> 460.dp; else -> 400.dp }) { DialogContent(app, it) } } }
    app.account.error?.let { problem ->
        key(problem) {
            DialogHost(app.account::clearError) {
                val signedIn = app.account.profile != null && !app.account.expired
                Text(if (signedIn) "Session not saved" else "Couldn't sign in", style = HyroTheme.type.title)
                Text(problem, style = HyroTheme.type.body, color = HyroTheme.colors.textSecondary)
                Buttons {
                    TextBtn("Close", app.account::clearError, primary = signedIn)
                    if (!signedIn) TextBtn("Try again", app.account::signIn, primary = true)
                }
            }
        }
    }
    ContinueHost(app)
    ToastHost(app)
}

@Composable
private fun Menu(app: AppState, menu: OpenMenu) {
    val c = HyroTheme.colors
    val motion = HyroTheme.motion
    val focus = LocalFocusManager.current
    val first = remember { FocusRequester() }
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        first.requestFocus()
        appear.animateTo(1f, motion.fast())
    }
    Box(Modifier.fillMaxSize().onPressOutside { app.menu = null }) {
        OnGlass(app) { Column(
            Modifier
                .layout { measurable, constraints ->
                    val box = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                    val edge = 8.dp.roundToPx()
                    // Stays inside the window, whichever corner was clicked.
                    val x = menu.at.x.toInt().coerceIn(edge, (constraints.maxWidth - box.width - edge).coerceAtLeast(edge))
                    val y = menu.at.y.toInt().coerceIn(edge, (constraints.maxHeight - box.height - edge).coerceAtLeast(edge))
                    layout(constraints.maxWidth, constraints.maxHeight) { box.place(x, y) }
                }
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = 0.96f + 0.04f * appear.value
                    scaleY = scaleX
                }
                .frostedPanel(app.showsGlass, c, Corner.popupRadius)
                // The glass is there at once and only what is on it fades. Glass that fades has nothing to blur.
                .graphicsLayer { alpha = appear.value }
                .onPointerEvent(PointerEventType.Press) { it.changes.forEach { change -> change.consume() } }
                .onPreviewKeyEvent {
                    if (it.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (it.key) {
                        Key.DirectionDown -> focus.moveFocus(FocusDirection.Next)
                        Key.DirectionUp -> focus.moveFocus(FocusDirection.Previous)
                        else -> return@onPreviewKeyEvent false
                    }
                    true
                }
                .width(224.dp).padding(5.dp),
        ) {
            val firstEnabled = menu.entries.indexOfFirst { it?.enabled == true }
            menu.entries.forEachIndexed { i, entry ->
                if (entry == null) {
                    Box(Modifier.padding(horizontal = 5.dp, vertical = 5.dp).fillMaxWidth().height(1.dp).background(c.border))
                } else {
                    MenuRow(entry, if (i == firstEnabled) Modifier.focusRequester(first) else Modifier) {
                        app.menuPlace = menu.at
                        app.menu = null
                        entry.action()
                    }
                }
            }
        } }
    }
}

/** Colors that can be read on glass, whatever is behind it. */
@Composable
private fun OnGlass(app: AppState, content: @Composable () -> Unit) {
    val base = HyroTheme.colors
    CompositionLocalProvider(LocalHyroColors provides if (app.showsGlass) base.onGlass() else base, content = content)
}

@Composable
private fun MenuRow(entry: MenuEntry, modifier: Modifier, onClick: () -> Unit) {
    val c = HyroTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val focused by source.collectIsFocusedAsState()
    val shape = Corner.small
    Row(
        modifier.fillMaxWidth().clip(shape).background(if (hovered || focused) c.hover else Color.Transparent)
            .graphicsLayer { alpha = if (entry.enabled) 1f else 0.45f }
            .tap(source, shape, entry.label, enabled = entry.enabled, onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp),
        Arrangement.spacedBy(11.dp), Alignment.CenterVertically,
    ) {
        Glyph(entry.icon, c.textSecondary, 16.dp)
        Text(entry.label, style = HyroTheme.type.body, maxLines = if (entry.enabled) 1 else 2)
    }
}

@Composable
private fun DialogHost(close: () -> Unit, width: Dp = 400.dp, content: @Composable ColumnScope.() -> Unit) {
    val app = LocalApp.current
    val c = HyroTheme.colors
    val motion = HyroTheme.motion
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, motion.base()) }
    Box(Modifier.fillMaxSize().drawBehind { drawRect(c.scrim, alpha = appear.value * if (app.showsGlass) 0.75f else 1f) }, Alignment.Center) {
        // Lies behind the dialog instead of around it, because text fields need their clicks untouched.
        Box(Modifier.fillMaxSize().onPressOutside(close))
        OnGlass(app) {
            Column(
                Modifier.graphicsLayer { translationY = (1f - appear.value) * 12.dp.toPx() }.padding(16.dp).widthIn(max = width)
                    .frostedPanel(app.showsGlass, c, Corner.popupRadius)
                    // Takes part in hit testing, so nothing behind the dialog gets its clicks.
                    .pointerInput(Unit) {}
                    .graphicsLayer { alpha = appear.value }
                    .padding(22.dp),
                Arrangement.spacedBy(16.dp),
            ) { content() }
        }
    }
}

@Composable
private fun ColumnScope.DialogContent(app: AppState, dialog: Dialog) {
    val c = HyroTheme.colors
    val close = { app.dialog = null }
    when (dialog) {
        Dialog.SignOut -> {
            Text("Sign out?", style = HyroTheme.type.title)
            Text(
                "Your liked songs, playlists and history stay in your YouTube Music account and on your phone. They are removed from this PC.",
                style = HyroTheme.type.body, color = c.textSecondary,
            )
            Buttons {
                TextBtn("Cancel", close)
                TextBtn("Sign out", {
                    close()
                    app.account.signOut()
                    app.say("Signed out")
                }, primary = true)
            }
        }
        is Dialog.NewPlaylist -> NameForm("New playlist", "", "Create", close) { name ->
            val created = app.store.createPlaylist(name, dialog.tracks)
            if (dialog.tracks.isEmpty()) app.go(Route.LocalPlaylist(created.id)) else app.say("Added to ${created.name}")
        }
        is Dialog.CropCover -> CropPicture(app, dialog, close)
        is Dialog.Rename -> NameForm("Rename playlist", dialog.name, "Rename", close) { app.store.renamePlaylist(dialog.id, it) }
        is Dialog.Delete -> {
            Text("Delete ${dialog.name}?", style = HyroTheme.type.title)
            Text(
                if (dialog.inAccount) "This also deletes it from your YouTube Music account, so it disappears from your phone too."
                else "This removes the playlist from this PC. The songs stay available in search.",
                style = HyroTheme.type.body, color = c.textSecondary,
            )
            Buttons {
                TextBtn("Cancel", close)
                TextBtn("Delete", {
                    close()
                    app.store.deletePlaylist(dialog.id)
                    app.nav.drop(Route.LocalPlaylist(dialog.id))
                    app.say("Deleted ${dialog.name}")
                }, danger = true)
            }
        }
        is Dialog.AddToPlaylist -> PlaylistPicker(app, dialog.tracks, close)
        Dialog.Translation -> TranslationSetup(app, close)
        Dialog.Phone -> PhoneLoginDialog(app, close)
        Dialog.Update -> app.updater?.let { UpdateDialog(app, it, close) }
        is Dialog.RemoveDownloads -> {
            Text(dialog.name?.let { "Remove the download of $it?" } ?: "Remove all downloads?", style = HyroTheme.type.title)
            Text(
                "This deletes ${songCount(app.downloads?.index?.songs.orEmpty().count { it.track.id in dialog.ids })} from this PC. They still play over the internet, and your library stays as it is.",
                style = HyroTheme.type.body, color = c.textSecondary,
            )
            Buttons {
                TextBtn("Cancel", close)
                TextBtn("Remove", {
                    close()
                    when {
                        dialog.name == null -> app.downloads?.removeAll()
                        dialog.item != null -> app.downloads?.removeList(dialog.item)
                        else -> app.downloads?.remove(dialog.ids)
                    }
                    app.say("Downloads removed")
                }, danger = true)
            }
        }
        Dialog.TogetherBeta -> TogetherBetaNotice(app, close)
        Dialog.TogetherReport -> TogetherReport(app, close)
        is Dialog.RemoveDevice -> RemoveDevice(app, dialog, close)
        is Dialog.FindVideo -> app.versions?.let { FindVideo(app, app.scope, it, dialog.track, close) }
        is Dialog.ShareLyrics -> ShareLyrics(app, dialog.track, dialog.text, close)
    }
}

@Composable
private fun ColumnScope.Buttons(content: @Composable () -> Unit) =
    Row(Modifier.align(Alignment.End), Arrangement.spacedBy(8.dp)) { content() }

@Composable
private fun ColumnScope.NameForm(title: String, initial: String, action: String, close: () -> Unit, submit: (String) -> Unit) {
    val c = HyroTheme.colors
    var name by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val valid = name.text.isNotBlank()
    val done = {
        if (valid) {
            close()
            submit(name.text)
        }
    }
    Text(title, style = HyroTheme.type.title)
    TextInput(
        name, { if (it.text.length <= 80) name = it }, "Playlist name",
        Modifier.fillMaxWidth().background(c.raised, Corner.control).border(1.dp, c.textPrimary, Corner.control)
            .padding(horizontal = 12.dp, vertical = 10.dp).focusRequester(focus).onPreviewKeyEvent {
                if (it.key != Key.Enter || it.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                done()
                true
            },
    )
    Buttons {
        TextBtn("Cancel", close)
        TextBtn(action, done, primary = true, enabled = valid)
    }
}

@Composable
private fun ColumnScope.PlaylistPicker(app: AppState, tracks: List<Track>, close: () -> Unit) {
    val c = HyroTheme.colors
    Text("Add to playlist", style = HyroTheme.type.title)
    val playlists = app.store.library.playlists
    if (playlists.isEmpty()) Text("You don't have any playlists yet.", style = HyroTheme.type.body, color = c.textSecondary)
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 300.dp)) {
        items(playlists, key = { it.id }) { p ->
            val source = remember { MutableInteractionSource() }
            val hovered by source.collectIsHoveredAsState()
            val shape = Corner.control
            Row(
                Modifier.fillMaxWidth().clip(shape).background(if (hovered) c.hover else Color.Transparent)
                    .tap(source, shape, p.name, Role.Button) {
                        close()
                        val added = app.store.addToPlaylist(p.id, tracks)
                        app.say(if (added == 0) "Already in ${p.name}" else "Added to ${p.name}")
                    }.padding(7.dp),
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                Art(app.store.coverOf(p) ?: p.tracks.firstOrNull()?.thumb, 120, Modifier.size(40.dp), fallback = HyroIcons.Playlist)
                Column {
                    Text(p.name, style = HyroTheme.type.headline, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(songCount(p.tracks.size), style = HyroTheme.type.caption, color = c.textSecondary)
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TextBtn("New playlist", { app.dialog = Dialog.NewPlaylist(tracks) }, icon = HyroIcons.Plus)
        Spacer(Modifier.weight(1f))
        TextBtn("Cancel", close)
    }
}

/** "Continue from your phone": another device's song, offered above the player. */
@Composable
private fun ContinueHost(app: AppState) {
    val handoff = app.handoff ?: return
    val c = HyroTheme.colors
    val motion = HyroTheme.motion
    var last by remember { mutableStateOf<Handoff.Offer?>(null) }
    handoff.offer?.let { last = it }
    Box(Modifier.fillMaxSize().padding(bottom = (if (app.pillShown) PillSpace else 24.dp) + 8.dp), Alignment.BottomCenter) {
        // Slides only: glass inside a fading layer would have nothing behind it to blur.
        AnimatedVisibility(
            handoff.offer != null && app.dialog == null,
            enter = slideInVertically(motion.base()) { it * 2 }, exit = slideOutVertically(motion.fast()) { it * 2 },
        ) {
            val offer = last ?: return@AnimatedVisibility
            val playing = offer.playing
            Row(
                Modifier.widthIn(max = 520.dp).frostedPanel(app.showsGlass, c, Corner.popupRadius).padding(start = 10.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                Art(playing.thumb, 120, Modifier.size(44.dp), Corner.small, HyroIcons.Note)
                Column(Modifier.weight(1f, fill = false).widthIn(max = 260.dp)) {
                    Text("Continue from ${offer.from}", style = HyroTheme.type.headline, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${playing.title}, at ${formatTime(offer.state.positionNow())}", style = HyroTheme.type.caption,
                        color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                TextBtn("Not now", handoff::dismiss)
                TextBtn("Continue", handoff::accept, primary = true, enabled = !handoff.busy)
            }
        }
    }
}

@Composable
private fun ToastHost(app: AppState) {
    val c = HyroTheme.colors
    val motion = HyroTheme.motion
    // Keeps the words on screen while the message fades out.
    var last by remember { mutableStateOf("") }
    app.toast?.let { last = it }
    Box(Modifier.fillMaxSize().padding(bottom = if (app.pillShown) PillSpace else 24.dp), Alignment.BottomCenter) {
        AnimatedVisibility(
            app.toast != null, enter = fadeIn(motion.base()) + slideInVertically(motion.base()) { it / 4 }, exit = fadeOut(motion.fast()),
        ) {
            Text(
                last, Modifier.background(c.textPrimary, Corner.control).padding(horizontal = 15.dp, vertical = 9.dp),
                c.base, style = HyroTheme.type.headline, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ColumnScope.RemoveDevice(app: AppState, dialog: Dialog.RemoveDevice, close: () -> Unit) {
    val c = HyroTheme.colors
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    Text("Log out ${dialog.name}?", style = HyroTheme.type.title)
    Text(
        "${dialog.name} stops using your account in Hyro Music and leaves your linked devices. To use it again, log in on it again.",
        style = HyroTheme.type.body, color = c.textSecondary,
    )
    app.linked?.error?.takeIf { busy.not() }?.let { Text(it, style = HyroTheme.type.body, color = c.danger) }
    Buttons {
        TextBtn("Cancel", close)
        TextBtn("Log out", {
            busy = true
            scope.launch {
                if (app.linked?.remove(dialog.id) == true) {
                    close()
                    app.say("${dialog.name} was logged out")
                }
                busy = false
            }
        }, primary = true, enabled = !busy)
    }
}
