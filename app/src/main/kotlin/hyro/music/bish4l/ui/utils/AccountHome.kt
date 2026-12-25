package hyro.music.bish4l.ui.utils

import com.music.innertube.models.SectionLayoutType
import com.music.innertube.models.SongItem
import com.music.innertube.pages.HomePage
import hyro.music.bish4l.ui.screens.HomeSection
import hyro.music.bish4l.viewmodels.isLivePerformanceSectionTitle
import kotlin.random.Random

/**
 * The home page of a signed-in listener: the big card with one song list under it, then YouTube's rows
 * in YouTube's order, then Hyro's own rows. "Suggested for you" is that song list if YouTube sent none. A Hyro row goes when YouTube sends the same one ([youTubeTitles]).
 *
 * [inPlace] are Hyro sections that draw a row YouTube sent, so they keep that row's place.
 * Until YouTube has no more rows ([youTubeDone]), what belongs below them waits.
 */
fun accountHome(
    sections: List<HomeSection>,
    youTubeTitles: List<String>,
    inPlace: Set<HomeSection>,
    youTubeDone: Boolean,
): List<HomeSection> {
    fun sent(vararg names: String) = youTubeTitles.any { title -> names.any { title.contains(it, ignoreCase = true) } }

    fun rank(section: HomeSection): Int = when (section) {
        HomeSection.HeroCarousel -> 0
        HomeSection.TopList, HomeSection.SpeedDial -> 1
        in inPlace -> 2
        is HomeSection.HomePageSection -> if (section.own) 13 else 2
        HomeSection.MusicVideos -> 3
        HomeSection.NewReleases -> LAST_BESIDE_YOUTUBE
        HomeSection.CoversAndRemixes -> 5
        HomeSection.LivePerformances -> 6
        HomeSection.MoodAndGenres -> 7
        HomeSection.SuggestedForYou -> if (HomeSection.TopList in sections) 8 else 1
        HomeSection.AiRecommendations -> 9
        HomeSection.QuickPicks -> 10
        HomeSection.KeepListening -> 11
        HomeSection.DailyDiscover -> 12
        is HomeSection.SimilarRecommendation -> 14
        HomeSection.TopArtists -> 15
    }

    return sections
        .filterNot { section ->
            when (section) {
                HomeSection.QuickPicks -> sent("quick picks")
                HomeSection.KeepListening -> sent("listen again", "forgotten favorites")
                HomeSection.NewReleases -> sent("new release")
                else -> false
            }
        }
        .filter { youTubeDone || rank(it) <= LAST_BESIDE_YOUTUBE }
        .sortedBy(::rank)
}

private const val LAST_BESIDE_YOUTUBE = 4

private val TOP_LISTS = listOf(listOf("song mixes"), listOf("trending songs"), listOf("covers and remixes", "covers & remixes"))

fun isCoversTitle(title: String) = TOP_LISTS.last().any { title.contains(it, ignoreCase = true) }

/** The rows that can stand under the big card: those of [TOP_LISTS], or any list of songs if there are none. */
fun topLists(rows: List<HomePage.Section>): List<HomePage.Section> {
    val songLists = rows.filter { row ->
        row.layoutType == SectionLayoutType.COMPACT_LIST && !isLivePerformanceSectionTitle(row.title) &&
            row.items.count { it is SongItem } >= 4
    }
    return TOP_LISTS.mapNotNull { names -> songLists.firstOrNull { row -> names.any { row.title.contains(it, ignoreCase = true) } } }
        .ifEmpty { songLists }
}

/** Whether one of [TOP_LISTS] is among [rows], so there is something to show already. */
fun hasTopList(rows: List<HomePage.Section>) =
    topLists(rows).any { row -> TOP_LISTS.flatten().any { row.title.contains(it, ignoreCase = true) } }

/** Whether every one of [TOP_LISTS] is among [rows], so there is no need to look further. */
fun hasAllTopLists(rows: List<HomePage.Section>) =
    TOP_LISTS.all { names -> topLists(rows).any { row -> names.any { row.title.contains(it, ignoreCase = true) } } }

/** The list to show after the one called [last]; any of them at first. */
fun nextTopList(rows: List<HomePage.Section>, last: String?, random: Random = Random): HomePage.Section? {
    val lists = topLists(rows)
    if (last == null) return lists.randomOrNull(random)
    return lists.getOrNull((lists.indexOfFirst { it.title == last } + 1) % lists.size.coerceAtLeast(1))
}
