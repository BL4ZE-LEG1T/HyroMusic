package hyro.music.bish4l.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import hyro.music.bish4l.R

/** The top of every playlist page: cover, name, song count, and Shuffle, Play and one more button. */
@Composable
fun CollectionHeader(
    title: String,
    details: String,
    onShuffle: () -> Unit,
    onPlay: () -> Unit,
    trailing: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    owner: String? = null,
    explicit: Boolean = false,
    isPlaying: Boolean = false,
    below: @Composable () -> Unit = {},
    cover: @Composable BoxScope.() -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 20.dp),
    ) {
        Box(
            modifier = Modifier
                .then(
                    if (LocalConfiguration.current.screenWidthDp > 600) Modifier.size(300.dp)
                    else Modifier.fillMaxWidth().padding(horizontal = 48.dp).aspectRatio(1f)
                )
                .clip(RoundedCornerShape(16.dp)),
            content = cover,
        )

        Spacer(Modifier.height(24.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = pageInk,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 32.dp),
        )
        if (!owner.isNullOrBlank()) {
            Text(
                text = owner,
                style = MaterialTheme.typography.bodyLarge,
                color = pageInk.copy(alpha = 0.85f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 4.dp),
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 32.dp, end = 32.dp, top = 6.dp),
        ) {
            if (explicit) {
                Icon(
                    painter = painterResource(R.drawable.explicit),
                    contentDescription = stringResource(R.string.explicit),
                    tint = pageInk.copy(alpha = 0.7f),
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = details,
                style = MaterialTheme.typography.bodyMedium,
                color = pageInk.copy(alpha = 0.7f),
            )
        }

        Spacer(Modifier.height(20.dp))
        CollectionActions(
            onShuffle = onShuffle,
            onPlay = onPlay,
            isPlaying = isPlaying,
            trailing = trailing,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        below()
    }
}

/** Shuffle, a wide Play, and one button that depends on the page. */
@Composable
fun CollectionActions(
    onShuffle: () -> Unit,
    onPlay: () -> Unit,
    trailing: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = false,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.widthIn(max = 420.dp).fillMaxWidth(),
    ) {
        FrostedRoundButton(R.drawable.shuffle, stringResource(R.string.shuffle), onShuffle)
        val onPill = MaterialTheme.colorScheme.surface.copy(alpha = 1f)
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .height(50.dp)
                .clip(CircleShape)
                .background(pageInk)
                .clickable(role = Role.Button, onClick = onPlay),
        ) {
            Icon(
                painter = painterResource(if (isPlaying) R.drawable.pause_applemusic else R.drawable.play_applemusic),
                contentDescription = null,
                tint = onPill,
                modifier = Modifier.size(26.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(if (isPlaying) R.string.pause else R.string.play),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = onPill,
                maxLines = 1,
            )
        }
        trailing()
    }
}
