

package hyro.music.bish4l.ui.screens.settings

import hyro.music.bish4l.ui.component.listenTogetherOffered
import hyro.music.bish4l.R
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment

import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.navigation.NavController
import hyro.music.bish4l.BuildConfig
import hyro.music.bish4l.LocalPlayerAwareWindowInsets
import hyro.music.bish4l.ui.component.IconButton
import hyro.music.bish4l.ui.component.Material3SettingsGroup
import hyro.music.bish4l.ui.component.Material3SettingsItem
import hyro.music.bish4l.ui.screens.Screens
import hyro.music.bish4l.ui.utils.backToMain
import hyro.music.bish4l.ui.utils.rememberIosOverscrollFactory
import hyro.music.bish4l.app.updater.getUpdateAvailableState


@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun SettingsScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
highlightKey: String? = null) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val isUpdateAvailable = getUpdateAvailableState(context) && hyro.music.bish4l.app.updater.getAutoUpdateCheckSetting(context)

    var searchQuery by rememberSaveable { mutableStateOf("") }
    val searchLower = searchQuery.lowercase()

    val accountText = stringResource(R.string.account)
    val appearanceText = stringResource(R.string.appearance)
    val playerText = stringResource(R.string.player_and_audio)
    val contentText = stringResource(R.string.content)
    val aiLyricsText = stringResource(R.string.ai_lyrics_translation)
    val privacyText = stringResource(R.string.privacy)
    val storageText = stringResource(R.string.storage)
    val backupText = stringResource(R.string.backup_restore)
    val advancedText = stringResource(R.string.advanced_settings)
    val advancedDesc = stringResource(R.string.advanced_settings_desc)
    val aboutAndUpdatesText = "About & Updates"
    
    val accountDesc = stringResource(R.string.setting_desc_account)
    val appearanceDesc = stringResource(R.string.setting_desc_appearance)
    val playerDesc = stringResource(R.string.setting_desc_player)
    val contentDesc = stringResource(R.string.setting_desc_content)
    val aiLyricsDesc = stringResource(R.string.setting_desc_ai)
    val privacyDesc = stringResource(R.string.setting_desc_privacy)
    val storageDesc = stringResource(R.string.setting_desc_storage)
    val backupDesc = stringResource(R.string.setting_desc_backup)
    val aboutDesc = stringResource(R.string.setting_desc_about)

    val scrollState = rememberScrollState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateFlow.collectAsState()
    val isTransitionRunning = lifecycleState != Lifecycle.State.RESUMED

    val iosOverscrollFactory = rememberIosOverscrollFactory(
        isTransitionRunning = { isTransitionRunning }
    )

    DisposableEffect(Unit) {
        iosOverscrollFactory.reset()
        onDispose {
            iosOverscrollFactory.reset()
        }
    }

    CompositionLocalProvider(LocalOverscrollFactory provides iosOverscrollFactory) {
        Column(
            Modifier
                .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal))
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp)
        ) {
        Spacer(
            Modifier.windowInsetsPadding(
                LocalPlayerAwareWindowInsets.current.only(
                    WindowInsetsSides.Top
                )
            )
        )
        Text(
            text = stringResource(R.string.settings),
            style = MaterialTheme.typography.displaySmall.copy(
                fontWeight = FontWeight.SemiBold
            ),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 8.dp, top = 24.dp, bottom = 16.dp)
        )

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(stringResource(R.string.search)) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = stringResource(R.string.search)
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { searchQuery = "" }) {
                        Icon(
                            imageVector = Icons.Rounded.Clear,
                            contentDescription = "Clear"
                        )
                    }
                }
            },
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 8.dp, bottom = 16.dp)
        )

        val accountMatches = accountText.lowercase().contains(searchLower) || accountDesc.lowercase().contains(searchLower)
        val playerMatches = playerText.lowercase().contains(searchLower) || playerDesc.lowercase().contains(searchLower)
        val contentMatches = contentText.lowercase().contains(searchLower) || contentDesc.lowercase().contains(searchLower)
        val aiMatches = aiLyricsText.lowercase().contains(searchLower) || aiLyricsDesc.lowercase().contains(searchLower)
        val appearanceMatches = appearanceText.lowercase().contains(searchLower) || appearanceDesc.lowercase().contains(searchLower)
        val privacyMatches = privacyText.lowercase().contains(searchLower) || privacyDesc.lowercase().contains(searchLower)
        val storageMatches = storageText.lowercase().contains(searchLower) || storageDesc.lowercase().contains(searchLower)
        val backupMatches = backupText.lowercase().contains(searchLower) || backupDesc.lowercase().contains(searchLower)
        val advancedMatches = advancedText.lowercase().contains(searchLower) || advancedDesc.lowercase().contains(searchLower)
        val aboutMatches = aboutAndUpdatesText.lowercase().contains(searchLower) || aboutDesc.lowercase().contains(searchLower) || "updates".contains(searchLower)

        val accountItem = Material3SettingsItem(
            isHighlighted = (highlightKey == accountText),
            icon = painterResource(R.drawable.account),
            title = { Text(accountText) },
            description = { Text(accountDesc) },
            showChevron = true,
            onClick = { navController.navigate("settings/account") }
        )

        val playerItem = Material3SettingsItem(
            isHighlighted = (highlightKey == playerText),
            icon = painterResource(R.drawable.play),
            title = { Text(playerText) },
            description = { Text(playerDesc) },
            showChevron = true,
            onClick = { navController.navigate("settings/player") }
        )

        val contentItem = Material3SettingsItem(
            isHighlighted = (highlightKey == contentText),
            icon = painterResource(R.drawable.language),
            title = { Text(contentText) },
            description = { Text(contentDesc) },
            showChevron = true,
            onClick = { navController.navigate("settings/content") }
        )

        val aiLyricsItem = Material3SettingsItem(
            isHighlighted = (highlightKey == aiLyricsText),
            customIcon = {
                Text(
                    text = "Ai",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    color = if (highlightKey == aiLyricsText)
                        MaterialTheme.colorScheme.primary
                    else
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.9f)
                )
            },
            title = { Text(aiLyricsText) },
            description = { Text(aiLyricsDesc) },
            showChevron = true,
            onClick = { navController.navigate("settings/ai") }
        )

        val appearanceItem = Material3SettingsItem(
            isHighlighted = (highlightKey == appearanceText),
            icon = painterResource(R.drawable.palette),
            title = { Text(appearanceText) },
            description = { Text(appearanceDesc) },
            showChevron = true,
            onClick = { navController.navigate("settings/appearance") }
        )

        val privacyItem = Material3SettingsItem(
            isHighlighted = (highlightKey == privacyText),
            icon = painterResource(R.drawable.security),
            title = { Text(privacyText) },
            description = { Text(privacyDesc) },
            showChevron = true,
            onClick = { navController.navigate("settings/privacy") }
        )

        val storageItem = Material3SettingsItem(
            isHighlighted = (highlightKey == storageText),
            icon = painterResource(R.drawable.storage),
            title = { Text(storageText) },
            description = { Text(storageDesc) },
            showChevron = true,
            onClick = { navController.navigate("settings/storage") }
        )

        val backupItem = Material3SettingsItem(
            isHighlighted = (highlightKey == backupText),
            icon = painterResource(R.drawable.restore),
            title = { Text(backupText) },
            description = { Text(backupDesc) },
            showChevron = true,
            onClick = { navController.navigate("settings/backup_restore") }
        )

        val advancedItem = Material3SettingsItem(
            isHighlighted = (highlightKey == advancedText),
            icon = painterResource(R.drawable.tune),
            title = { Text(advancedText) },
            description = { Text(advancedDesc) },
            showChevron = true,
            onClick = { navController.navigate("settings/advanced") }
        )

        val aboutItem = Material3SettingsItem(
            isHighlighted = (highlightKey == aboutAndUpdatesText),
            icon = painterResource(if (isUpdateAvailable) R.drawable.ic_stat_hyro else R.drawable.info),
            title = { Text(aboutAndUpdatesText) },
            description = if (isUpdateAvailable) {
                {
                    Text(
                        text = stringResource(R.string.update_available),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            } else {
                { Text(aboutDesc) }
            },
            showChevron = true,
            onClick = { navController.navigate("settings/about") }
        )

        val accountGroup = if (accountMatches) listOf(accountItem) else emptyList()
        val listeningGroup = buildList {
            if (playerMatches) add(playerItem)
            if (contentMatches) add(contentItem)
            if (aiMatches) add(aiLyricsItem)
        }
        val appearanceGroup = if (appearanceMatches) listOf(appearanceItem) else emptyList()
        val dataGroup = buildList {
            if (privacyMatches) add(privacyItem)
            if (storageMatches) add(storageItem)
            if (backupMatches) add(backupItem)
        }
        val aboutGroup = buildList {
            if (advancedMatches) add(advancedItem)
            if (aboutMatches) add(aboutItem)
        }

        val listenTogetherOffered = listenTogetherOffered()
        val matchedSubSettings = if (searchQuery.isNotEmpty()) {
            getAllSearchableSettings().filter { listenTogetherOffered || it.route != "settings/integrations/listen_together" }
                .filter { 
                    it.title.lowercase().contains(searchLower) || 
                    (it.description?.lowercase()?.contains(searchLower) == true)
                }
                .map { setting ->
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.search),
                        title = { Text(setting.title) },
                        description = { 
                            if (setting.description != null) {
                                Text("${setting.category} • ${setting.description}") 
                            } else {
                                Text(setting.category)
                            }
                        },
                        showChevron = true,
                        onClick = { 
                            val encodedTitle = android.net.Uri.encode(setting.title)
                            val finalRoute = if (setting.route.contains("?")) "${setting.route}&highlightKey=$encodedTitle" else "${setting.route}?highlightKey=$encodedTitle"
                            navController.navigate(finalRoute)
                        }
                    )
                }
        } else {
            emptyList()
        }

        val allGroups = listOf(accountGroup, listeningGroup, appearanceGroup, dataGroup, aboutGroup)
        val hasAnyItem = allGroups.any { it.isNotEmpty() } || matchedSubSettings.isNotEmpty()

        if (!hasAnyItem && searchQuery.isNotEmpty()) {
            Spacer(modifier = Modifier.height(32.dp))
            Text(
                text = "No settings found for \"$searchQuery\"",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            )
        } else {
            Spacer(modifier = Modifier.height(16.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp)
            ) {
                if (accountGroup.isNotEmpty()) {
                    Material3SettingsGroup(scrollState = scrollState, showChevron = true, items = accountGroup)
                }
                if (listeningGroup.isNotEmpty()) {
                    Material3SettingsGroup(scrollState = scrollState, showChevron = true, items = listeningGroup)
                }
                if (appearanceGroup.isNotEmpty()) {
                    Material3SettingsGroup(scrollState = scrollState, showChevron = true, items = appearanceGroup)
                }
                if (dataGroup.isNotEmpty()) {
                    Material3SettingsGroup(scrollState = scrollState, showChevron = true, items = dataGroup)
                }
                if (aboutGroup.isNotEmpty()) {
                    Material3SettingsGroup(scrollState = scrollState, showChevron = true, items = aboutGroup)
                }
                if (matchedSubSettings.isNotEmpty()) {
                    Material3SettingsGroup(scrollState = scrollState, showChevron = true, items = matchedSubSettings)
                }
            }
        }
        
        Spacer(modifier = Modifier.height(50.dp))
        Spacer(
            Modifier.windowInsetsPadding(
                LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom)
            )
        )
    }
    }

    TopAppBar(
        title = {
            androidx.compose.animation.AnimatedVisibility(
                visible = scrollState.value > 100,
                enter = androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.fadeOut()
            ) {
                Text(
                    text = stringResource(R.string.settings),
                    style = MaterialTheme.typography.titleLarge
                )
            }
        },
        navigationIcon = {
            IconButton(
                onClick = navController::navigateUp,
                onLongClick = navController::backToMain
            ) {
                Icon(
                    painterResource(R.drawable.arrow_back),
                    contentDescription = null
                )
            }
        }
    )
}
