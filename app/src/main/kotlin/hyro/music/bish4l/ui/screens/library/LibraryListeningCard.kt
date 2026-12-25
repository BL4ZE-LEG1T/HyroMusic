package hyro.music.bish4l.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import hyro.music.bish4l.R
import hyro.music.bish4l.ui.component.frosted
import hyro.music.bish4l.ui.component.pageInk
import hyro.music.bish4l.utils.formatListeningDuration
import hyro.music.bish4l.viewmodels.DayMinutes
import hyro.music.bish4l.viewmodels.LibraryStats
import java.time.format.TextStyle
import java.util.Locale

private val CardShape = RoundedCornerShape(24.dp)
private val BoxShape = RoundedCornerShape(20.dp)

/** Listening time of today and the last seven days, the most played song and the way to the top list. */
@Composable
fun LibraryListeningCard(
    stats: LibraryStats,
    onOpenListening: () -> Unit,
    onOpenTopSong: () -> Unit,
    onOpenTopList: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ink = pageInk
    Column(modifier.fillMaxWidth().frosted(CardShape)) {
        if (!stats.hasHistory) {
            Column(Modifier.fillMaxWidth().clickable(onClick = onOpenTopSong).padding(18.dp)) {
                Text(
                    text = stringResource(R.string.listening_stats_empty),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = ink,
                )
                Text(
                    text = stringResource(R.string.listening_stats_empty_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ink.copy(alpha = 0.65f),
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            return@Column
        }

        Row(
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenListening).padding(18.dp),
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = stringResource(R.string.listened_today),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ink.copy(alpha = 0.65f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = formatListeningDuration(stats.todayMinutes * 60_000L),
                    fontSize = 32.sp,
                    lineHeight = 38.sp,
                    fontWeight = FontWeight.Bold,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            WeekBars(stats.week)
        }

        HorizontalDivider(
            thickness = 1.dp,
            color = ink.copy(alpha = 0.10f),
            modifier = Modifier.padding(horizontal = 18.dp),
        )

        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onOpenTopSong)
                    .padding(start = 18.dp, top = 14.dp, bottom = 14.dp, end = 10.dp),
            ) {
                AsyncImage(
                    model = stats.topSongThumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ink.copy(alpha = 0.08f)),
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = stats.topSongTitle,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.top_song) + " · " +
                            pluralStringResource(R.plurals.n_play, stats.topSongPlays, stats.topSongPlays),
                        style = MaterialTheme.typography.bodySmall,
                        color = ink.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                text = stringResource(R.string.my_top) + " " + stats.topSize,
                style = MaterialTheme.typography.labelLarge,
                color = ink,
                maxLines = 1,
                modifier = Modifier
                    .padding(end = 18.dp)
                    .frosted(CircleShape)
                    .clickable(onClick = onOpenTopList)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}

private val BarHeight = 52.dp

@Composable
private fun WeekBars(week: List<DayMinutes>) {
    val most = week.maxOfOrNull { it.minutes }?.coerceAtLeast(1L) ?: 1L
    val locale = Locale.getDefault()
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.Bottom) {
        week.forEachIndexed { index, day ->
            val today = index == week.lastIndex
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clearAndSetSemantics {
                    contentDescription = day.date.dayOfWeek.getDisplayName(TextStyle.FULL, locale) + ", " +
                        formatListeningDuration(day.minutes * 60_000L)
                },
            ) {
                Box(
                    Modifier
                        .width(14.dp)
                        .height((BarHeight * (day.minutes / most.toFloat())).coerceAtLeast(4.dp))
                        .background(pageInk.copy(alpha = if (today) 1f else 0.22f), RoundedCornerShape(5.dp))
                )
                Text(
                    text = day.date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale),
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    fontWeight = if (today) FontWeight.SemiBold else FontWeight.Normal,
                    color = pageInk.copy(alpha = if (today) 1f else 0.6f),
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

/** Liked, Downloads and Local, side by side. */
@Composable
fun LibraryShortcuts(onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = modifier.fillMaxWidth()) {
        listOf(
            Triple(R.string.liked, R.drawable.favorite_border, "auto_playlist/liked"),
            Triple(R.string.offline, R.drawable.download, "auto_playlist/downloaded"),
            Triple(R.string.filter_local, R.drawable.snippet_folder, "local_songs"),
        ).forEach { (label, icon, route) ->
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .frosted(BoxShape)
                    .clickable { onOpen(route) }
                    .padding(horizontal = 14.dp, vertical = 14.dp),
            ) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    tint = pageInk,
                    modifier = Modifier.size(22.dp),
                )
                Text(
                    text = stringResource(label),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = pageInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
