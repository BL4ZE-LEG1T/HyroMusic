package hyro.music.bish4l.ui.screens

import hyro.music.bish4l.ui.component.ItemThumbnail
import android.content.Context
import android.os.Build
import android.text.format.DateUtils
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton as M3IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.haze
import dev.chrisbanes.haze.hazeChild
import hyro.music.bish4l.LocalPlayerAwareWindowInsets
import hyro.music.bish4l.LocalPlayerConnection
import hyro.music.bish4l.R
import hyro.music.bish4l.extensions.toMediaItem
import hyro.music.bish4l.playback.queues.ListQueue
import hyro.music.bish4l.ui.component.AppGlassStyle
import hyro.music.bish4l.ui.component.FrostedRoundButton
import hyro.music.bish4l.ui.component.IconButton
import hyro.music.bish4l.ui.component.LocalMenuState
import hyro.music.bish4l.ui.component.SlidingSelector
import hyro.music.bish4l.ui.component.StatsBars
import hyro.music.bish4l.ui.component.StatsHours
import hyro.music.bish4l.ui.component.averageColor
import hyro.music.bish4l.ui.component.frosted
import hyro.music.bish4l.ui.component.frostedOverPicture
import hyro.music.bish4l.ui.component.pageInk
import hyro.music.bish4l.ui.menu.AlbumMenu
import hyro.music.bish4l.ui.menu.ArtistMenu
import hyro.music.bish4l.ui.menu.SongMenu
import hyro.music.bish4l.ui.utils.backToMain
import hyro.music.bish4l.utils.formatListeningDuration
import hyro.music.bish4l.viewmodels.StatsChart
import hyro.music.bish4l.viewmodels.StatsPage
import hyro.music.bish4l.viewmodels.StatsRange
import hyro.music.bish4l.viewmodels.StatsSpan
import hyro.music.bish4l.viewmodels.StatsStep
import hyro.music.bish4l.viewmodels.StatsViewModel
import hyro.music.bish4l.viewmodels.TopSong
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val Edge = 20.dp
private val CardShape = RoundedCornerShape(24.dp)
private val BoxShape = RoundedCornerShape(20.dp)
private const val FEW_SONGS = 5

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StatsScreen(
    navController: NavController,
    viewModel: StatsViewModel = hiltViewModel(),
) {
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val coroutineScope = rememberCoroutineScope()

    val page by viewModel.page.collectAsState()
    val lists by viewModel.lists.collectAsState()
    var allSongs by rememberSaveable { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val hazeState = remember { HazeState() }
    val topSongs = stringResource(R.string.stats_top_songs)

    fun play(songs: List<TopSong>, from: Int, shuffled: Boolean = false) {
        playerConnection.playQueue(
            ListQueue(title = topSongs, items = songs.map { it.song.toMediaItem() }, startIndex = from),
            startShuffled = shuffled,
        )
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            contentPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues(),
            modifier = Modifier.fillMaxSize().haze(hazeState),
        ) {
            val now = page ?: return@LazyColumn

            item(key = "period") {
                Column(Modifier.padding(horizontal = Edge)) {
                    SlidingSelector(
                        options = listOf(
                            stringResource(R.string.stats_week),
                            stringResource(R.string.stats_month),
                            stringResource(R.string.stats_year),
                            stringResource(R.string.filter_all),
                        ),
                        selected = now.choice.range.ordinal,
                        onSelect = { viewModel.showRange(StatsRange.entries[it]) },
                        frosted = true,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    PeriodRow(now, onMove = viewModel::move)
                }
            }

            item(key = "time") {
                TimeCard(now, onTapBar = viewModel::tapBar, modifier = Modifier.padding(horizontal = Edge))
            }

            val found = lists ?: return@LazyColumn
            if (now.playTime == 0L) {
                item(key = "nothing") {
                    Text(
                        text = stringResource(R.string.stats_nothing),
                        style = MaterialTheme.typography.bodyLarge,
                        color = pageInk.copy(alpha = 0.65f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 40.dp),
                    )
                }
                return@LazyColumn
            }

            item(key = "counts") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(start = Edge, end = Edge, top = 12.dp),
                ) {
                    CountBox(found.songCount, stringResource(R.string.songs), Modifier.weight(1f))
                    CountBox(found.artistCount, stringResource(R.string.artists), Modifier.weight(1f))
                    CountBox(found.albumCount, stringResource(R.string.albums), Modifier.weight(1f))
                }
            }

            if (found.songs.isNotEmpty()) {
                item(key = "songs_title") {
                    SectionTitle(topSongs) {
                        FrostedRoundButton(
                            icon = R.drawable.shuffle,
                            description = stringResource(R.string.shuffle),
                            onClick = { play(found.songs, found.songs.indices.random(), shuffled = true) },
                            size = 42.dp,
                        )
                        FrostedRoundButton(
                            icon = R.drawable.play_applemusic,
                            description = stringResource(R.string.play),
                            onClick = { play(found.songs, 0) },
                            size = 42.dp,
                        )
                    }
                }
                itemsIndexed(
                    items = if (allSongs) found.songs else found.songs.take(FEW_SONGS),
                    key = { _, top -> top.song.id },
                    contentType = { _, _ -> "song" },
                ) { index, top ->
                    val active = top.song.id == mediaMetadata?.id
                    SongRow(
                        rank = index + 1,
                        top = top,
                        part = top.playTime / found.songs.first().playTime.coerceAtLeast(1L).toFloat(),
                        isActive = active,
                        isPlaying = isPlaying,
                        modifier = Modifier
                            .animateItem()
                            .combinedClickable(
                                onClick = {
                                    if (active) playerConnection.togglePlayPause() else play(found.songs, index)
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    menuState.show {
                                        SongMenu(
                                            originalSong = top.song,
                                            navController = navController,
                                            onDismiss = menuState::dismiss,
                                        )
                                    }
                                },
                            ),
                    )
                }
                if (found.songs.size > FEW_SONGS) {
                    item(key = "songs_more") {
                        Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = stringResource(if (allSongs) R.string.show_less else R.string.show_more),
                                style = MaterialTheme.typography.labelLarge,
                                color = pageInk,
                                modifier = Modifier
                                    .frosted(CircleShape)
                                    .combinedClickable(onClick = { allSongs = !allSongs })
                                    .padding(horizontal = 22.dp, vertical = 12.dp),
                            )
                        }
                    }
                }
            }

            if (found.artists.isNotEmpty()) {
                item(key = "artists") {
                    SectionTitle(stringResource(R.string.stats_top_artists))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = Edge),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        items(found.artists, key = { it.id }) { artist ->
                            PictureTile(
                                picture = artist.artist.thumbnailUrl,
                                title = artist.artist.name,
                                playTime = artist.timeListened?.toLong() ?: 0L,
                                width = 88.dp,
                                round = true,
                                onClick = { navController.navigate("artist/${artist.id}") },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    menuState.show {
                                        ArtistMenu(
                                            originalArtist = artist,
                                            coroutineScope = coroutineScope,
                                            onDismiss = menuState::dismiss,
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }

            if (found.albums.isNotEmpty()) {
                item(key = "albums") {
                    SectionTitle(stringResource(R.string.stats_top_albums))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = Edge),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(found.albums, key = { it.album.id }) { (album, stored) ->
                            PictureTile(
                                picture = album.thumbnailUrl,
                                title = album.title,
                                playTime = album.playTime,
                                width = 124.dp,
                                round = false,
                                onClick = { navController.navigate("album/${album.id}") },
                                onLongClick = stored?.let {
                                    {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        menuState.show {
                                            AlbumMenu(
                                                originalAlbum = it,
                                                navController = navController,
                                                onDismiss = menuState::dismiss,
                                            )
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }

            if (found.hours.any { it > 0L }) {
                item(key = "hours") {
                    SectionTitle(stringResource(R.string.stats_when))
                    StatsHours(
                        hours = found.hours,
                        modifier = Modifier
                            .padding(horizontal = Edge)
                            .fillMaxWidth()
                            .frosted(CardShape)
                            .padding(18.dp),
                    )
                }
            }

            item(key = "end") { Spacer(Modifier.height(24.dp)) }
        }

        StatsTopBar(navController, listState, hazeState)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BoxScope.StatsTopBar(navController: NavController, listState: LazyListState, hazeState: HazeState) {
    val fadeOver = with(LocalDensity.current) { 32.dp.toPx() }
    val scrolled by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / fadeOver).coerceIn(0f, 1f)
        }
    }
    val showGlass by remember { derivedStateOf { scrolled > 0f } }
    Box(Modifier.align(Alignment.TopCenter).fillMaxWidth()) {
        if (showGlass) {
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer { alpha = scrolled }
                    .then(
                        if (Build.VERSION.SDK_INT >= 31) Modifier.hazeChild(state = hazeState, style = AppGlassStyle)
                        else Modifier.background(AppGlassStyle.backgroundColor.copy(alpha = 0.9f))
                    )
            )
        }
        TopAppBar(
            title = {
                Text(
                    text = stringResource(R.string.stats),
                    fontWeight = FontWeight.Bold,
                    color = pageInk,
                    modifier = Modifier.padding(start = 8.dp),
                )
            },
            navigationIcon = {
                IconButton(
                    modifier = Modifier.padding(start = 10.dp).size(44.dp).frostedOverPicture(CircleShape),
                    onClick = navController::navigateUp,
                    onLongClick = navController::backToMain,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.arrow_back),
                        contentDescription = stringResource(R.string.cd_back),
                        tint = pageInk,
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent,
            ),
        )
    }
}

/** The dates on the page, with arrows to the periods before and after. */
@Composable
private fun PeriodRow(page: StatsPage, onMove: (Int) -> Unit) {
    val steps = page.choice.range != StatsRange.ALL
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().height(60.dp),
    ) {
        if (steps) {
            Arrow(R.drawable.chevron_leftpx, stringResource(R.string.stats_earlier), page.chart.hasEarlier) { onMove(1) }
        }
        Text(
            text = periodName(page),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = pageInk,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (steps) {
            Arrow(R.drawable.chevron_right_px, stringResource(R.string.stats_later), page.choice.back > 0) { onMove(-1) }
        }
    }
}

@Composable
private fun Arrow(icon: Int, description: String, enabled: Boolean, onClick: () -> Unit) {
    M3IconButton(onClick = onClick, enabled = enabled) {
        Icon(
            painter = painterResource(icon),
            contentDescription = description,
            tint = pageInk.copy(alpha = if (enabled) 0.85f else 0.25f),
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun TimeCard(page: StatsPage, onTapBar: (Int) -> Unit, modifier: Modifier = Modifier) {
    val ink = pageInk
    val chart = page.chart
    val selected = page.selected
    Column(modifier.fillMaxWidth().frosted(CardShape).padding(18.dp)) {
        Text(
            text = selected?.let { spanName(it.span, chart.step) } ?: stringResource(R.string.stats_total),
            style = MaterialTheme.typography.bodyMedium,
            color = ink.copy(alpha = 0.65f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = formatListeningDuration(page.playTime),
            fontSize = 44.sp,
            lineHeight = 52.sp,
            letterSpacing = (-1).sp,
            fontWeight = FontWeight.Bold,
            color = ink,
            maxLines = 1,
        )
        Text(
            // An empty line keeps the chart in its place.
            text = if (selected != null) stringResource(R.string.stats_tap_again) else changeText(page.choice.range, chart),
            style = MaterialTheme.typography.bodyMedium,
            color = ink.copy(alpha = 0.65f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        StatsBars(
            chart = chart,
            selected = page.choice.bar,
            onTap = onTapBar,
            name = { spanName(it, chart.step) },
            modifier = Modifier.padding(top = 18.dp),
        )
        chart.average?.let { average ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 14.dp)) {
                val color = averageColor
                Spacer(
                    Modifier.width(18.dp).height(2.dp).drawBehind {
                        val dash = Size(size.width * 0.4f, size.height)
                        drawRect(color, size = dash)
                        drawRect(color, topLeft = androidx.compose.ui.geometry.Offset(size.width - dash.width, 0f), size = dash)
                    }
                )
                Text(
                    text = stringResource(
                        when (chart.step) {
                            StatsStep.DAY -> R.string.stats_average_day
                            StatsStep.MONTH -> R.string.stats_average_month
                            StatsStep.YEAR -> R.string.stats_average_year
                        },
                        formatListeningDuration(average),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = ink.copy(alpha = 0.65f),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun changeText(range: StatsRange, chart: StatsChart): String {
    val change = chart.change ?: return ""
    val more = change > 0
    val text = when (range) {
        StatsRange.WEEK -> if (more) R.string.stats_more_week else R.string.stats_less_week
        StatsRange.MONTH -> when {
            chart.isRunning -> if (more) R.string.stats_more_month_so_far else R.string.stats_less_month_so_far
            else -> if (more) R.string.stats_more_month else R.string.stats_less_month
        }
        StatsRange.YEAR -> when {
            chart.isRunning -> if (more) R.string.stats_more_year_so_far else R.string.stats_less_year_so_far
            else -> if (more) R.string.stats_more_year else R.string.stats_less_year
        }
        StatsRange.ALL -> return ""
    }
    return stringResource(text, formatListeningDuration(abs(change)))
}

@Composable
private fun CountBox(count: Int, label: String, modifier: Modifier = Modifier) {
    Column(modifier.frosted(BoxShape).padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text(
            text = count.toString(),
            fontSize = 24.sp,
            lineHeight = 30.sp,
            fontWeight = FontWeight.SemiBold,
            color = pageInk,
            maxLines = 1,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = pageInk.copy(alpha = 0.65f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SectionTitle(text: String, actions: @Composable () -> Unit = {}) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = Edge, end = Edge, top = 28.dp, bottom = 10.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = pageInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        actions()
    }
}

@Composable
private fun SongRow(
    rank: Int,
    top: TopSong,
    /** Its time next to that of the first song, 0 to 1. */
    part: Float,
    isActive: Boolean,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val ink = pageInk
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().padding(horizontal = Edge, vertical = 8.dp),
    ) {
        Text(
            text = rank.toString(),
            style = MaterialTheme.typography.bodyMedium,
            color = ink.copy(alpha = 0.6f),
            maxLines = 1,
            modifier = Modifier.width(28.dp),
        )
        ItemThumbnail(
            thumbnailUrl = top.song.song.thumbnailUrl,
            isActive = isActive,
            isPlaying = isPlaying,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.size(50.dp),
        )
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                text = top.song.song.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = top.song.artists.joinToString { it.name },
                style = MaterialTheme.typography.bodySmall,
                color = ink.copy(alpha = 0.65f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(
                Modifier
                    .padding(top = 6.dp)
                    .fillMaxWidth()
                    .height(4.dp)
                    .drawBehind {
                        val round = CornerRadius(size.height / 2)
                        drawRoundRect(ink.copy(alpha = 0.12f), cornerRadius = round)
                        drawRoundRect(
                            ink.copy(alpha = 0.8f),
                            size = Size((size.width * part).coerceAtLeast(size.height), size.height),
                            cornerRadius = round,
                        )
                    }
            )
        }
        Text(
            text = formatListeningDuration(top.playTime),
            style = MaterialTheme.typography.bodyMedium,
            color = ink.copy(alpha = 0.65f),
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PictureTile(
    picture: String?,
    title: String,
    playTime: Long,
    width: Dp,
    round: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
) {
    Column(
        horizontalAlignment = if (round) Alignment.CenterHorizontally else Alignment.Start,
        modifier = Modifier.width(width).combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        ItemThumbnail(
            thumbnailUrl = picture,
            isActive = false,
            isPlaying = false,
            shape = if (round) CircleShape else RoundedCornerShape(14.dp),
            modifier = Modifier.size(width),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = pageInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            text = formatListeningDuration(playTime),
            style = MaterialTheme.typography.bodySmall,
            color = pageInk.copy(alpha = 0.65f),
            maxLines = 1,
        )
    }
}

@Composable
private fun periodName(page: StatsPage): String {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val span = page.chart.span
    return when (page.choice.range) {
        StatsRange.WEEK -> dates(context, span.start, span.end.minusDays(1), DateUtils.FORMAT_SHOW_DATE)
        StatsRange.MONTH -> month(span.start, locale)
        StatsRange.YEAR -> span.start.year.toString()
        StatsRange.ALL -> stringResource(
            R.string.stats_since,
            dates(context, page.chart.firstDay, page.chart.firstDay, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR),
        )
    }
}

@Composable
private fun spanName(span: StatsSpan, step: StatsStep): String {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    return when (step) {
        StatsStep.DAY ->
            dates(context, span.start, span.start, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY)
        StatsStep.MONTH -> month(span.start, locale)
        StatsStep.YEAR -> span.start.year.toString()
    }
}

private fun month(day: LocalDate, locale: Locale): String =
    DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "yMMMM"), locale).format(day)

/** Written the way the phone's language does; the year shows only when it is not this one. */
private fun dates(context: Context, first: LocalDate, last: LocalDate, flags: Int): String {
    val zone = ZoneId.systemDefault()
    fun noon(day: LocalDate) = day.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
    return DateUtils.formatDateRange(context, noon(first), noon(last), flags)
}
