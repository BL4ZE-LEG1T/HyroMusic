package hyro.music.bish4l.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import hyro.music.bish4l.R

/** One line of a settings list: a symbol, a name, and at the end what it is set to. */
class SettingsLine(
    @param:DrawableRes val icon: Int,
    val title: String,
    val description: String? = null,
    val value: String? = null,
    /** A red dot in front of [value]: something waits for the user there. */
    val isNew: Boolean = false,
    /** In place of [icon], such as the picture of the account. */
    val picture: (@Composable () -> Unit)? = null,
    val onClick: () -> Unit,
)

/** A thin outlined card with lines in it. Shows nothing without any. */
@Composable
fun SettingsCard(lines: List<SettingsLine>, modifier: Modifier = Modifier) {
    if (lines.isEmpty()) return
    Column(modifier.fillMaxWidth().frosted(RoundedCornerShape(24.dp))) {
        lines.forEachIndexed { index, line ->
            if (index > 0) SettingsDivider()
            SettingsRow(line)
        }
    }
}

@Composable
private fun SettingsRow(line: SettingsLine) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = line.onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = SettingsRowInset, vertical = 10.dp),
    ) {
        if (line.picture != null) {
            line.picture.invoke()
        } else {
            Icon(painterResource(line.icon), contentDescription = null, tint = pageInk, modifier = Modifier.size(SettingsSymbolSize))
        }
        Spacer(Modifier.width(SettingsSymbolGap))
        Column(Modifier.weight(1f)) {
            Text(line.title, style = MaterialTheme.typography.bodyLarge, color = pageInk)
            if (line.description != null) {
                Text(
                    text = line.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = pageInk.copy(alpha = SettingsQuietAlpha),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (line.value != null) {
            Spacer(Modifier.width(12.dp))
            if (line.isNew) {
                Box(Modifier.size(7.dp).background(MaterialTheme.colorScheme.error, CircleShape))
                Spacer(Modifier.width(7.dp))
            }
            Text(
                text = line.value,
                style = MaterialTheme.typography.bodyMedium,
                color = pageInk.copy(alpha = if (line.isNew) 1f else SettingsQuietAlpha),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 140.dp),
            )
        }
        Spacer(Modifier.width(6.dp))
        Icon(
            painterResource(R.drawable.settings_open),
            contentDescription = null,
            tint = pageInk.copy(alpha = 0.35f),
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
fun SettingsSearchField(query: String, onQueryChange: (String) -> Unit, modifier: Modifier = Modifier) {
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = pageInk),
        cursorBrush = SolidColor(pageInk),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { field ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.frosted(CircleShape).heightIn(min = 46.dp).padding(start = SettingsRowInset, end = 6.dp),
            ) {
                Icon(
                    painterResource(R.drawable.settings_search),
                    contentDescription = null,
                    tint = pageInk.copy(alpha = SettingsQuietAlpha),
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            stringResource(R.string.settings_search_hint),
                            style = MaterialTheme.typography.bodyLarge,
                            color = pageInk.copy(alpha = SettingsQuietAlpha),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    field()
                }
                if (query.isNotEmpty()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button) { onQueryChange("") },
                    ) {
                        Icon(
                            painterResource(R.drawable.settings_clear),
                            contentDescription = stringResource(R.string.close),
                            tint = pageInk.copy(alpha = SettingsQuietAlpha),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        },
    )
}
