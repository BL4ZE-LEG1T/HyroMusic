@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package hyro.music.bish4l.ui.screens.settings

import hyro.music.bish4l.ui.component.pageInk
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import hyro.music.bish4l.BuildConfig
import hyro.music.bish4l.LocalPlayerAwareWindowInsets
import hyro.music.bish4l.R
import hyro.music.bish4l.app.announcement.GITHUB_PAGE_URL
import hyro.music.bish4l.constants.PRIVACY_POLICY_URL
import hyro.music.bish4l.constants.TERMS_OF_SERVICE_URL
import hyro.music.bish4l.ui.component.frosted
import hyro.music.bish4l.ui.component.SettingsDivider
import hyro.music.bish4l.ui.component.SettingsHeading
import hyro.music.bish4l.ui.component.SettingsBarTitle
import hyro.music.bish4l.ui.component.SettingsTitle
import hyro.music.bish4l.app.updater.UpdateManager
import hyro.music.bish4l.app.updater.UpdateState
import hyro.music.bish4l.ui.component.IconButton
import hyro.music.bish4l.ui.utils.backToMain
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    onBack: (() -> Unit)? = null,
    highlightKey: String? = null,
    openDialogInitially: Boolean = false,
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val updateState by UpdateManager.updateState.collectAsState()
    val availableState = updateState as? UpdateState.UpdateAvailable
    val isUpdateAvailable = availableState != null

    var isManualChecking by remember { mutableStateOf(false) }

    val openPage = { url: String ->
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Toast.makeText(context, "Cannot open browser", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(openDialogInitially) {
        if (openDialogInitially) {
            UpdateManager.resetSessionDismissal()
            if (updateState !is UpdateState.UpdateAvailable && updateState !is UpdateState.Checking) {
                UpdateManager.checkForUpdate(manual = false)
            }
        }
    }

    LaunchedEffect(updateState) {
        if (isManualChecking) {
            when (updateState) {
                is UpdateState.Error -> {
                    val errorMsg = (updateState as UpdateState.Error).message
                    Toast.makeText(context, errorMsg, Toast.LENGTH_LONG).show()
                    isManualChecking = false
                }
                is UpdateState.UpToDate -> {
                    Toast.makeText(context, context.getString(R.string.app_update_uptodate), Toast.LENGTH_SHORT).show()
                    isManualChecking = false
                }
                is UpdateState.UpdateAvailable -> {
                    isManualChecking = false
                    UpdateManager.resetSessionDismissal()
                }
                else -> {}
            }
        }
    }

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { SettingsBarTitle("About & Updates") { listState.firstVisibleItemIndex > 0 } },
                navigationIcon = {
                    IconButton(
                        onClick = { onBack?.invoke() ?: navController.navigateUp() },
                        onLongClick = navController::backToMain,
                    ) {
                        Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal)
                ),
            contentPadding = PaddingValues(
                start = 16.dp,
                top = innerPadding.calculateTopPadding(),
                end = 16.dp,
                bottom = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item { SettingsTitle("About & Updates", bottom = 0.dp) }

            item {
                AboutHeroCard()
            }

            item {
                AboutGroup("System") {
                    AboutSettingRow(
                        icon = painterResource(R.drawable.settings_refresh),
                        title = "System update",
                        subtitle = when (updateState) {
                            is UpdateState.UpdateAvailable -> "Update available: ${availableState?.versionName.orEmpty()}"
                            is UpdateState.Checking -> "Checking for updates..."
                            is UpdateState.Error -> (updateState as UpdateState.Error).message
                            else -> stringResource(R.string.app_update_uptodate)
                        },
                        subtitleColor = when (updateState) {
                            is UpdateState.UpdateAvailable -> MaterialTheme.colorScheme.primary
                            is UpdateState.Error -> MaterialTheme.colorScheme.error
                            else -> pageInk.copy(alpha = 0.6f)
                        },
                        end = R.drawable.settings_open,
                        onClick = {
                            if (isUpdateAvailable) {
                                UpdateManager.resetSessionDismissal()
                            } else if (updateState !is UpdateState.Checking) {
                                isManualChecking = true
                                coroutineScope.launch {
                                    UpdateManager.checkForUpdate(true)
                                }
                                Toast.makeText(context, "Checking for updates...", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }

            item {
                AboutGroup("Developer") {
                    AboutSettingRow(
                        icon = painterResource(R.drawable.settings_content),
                        title = "Website",
                        subtitle = "hyromusic.xyz",
                        end = R.drawable.settings_outside,
                        onClick = { openPage("https://www.hyromusic.xyz/") },
                    )
                    SettingsDivider()
                    AboutSettingRow(
                        icon = painterResource(R.drawable.github),
                        title = "GitHub",
                        subtitle = GITHUB_PAGE_URL.removePrefix("https://"),
                        end = R.drawable.settings_outside,
                        onClick = { openPage(GITHUB_PAGE_URL) },
                    )
                    SettingsDivider()
                    AboutSettingRow(
                        icon = painterResource(R.drawable.ic_instagram_new),
                        title = "Instagram",
                        subtitle = "@blaze._.4",
                        end = R.drawable.settings_outside,
                        onClick = { openPage("https://instagram.com/blaze._.4") },
                    )
                }
            }

            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
                    AboutLink("Privacy Policy") { openPage(PRIVACY_POLICY_URL) }
                    AboutLink("Terms of Service") { openPage(TERMS_OF_SERVICE_URL) }
                }
            }
        }
    }
}

@Composable
private fun AboutGroup(name: String, rows: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        SettingsHeading(name)
        Column(Modifier.fillMaxWidth().frosted(RoundedCornerShape(24.dp)), content = rows)
    }
}

/** Small, but as easy to hit as a button. */
@Composable
private fun AboutLink(text: String, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, color = pageInk.copy(alpha = 0.7f), textDecoration = TextDecoration.Underline,
            style = MaterialTheme.typography.bodyMedium, maxLines = 1,
        )
    }
}

@Composable
private fun AboutHeroCard() {
    val dotColor = pageInk.copy(alpha = 0.045f)
    val lineColor = pageInk.copy(alpha = 0.06f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .frosted(RoundedCornerShape(24.dp))
            .drawBehind {
                // Dotted texture
                val dotSpacing = 18.dp.toPx()
                val dotRadius = 1.1.dp.toPx()
                var x = dotSpacing / 2
                while (x < size.width) {
                    var y = dotSpacing / 2
                    while (y < size.height) {
                        drawCircle(color = dotColor, radius = dotRadius, center = Offset(x, y))
                        y += dotSpacing
                    }
                    x += dotSpacing
                }

                // Faint circular outline arcs
                drawCircle(
                    color = lineColor,
                    radius = size.width * 0.42f,
                    center = Offset(0f, size.height * 0.2f),
                    style = Stroke(width = 1.dp.toPx())
                )
                drawCircle(
                    color = lineColor,
                    radius = size.width * 0.38f,
                    center = Offset(size.width * 0.95f, size.height * 0.85f),
                    style = Stroke(width = 1.dp.toPx())
                )
                drawCircle(
                    color = lineColor,
                    radius = size.width * 0.58f,
                    center = Offset(size.width * 0.95f, size.height * 0.85f),
                    style = Stroke(width = 1.dp.toPx())
                )
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 32.dp, horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // App Icon
            Box(
                modifier = Modifier
                    .size(86.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(R.drawable.hyro_logo),
                    contentDescription = null,
                    modifier = Modifier.size(62.dp)
                )
            }

            Spacer(Modifier.height(14.dp))

            // App Name
            Text(
                text = "Hyro Music",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = pageInk
            )

            Spacer(Modifier.height(10.dp))

            // Two pills: Version and RELEASE
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = pageInk.copy(alpha = 0.1f)
                ) {
                    Text(
                        text = BuildConfig.VERSION_NAME,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = pageInk.copy(alpha = 0.85f),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = pageInk.copy(alpha = 0.1f)
                ) {
                    Text(
                        text = if (BuildConfig.DEBUG) "DEBUG" else "RELEASE",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = pageInk.copy(alpha = 0.85f),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AboutSettingRow(
    icon: Painter,
    title: String,
    subtitle: String? = null,
    subtitleColor: Color = pageInk.copy(alpha = 0.6f),
    @DrawableRes end: Int,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painter = icon, contentDescription = null, tint = pageInk, modifier = Modifier.size(24.dp))

        Spacer(modifier = Modifier.width(16.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = pageInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = subtitleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))
        Icon(painterResource(end), contentDescription = null, tint = pageInk.copy(alpha = 0.4f), modifier = Modifier.size(20.dp))
    }
}
