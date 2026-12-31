package hyro.music.bish4l.ui.component

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import hyro.music.bish4l.R
import hyro.music.bish4l.ui.utils.scrollToOnHighlight

/** Where a setting is shown: on its normal page or on the Advanced page. */
enum class SettingLevel { EVERYDAY, ADVANCED }

/** Set by the pages that are split in an everyday and an advanced half; other pages show all they have. */
val LocalSettingLevel = staticCompositionLocalOf<SettingLevel?> { null }

private const val DisabledAlpha = 0.38f

/** A thin outlined card with settings in it, in the look of the main settings page ([SettingsCard]). */
@Composable
fun Material3SettingsGroup(
    title: String? = null,
    scrollState: ScrollState? = null,
    items: List<Material3SettingsItem>
) {
    val level = LocalSettingLevel.current
    val shown = items.filter { level == null || it.level == level }
    if (shown.isEmpty()) return

    // The split pages leave the gap to the group, because a group may have nothing to show.
    if (level != null) Spacer(Modifier.height(16.dp))
    Column(Modifier.fillMaxWidth()) {
        title?.let { SettingsHeading(it) }
        Column(Modifier.fillMaxWidth().frosted(RoundedCornerShape(24.dp)).animateContentSize()) {
            shown.forEachIndexed { index, item ->
                if (index > 0) SettingsDivider(underText = item.icon != null)
                SettingRow(item, scrollState)
            }
        }
    }
}

@Composable
private fun SettingRow(item: Material3SettingsItem, scrollState: ScrollState?) {
    val ink = if (item.enabled) pageInk else pageInk.copy(alpha = DisabledAlpha)
    val quietInk = pageInk.copy(alpha = if (item.enabled) SettingsQuietAlpha else DisabledAlpha)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .then(if (item.isHighlighted) Modifier.background(pageInk.copy(alpha = 0.12f)) else Modifier)
            .clickable(enabled = item.enabled && item.onClick != null, onClick = { item.onClick?.invoke() })
            .then(if (scrollState != null) Modifier.scrollToOnHighlight(scrollState, item.isHighlighted) else Modifier)
            .heightIn(min = 52.dp)
            .padding(horizontal = SettingsRowInset, vertical = 10.dp),
    ) {
        item.icon?.let { icon ->
            Box {
                Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(SettingsSymbolSize))
                if (item.showBadge) {
                    Box(Modifier.align(Alignment.TopEnd).size(6.dp).background(MaterialTheme.colorScheme.error, CircleShape))
                }
            }
            Spacer(Modifier.width(SettingsSymbolGap))
        }

        CompositionLocalProvider(LocalContentColor provides ink) {
            Column(Modifier.weight(1f)) {
                ProvideTextStyle(MaterialTheme.typography.bodyLarge.copy(color = ink), item.title)
                item.description?.let { description ->
                    ProvideTextStyle(MaterialTheme.typography.bodyMedium.copy(color = quietInk), description)
                }
            }
            item.value?.let { value ->
                Spacer(Modifier.width(12.dp))
                Box(Modifier.widthIn(max = 150.dp)) {
                    ProvideTextStyle(MaterialTheme.typography.bodyMedium.copy(color = quietInk, textAlign = TextAlign.End), value)
                }
            }
            if (item.trailingContent != null) {
                Spacer(Modifier.width(12.dp))
                item.trailingContent.invoke()
            } else if (item.onClick != null) {
                Spacer(Modifier.width(6.dp))
                Icon(
                    painterResource(R.drawable.settings_open),
                    contentDescription = null,
                    tint = pageInk.copy(alpha = if (item.enabled) 0.35f else 0.15f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

data class Material3SettingsItem(
    val icon: Painter? = null,
    val title: @Composable () -> Unit,
    val description: (@Composable () -> Unit)? = null,
    /** What it is set to, at the end of the line. For short texts; a long one goes in [description]. */
    val value: (@Composable () -> Unit)? = null,
    val trailingContent: (@Composable () -> Unit)? = null,
    val showBadge: Boolean = false,
    val isHighlighted: Boolean = false,
    val enabled: Boolean = true,
    val level: SettingLevel = SettingLevel.ADVANCED,
    val onClick: (() -> Unit)? = null
)
