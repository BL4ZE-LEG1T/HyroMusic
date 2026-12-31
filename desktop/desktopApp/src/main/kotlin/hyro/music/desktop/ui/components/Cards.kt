package hyro.music.desktop.ui.components

import hyro.music.desktop.data.LocalPlaylist
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import hyro.music.desktop.data.Collection
import hyro.music.desktop.data.Kind
import hyro.music.desktop.data.Media
import hyro.music.desktop.data.Section
import hyro.music.desktop.data.Track
import hyro.music.desktop.data.formatTime
import hyro.music.desktop.theme.Corner
import hyro.music.desktop.theme.CoverShade
import hyro.music.desktop.theme.HyroTheme
import hyro.music.desktop.theme.IconSize
import hyro.music.desktop.theme.Space
import hyro.music.desktop.ui.DownloadMark
import hyro.music.desktop.ui.LocalApp
import hyro.music.desktop.ui.LocalPageEdges
import hyro.music.desktop.ui.MenuEntry
import hyro.music.desktop.ui.OpenMenu
import hyro.music.desktop.ui.Route
import kotlinx.coroutines.launch

private val Media.isArtist get() = this is Collection && kind == Kind.ARTIST

val Media.fallbackIcon
    get() = when ((this as? Collection)?.kind) {
        null -> HyroIcons.Note
        Kind.ARTIST -> HyroIcons.Person
        Kind.PLAYLIST -> HyroIcons.Playlist
        Kind.ALBUM -> HyroIcons.Album
    }

val CardGap = 20.dp

/** Wide enough for songs longer than an hour. */
val TimeColumn = 52.dp

/** How many columns of at least [min] fit in [width]. */
fun columnsFor(width: Dp, min: Dp, gap: Dp): Int = ((width + gap) / (min + gap)).toInt().coerceAtLeast(1)

/** Cards stay near 165dp in normal windows and grow a little on very wide ones. */
fun cardColumns(width: Dp) = columnsFor(width, if (width > 1500.dp) 196.dp else 164.dp, CardGap)

fun songColumns(width: Dp) = columnsFor(width, 280.dp, Space.l).coerceAtMost(3)

@Composable
fun MediaCard(
    item: Media,
    modifier: Modifier = Modifier,
    /** Second line instead of the item's own. */
    note: String? = null,
    /** What a click does, when it isn't opening or playing the item. */
    onClick: (() -> Unit)? = null,
) {
    val app = LocalApp.current
    val c = HyroTheme.colors
    val motion = HyroTheme.motion
    val play = onClick ?: { app.play(item) }
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val focused by source.collectIsFocusedAsState()
    val lift by animateFloatAsState(if (hovered && !motion.reduced) 1f else 0f, motion.fast())
    val reveal by animateFloatAsState(if (hovered || focused) 1f else 0f, motion.fast())
    Column(
        modifier.contextMenu { app.menuFor(item) }.pressScale(source)
            .tap(source, Corner.card, "${item.title}, ${item.subtitle}") { onClick?.invoke() ?: app.openOrPlay(item) },
        horizontalAlignment = if (item.isArtist) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        Box(Modifier.graphicsLayer { translationY = -4.dp.toPx() * lift }) {
            val shape = if (item.isArtist) CircleShape else Corner.card
            Art(item.thumb, 400, Modifier.fillMaxWidth().aspectRatio(1f).coverShadow(shape), shape, item.fallbackIcon)
            if (!item.isArtist && reveal > 0f) {
                PlayButton(
                    40.dp, "Play ${item.title}", play,
                    Modifier.align(Alignment.BottomEnd).padding(10.dp).graphicsLayer {
                        alpha = reveal
                        translationY = (1f - reveal) * 6.dp.toPx()
                    },
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(item.title, style = HyroTheme.type.headline, maxLines = 1, overflow = TextOverflow.Ellipsis)
        // "Artist" under every round picture says nothing new.
        if (note != null || !item.isArtist) Text(
            note ?: item.subtitle, style = HyroTheme.type.caption, color = c.textSecondary,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** On black a shadow can't be seen, so only light mode pays for one. */
@Composable
fun Modifier.coverShadow(shape: Shape = Corner.card): Modifier {
    val c = HyroTheme.colors
    return if (c.isDark) this else shadow(6.dp, shape, ambientColor = c.scrim, spotColor = c.scrim)
}

/** Four covers in one, for playlists and mixes. With fewer different covers it shows just the first. */
@Composable
fun Collage(tracks: List<Track>, modifier: Modifier, shape: Shape = Corner.card) {
    val covers = remember(tracks) { tracks.asSequence().mapNotNull { it.thumb }.distinct().take(4).toList() }
    if (covers.size < 4) return Art(covers.firstOrNull(), 400, modifier, shape, HyroIcons.Playlist)
    Column(modifier.clip(shape)) {
        covers.chunked(2).forEach { pair ->
            Row(Modifier.weight(1f)) { pair.forEach { Art(it, 240, Modifier.weight(1f).fillMaxHeight(), Corner.none) } }
        }
    }
}

/** A playlist's own picture, or else the covers of its songs. */
@Composable
fun PlaylistCover(playlist: LocalPlaylist, modifier: Modifier, shape: Shape = Corner.card) {
    val own = LocalApp.current.store.coverOf(playlist) ?: return Collage(playlist.tracks, modifier, shape)
    Art(own, 400, modifier, shape, HyroIcons.Playlist)
}

/** A quiet tile with an icon where there is no cover, such as Liked songs. */
@Composable
fun IconTile(icon: ImageVector, modifier: Modifier, shape: Shape = Corner.card) =
    Box(modifier.background(HyroTheme.colors.raised, shape), Alignment.Center) { Icon(icon, null, Modifier.fillMaxSize(0.36f), HyroTheme.colors.textPrimary) }

/** Any cover with a name and a line under it. */
@Composable
fun CoverCard(
    title: String, text: String, modifier: Modifier, menu: () -> List<MenuEntry?>, onPlay: (() -> Unit)?, onClick: () -> Unit,
    cover: @Composable (Modifier) -> Unit,
) {
    val c = HyroTheme.colors
    val motion = HyroTheme.motion
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val focused by source.collectIsFocusedAsState()
    val lift by animateFloatAsState(if (hovered && !motion.reduced) 1f else 0f, motion.fast())
    val reveal by animateFloatAsState(if (onPlay != null && (hovered || focused)) 1f else 0f, motion.fast())
    Column(modifier.contextMenu(menu).pressScale(source).tap(source, Corner.card, "$title, $text", onClick = onClick)) {
        Box(Modifier.graphicsLayer { translationY = -4.dp.toPx() * lift }) {
            cover(Modifier.fillMaxWidth().aspectRatio(1f))
            if (onPlay != null && reveal > 0f) {
                PlayButton(40.dp, "Play $title", onPlay, Modifier.align(Alignment.BottomEnd).padding(10.dp).graphicsLayer { alpha = reveal })
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(title, style = HyroTheme.type.headline, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(text, style = HyroTheme.type.caption, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** A song in a list. [number] adds a position column, [showAlbum] the album column wide windows have room for. */
@Composable
fun TrackRow(
    track: Track,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    number: Int? = null,
    showAlbum: Boolean = false,
    showArt: Boolean = true,
    /** A thin line above, for every row but the first. */
    divider: Boolean = false,
    isCurrent: Boolean = LocalApp.current.player.current?.id == track.id,
    extraMenu: List<MenuEntry> = emptyList(),
    /** Shows whether the song is on this PC. */
    downloadMark: Boolean = true,
) {
    val app = LocalApp.current
    val c = HyroTheme.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val playing by app.player.engine.isPlaying.collectAsState()
    var moreButton by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val menu = { app.menuFor(track, extraMenu) }
    val shape = Corner.control
    val stateIcon = if (isCurrent && playing) HyroIcons.Pause else HyroIcons.Play
    Row(
        modifier.fillMaxWidth().height(60.dp).contextMenu(menu).drawBehind {
            if (divider) {
                val from = Space.s + (if (number != null) 38.dp else 0.dp) + if (showArt) 60.dp else 0.dp
                drawRect(c.border, Offset(from.toPx(), 0f), Size(size.width - from.toPx() - Space.s.toPx(), 1.dp.toPx()))
            }
        }.clip(shape).background(if (hovered || isCurrent) c.hover else Color.Transparent)
            .tap(source, shape, "${track.title}, ${track.subtitle}") { if (isCurrent) app.player.toggle() else onPlay() }
            .padding(horizontal = 8.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        if (number != null) {
            Box(Modifier.width(26.dp), Alignment.Center) {
                when {
                    hovered -> Glyph(stateIcon, c.textPrimary, 16.dp)
                    isCurrent -> Equalizer(playing)
                    else -> Text("$number", style = HyroTheme.type.number, color = c.textSecondary)
                }
            }
        }
        if (showArt) {
            Box {
                Art(track.thumb, 120, Modifier.size(48.dp), Corner.small)
                if (hovered && number == null) {
                    Box(Modifier.size(48.dp).background(CoverShade, Corner.small), Alignment.Center) {
                        Glyph(stateIcon, Color.White, 18.dp)
                    }
                }
            }
        }
        Column(Modifier.weight(if (showAlbum) 1.4f else 1f)) {
            Text(
                track.title, style = HyroTheme.type.headline,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                if (downloadMark) DownloadMark(app, track.id)
                Text(
                    track.subtitle, style = HyroTheme.type.caption, color = c.textSecondary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (showAlbum) {
            Text(
                track.album.orEmpty(), Modifier.weight(1f), style = HyroTheme.type.body, color = c.textSecondary,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Box(Modifier.width(18.dp)) {
                // The bars take the heart's place, so the album column stays in line.
                if (isCurrent && number == null) Equalizer(playing)
                else if (app.store.isLiked(track.id)) Glyph(HyroIcons.HeartFilled, c.textPrimary, 14.dp)
            }
        }
        if (isCurrent && number == null && !showAlbum) Equalizer(playing)
        Box(Modifier.width(TimeColumn), Alignment.CenterEnd) {
            if (hovered) {
                IconBtn(
                    HyroIcons.More, "More for ${track.title}",
                    {
                        moreButton?.takeIf { it.isAttached }?.let {
                            app.menu = OpenMenu(it.localToRoot(Offset(0f, it.size.height.toFloat())), menu())
                        }
                    },
                    Modifier.onGloballyPositioned { moreButton = it }, tooltip = false,
                )
            } else {
                Text(
                    track.durationSec?.let { formatTime(it * 1000L) }.orEmpty(),
                    style = HyroTheme.type.number, color = c.textSecondary, maxLines = 1, softWrap = false,
                )
            }
        }
    }
}

/** [onOpen] turns the heading into a link with a chevron. [action] is a quiet button at the end of the line. */
@Composable
fun SectionHeader(
    title: String, modifier: Modifier = Modifier, onOpen: (() -> Unit)? = null, action: String? = null, onAction: () -> Unit = {},
) {
    Row(modifier.fillMaxWidth().padding(bottom = Space.sm), verticalAlignment = Alignment.CenterVertically) {
        if (onOpen == null) {
            Text(title, style = HyroTheme.type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else {
            val source = remember { MutableInteractionSource() }
            val hovered by source.collectIsHoveredAsState()
            val nudge = animateFloatAsState(if (hovered && !HyroTheme.motion.reduced) 1f else 0f, HyroTheme.motion.fast())
            Row(Modifier.weight(1f, fill = false).tap(source, Corner.small, "Open $title", onClick = onOpen), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f, fill = false), style = HyroTheme.type.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Glyph(
                    HyroIcons.Forward, if (hovered) HyroTheme.colors.textPrimary else HyroTheme.colors.textSecondary, IconSize.normal,
                    Modifier.graphicsLayer { translationX = 3.dp.toPx() * nudge.value },
                )
            }
        }
        if (action != null) {
            Spacer(Modifier.weight(1f))
            LinkBtn(action, "$action: $title", onAction)
        }
    }
}

/** Lays out [columns] equal cells, leaving empty space where a row is not full. */
@Composable
fun <T> CellRow(
    cells: List<T>,
    columns: Int,
    gap: Dp,
    modifier: Modifier = Modifier,
    cell: @Composable RowScope.(Int, T) -> Unit,
) {
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(gap)) {
        cells.forEachIndexed { i, item -> cell(i, item) }
        repeat(columns - cells.size) { Spacer(Modifier.weight(1f)) }
    }
}

/**
 * A row of covers that scrolls sideways from one window edge to the other, under the sidebar. The
 * heading opens all of them.
 */
fun LazyListScope.shelf(
    section: Section,
    width: Dp,
    key: String,
    onOpen: (() -> Unit)? = null,
    /** False when there is no page with all of them. */
    opens: Boolean = true,
    size: Dp? = null,
    card: @Composable (Media, Modifier) -> Unit = { m, at -> MediaCard(m, at) },
) {
    if (section.items.isEmpty()) return
    item(key) {
        val app = LocalApp.current
        Column(Modifier.padding(bottom = Space.xl)) {
            SectionHeader(section.title, onOpen = onOpen ?: { app.go(Route.Items(section)) }.takeIf { opens && section.items.size > 3 })
            Covers(remember(section) { section.items.distinctBy { it.id } }, width, size, card)
        }
    }
}

@Composable
private fun Covers(items: List<Media>, width: Dp, fixedSize: Dp?, card: @Composable (Media, Modifier) -> Unit) {
    val edges = LocalPageEdges.current
    val motion = HyroTheme.motion
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val list = rememberLazyListState()
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val round = items.all { it.isArtist }
    val size = fixedSize ?: if (round) 132.dp else if (width < 720.dp) 168.dp else 196.dp
    Box(Modifier.toWindowEdges().hoverable(hover)) {
        LazyRow(
            state = list, contentPadding = PaddingValues(edges.start, 6.dp, edges.end, 0.dp), horizontalArrangement = Arrangement.spacedBy(CardGap),
        ) { items(items, key = Media::id) { card(it, Modifier.width(size)) } }
        val turn = { direction: Int ->
            scope.launch {
                // Whole cards, so the next page starts where this one ended.
                val step = (size + CardGap) * (width / (size + CardGap)).toInt().coerceAtLeast(1)
                val by = with(density) { step.toPx() } * direction
                if (motion.reduced) list.scrollBy(by) else list.animateScrollBy(by, motion.expand())
            }
            Unit
        }
        val middle = 6.dp + size / 2 - 18.dp
        Turn(HyroIcons.Back, "Previous covers", hovered && list.canScrollBackward, Modifier.padding(start = edges.start - 18.dp, top = middle)) { turn(-1) }
        Turn(
            HyroIcons.Forward, "More covers", hovered && list.canScrollForward,
            Modifier.align(Alignment.TopEnd).padding(end = (edges.end - 18.dp).coerceAtLeast(Space.s), top = middle),
        ) { turn(1) }
    }
}

@Composable
private fun Turn(icon: ImageVector, label: String, shown: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = HyroTheme.colors
    val appear = animateFloatAsState(if (shown) 1f else 0f, HyroTheme.motion.fast())
    if (!shown && appear.value == 0f) return
    Box(modifier.graphicsLayer { alpha = appear.value }.background(c.menu, CircleShape).border(1.dp, c.borderStrong, CircleShape)) {
        IconBtn(icon, label, onClick, size = 36.dp, tint = c.textPrimary, tooltip = false)
    }
}

/** Cards that wrap over as many rows as needed. Rows load only when they scroll into view. */
fun LazyListScope.cardGrid(items: List<Media>, width: Dp, key: String) {
    val columns = cardColumns(width)
    itemsIndexed(items.chunked(columns), key = { row, _ -> "$key/$row" }) { _, cells ->
        CellRow(cells, columns, CardGap, Modifier.padding(bottom = Space.l)) { _, item ->
            MediaCard(item, Modifier.weight(1f))
        }
    }
}

/** Songs side by side in two or more columns, for short lists on overview pages. */
@Composable
fun SongColumns(tracks: List<Track>, width: Dp, modifier: Modifier = Modifier, onPlay: (Int) -> Unit) {
    val columns = songColumns(width)
    Column(modifier) {
        tracks.withIndex().chunked(columns).forEach { row ->
            CellRow(row, columns, Space.l) { _, (i, track) -> TrackRow(track, { onPlay(i) }, Modifier.weight(1f), divider = i >= columns) }
        }
    }
}

@Composable
fun ShelfSkeleton(width: Dp) {
    val columns = cardColumns(width)
    Column(Modifier.padding(bottom = Space.xl)) {
        Skeleton(Modifier.padding(top = 4.dp, bottom = 22.dp).size(180.dp, 20.dp))
        CellRow(List(columns) { it }, columns, CardGap) { _, _ ->
            Column(Modifier.weight(1f)) {
                Skeleton(Modifier.fillMaxWidth().aspectRatio(1f), Corner.card)
                Skeleton(Modifier.padding(top = 12.dp).fillMaxWidth(0.7f).height(12.dp))
                Skeleton(Modifier.padding(top = 7.dp).fillMaxWidth(0.45f).height(10.dp))
            }
        }
    }
}

@Composable
fun RowsSkeleton(count: Int) {
    Column {
        repeat(count) {
            Row(
                Modifier.height(60.dp).padding(horizontal = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                Skeleton(Modifier.size(48.dp))
                Column(Modifier.weight(1f)) {
                    Skeleton(Modifier.fillMaxWidth(0.3f).height(12.dp))
                    Skeleton(Modifier.padding(top = 7.dp).fillMaxWidth(0.18f).height(10.dp))
                }
                Skeleton(Modifier.size(30.dp, 10.dp))
            }
        }
    }
}
