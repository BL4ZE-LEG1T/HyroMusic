/**
 * vivimusic Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

@file:OptIn(ExperimentalSharedTransitionApi::class)

package hyro.music.bish4l.ui.component

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import hyro.music.bish4l.ui.utils.GlassTier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import hyro.music.bish4l.ui.player.FloatingMiniPlayer
import hyro.music.bish4l.ui.screens.Screens
import hyro.music.bish4l.constants.LiquidGlassPlayerEnabledKey
import hyro.music.bish4l.ui.component.GlassEffectConfig
import hyro.music.bish4l.ui.component.isGlassSupported
import hyro.music.bish4l.ui.component.liquidGlass
import hyro.music.bish4l.ui.component.floatingtabbar.FloatingTabBar
import hyro.music.bish4l.ui.component.floatingtabbar.FloatingTabBarDefaults
import hyro.music.bish4l.ui.component.floatingtabbar.FloatingTabBarScrollConnection
import hyro.music.bish4l.ui.utils.LocalPerformanceProfile

/**
 * The iOS 26 style floating navigation bar, an alternative to [AppNavigationBar].
 *
 * Collapses to an inline pill while scrolling down (driven by [scrollConnection]) and
 * expands back on scroll up. The search destination is rendered as the standalone
 * circular tab. When the liquid glass effect is enabled for the navigation bar, the tab
 * bar surfaces sample the app backdrop through [Modifier.liquidGlass].
 *
 * When [showPlayerAccessory] is true the now playing controls dock into the bar as an
 * accessory (a pill above the tabs when expanded, inline between the tab pill and the
 * search tab when collapsed) and [onAccessoryClick] opens the full player.
 */
/**
 * Widest the floating bottom bars (nav pill, docked and floating mini-player) grow on wide
 * windows such as phone landscape and tablets; narrower windows are unaffected.
 */
val FloatingBarMaxWidth = 560.dp

private val MaxTabWidth = 92.dp
private val IconSize = 24.dp
private val TabPadding = 8.dp
private val BarPadding = 4.dp
private val PartSpacing = 8.dp
private val LabelSize = 12.sp
private val LabelHeight = 16.sp

@Composable
fun AppFloatingNavBar(
    navigationItems: List<Screens>,
    currentRoute: String?,
    onItemClick: (Screens, Boolean) -> Unit,
    scrollConnection: FloatingTabBarScrollConnection,
    modifier: Modifier = Modifier,
    showPlayerAccessory: Boolean = false,
    onAccessoryClick: () -> Unit = {},
) {
    val glassConfig = LocalGlassEffectConfig.current
    val profile = LocalPerformanceProfile.current
    // Without the glass, by choice or because this phone can't draw it, the bars have the haze.
    val navGlass = glassConfig.navBarEnabled && profile.glassTier == GlassTier.FULL

    val adaptiveTextColor = if (glassConfig.textColor.isSpecified) {
        glassConfig.textColor
    } else if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
        Color.Black
    } else {
        Color.White
    }

    val selectedContentColor = adaptiveTextColor
    val unselectedContentColor = adaptiveTextColor.copy(alpha = 0.65f)

    val pillShape = RoundedCornerShape(percent = 50)
    val tabBarContentModifier = if (navGlass) {
        if (glassConfig.glassStyle == "frost_blur") {
            Modifier.frostBlur(shape = RoundedCornerShape(percent = 50))
        } else {
            Modifier.liquidGlass(
                config = glassConfig,
                shape = RoundedCornerShape(percent = 50),
            )
        }
    } else {
        Modifier.barHaze(BarHaze.NAV_BAR, pillShape)
    }

    val selectedTabKey = navigationItems.firstOrNull { screen ->
        isRouteSelected(currentRoute, screen.route, navigationItems)
    }?.route

    val searchScreen = navigationItems.firstOrNull { it == Screens.Search }
    val tabScreens = remember(navigationItems) { navigationItems.filter { it != Screens.Search } }

    val miniPlayerModifier = if (navGlass) {
        Modifier.liquidGlass(
            config = GlassEffectConfig(
                globalEnabled = true,
                surfaceOpacity = 0.4f,
                blurRadius = 18f,
                glassStyle = "liquid_glass"
            ),
            shape = RoundedCornerShape(percent = 50),
            applyEdgeEffects = true,
            drawHighlightAndShadow = true
        )
    } else {
        Modifier.barHaze(BarHaze.MINI_PLAYER, pillShape)
    }

    val inlineAccessory: (@Composable SharedTransitionScope.(Modifier, AnimatedVisibilityScope) -> Unit)? =
        if (showPlayerAccessory) {
            { accessoryModifier, _ ->
                FloatingMiniPlayer(
                    isInline = true,
                    contentColor = adaptiveTextColor,
                    onClick = onAccessoryClick,
                    modifier = accessoryModifier.then(miniPlayerModifier),
                )
            }
        } else {
            null
        }
    val expandedAccessory: (@Composable SharedTransitionScope.(Modifier, AnimatedVisibilityScope) -> Unit)? =
        if (showPlayerAccessory) {
            { accessoryModifier, _ ->
                FloatingMiniPlayer(
                    isInline = false,
                    contentColor = adaptiveTextColor,
                    onClick = onAccessoryClick,
                    modifier = accessoryModifier.fillMaxWidth().then(miniPlayerModifier),
                )
            }
        } else {
            null
        }

    // Every tab gets the same width, so the names of all of them fit beside the search circle.
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.BottomCenter) {
        val searchCircle = IconSize + with(LocalDensity.current) { LabelHeight.toDp() } + (TabPadding + BarPadding) * 2
        val room = maxWidth - BarPadding * 2 - if (searchScreen != null) searchCircle + PartSpacing else 0.dp
        val tabWidth = (room / tabScreens.size.coerceAtLeast(1)).coerceIn(0.dp, MaxTabWidth)

        FloatingTabBar(
            selectedTabKey = selectedTabKey,
            scrollConnection = scrollConnection,
            tabBarContentModifier = tabBarContentModifier,
            inlineAccessory = inlineAccessory,
            expandedAccessory = expandedAccessory,
            colors = FloatingTabBarDefaults.colors(
                backgroundColor = Color.Transparent,
                accessoryBackgroundColor = Color.Transparent,
                selectedTabColor = adaptiveTextColor.copy(alpha = if (adaptiveTextColor.luminance() > 0.5f) 0.17f else 0.09f),
            ),
            // The haze lies flat: a shadow under a translucent fill shows through it.
            elevations = if (navGlass) {
                FloatingTabBarDefaults.elevations()
            } else {
                FloatingTabBarDefaults.elevations(inlineElevation = 0.dp, expandedElevation = 0.dp)
            },
            // The tab content lambdas are captured once per contentKey, so anything they
            // close over (selection, colors) must be part of the key to avoid stale UI.
            contentKey = listOf(selectedTabKey, navigationItems, selectedContentColor, unselectedContentColor, tabWidth),
            sizes = FloatingTabBarDefaults.sizes(
                tabBarContentPadding = PaddingValues(BarPadding),
                tabExpandedContentPadding = PaddingValues(vertical = TabPadding),
                componentSpacing = PartSpacing,
            ),
        ) {
            tabScreens.forEach { screen ->
                val isSelected = screen.route == selectedTabKey
                tab(
                    key = screen.route,
                    title = {
                        Text(
                            text = stringResource(screen.titleId),
                            color = if (isSelected) selectedContentColor else unselectedContentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            fontSize = LabelSize,
                            lineHeight = LabelHeight,
                            modifier = Modifier.width(tabWidth).padding(horizontal = 2.dp),
                        )
                    },
                    icon = {
                        Icon(
                            painter = painterResource(
                                if (isSelected) screen.iconIdActive else screen.iconIdInactive
                            ),
                            contentDescription = stringResource(screen.titleId),
                            tint = if (isSelected) selectedContentColor else unselectedContentColor,
                        )
                    },
                    onClick = { onItemClick(screen, isSelected) },
                )
            }

            searchScreen?.let { screen ->
                val isSelected = screen.route == selectedTabKey
                standaloneTab(
                    key = screen.route,
                    icon = {
                        Icon(
                            painter = painterResource(
                                if (isSelected) screen.iconIdActive else screen.iconIdInactive
                            ),
                            contentDescription = stringResource(screen.titleId),
                            tint = if (isSelected) selectedContentColor else unselectedContentColor,
                        )
                    },
                    onClick = { onItemClick(screen, isSelected) },
                )
            }
        }
    }
}
