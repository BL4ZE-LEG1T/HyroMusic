package hyro.music.bish4l.ui.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import hyro.music.bish4l.R
import hyro.music.bish4l.utils.AppIcon

/** Lets people pick a launcher icon. Nothing changes until they confirm. */
@Composable
fun AppIconDialog(
    current: AppIcon,
    onDismiss: () -> Unit,
    onConfirm: (AppIcon) -> Unit,
) {
    var picked by rememberSaveable { mutableStateOf(current) }

    DefaultDialog(
        onDismiss = onDismiss,
        title = { Text(stringResource(R.string.app_icon_title)) },
        buttons = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
            TextButton(onClick = { onConfirm(picked) }, enabled = picked != current) {
                Text(stringResource(R.string.app_icon_apply))
            }
        },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
        ) {
            AppIcon.entries.forEach { icon ->
                val selected = icon == picked
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .selectable(selected = selected, role = Role.RadioButton, onClick = { picked = icon })
                        .padding(vertical = 8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .border(
                                width = 3.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                shape = CircleShape,
                            )
                            .padding(6.dp),
                    ) {
                        AppIconPreview(icon, size = 64.dp)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(icon.label),
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = TextAlign.Center,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(R.string.app_icon_note),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The icon the way a round launcher crops it: the middle 72 of an adaptive icon's 108 units. */
@Composable
fun AppIconPreview(icon: AppIcon, size: Dp, modifier: Modifier = Modifier) {
    val fullSize = size * 1.5f
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape),
    ) {
        Image(
            painterResource(icon.background),
            contentDescription = null,
            modifier = Modifier.requiredSize(fullSize),
        )
        Image(
            painterResource(icon.foreground),
            contentDescription = null,
            modifier = Modifier.requiredSize(fullSize),
        )
    }
}
