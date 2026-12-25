

package hyro.music.bish4l.ui.screens

import hyro.music.bish4l.ui.component.LocalSettingLevel
import hyro.music.bish4l.ui.component.SettingLevel
import hyro.music.bish4l.ui.screens.settings.AdvancedSettings
import android.app.Activity
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.Composable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import hyro.music.bish4l.ui.utils.rememberIosOverscrollFactory
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDeepLink
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.compose.dialog
import androidx.navigation.navArgument
import hyro.music.bish4l.constants.DarkModeKey
import hyro.music.bish4l.constants.PureBlackKey
import hyro.music.bish4l.ui.screens.artist.ArtistAlbumsScreen
import hyro.music.bish4l.ui.screens.artist.ArtistItemsScreen
import hyro.music.bish4l.ui.screens.artist.ArtistScreen
import hyro.music.bish4l.ui.screens.artist.ArtistSongsScreen
import hyro.music.bish4l.ui.screens.equalizer.EqScreen
import hyro.music.bish4l.ui.screens.library.LibraryScreen
import hyro.music.bish4l.ui.screens.library.LocalSongScreen
import hyro.music.bish4l.ui.screens.playlist.AutoPlaylistScreen
import hyro.music.bish4l.ui.screens.playlist.CachePlaylistScreen
import hyro.music.bish4l.ui.screens.playlist.LocalPlaylistScreen
import hyro.music.bish4l.ui.screens.playlist.OnlinePlaylistScreen
import hyro.music.bish4l.ui.screens.playlist.TopPlaylistScreen
import hyro.music.bish4l.ui.screens.search.OnlineSearchResult
import hyro.music.bish4l.ui.screens.search.SearchScreen
import hyro.music.bish4l.ui.screens.settings.AboutScreen
import hyro.music.bish4l.ui.screens.settings.AppearanceSettings
import hyro.music.bish4l.ui.screens.settings.BackupAndRestore
import hyro.music.bish4l.ui.screens.settings.ContentSettings
import hyro.music.bish4l.ui.screens.settings.UptimeScreen
import hyro.music.bish4l.ui.screens.settings.DarkMode
import hyro.music.bish4l.ui.screens.settings.PlayerSettings
import hyro.music.bish4l.ui.screens.settings.PrivacySettings
import hyro.music.bish4l.ui.screens.settings.RomanizationSettings
import hyro.music.bish4l.ui.screens.settings.SettingsScreen
import hyro.music.bish4l.ui.screens.settings.AccountSettingsScreen
import hyro.music.bish4l.ui.screens.settings.LinkDesktopScreen
import hyro.music.bish4l.ui.screens.settings.LinkedDevicesScreen
import hyro.music.bish4l.ui.screens.settings.StorageSettings
import hyro.music.bish4l.ui.screens.settings.ThemeScreen
import hyro.music.bish4l.ui.screens.settings.FontScreen
import hyro.music.bish4l.ui.screens.settings.AiSettings

import hyro.music.bish4l.ui.screens.settings.integrations.ListenTogetherSettings
import hyro.music.bish4l.ui.screens.recognition.RecognitionScreen
import hyro.music.bish4l.ui.screens.recognition.RecognitionHistoryScreen
import hyro.music.bish4l.app.updater.UpdateScreen
import hyro.music.bish4l.utils.rememberEnumPreference
import hyro.music.bish4l.utils.rememberPreference
import hyro.music.bish4l.app.changelog.ChangelogScreen
import hyro.music.bish4l.ui.screens.equalizer.axion.AxionEqScreen
import hyro.music.bish4l.ui.screens.ambient.AmbientModeScreen

const val SETTINGS_ROUTE = "settings"

val SpringSlideSpec = spring<IntOffset>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMediumLow
)

val SettingsSubPageEnterTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
    slideInVertically(
        animationSpec = SpringSlideSpec,
        initialOffsetY = { it / 4 }
    ) + fadeIn(
        animationSpec = SpringFadeSpec
    )
}

val SettingsSubPageExitTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
    slideOutVertically(
        animationSpec = SpringSlideSpec,
        targetOffsetY = { -it / 4 }
    ) + fadeOut(
        animationSpec = SpringFadeSpec
    )
}

val SettingsSubPagePopEnterTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
    slideInVertically(
        animationSpec = SpringSlideSpec,
        initialOffsetY = { -it / 4 }
    ) + fadeIn(
        animationSpec = SpringFadeSpec
    )
}

val SettingsSubPagePopExitTransition: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
    slideOutVertically(
        animationSpec = SpringSlideSpec,
        targetOffsetY = { it / 4 }
    ) + fadeOut(
        animationSpec = SpringFadeSpec
    )
}

@OptIn(ExperimentalFoundationApi::class)
fun NavGraphBuilder.settingsComposable(
    route: String,
    arguments: List<NamedNavArgument> = emptyList(),
    deepLinks: List<NavDeepLink> = emptyList(),
    content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit
) {
    composable(
        route = route,
        arguments = arguments,
        deepLinks = deepLinks,
        enterTransition = SettingsSubPageEnterTransition,
        exitTransition = SettingsSubPageExitTransition,
        popEnterTransition = SettingsSubPagePopEnterTransition,
        popExitTransition = SettingsSubPagePopExitTransition,
        content = { backStackEntry ->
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
                content(backStackEntry)
            }
        }
    )
}

val SpringFadeSpec = spring<Float>(
    stiffness = Spring.StiffnessMedium
)

val SpringSlideAnimationSpec = SpringSlideSpec
val SpringFadeAnimationSpec = SpringFadeSpec

@OptIn(ExperimentalMaterial3Api::class)
fun NavGraphBuilder.navigationBuilder(
    navController: NavHostController,
    scrollBehavior: TopAppBarScrollBehavior,
    activity: Activity,
    snackbarHostState: SnackbarHostState,
    onAccountClick: ((androidx.compose.ui.geometry.Rect?) -> Unit)? = null,
) {
    composable("onboarding_welcome") {
        hyro.music.bish4l.ui.screens.onboarding.WelcomeScreen(navController)
    }
    composable("onboarding_login") {
        LoginScreen(navController, onSignedIn = { navController.popBackStack() })
    }
    composable("onboarding_language") {
        hyro.music.bish4l.ui.screens.onboarding.LanguageGenrePickerScreen(navController)
    }
    composable("onboarding_artist") {
        hyro.music.bish4l.ui.screens.onboarding.ArtistPickerScreen(navController)
    }

    composable(Screens.Home.route) {
        val homeViewModel: hyro.music.bish4l.viewmodels.HomeViewModel = androidx.hilt.navigation.compose.hiltViewModel(activity as androidx.activity.ComponentActivity)
        HomeScreen(
            navController = navController,
            snackbarHostState = snackbarHostState,
            viewModel = homeViewModel,
            onAccountClick = onAccountClick,
        )
    }

    composable(Screens.Search.route) {
        val pureBlackEnabled by rememberPreference(PureBlackKey, defaultValue = true)
        val darkTheme by rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.ON)
        val isSystemInDarkTheme = isSystemInDarkTheme()
        val useDarkTheme = remember(darkTheme, isSystemInDarkTheme) {
            if (darkTheme == DarkMode.AUTO) isSystemInDarkTheme else darkTheme == DarkMode.ON
        }
        val pureBlack = remember(pureBlackEnabled, useDarkTheme) {
            pureBlackEnabled && useDarkTheme
        }
        SearchScreen(
            navController = navController,
            pureBlack = pureBlack
        )
    }

    composable(Screens.Library.route) {
        LibraryScreen(navController)
    }

    composable(
        route = "${Screens.ListenTogether.route}?tab={tab}",
        arguments = listOf(
            navArgument("tab") {
                type = NavType.IntType
                defaultValue = 0
            }
        )
    ) { backStackEntry ->
        val tab = backStackEntry.arguments?.getInt("tab") ?: 0
        ListenTogetherScreen(navController, showTopBar = true, initialTab = tab)
    }

    composable(
        route = "listen_together_from_topbar",
    ) {
        ListenTogetherScreen(navController, showTopBar = true)
    }

    composable("history") {
        HistoryScreen(navController)
    }

    composable("ambient_mode") {
        AmbientModeScreen(navController)
    }

    composable("local_songs") {
        LocalSongScreen(navController)
    }

    composable("stats") {
        StatsScreen(navController)
    }

    composable("mood_and_genres") {
        MoodAndGenresScreen(navController, scrollBehavior)
    }

    composable("account") {
        AccountScreen(navController, scrollBehavior)
    }

    composable("new_release") {
        NewReleaseScreen(navController, scrollBehavior)
    }

    composable("charts_screen") {
        ChartsScreen(navController)
    }

    composable(
        route = "browse/{browseId}",
        arguments = listOf(
            navArgument("browseId") {
                type = NavType.StringType
            }
        )
    ) {
        BrowseScreen(
            navController,
            scrollBehavior,
            it.arguments?.getString("browseId")
        )
    }

    composable(
        route = "search/{query}",
        arguments = listOf(
            navArgument("query") {
                type = NavType.StringType
            },
        ),
        enterTransition = {
            fadeIn(tween(250))
        },
        exitTransition = {
            if (targetState.destination.route?.startsWith("search/") == true) {
                fadeOut(tween(200))
            } else {
                fadeOut(tween(200)) + slideOutHorizontally { -it / 2 }
            }
        },
        popEnterTransition = {
            if (initialState.destination.route?.startsWith("search/") == true) {
                fadeIn(tween(250))
            } else {
                fadeIn(tween(250)) + slideInHorizontally { -it / 2 }
            }
        },
        popExitTransition = {
            fadeOut(tween(200))
        },
    ) {
        OnlineSearchResult(navController)
    }

    composable(
        route = "album/{albumId}",
        arguments = listOf(
            navArgument("albumId") {
                type = NavType.StringType
            },
        ),
    ) {
        AlbumScreen(navController, scrollBehavior)
    }

    composable(
        route = "artist/{artistId}",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            },
        ),
    ) {
        ArtistScreen(navController, scrollBehavior)
    }

    composable(
        route = "artist/{artistId}/songs",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            },
        ),
    ) {
        ArtistSongsScreen(navController, scrollBehavior)
    }

    composable(
        route = "artist/{artistId}/albums",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            }
        )
    ) {
        ArtistAlbumsScreen(navController, scrollBehavior)
    }

    composable(
        route = "artist/{artistId}/items?browseId={browseId}?params={params}",
        arguments = listOf(
            navArgument("artistId") {
                type = NavType.StringType
            },
            navArgument("browseId") {
                type = NavType.StringType
                nullable = true
            },
            navArgument("params") {
                type = NavType.StringType
                nullable = true
            },
        ),
    ) {
        ArtistItemsScreen(navController, scrollBehavior)
    }

    composable(
        route = "online_playlist/{playlistId}",
        arguments = listOf(
            navArgument("playlistId") {
                type = NavType.StringType
            },
        ),
    ) {
        OnlinePlaylistScreen(navController, scrollBehavior)
    }

    composable(
        route = "local_playlist/{playlistId}",
        arguments = listOf(
            navArgument("playlistId") {
                type = NavType.StringType
            },
        ),
    ) {
        LocalPlaylistScreen(navController, scrollBehavior)
    }

    composable(
        route = "auto_playlist/{playlist}",
        arguments = listOf(
            navArgument("playlist") {
                type = NavType.StringType
            },
        ),
    ) {
        AutoPlaylistScreen(navController, scrollBehavior)
    }

    composable(
        route = "cache_playlist/{playlist}",
        arguments = listOf(
            navArgument("playlist") {
                type = NavType.StringType
            },
        ),
    ) {
        CachePlaylistScreen(navController, scrollBehavior)
    }

    composable(
        route = "top_playlist/{top}",
        arguments = listOf(
            navArgument("top") {
                type = NavType.StringType
            },
        ),
    ) {
        TopPlaylistScreen(navController, scrollBehavior)
    }

    composable(
        route = "youtube_browse/{browseId}?params={params}",
        arguments = listOf(
            navArgument("browseId") {
                type = NavType.StringType
                nullable = true
            },
            navArgument("params") {
                type = NavType.StringType
                nullable = true
            },
        ),
    ) {
        YouTubeBrowseScreen(navController)
    }

    composable(
        route = SETTINGS_ROUTE,
        enterTransition = {
            slideInVertically(
                animationSpec = SpringSlideSpec,
                initialOffsetY = { -it / 4 }
            ) + fadeIn(
                animationSpec = SpringFadeSpec
            )
        },
        exitTransition = {
            slideOutVertically(
                animationSpec = SpringSlideSpec,
                targetOffsetY = { -it / 4 }
            ) + fadeOut(
                animationSpec = SpringFadeSpec
            )
        },
        popEnterTransition = {
            slideInVertically(
                animationSpec = SpringSlideSpec,
                initialOffsetY = { -it / 4 }
            ) + fadeIn(
                animationSpec = SpringFadeSpec
            )
        },
        popExitTransition = {
            slideOutVertically(
                animationSpec = SpringSlideSpec,
                targetOffsetY = { it / 4 }
            ) + fadeOut(
                animationSpec = SpringFadeSpec
            )
        }
    ) {
        SettingsScreen(navController, scrollBehavior)
    }

    settingsComposable(
        route = "settings/account?highlightKey={highlightKey}",
        arguments = listOf(navArgument("highlightKey") { type = NavType.StringType; nullable = true })
    ) { backStackEntry ->
        AccountSettingsScreen(navController, scrollBehavior, highlightKey = backStackEntry.arguments?.getString("highlightKey"))
    }

    settingsComposable(route = "settings/account/link") {
        LinkDesktopScreen(navController, scrollBehavior)
    }

    settingsComposable(route = "settings/account/devices") {
        LinkedDevicesScreen(navController, scrollBehavior)
    }

    settingsComposable(
        route = "settings/appearance?highlightKey={highlightKey}",
        arguments = listOf(navArgument("highlightKey") { type = NavType.StringType; nullable = true })
    ) { backStackEntry ->
        CompositionLocalProvider(LocalSettingLevel provides SettingLevel.EVERYDAY) {
            AppearanceSettings(navController, scrollBehavior, activity, snackbarHostState, highlightKey = backStackEntry.arguments?.getString("highlightKey"))
        }
    }

    settingsComposable("settings/appearance/theme") {
        ThemeScreen(navController)
    }

    settingsComposable("settings/appearance/font") {
        FontScreen(navController)
    }

    settingsComposable("settings/font") {
        FontScreen(navController)
    }

    settingsComposable(
        route = "settings/content?highlightKey={highlightKey}",
        arguments = listOf(navArgument("highlightKey") { type = NavType.StringType; nullable = true })
    ) { backStackEntry ->
        CompositionLocalProvider(LocalSettingLevel provides SettingLevel.EVERYDAY) {
            ContentSettings(navController, scrollBehavior, highlightKey = backStackEntry.arguments?.getString("highlightKey"))
        }
    }

    settingsComposable("uptime") {
        UptimeScreen(navController, scrollBehavior)
    }

    settingsComposable("settings/content/romanization") {
        RomanizationSettings(navController, scrollBehavior)
    }

    settingsComposable(
        route = "settings/ai?highlightKey={highlightKey}",
        arguments = listOf(navArgument("highlightKey") { type = NavType.StringType; nullable = true })
    ) { backStackEntry ->
        AiSettings(navController, scrollBehavior, highlightKey = backStackEntry.arguments?.getString("highlightKey"))
    }
    

    settingsComposable(
        route = "settings/player?highlightKey={highlightKey}",
        arguments = listOf(navArgument("highlightKey") { type = NavType.StringType; nullable = true })
    ) { backStackEntry ->
        CompositionLocalProvider(LocalSettingLevel provides SettingLevel.EVERYDAY) {
            PlayerSettings(navController, scrollBehavior, highlightKey = backStackEntry.arguments?.getString("highlightKey"))
        }
    }

    settingsComposable(
        route = "settings/storage?autoOpenExportPicker={autoOpenExportPicker}&highlightKey={highlightKey}",
        arguments = listOf(
            navArgument("autoOpenExportPicker") {
                type = NavType.BoolType
                defaultValue = false
            },
            navArgument("highlightKey") { type = NavType.StringType; nullable = true }
        )
    ) { backStackEntry ->
        val autoOpenExportPicker =
            backStackEntry.arguments?.getBoolean("autoOpenExportPicker") ?: false
        StorageSettings(
            navController = navController,
            scrollBehavior = scrollBehavior,
            autoOpenExportPicker = autoOpenExportPicker,
            highlightKey = backStackEntry.arguments?.getString("highlightKey")
        )
    }

    settingsComposable("settings/advanced") {
        AdvancedSettings(navController)
    }

    settingsComposable(
        route = "settings/advanced/appearance?highlightKey={highlightKey}",
        arguments = listOf(navArgument("highlightKey") { type = NavType.StringType; nullable = true })
    ) { backStackEntry ->
        CompositionLocalProvider(LocalSettingLevel provides SettingLevel.ADVANCED) {
            AppearanceSettings(navController, scrollBehavior, activity, snackbarHostState, highlightKey = backStackEntry.arguments?.getString("highlightKey"))
        }
    }

    settingsComposable(
        route = "settings/advanced/player?highlightKey={highlightKey}",
        arguments = listOf(navArgument("highlightKey") { type = NavType.StringType; nullable = true })
    ) { backStackEntry ->
        CompositionLocalProvider(LocalSettingLevel provides SettingLevel.ADVANCED) {
            PlayerSettings(navController, scrollBehavior, highlightKey = backStackEntry.arguments?.getString("highlightKey"))
        }
    }

    settingsComposable(
        route = "settings/advanced/content?highlightKey={highlightKey}",
        arguments = listOf(navArgument("highlightKey") { type = NavType.StringType; nullable = true })
    ) { backStackEntry ->
        CompositionLocalProvider(LocalSettingLevel provides SettingLevel.ADVANCED) {
            ContentSettings(navController, scrollBehavior, highlightKey = backStackEntry.arguments?.getString("highlightKey"))
        }
    }

    settingsComposable("settings/equalizer") {
        AxionEqScreen(onBackClick = { navController.navigateUp() })
    }

    settingsComposable(
        route = "settings/privacy?highlightKey={highlightKey}",
        arguments = listOf(navArgument("highlightKey") { type = NavType.StringType; nullable = true })
    ) { backStackEntry ->
        PrivacySettings(navController, scrollBehavior, highlightKey = backStackEntry.arguments?.getString("highlightKey"))
    }

    settingsComposable(
        route = "settings/backup_restore?highlightKey={highlightKey}",
        arguments = listOf(navArgument("highlightKey") { type = NavType.StringType; nullable = true })
    ) { backStackEntry ->
        BackupAndRestore(navController, scrollBehavior, highlightKey = backStackEntry.arguments?.getString("highlightKey"))
    }

    settingsComposable("settings/discord") {
        hyro.music.bish4l.ui.screens.settings.DiscordSettings(navController, scrollBehavior)
    }

    settingsComposable("settings/lastfm") {
        hyro.music.bish4l.ui.screens.settings.LastFMSettingsScreen(navController)
    }

    settingsComposable("settings/discord/experimental") {
        hyro.music.bish4l.ui.screens.settings.DiscordExperimental(navController)
    }

    settingsComposable("settings/spotify_import") {
        SpotifyImportScreen(navController)
    }

    settingsComposable(route = "settings/integrations/listen_together") {
        ListenTogetherSettings(navController, scrollBehavior)
    }

    settingsComposable(
        route = "settings/about?highlightKey={highlightKey}&showDialog={showDialog}",
        arguments = listOf(
            navArgument("highlightKey") { type = NavType.StringType; nullable = true },
            navArgument("showDialog") { type = NavType.BoolType; defaultValue = false }
        )
    ) { backStackEntry ->
        AboutScreen(
            navController = navController,
            scrollBehavior = scrollBehavior,
            highlightKey = backStackEntry.arguments?.getString("highlightKey"),
            openDialogInitially = backStackEntry.arguments?.getBoolean("showDialog") ?: false
        )
    }

    settingsComposable("update") {
        AboutScreen(
            navController = navController,
            scrollBehavior = scrollBehavior,
            openDialogInitially = true
        )
    }

    composable("login") {
        LoginScreen(navController)
    }

    dialog("equalizer") {
        EqScreen(navController = navController)
    }

    composable("recognition") {
        RecognitionScreen(navController)
    }

    composable("recognition_history") {
        RecognitionHistoryScreen(navController)
    }
    settingsComposable("settings/changelog") {
        ChangelogScreen(navController,scrollBehavior)
    }
}
