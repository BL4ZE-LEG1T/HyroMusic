package hyro.music.bish4l.ui.screens

import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.innertube.utils.parseCookieString
import hyro.music.bish4l.BuildConfig
import hyro.music.bish4l.R
import hyro.music.bish4l.constants.AccountEmailKey
import hyro.music.bish4l.constants.InnerTubeCookieKey
import hyro.music.bish4l.constants.PRIVACY_POLICY_URL
import hyro.music.bish4l.constants.SpotifyAccessTokenKey
import hyro.music.bish4l.constants.SpotifyAccountNameKey
import hyro.music.bish4l.constants.SpotifySpDcKey
import hyro.music.bish4l.constants.TERMS_OF_SERVICE_URL
import hyro.music.bish4l.ui.component.FrostedPopup
import hyro.music.bish4l.utils.rememberPreference
import hyro.music.bish4l.viewmodels.HomeViewModel

@Composable
fun SettingDialoge(
    onDismissRequest: () -> Unit,
    onNavigate: (String) -> Unit,
    homeViewModel: HomeViewModel,
    anchor: Rect? = null,
) {
    val uriHandler = LocalUriHandler.current
    val (innerTubeCookie, _) = rememberPreference(InnerTubeCookieKey, "")
    val isLoggedIn = remember(innerTubeCookie) {
        innerTubeCookie.isNotEmpty() && "SAPISID" in parseCookieString(innerTubeCookie)
    }

    val (accountEmail, _) = rememberPreference(AccountEmailKey, "")
    val accountName by homeViewModel.accountName.collectAsState()
    val accountImageUrl by homeViewModel.accountImageUrl.collectAsState()

    val (spotifySpDc) = rememberPreference(SpotifySpDcKey, "")
    val (spotifyAccessToken) = rememberPreference(SpotifyAccessTokenKey, "")
    val (spotifyAccountName) = rememberPreference(SpotifyAccountNameKey, "")
    val isSpotifyConnected = remember(spotifySpDc, spotifyAccessToken, spotifyAccountName) {
        spotifySpDc.isNotBlank() || spotifyAccessToken.isNotBlank() || spotifyAccountName.isNotBlank()
    }

    FrostedPopup(anchor = anchor, onDismiss = onDismissRequest) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 8.dp),
        ) {
            FrostedSectionTitle("Account")

            FrostedAccountRow(
                icon = painterResource(R.drawable.account),
                title = if (isLoggedIn) accountName else "Anonymous",
                description = if (isLoggedIn) accountEmail.ifEmpty { "Logged In" } else "Not Logged In",
                trailingContent = if (isLoggedIn && !accountImageUrl.isNullOrBlank()) {
                    {
                        AsyncImage(
                            model = accountImageUrl,
                            contentDescription = "Profile Photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape),
                        )
                    }
                } else null,
                onClick = {
                    onDismissRequest()
                    if (isLoggedIn) onNavigate("settings/account") else onNavigate("login")
                },
            )

            val spotifyTitle = if (!isSpotifyConnected) {
                stringResource(R.string.import_from_spotify)
            } else if (spotifyAccountName.isNotBlank()) {
                stringResource(R.string.spotify_connected_as, spotifyAccountName)
            } else {
                stringResource(R.string.spotify_connected)
            }

            FrostedAccountRow(
                icon = painterResource(R.drawable.ic_spotify),
                title = spotifyTitle,
                description = stringResource(R.string.import_from_spotify_desc),
                onClick = {
                    onDismissRequest()
                    onNavigate("settings/spotify_import")
                },
            )

            FrostedSectionDivider()
            FrostedSectionTitle("App")

            FrostedAccountRow(
                icon = painterResource(R.drawable.settings),
                title = stringResource(R.string.settings),
                description = stringResource(R.string.setting_desc_settings_main),
                onClick = {
                    onDismissRequest()
                    onNavigate("settings")
                },
            )

            FrostedAccountRow(
                icon = painterResource(R.drawable.info),
                title = "About & Updates",
                trailingContent = {
                    Text(
                        text = BuildConfig.VERSION_NAME,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.72f),
                    )
                },
                onClick = {
                    onDismissRequest()
                    onNavigate("settings/about")
                },
            )

            FrostedSectionDivider()

            val footerColor = Color.White.copy(alpha = 0.72f)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = "Privacy Policy",
                    style = MaterialTheme.typography.bodySmall,
                    color = footerColor,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { uriHandler.openUri(PRIVACY_POLICY_URL) }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
                Text(
                    text = " • ",
                    color = footerColor,
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = "Terms of Service",
                    style = MaterialTheme.typography.bodySmall,
                    color = footerColor,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { uriHandler.openUri(TERMS_OF_SERVICE_URL) }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun FrostedSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        ),
        color = Color.White.copy(alpha = 0.72f),
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
private fun FrostedSectionDivider() {
    HorizontalDivider(
        color = Color.White.copy(alpha = 0.10f),
        thickness = 0.5.dp,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
private fun FrostedAccountRow(
    icon: Painter,
    title: String,
    description: String? = null,
    trailingContent: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(14.dp))
            .then(
                if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = icon,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.90f),
            modifier = Modifier.size(22.dp),
        )

        Spacer(modifier = Modifier.width(16.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (!description.isNullOrEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                    ),
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (trailingContent != null) {
            Spacer(modifier = Modifier.width(12.dp))
            trailingContent()
        }
    }
}
