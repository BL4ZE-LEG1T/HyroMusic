@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package hyro.music.bish4l.ui.screens.settings

import hyro.music.bish4l.ui.component.pageInk
import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import hyro.music.bish4l.BuildConfig
import hyro.music.bish4l.LocalPlayerAwareWindowInsets
import hyro.music.bish4l.R
import hyro.music.bish4l.app.updater.UpdateManager
import hyro.music.bish4l.app.updater.UpdateState
import hyro.music.bish4l.app.updater.getAutoUpdateCheckSetting
import hyro.music.bish4l.app.updater.getUpdateNotificationsSetting
import hyro.music.bish4l.app.updater.saveAutoUpdateCheckSetting
import hyro.music.bish4l.app.updater.saveUpdateAvailableState
import hyro.music.bish4l.app.updater.saveUpdateNotificationsSetting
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
    var autoUpdateEnabled by remember { mutableStateOf(getAutoUpdateCheckSetting(context)) }
    var updateNotificationsEnabled by remember { mutableStateOf(getUpdateNotificationsSetting(context)) }
    val coroutineScope = rememberCoroutineScope()
    val updateState by UpdateManager.updateState.collectAsState()
    val availableState = updateState as? UpdateState.UpdateAvailable
    val isUpdateAvailable = availableState != null

    var isManualChecking by remember { mutableStateOf(false) }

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

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "About & Updates",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = { onBack?.invoke() ?: navController.navigateUp() },
                        onLongClick = navController::backToMain,
                    ) {
                        Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
                    }
                },
                windowInsets = TopAppBarDefaults.windowInsets,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal)
                ),
            contentPadding = PaddingValues(
                start = 16.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                end = 16.dp,
                bottom = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // 1. Hero Card
            item {
                AboutHeroCard()
            }

            // 2. Section "App Updates"
            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "App Updates",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = pageInk.copy(alpha = 0.7f),
                        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
                    )
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // Row 1: System update
                            AboutSettingRow(
                                icon = painterResource(R.drawable.update),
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
                                trailing = {
                                    Icon(
                                        painter = painterResource(R.drawable.chevron_right_px),
                                        contentDescription = null,
                                        tint = pageInk.copy(alpha = 0.4f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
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

                            HorizontalDivider(
                                modifier = Modifier.padding(start = 72.dp, end = 16.dp),
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )

                            // Row 2: Version
                            AboutSettingRow(
                                icon = painterResource(R.drawable.info),
                                title = "Version",
                                subtitle = BuildConfig.VERSION_NAME,
                                trailing = {
                                    Icon(
                                        painter = painterResource(R.drawable.chevron_right_px),
                                        contentDescription = null,
                                        tint = pageInk.copy(alpha = 0.4f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                onClick = {
                                    Toast.makeText(context, "Hyro Music v${BuildConfig.VERSION_NAME}", Toast.LENGTH_SHORT).show()
                                }
                            )

                            HorizontalDivider(
                                modifier = Modifier.padding(start = 72.dp, end = 16.dp),
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )

                            // Row 3: Automatic update check
                            AboutSettingRow(
                                icon = painterResource(R.drawable.update),
                                title = stringResource(R.string.auto_update_check),
                                subtitle = stringResource(R.string.auto_update_check_subtitle),
                                trailing = {
                                    Switch(
                                        checked = autoUpdateEnabled,
                                        onCheckedChange = { enabled ->
                                            autoUpdateEnabled = enabled
                                            saveAutoUpdateCheckSetting(context, enabled)
                                            UpdateManager.scheduleBackgroundChecks(context)
                                            if (!enabled) {
                                                saveUpdateAvailableState(context, false)
                                            }
                                        },
                                        thumbContent = {
                                            Icon(
                                                painter = painterResource(
                                                    id = if (autoUpdateEnabled) R.drawable.check else R.drawable.close
                                                ),
                                                contentDescription = null,
                                                modifier = Modifier.size(SwitchDefaults.IconSize)
                                            )
                                        }
                                    )
                                },
                                onClick = {
                                    autoUpdateEnabled = !autoUpdateEnabled
                                    saveAutoUpdateCheckSetting(context, autoUpdateEnabled)
                                    UpdateManager.scheduleBackgroundChecks(context)
                                    if (!autoUpdateEnabled) {
                                        saveUpdateAvailableState(context, false)
                                    }
                                }
                            )

                            HorizontalDivider(
                                modifier = Modifier.padding(start = 72.dp, end = 16.dp),
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )

                            // Row 4: Update Notifications
                            AboutSettingRow(
                                icon = painterResource(R.drawable.notification),
                                title = stringResource(R.string.update_notifications),
                                subtitle = stringResource(R.string.update_notifications_subtitle),
                                trailing = {
                                    Switch(
                                        checked = updateNotificationsEnabled,
                                        onCheckedChange = { enabled ->
                                            updateNotificationsEnabled = enabled
                                            saveUpdateNotificationsSetting(context, enabled)
                                            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                                    (context as? Activity)?.let {
                                                        ActivityCompat.requestPermissions(it, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1000)
                                                    }
                                                }
                                            }
                                        },
                                        thumbContent = {
                                            Icon(
                                                painter = painterResource(
                                                    id = if (updateNotificationsEnabled) R.drawable.check else R.drawable.close
                                                ),
                                                contentDescription = null,
                                                modifier = Modifier.size(SwitchDefaults.IconSize)
                                            )
                                        }
                                    )
                                },
                                onClick = {
                                    updateNotificationsEnabled = !updateNotificationsEnabled
                                    saveUpdateNotificationsSetting(context, updateNotificationsEnabled)
                                    if (updateNotificationsEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                            (context as? Activity)?.let {
                                                ActivityCompat.requestPermissions(it, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1000)
                                            }
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // 3. Section "Developer"
            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Developer",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = pageInk.copy(alpha = 0.7f),
                        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
                    )
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            // Website
                            AboutSettingRow(
                                icon = painterResource(R.drawable.website),
                                title = "Website",
                                subtitle = "hyromusic.xyz",
                                trailing = {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_open_in_new),
                                        contentDescription = null,
                                        tint = pageInk.copy(alpha = 0.4f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                onClick = {
                                    try {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.hyromusic.xyz/")).apply {
                                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                        }
                                        context.startActivity(intent)
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Cannot open browser", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )

                            HorizontalDivider(
                                modifier = Modifier.padding(start = 72.dp, end = 16.dp),
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )

                            // Instagram
                            AboutSettingRow(
                                icon = painterResource(R.drawable.ic_instagram_new),
                                title = "Instagram",
                                subtitle = "@blaze._.4",
                                trailing = {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_open_in_new),
                                        contentDescription = null,
                                        tint = pageInk.copy(alpha = 0.4f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                onClick = {
                                    try {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://instagram.com/blaze._.4")).apply {
                                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                        }
                                        context.startActivity(intent)
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Cannot open Instagram", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutHeroCard() {
    val dotColor = pageInk.copy(alpha = 0.045f)
    val lineColor = pageInk.copy(alpha = 0.06f)
    Card(
        modifier = Modifier
            .fillMaxWidth()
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
            },
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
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
                    color = MaterialTheme.colorScheme.surfaceContainerHighest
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
                    color = MaterialTheme.colorScheme.surfaceContainerHighest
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
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = icon,
                contentDescription = null,
                tint = pageInk.copy(alpha = 0.9f),
                modifier = Modifier.size(22.dp)
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                color = pageInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 13.sp,
                    color = subtitleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (trailing != null) {
            Spacer(modifier = Modifier.width(12.dp))
            trailing()
        }
    }
}
