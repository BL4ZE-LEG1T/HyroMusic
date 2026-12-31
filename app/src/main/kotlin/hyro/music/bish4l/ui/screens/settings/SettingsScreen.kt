package hyro.music.bish4l.ui.screens.settings

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import coil3.imageLoader
import com.music.innertube.utils.parseCookieString
import hyro.music.bish4l.BuildConfig
import hyro.music.bish4l.LocalPlayerAwareWindowInsets
import hyro.music.bish4l.LocalPlayerConnection
import hyro.music.bish4l.R
import hyro.music.bish4l.ui.component.SettingsBarTitle
import hyro.music.bish4l.ui.component.SettingsTitle
import hyro.music.bish4l.app.updater.getAutoUpdateCheckSetting
import hyro.music.bish4l.app.updater.getUpdateAvailableState
import hyro.music.bish4l.constants.InnerTubeCookieKey
import hyro.music.bish4l.extensions.tryOrNull
import hyro.music.bish4l.ui.component.IconButton
import hyro.music.bish4l.ui.component.SettingsCard
import hyro.music.bish4l.ui.component.SettingsLine
import hyro.music.bish4l.ui.component.SettingsSearchField
import hyro.music.bish4l.ui.component.frosted
import hyro.music.bish4l.ui.component.isLightPage
import hyro.music.bish4l.ui.component.listenTogetherOffered
import hyro.music.bish4l.ui.component.pageInk
import hyro.music.bish4l.ui.utils.backToMain
import hyro.music.bish4l.ui.utils.formatFileSize
import hyro.music.bish4l.ui.utils.rememberIosOverscrollFactory
import hyro.music.bish4l.utils.rememberPreference
import hyro.music.bish4l.viewmodels.HomeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A page of the settings. [about] is not shown, but the search looks through it too. */
private class SettingsPage(val line: SettingsLine, val about: String) {
    fun matches(query: String) = line.title.contains(query, ignoreCase = true) || about.contains(query, ignoreCase = true)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(navController: NavController, scrollBehavior: TopAppBarScrollBehavior) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val query = searchQuery.trim()
    val scrollState = rememberScrollState()

    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val isTransitionRunning = lifecycleState != Lifecycle.State.RESUMED
    val iosOverscrollFactory = rememberIosOverscrollFactory(isTransitionRunning = { isTransitionRunning })
    DisposableEffect(Unit) {
        iosOverscrollFactory.reset()
        onDispose { iosOverscrollFactory.reset() }
    }

    val groups = settingsPages(navController).map { group ->
        group.filter { query.isEmpty() || it.matches(query) }.map { it.line }
    }
    val found = if (query.isEmpty()) emptyList() else foundSettings(query, navController)

    CompositionLocalProvider(LocalOverscrollFactory provides iosOverscrollFactory) {
        Column(
            Modifier
                .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal))
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Top)))
            SettingsTitle(stringResource(R.string.settings), bottom = 14.dp)
            SettingsSearchField(searchQuery, onQueryChange = { searchQuery = it })
            Spacer(Modifier.height(16.dp))

            if (query.isNotEmpty() && found.isEmpty() && groups.all { it.isEmpty() }) {
                Text(
                    text = stringResource(R.string.settings_search_empty, query),
                    style = MaterialTheme.typography.bodyLarge,
                    color = pageInk.copy(alpha = 0.55f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 32.dp),
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    groups.forEach { SettingsCard(it) }
                    SettingsCard(found)
                }
            }

            Spacer(Modifier.height(50.dp))
            Spacer(Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom)))
        }
    }

    TopAppBar(
        title = {
            SettingsBarTitle(stringResource(R.string.settings)) { scrollState.value > 120 }
        },
        navigationIcon = {
            IconButton(onClick = navController::navigateUp, onLongClick = navController::backToMain) {
                Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
            }
        },
    )
}

@Composable
private fun settingsPages(navController: NavController): List<List<SettingsPage>> {
    val context = LocalContext.current
    val updateWaits = getUpdateAvailableState(context) && getAutoUpdateCheckSetting(context)

    @Composable
    fun page(icon: Int, title: String, about: Int, route: String, value: String? = null, isNew: Boolean = false) = SettingsPage(
        SettingsLine(icon, title, value = value, isNew = isNew) { navController.navigate(route) },
        about = stringResource(about),
    )

    return listOf(
        listOf(accountPage { navController.navigate("settings/account") }),
        listOfNotNull(
            SettingsPage(
                SettingsLine(R.drawable.settings_desktop, stringResource(R.string.settings_connect_pc)) { navController.navigate("settings/account/link") },
                about = stringResource(R.string.link_desktop_entry) + " " + stringResource(R.string.link_desktop_entry_desc),
            ),
            if (listenTogetherOffered()) SettingsPage(
                SettingsLine(R.drawable.settings_group, stringResource(R.string.listen_together), value = stringResource(R.string.beta)) {
                    navController.navigate("listen_together?tab=0")
                },
                about = stringResource(R.string.setting_desc_listen_together),
            ) else null,
        ),
        listOf(
            page(R.drawable.settings_player, stringResource(R.string.player_and_audio), R.string.setting_desc_player, "settings/player"),
            page(R.drawable.settings_content, stringResource(R.string.content), R.string.setting_desc_content, "settings/content", appLanguage()),
            page(R.drawable.settings_ai, stringResource(R.string.ai_lyrics_translation), R.string.setting_desc_ai, "settings/ai"),
            page(
                R.drawable.settings_appearance, stringResource(R.string.appearance), R.string.setting_desc_appearance, "settings/appearance",
                stringResource(if (isLightPage) R.string.settings_theme_light else R.string.settings_theme_dark),
            ),
        ),
        listOf(
            page(R.drawable.settings_privacy, stringResource(R.string.privacy), R.string.setting_desc_privacy, "settings/privacy"),
            page(R.drawable.settings_storage, stringResource(R.string.storage), R.string.setting_desc_storage, "settings/storage", usedStorage()),
            page(R.drawable.settings_backup, stringResource(R.string.backup_restore), R.string.setting_desc_backup, "settings/backup_restore"),
        ),
        listOf(
            page(R.drawable.settings_advanced, stringResource(R.string.advanced_settings), R.string.advanced_settings_desc, "settings/advanced"),
            page(
                R.drawable.settings_about, "About & Updates", R.string.setting_desc_about, "settings/about",
                if (updateWaits) stringResource(R.string.update_available) else BuildConfig.VERSION_NAME,
                isNew = updateWaits,
            ),
        ),
    )
}

/** The account with its picture and name, or just "Account" when nobody is signed in. */
@Composable
private fun accountPage(onClick: () -> Unit): SettingsPage {
    val account = stringResource(R.string.account)
    val about = stringResource(R.string.setting_desc_account)
    val cookie by rememberPreference(InnerTubeCookieKey, "")
    val isLoggedIn = remember(cookie) { "SAPISID" in parseCookieString(cookie) }
    // Home's own. A second one would load the whole Home page again.
    val home: HomeViewModel = hiltViewModel(LocalActivity.current as ComponentActivity)
    val name by home.accountName.collectAsState()
    val picture by home.accountImageUrl.collectAsState()

    val shownName = name.takeIf { isLoggedIn && it.isNotBlank() && it != "Guest" }
    return SettingsPage(
        SettingsLine(
            icon = R.drawable.settings_account,
            title = shownName ?: account,
            description = if (shownName == null) about else stringResource(R.string.settings_account_desc),
            picture = { AccountPicture(picture.takeIf { isLoggedIn && !it.isNullOrBlank() }) },
            onClick = onClick,
        ),
        about = "$account $about",
    )
}

@Composable
private fun AccountPicture(url: String?) {
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(44.dp).frosted(CircleShape)) {
        // Also what is there while the picture loads, or when it can't.
        Icon(painterResource(R.drawable.settings_account), contentDescription = null, tint = pageInk, modifier = Modifier.size(24.dp))
        if (url != null) {
            AsyncImage(url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(44.dp).clip(CircleShape))
        }
    }
}

/** The language the app is in now, in its own words. */
@Composable
private fun appLanguage(): String? {
    val locale = LocalConfiguration.current.locales[0] ?: return null
    return locale.getDisplayLanguage(locale).replaceFirstChar { it.titlecase(locale) }.ifBlank { null }
}

/** Downloads, saved songs and pictures together; nothing until it is counted. */
@Composable
private fun usedStorage(): String? {
    val context = LocalContext.current
    val service = LocalPlayerConnection.current?.service
    return produceState<String?>(null, service) {
        if (service == null) return@produceState
        value = withContext(Dispatchers.IO) {
            tryOrNull {
                formatFileSize(service.playerCache.cacheSpace + service.downloadCache.cacheSpace + (context.imageLoader.diskCache?.size ?: 0L))
            }
        }
    }.value
}

@Composable
private fun foundSettings(query: String, navController: NavController): List<SettingsLine> {
    val listenTogetherOffered = listenTogetherOffered()
    val listenTogether = stringResource(R.string.listen_together)
    return getAllSearchableSettings()
        .filter { listenTogetherOffered || it.route != "settings/integrations/listen_together" }
        // One of the pages above already.
        .filter { it.title != listenTogether }
        .filter { it.title.contains(query, ignoreCase = true) || it.description?.contains(query, ignoreCase = true) == true }
        .map { setting ->
            SettingsLine(
                icon = R.drawable.settings_search,
                title = setting.title,
                description = listOfNotNull(setting.category, setting.description).joinToString(" • "),
            ) {
                val start = if ("?" in setting.route) "&" else "?"
                navController.navigate("${setting.route}${start}highlightKey=${Uri.encode(setting.title)}")
            }
        }
}
