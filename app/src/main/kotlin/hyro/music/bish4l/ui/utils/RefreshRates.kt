package hyro.music.bish4l.ui.utils

import android.view.Display
import kotlin.math.abs
import kotlin.math.roundToInt

/** No speed chosen yet: use the fastest one the screen has. */
const val FASTEST_REFRESH_RATE = 0

private val COMMON_REFRESH_RATES = setOf(60, 90, 120, 144, 165, 240)

/**
 * The speeds a listener can choose from, slowest first: the common ones this screen has, and always
 * its fastest. Screens also list very low ones, for battery saving, and in-between ones.
 */
fun refreshRateChoices(supported: List<Float>): List<Int> {
    val rates = supported.map { it.roundToInt() }.distinct().sorted()
    return rates.filter { it in COMMON_REFRESH_RATES || it == rates.last() }
}

/** The one of [choices] that [choice] stands for. A phone without that speed uses the nearest. */
fun selectedRefreshRate(choices: List<Int>, choice: Int): Int? =
    if (choice == FASTEST_REFRESH_RATE) choices.maxOrNull()
    else choices.sortedDescending().minByOrNull { abs(it - choice) }

/** The exact speed to ask this screen for, or null when it lists none. */
fun wantedRefreshRate(supported: List<Float>, highRefreshRate: Boolean, choice: Int): Float? {
    val wanted = if (highRefreshRate) selectedRefreshRate(refreshRateChoices(supported), choice) ?: return null else 60
    return supported.minByOrNull { abs(it - wanted) }
}

/** The display modes that keep the current resolution, so choosing a speed never changes the sharpness. */
fun Display.modesAtThisResolution(): List<Display.Mode> {
    val now = mode
    val all = supportedModes.toList()
    return all.filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }.ifEmpty { all }
}
