

package hyro.music.bish4l.ui.screens.settings

import android.content.Intent

import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.navigation.NavController
import hyro.music.bish4l.LocalPlayerAwareWindowInsets
import hyro.music.bish4l.R
import hyro.music.bish4l.ui.component.SettingsBarTitle
import hyro.music.bish4l.ui.component.SettingsTitle
import hyro.music.bish4l.ui.component.SettingsSwitch
import hyro.music.bish4l.constants.AppLanguageKey
import hyro.music.bish4l.constants.ContentCountryKey
import hyro.music.bish4l.constants.ContentLanguageKey
import hyro.music.bish4l.constants.SuggestionRegionKey
import hyro.music.bish4l.constants.SuggestionRegionSlugToName
import hyro.music.bish4l.ui.screens.search.suggestions.SuggestionRegionSheet
import hyro.music.bish4l.constants.CountryCodeToName
import hyro.music.bish4l.constants.EnableBetterLyricsKey
import hyro.music.bish4l.constants.EnableKugouKey
import hyro.music.bish4l.constants.EnableLrcLibKey
import hyro.music.bish4l.constants.EnableSimpMusicKey
import hyro.music.bish4l.constants.EnableYouLyPlusKey
import hyro.music.bish4l.constants.EnablePaxsenixKey
import hyro.music.bish4l.constants.FetchFasterLyricsKey

import hyro.music.bish4l.constants.HideExplicitKey
import hyro.music.bish4l.constants.HideVideoSongsKey
import hyro.music.bish4l.constants.HideYoutubeShortsKey
import hyro.music.bish4l.constants.SponsorBlockEnabledKey
import hyro.music.bish4l.constants.AlbumCanvasEnabledKey
import hyro.music.bish4l.constants.DEFAULT_ALBUM_CANVAS
import hyro.music.bish4l.constants.LanguageCodeToName
import hyro.music.bish4l.constants.LyricsProviderOrderKey
import hyro.music.bish4l.constants.ProxyEnabledKey
import hyro.music.bish4l.constants.ProxyPasswordKey
import hyro.music.bish4l.constants.ProxyTypeKey
import hyro.music.bish4l.constants.ProxyUrlKey
import hyro.music.bish4l.constants.ProxyUsernameKey
import hyro.music.bish4l.constants.SYSTEM_DEFAULT
import hyro.music.bish4l.constants.ShowArtistDescriptionKey
import hyro.music.bish4l.constants.ShowArtistSubscriberCountKey
import hyro.music.bish4l.constants.ShowMonthlyListenersKey
import hyro.music.bish4l.constants.ShowArtistVideoKey
import hyro.music.bish4l.constants.ShowArtistBackgroundVideoKey
import hyro.music.bish4l.ui.component.EnumDialog
import hyro.music.bish4l.ui.component.IconButton
import hyro.music.bish4l.ui.component.Material3SettingsGroup
import hyro.music.bish4l.ui.component.LocalSettingLevel
import hyro.music.bish4l.ui.component.Material3SettingsItem
import hyro.music.bish4l.ui.component.SettingLevel
import hyro.music.bish4l.ui.utils.backToMain
import hyro.music.bish4l.utils.rememberEnumPreference
import hyro.music.bish4l.utils.rememberPreference
import androidx.compose.ui.text.font.FontWeight
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import com.music.innertube.models.IpVersion
import hyro.music.bish4l.constants.IpVersionKey

import hyro.music.bish4l.lyrics.LyricsProviderRegistry
import hyro.music.bish4l.ui.component.DraggableLyricsProviderItem
import hyro.music.bish4l.ui.component.DraggableLyricsProviderList
import androidx.compose.runtime.mutableStateListOf
import hyro.music.bish4l.utils.PlaybackLogManager
import hyro.music.bish4l.ui.component.PlaybackLogsDialog
import androidx.compose.runtime.collectAsState
import java.net.Proxy

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContentSettings(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
highlightKey: String? = null) {
    val scrollState = androidx.compose.foundation.rememberScrollState()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    
    val (appLanguage, onAppLanguageChange) = rememberPreference(key = AppLanguageKey, defaultValue = SYSTEM_DEFAULT)

    val (contentLanguage, onContentLanguageChange) = rememberPreference(key = ContentLanguageKey, defaultValue = "system")
    val (contentCountry, onContentCountryChange) = rememberPreference(key = ContentCountryKey, defaultValue = "system")
    val (suggestionRegion, onSuggestionRegionChange) = rememberPreference(key = SuggestionRegionKey, defaultValue = "system")
    val (hideExplicit, onHideExplicitChange) = rememberPreference(key = HideExplicitKey, defaultValue = false)
    val (hideVideoSongs, onHideVideoSongsChange) = rememberPreference(key = HideVideoSongsKey, defaultValue = false)

    val (hideYoutubeShorts, onHideYoutubeShortsChange) = rememberPreference(key = HideYoutubeShortsKey, defaultValue = false)
    val (sponsorBlockEnabled, onSponsorBlockEnabledChange) = rememberPreference(key = SponsorBlockEnabledKey, defaultValue = false)
    val (showArtistDescription, onShowArtistDescriptionChange) = rememberPreference(key = ShowArtistDescriptionKey, defaultValue = true)
    val (showArtistSubscriberCount, onShowArtistSubscriberCountChange) = rememberPreference(key = ShowArtistSubscriberCountKey, defaultValue = true)
    val (showMonthlyListeners, onShowMonthlyListenersChange) = rememberPreference(key = ShowMonthlyListenersKey, defaultValue = true)
    val (showArtistVideo, onShowArtistVideoChange) = rememberPreference(key = ShowArtistVideoKey, defaultValue = true)
    val (showArtistBackgroundVideo, onShowArtistBackgroundVideoChange) = rememberPreference(key = ShowArtistBackgroundVideoKey, defaultValue = true)
    val (proxyEnabled, onProxyEnabledChange) = rememberPreference(key = ProxyEnabledKey, defaultValue = false)
    val (proxyType, onProxyTypeChange) = rememberEnumPreference(key = ProxyTypeKey, defaultValue = Proxy.Type.HTTP)
    val (proxyUrl, onProxyUrlChange) = rememberPreference(key = ProxyUrlKey, defaultValue = "host:port")
    val (proxyUsername, onProxyUsernameChange) = rememberPreference(key = ProxyUsernameKey, defaultValue = "username")
    val (proxyPassword, onProxyPasswordChange) = rememberPreference(key = ProxyPasswordKey, defaultValue = "password")
    val (enableKugou, onEnableKugouChange) = rememberPreference(key = EnableKugouKey, defaultValue = true)
    val (enableLrclib, onEnableLrclibChange) = rememberPreference(key = EnableLrcLibKey, defaultValue = true)
    val (enableBetterLyrics, onEnableBetterLyricsChange) = rememberPreference(key = EnableBetterLyricsKey, defaultValue = true)
    val (enableSimpMusic, onEnableSimpMusicChange) = rememberPreference(key = EnableSimpMusicKey, defaultValue = true)
    val (enableYouLyPlus, onEnableYouLyPlusChange) = rememberPreference(key = EnableYouLyPlusKey, defaultValue = true)
    val (enablePaxsenix, onEnablePaxsenixChange) = rememberPreference(key = EnablePaxsenixKey, defaultValue = true)
    val (fetchFasterLyrics, onFetchFasterLyricsChange) = rememberPreference(key = FetchFasterLyricsKey, defaultValue = false)

    val (lyricsProviderOrder, onLyricsProviderOrderChange) = rememberPreference(
        key = LyricsProviderOrderKey,
        defaultValue = "",
    )
    val (ipVersion, onIpVersionChange) = rememberEnumPreference(
        IpVersionKey,
        defaultValue = IpVersion.AUTO
    )
    val (albumCanvasEnabled, onAlbumCanvasEnabledChange) = rememberPreference(key = AlbumCanvasEnabledKey, defaultValue = DEFAULT_ALBUM_CANVAS)

    var showPlaybackLogsDialog by rememberSaveable { mutableStateOf(false) }
    var showSuggestionSheet by rememberSaveable { mutableStateOf(false) }
    val playbackLogs by PlaybackLogManager.logs.collectAsState()

    var showProxyConfigurationDialog by rememberSaveable {
        mutableStateOf(false)
    }

    if (showProxyConfigurationDialog) {
        var expandedDropdown by remember { mutableStateOf(false) }

        var tempProxyUrl by rememberSaveable { mutableStateOf(proxyUrl) }
        var tempProxyUsername by rememberSaveable { mutableStateOf(proxyUsername) }
        var tempProxyPassword by rememberSaveable { mutableStateOf(proxyPassword) }
        var authEnabled by rememberSaveable { mutableStateOf(proxyUsername.isNotBlank() || proxyPassword.isNotBlank()) }

        AlertDialog(
            onDismissRequest = { showProxyConfigurationDialog = false },
            title = {
                Text(stringResource(R.string.config_proxy))
            },
            text = {
                val dialogScrollState = androidx.compose.foundation.rememberScrollState()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(dialogScrollState),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ExposedDropdownMenuBox(
                        expanded = expandedDropdown,
                        onExpandedChange = { expandedDropdown = !expandedDropdown },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = proxyType.name,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.proxy_type)) },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedDropdown)
                            },
                            colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors(),
                            modifier = Modifier
                                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = expandedDropdown,
                            onDismissRequest = { expandedDropdown = false }
                        ) {
                            listOf(Proxy.Type.HTTP, Proxy.Type.SOCKS).forEach { type ->
                                DropdownMenuItem(
                                    text = { Text(type.name) },
                                    onClick = {
                                        onProxyTypeChange(type)
                                        expandedDropdown = false
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = tempProxyUrl,
                        onValueChange = { tempProxyUrl = it },
                        label = { Text(stringResource(R.string.proxy_url)) },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(stringResource(R.string.enable_authentication))
                        SettingsSwitch(
                            checked = authEnabled,
                            onCheckedChange = {
                                authEnabled = it
                                if (!it) {
                                    tempProxyUsername = ""
                                    tempProxyPassword = ""
                                }
                            }
                        )
                    }

                    AnimatedVisibility(visible = authEnabled) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = tempProxyUsername,
                                onValueChange = { tempProxyUsername = it },
                                label = { Text(stringResource(R.string.proxy_username)) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = tempProxyPassword,
                                onValueChange = { tempProxyPassword = it },
                                label = { Text(stringResource(R.string.proxy_password)) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onProxyUrlChange(tempProxyUrl)
                        onProxyUsernameChange(if (authEnabled) tempProxyUsername else "")
                        onProxyPasswordChange(if (authEnabled) tempProxyPassword else "")
                        showProxyConfigurationDialog = false
                    }
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showProxyConfigurationDialog = false
                }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    var showContentLanguageDialog by rememberSaveable {
        mutableStateOf(false)
    }

    if (showContentLanguageDialog) {
        EnumDialog(
            onDismiss = { showContentLanguageDialog = false },
            onSelect = {
                onContentLanguageChange(it)
                showContentLanguageDialog = false
            },
            title = stringResource(R.string.content_language),
            current = contentLanguage,
            values = (listOf(SYSTEM_DEFAULT) + LanguageCodeToName.keys.toList()),
            valueText = {
                LanguageCodeToName.getOrElse(it) { stringResource(R.string.system_default) }
            }
        )
    }

    var showContentCountryDialog by rememberSaveable {
        mutableStateOf(false)
    }

    if (showContentCountryDialog) {
        EnumDialog(
            onDismiss = { showContentCountryDialog = false },
            onSelect = {
                onContentCountryChange(it)
                showContentCountryDialog = false
            },
            title = stringResource(R.string.content_country),
            current = contentCountry,
            values = (listOf(SYSTEM_DEFAULT) + CountryCodeToName.keys.toList()),
            valueText = {
                CountryCodeToName.getOrElse(it) { stringResource(R.string.system_default) }
            }
        )
    }

    var showAppLanguageDialog by rememberSaveable {
        mutableStateOf(false)
    }

    if (showAppLanguageDialog) {
        EnumDialog(
            onDismiss = { showAppLanguageDialog = false },
            onSelect = {
                onAppLanguageChange(it)
                showAppLanguageDialog = false
            },
            title = stringResource(R.string.app_language),
            current = appLanguage,
            values = (listOf(SYSTEM_DEFAULT) + LanguageCodeToName.keys.toList()),
            valueText = {
                LanguageCodeToName.getOrElse(it) { stringResource(R.string.system_default) }
            }
        )
    }

    var showProviderPriorityDialog by rememberSaveable { mutableStateOf(false) }

    if (showProviderPriorityDialog) {
        val defaultOrder = LyricsProviderRegistry.getDefaultProviderOrder()
        
        val userToggleable = setOf("YouLyPlus", "Paxsenix", "BetterLyrics", "SimpMusic", "LrcLib", "Kugou")
        val enabledProviders = setOfNotNull(
            "LrcLib".takeIf { enableLrclib },
            "Kugou".takeIf { enableKugou },
            "BetterLyrics".takeIf { enableBetterLyrics },
            "SimpMusic".takeIf { enableSimpMusic },
            "YouLyPlus".takeIf { enableYouLyPlus },
            "Paxsenix".takeIf { enablePaxsenix },
        )

        
        val savedOrder = LyricsProviderRegistry.deserializeProviderOrder(lyricsProviderOrder)
        val normalizedOrder = savedOrder + defaultOrder.filter { it !in savedOrder }

        val lyricsIcon = painterResource(R.drawable.lyrics)
        val draggableItems = remember { mutableStateListOf<DraggableLyricsProviderItem>() }

        LaunchedEffect(normalizedOrder, enabledProviders) {
            val orderedEnabled = normalizedOrder.filter { it in enabledProviders }
            draggableItems.clear()
            draggableItems.addAll(
                orderedEnabled.map { name ->
                    DraggableLyricsProviderItem(
                        id = name,
                        name = LyricsProviderRegistry.getDisplayName(name),
                        icon = lyricsIcon,
                    )
                }
            )
        }

        val cardShape = AbsoluteSmoothCornerShape(30.dp, 60)
        val blockShape = AbsoluteSmoothCornerShape(22.dp, 60)
        val actionShape = AbsoluteSmoothCornerShape(18.dp, 60)

        BasicAlertDialog(onDismissRequest = { showProviderPriorityDialog = false }) {
            Surface(
                modifier = Modifier
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 360.dp),
                shape = cardShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 8.dp,
            ) {
                Column(
                    modifier = Modifier
                        .padding(horizontal = 18.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    
                    Surface(
                        shape = blockShape,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = AbsoluteSmoothCornerShape(12.dp, 60),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.lyrics),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = stringResource(R.string.lyrics_provider_priority),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        )
                                    }
                                }
                            }

                            Text(
                                text = stringResource(R.string.lyrics_provider_priority_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    
                    Surface(
                        shape = blockShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp),
                    ) {
                        DraggableLyricsProviderList(
                            items = draggableItems,
                            onItemsReordered = { reordered ->
                                val enabledOrder = reordered.map { it.id }
                                
                                val rest = normalizedOrder.filter { it !in enabledProviders }
                                onLyricsProviderOrderChange(
                                    LyricsProviderRegistry.serializeProviderOrder(enabledOrder + rest)
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                        )
                    }

                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Button(
                            onClick = { showProviderPriorityDialog = false },
                            shape = actionShape,
                        ) {
                            Text(text = stringResource(R.string.close))
                        }
                    }
                }
            }
        }
    }



    var showIpVersionDialog by rememberSaveable {
        mutableStateOf(false)
    }

    if (showIpVersionDialog) {
        EnumDialog(
            onDismiss = { showIpVersionDialog = false },
            onSelect = {
                onIpVersionChange(it)
                showIpVersionDialog = false
            },
            title = stringResource(R.string.network_ip_version),
            current = ipVersion,
            values = IpVersion.entries,
            valueText = {
                when (it) {
                    IpVersion.AUTO -> stringResource(R.string.ip_version_auto)
                    IpVersion.IPV4 -> stringResource(R.string.ip_version_ipv4)
                    IpVersion.IPV6 -> stringResource(R.string.ip_version_ipv6)
                }
            }
        )
    }

    if (showPlaybackLogsDialog) {
        PlaybackLogsDialog(
            logs = playbackLogs,
            onClear = { PlaybackLogManager.clearLogs() },
            onDismiss = { showPlaybackLogsDialog = false }
        )
    }

    if (showSuggestionSheet) {
        SuggestionRegionSheet(
            currentRegionSlug = suggestionRegion,
            onRegionSelected = { onSuggestionRegionChange(it) },
            onDismiss = { showSuggestionSheet = false }
        )
    }

    val pageTitle = stringResource(if (LocalSettingLevel.current == SettingLevel.ADVANCED) R.string.advanced_content else R.string.content)
    Column(
        Modifier
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal))
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Top)))
        SettingsTitle(pageTitle)

        Material3SettingsGroup(scrollState = scrollState, 
            title = stringResource(R.string.general),
            items = listOf(
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.content_language)),
    level = SettingLevel.EVERYDAY,
                    icon = painterResource(R.drawable.settings_content),
                    title = { Text(stringResource(R.string.content_language)) },
                    value = {
                        Text(
                            LanguageCodeToName.getOrElse(contentLanguage) { stringResource(R.string.system_default) }
                        )
                    },
                    onClick = { showContentLanguageDialog = true }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.content_country)),
    level = SettingLevel.EVERYDAY,
                    icon = painterResource(R.drawable.settings_place),
                    title = { Text(stringResource(R.string.content_country)) },
                    value = {
                        Text(
                            CountryCodeToName.getOrElse(contentCountry) { stringResource(R.string.system_default) }
                        )
                    },
                    onClick = { showContentCountryDialog = true }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == "Suggestions Region"),
                    icon = painterResource(R.drawable.settings_compass),
                    title = { Text("Suggestions Region") },
                    value = {
                        Text(
                            SuggestionRegionSlugToName.getOrElse(suggestionRegion) { "Global Charts" }
                        )
                    },
                    onClick = { showSuggestionSheet = true }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.hide_explicit)),
    level = SettingLevel.EVERYDAY,
                    icon = painterResource(R.drawable.settings_explicit),
                    title = { Text(stringResource(R.string.hide_explicit)) },
                    description = { Text(stringResource(R.string.hide_explicit_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = hideExplicit,
                            onCheckedChange = onHideExplicitChange,
                        )
                    },
                    onClick = { onHideExplicitChange(!hideExplicit) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.hide_video_songs)),
    level = SettingLevel.EVERYDAY,
                    icon = painterResource(R.drawable.settings_video),
                    title = { Text(stringResource(R.string.hide_video_songs)) },
                    description = { Text(stringResource(R.string.hide_video_songs_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = hideVideoSongs,
                            onCheckedChange = onHideVideoSongsChange,
                        )
                    },
                    onClick = { onHideVideoSongsChange(!hideVideoSongs) }
                ),

                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.hide_youtube_shorts)),
                    icon = painterResource(R.drawable.settings_no_shorts),
                    title = { Text(stringResource(R.string.hide_youtube_shorts)) },
                    description = { Text(stringResource(R.string.hide_youtube_shorts_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = hideYoutubeShorts,
                            onCheckedChange = onHideYoutubeShortsChange,
                        )
                    },
                    onClick = { onHideYoutubeShortsChange(!hideYoutubeShorts) }
                ),
                Material3SettingsItem(
                    isHighlighted = (highlightKey == stringResource(R.string.content_sponsor_block)),
                    icon = painterResource(R.drawable.settings_forward),
                    title = { Text(stringResource(R.string.content_sponsor_block)) },
                    description = { Text(stringResource(R.string.content_sponsor_block_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = sponsorBlockEnabled,
                            onCheckedChange = onSponsorBlockEnabledChange,
                        )
                    },
                    onClick = { onSponsorBlockEnabledChange(!sponsorBlockEnabled) }
                )
            )
        )

        

        Material3SettingsGroup(scrollState = scrollState, 
            title = stringResource(R.string.artist_page_settings),
            items = listOf(
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.show_artist_description)),
                    icon = painterResource(R.drawable.settings_about),
                    title = { Text(stringResource(R.string.show_artist_description)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = showArtistDescription,
                            onCheckedChange = onShowArtistDescriptionChange,
                        )
                    },
                    onClick = { onShowArtistDescriptionChange(!showArtistDescription) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.show_artist_subscriber_count)),
                    icon = painterResource(R.drawable.settings_account),
                    title = { Text(stringResource(R.string.show_artist_subscriber_count)) },
                    description = { Text(stringResource(R.string.show_artist_subscriber_count_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = showArtistSubscriberCount,
                            onCheckedChange = onShowArtistSubscriberCountChange,
                        )
                    },
                    onClick = { onShowArtistSubscriberCountChange(!showArtistSubscriberCount) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.show_artist_monthly_listeners)),
                    icon = painterResource(R.drawable.settings_account),
                    title = { Text(stringResource(R.string.show_artist_monthly_listeners)) },
                    description = { Text(stringResource(R.string.show_artist_monthly_listeners_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = showMonthlyListeners,
                            onCheckedChange = onShowMonthlyListenersChange,
                        )
                    },
                    onClick = { onShowMonthlyListenersChange(!showMonthlyListeners) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.show_artist_video)),
                    icon = painterResource(R.drawable.settings_video),
                    title = { Text(stringResource(R.string.show_artist_video)) },
                    description = { Text(stringResource(R.string.show_artist_video_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = showArtistVideo,
                            onCheckedChange = onShowArtistVideoChange,
                        )
                    },
                    onClick = { onShowArtistVideoChange(!showArtistVideo) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.show_artist_background_video)),
                    icon = painterResource(R.drawable.settings_video),
                    title = { Text(stringResource(R.string.show_artist_background_video)) },
                    description = { Text(stringResource(R.string.show_artist_background_video_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = showArtistBackgroundVideo,
                            onCheckedChange = onShowArtistBackgroundVideoChange,
                        )
                    },
                    onClick = { onShowArtistBackgroundVideoChange(!showArtistBackgroundVideo) }
                )
            )
        )

        Material3SettingsGroup(scrollState = scrollState, 
            title = stringResource(R.string.album_text),
            items = listOf(
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.show_album_canvas)),
                    icon = painterResource(R.drawable.settings_canvas),
                    title = { Text(stringResource(R.string.show_album_canvas)) },
                    description = { Text(stringResource(R.string.show_album_canvas_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = albumCanvasEnabled,
                            onCheckedChange = onAlbumCanvasEnabledChange,
                        )
                    },
                    onClick = { onAlbumCanvasEnabledChange(!albumCanvasEnabled) }
                )
            )
        )

        

        Material3SettingsGroup(scrollState = scrollState, 
            title = stringResource(R.string.app_language),
            items = listOf(
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.app_language)),
    level = SettingLevel.EVERYDAY,
                        icon = painterResource(R.drawable.settings_content),
                        title = { Text(stringResource(R.string.app_language)) },
                        description = { Text(stringResource(R.string.app_language_desc)) },
                        onClick = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_APP_LOCALE_SETTINGS,
                                    "package:${context.packageName}".toUri()
                                )
                            )
                        }
                    )
                } else {
                    Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.app_language)),
    level = SettingLevel.EVERYDAY,
                        icon = painterResource(R.drawable.settings_content),
                        title = { Text(stringResource(R.string.app_language)) },
                        description = {
                            Text(
                                LanguageCodeToName.getOrElse(appLanguage) { stringResource(R.string.system_default) }
                            )
                        },
                        onClick = { showAppLanguageDialog = true }
                    )
                }
            )
        )

        

        Material3SettingsGroup(scrollState = scrollState, 
            title = stringResource(R.string.proxy),
            items = buildList {
                add(Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.network_ip_version)),
                    icon = painterResource(R.drawable.settings_network),
                    title = { Text(stringResource(R.string.network_ip_version)) },
                    value = {
                        Text(
                            when (ipVersion) {
                                IpVersion.AUTO -> stringResource(R.string.ip_version_auto)
                                IpVersion.IPV4 -> stringResource(R.string.ip_version_ipv4)
                                IpVersion.IPV6 -> stringResource(R.string.ip_version_ipv6)
                            }
                        )
                    },
                    onClick = { showIpVersionDialog = true }
                ))
                add(
                    Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.enable_proxy)),
                        icon = painterResource(R.drawable.settings_shield),
                        title = { Text(stringResource(R.string.enable_proxy)) },
                        description = { Text(stringResource(R.string.enable_proxy_desc)) },
                        trailingContent = {
                            SettingsSwitch(
                                checked = proxyEnabled,
                                onCheckedChange = onProxyEnabledChange,
                            )
                        },
                        onClick = { onProxyEnabledChange(!proxyEnabled) }
                    )
                )
                if (proxyEnabled) {
                    add(
                        Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.config_proxy)),
                            icon = painterResource(R.drawable.settings_advanced),
                            title = { Text(stringResource(R.string.config_proxy)) },
                            description = { Text(stringResource(R.string.config_proxy_desc)) },
                            onClick = { showProxyConfigurationDialog = true }
                        )
                    )
                }
            }
        )

        

        Material3SettingsGroup(scrollState = scrollState, 
            title = stringResource(R.string.lyrics),
            items = listOf(
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.enable_lrclib)),
                    icon = painterResource(R.drawable.settings_lyrics),
                    title = { Text(stringResource(R.string.enable_lrclib)) },
                    description = { Text(stringResource(R.string.enable_lrclib_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = enableLrclib,
                            onCheckedChange = onEnableLrclibChange,
                        )
                    },
                    onClick = { onEnableLrclibChange(!enableLrclib) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.enable_kugou)),
                    icon = painterResource(R.drawable.settings_lyrics),
                    title = { Text(stringResource(R.string.enable_kugou)) },
                    description = { Text(stringResource(R.string.enable_kugou_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = enableKugou,
                            onCheckedChange = onEnableKugouChange,
                        )
                    },
                    onClick = { onEnableKugouChange(!enableKugou) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.enable_better_lyrics)),
                    icon = painterResource(R.drawable.settings_lyrics),
                    title = { Text(stringResource(R.string.enable_better_lyrics)) },
                    description = { Text(stringResource(R.string.enable_better_lyrics_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = enableBetterLyrics,
                            onCheckedChange = onEnableBetterLyricsChange,
                        )
                    },
                    onClick = { onEnableBetterLyricsChange(!enableBetterLyrics) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.enable_simpmusic)),
                    icon = painterResource(R.drawable.settings_lyrics),
                    title = { Text(stringResource(R.string.enable_simpmusic)) },
                    description = { Text(stringResource(R.string.enable_simpmusic_desc)) },
                    trailingContent = {
                        SettingsSwitch(
                            checked = enableSimpMusic,
                            onCheckedChange = onEnableSimpMusicChange,
                        )
                    },
                    onClick = { onEnableSimpMusicChange(!enableSimpMusic) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == "YouLyPlus"),
                    icon = painterResource(R.drawable.settings_lyrics),
                    title = { Text("YouLyPlus") },
                    description = { Text("LyricsPlus multi-server provider (YouLy+ extension backend)") },
                    trailingContent = {
                        SettingsSwitch(
                            checked = enableYouLyPlus,
                            onCheckedChange = onEnableYouLyPlusChange,
                        )
                    },
                    onClick = { onEnableYouLyPlusChange(!enableYouLyPlus) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == "PaxSenix"),
                    icon = painterResource(R.drawable.settings_lyrics),
                    title = { Text("PaxSenix") },
                    description = { Text("Apple Music quality synced lyrics with syllable-level timing") },
                    trailingContent = {
                        SettingsSwitch(
                            checked = enablePaxsenix,
                            onCheckedChange = onEnablePaxsenixChange,
                        )
                    },
                    onClick = { onEnablePaxsenixChange(!enablePaxsenix) }
                ),
                Material3SettingsItem(
                    isHighlighted = (highlightKey == "Fetch Faster Lyrics"),
                    icon = painterResource(R.drawable.settings_speed),
                    title = { Text("Fetch faster lyrics") },
                    description = { Text("Search for lyrics in parallel and choose the provider that responds first, ignoring priority") },
                    trailingContent = {
                        SettingsSwitch(
                            checked = fetchFasterLyrics,
                            onCheckedChange = onFetchFasterLyricsChange,
                        )
                    },
                    onClick = { onFetchFasterLyricsChange(!fetchFasterLyrics) }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.lyrics_provider_priority)),
                    icon = painterResource(R.drawable.settings_lyrics),
                    title = { Text(stringResource(R.string.lyrics_provider_priority)) },
                    description = { Text(stringResource(R.string.lyrics_provider_priority_desc)) },
                    onClick = { showProviderPriorityDialog = true },
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.lyrics_romanization)),
    level = SettingLevel.EVERYDAY,
                    icon = painterResource(R.drawable.settings_translate),
                    title = { Text(stringResource(R.string.lyrics_romanization)) },
                    description = { Text(stringResource(R.string.lyrics_romanization_desc)) },
                    onClick = { navController.navigate("settings/content/romanization") }
                )
            )
        )




























        


        Material3SettingsGroup(scrollState = scrollState, 
            title = stringResource(R.string.logs_heading),
            items = listOf(
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.playback_logs)),
    level = SettingLevel.EVERYDAY,
                    icon = painterResource(R.drawable.settings_log),
                    title = { Text(stringResource(R.string.playback_logs)) },
                    description = { Text(stringResource(R.string.playback_logs_desc)) },
                    onClick = { showPlaybackLogsDialog = true }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.service_uptime)),
    level = SettingLevel.EVERYDAY,
                    icon = painterResource(R.drawable.settings_pulse),
                    title = { Text(stringResource(R.string.service_uptime)) },
                    description = { Text(stringResource(R.string.service_uptime_desc)) },
                    onClick = { navController.navigate("uptime") }
                )
            )
        )
        Spacer(modifier = Modifier.height(16.dp))
    
        Spacer(Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom)))
    }

    TopAppBar(
        title = { SettingsBarTitle(pageTitle) { scrollState.value > 120 } },
        navigationIcon = {
            IconButton(
                onClick = navController::navigateUp,
                onLongClick = navController::backToMain,
            ) {
                Icon(
                    painterResource(R.drawable.arrow_back),
                    contentDescription = null,
                )
            }
        }
    )
}

