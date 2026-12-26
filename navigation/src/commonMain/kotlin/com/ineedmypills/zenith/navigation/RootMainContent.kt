package com.ineedmypills.zenith.navigation

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.ineedmypills.zenith.feature.bookmarks.ui.BookmarksContent
import com.ineedmypills.zenith.feature.home.ui.HomeContent
import com.ineedmypills.zenith.feature.search.ui.SearchContent
import com.ineedmypills.zenith.feature.settings.component.SettingsComponent
import com.ineedmypills.zenith.feature.settings.ui.SettingsMainScreen
import com.ineedmypills.zenith.ui.components.DesktopNavDestination
import com.ineedmypills.zenith.ui.components.DesktopNavigationRail
import com.ineedmypills.zenith.ui.layout.LocalBottomBarHeight
import com.ineedmypills.zenith.ui.layout.LocalNavigationSuiteType
import com.ineedmypills.zenith.ui.layout.LocalWindowSizeClass
import com.ineedmypills.zenith.ui.layout.NavigationSuiteType
import com.ineedmypills.zenith.ui.theme.LocalBlurSettings
import com.ineedmypills.zenith.ui.theme.LocalHazeState
import com.ineedmypills.zenith.ui.theme.LocalIsLowPerf
import com.ineedmypills.zenith.ui.theme.zenithMotion
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.rememberHazeState

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalMaterial3WindowSizeClassApi::class)
@Composable
public fun RootMainContent(
    child: RootComponent.Child.Main,
    component: RootComponent,
    modifier: Modifier = Modifier,
    isTv: Boolean = false,
) {
    val rootStack by component.childStack.subscribeAsState()
    val isRootMainActive = rootStack.active.instance is RootComponent.Child.Main
    val mainComponent = child.component
    val mainStack by mainComponent.childStack.subscribeAsState()
    val activeTab = mainStack.active.instance
    val selectedTab =
        when (activeTab) {
            is MainComponent.Child.Home -> MainComponent.Tab.HOME
            is MainComponent.Child.Search -> MainComponent.Tab.SEARCH
            is MainComponent.Child.Bookmarks -> MainComponent.Tab.BOOKMARKS
            is MainComponent.Child.Settings -> MainComponent.Tab.SETTINGS
        }
    val isLowPerf = LocalIsLowPerf.current
    val motionScheme = MaterialTheme.zenithMotion
    val reduceMotion = isLowPerf || motionScheme.isReducedMotion
    val effectsFadeSpec = if (reduceMotion) motionScheme.defaultEffects<Float>() else motionScheme.slowEffects<Float>()
    val spatialOffsetSpec = motionScheme.defaultSpatial<IntOffset>()

    val saveableStateHolder = rememberSaveableStateHolder()
    val homeHazeState = rememberHazeState()
    val searchHazeState = rememberHazeState()
    val bookmarksHazeState = rememberHazeState()
    val settingsHazeState = rememberHazeState()

    val activeHazeState =
        when (selectedTab) {
            MainComponent.Tab.HOME -> homeHazeState
            MainComponent.Tab.SEARCH -> searchHazeState
            MainComponent.Tab.BOOKMARKS -> bookmarksHazeState
            MainComponent.Tab.SETTINGS -> settingsHazeState
        }

    val blurSettings = LocalBlurSettings.current
    val isBlurEnabled = blurSettings.panels

    val settingsChildStackState =
        (activeTab as? MainComponent.Child.Settings)
            ?.component
            ?.childStack
            ?.subscribeAsState()
    val isInSettingsSubscreen =
        activeTab is MainComponent.Child.Settings &&
            settingsChildStackState?.value?.active?.instance !is SettingsComponent.Child.Main

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val useNavRail = isTv || maxWidth >= 600.dp || (maxHeight < 480.dp && maxWidth >= 400.dp)
        val navSuiteType = if (useNavRail) NavigationSuiteType.NavigationRail else NavigationSuiteType.NavigationBar
        val currentWindowSizeClass = WindowSizeClass.calculateFromSize(DpSize(maxWidth, maxHeight))
        val density = LocalDensity.current
        var measuredBottomBarHeight by remember { mutableStateOf(0.dp) }
        val showBottomBar = isRootMainActive && !useNavRail && !isInSettingsSubscreen
        val effectiveBottomBarHeight =
            when {
                !showBottomBar -> 0.dp
                measuredBottomBarHeight > 0.dp -> measuredBottomBarHeight
                else -> 80.dp
            }

        CompositionLocalProvider(
            LocalNavigationSuiteType provides navSuiteType,
            LocalWindowSizeClass provides currentWindowSizeClass,
            LocalBottomBarHeight provides effectiveBottomBarHeight,
        ) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
            ) { innerPadding ->
                RootMainScaffoldContent(
                    mainComponent = mainComponent,
                    component = component,
                    activeTab = activeTab,
                    selectedTab = selectedTab,
                    useNavRail = useNavRail,
                    reduceMotion = reduceMotion,
                    saveableStateHolder = saveableStateHolder,
                    homeHazeState = homeHazeState,
                    searchHazeState = searchHazeState,
                    bookmarksHazeState = bookmarksHazeState,
                    settingsHazeState = settingsHazeState,
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                )
            }

            AnimatedVisibility(
                visible = showBottomBar,
                enter =
                    if (reduceMotion) {
                        fadeIn(animationSpec = effectsFadeSpec)
                    } else {
                        slideInVertically(
                            initialOffsetY = { it },
                            animationSpec = spatialOffsetSpec,
                        ) + fadeIn(effectsFadeSpec)
                    },
                exit =
                    if (reduceMotion) {
                        fadeOut(animationSpec = effectsFadeSpec)
                    } else {
                        slideOutVertically(
                            targetOffsetY = { it },
                            animationSpec = spatialOffsetSpec,
                        ) + fadeOut(effectsFadeSpec)
                    },
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                RootMainBottomBar(
                    selectedTab = selectedTab,
                    isBlurEnabled = isBlurEnabled,
                    mainHazeState = activeHazeState,
                    onTabSelect = { mainComponent.selectTab(it) },
                    modifier =
                        Modifier.onSizeChanged { size ->
                            measuredBottomBarHeight = with(density) { size.height.toDp() }
                        },
                )
            }
        }
    }
}

@Composable
private fun RootMainScaffoldContent(
    mainComponent: MainComponent,
    component: RootComponent,
    activeTab: MainComponent.Child,
    selectedTab: MainComponent.Tab,
    useNavRail: Boolean,
    reduceMotion: Boolean,
    saveableStateHolder: SaveableStateHolder,
    homeHazeState: HazeState,
    searchHazeState: HazeState,
    bookmarksHazeState: HazeState,
    settingsHazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    val motionScheme = MaterialTheme.zenithMotion
    val effectsFadeSpec = if (reduceMotion) motionScheme.defaultEffects<Float>() else motionScheme.slowEffects<Float>()
    val spatialSizeSpec = motionScheme.defaultSpatial<IntSize>()

    Row(
        modifier = modifier.background(MaterialTheme.colorScheme.background),
    ) {
        AnimatedVisibility(
            visible = useNavRail,
            enter =
                if (reduceMotion) {
                    fadeIn(animationSpec = effectsFadeSpec)
                } else {
                    expandHorizontally(
                        animationSpec = spatialSizeSpec,
                        expandFrom = Alignment.Start,
                    ) + fadeIn(animationSpec = effectsFadeSpec)
                },
            exit =
                if (reduceMotion) {
                    fadeOut(animationSpec = effectsFadeSpec)
                } else {
                    shrinkHorizontally(
                        animationSpec = spatialSizeSpec,
                        shrinkTowards = Alignment.Start,
                    ) + fadeOut(animationSpec = effectsFadeSpec)
                },
        ) {
            val navDest =
                when (selectedTab) {
                    MainComponent.Tab.HOME -> DesktopNavDestination.HOME
                    MainComponent.Tab.SEARCH -> DesktopNavDestination.SEARCH
                    MainComponent.Tab.BOOKMARKS -> DesktopNavDestination.BOOKMARKS
                    MainComponent.Tab.SETTINGS -> DesktopNavDestination.SETTINGS
                }
            DesktopNavigationRail(
                selectedDestination = navDest,
                onDestinationSelect = { dest ->
                    mainComponent.selectTab(
                        when (dest) {
                            DesktopNavDestination.HOME -> MainComponent.Tab.HOME
                            DesktopNavDestination.SEARCH -> MainComponent.Tab.SEARCH
                            DesktopNavDestination.BOOKMARKS -> MainComponent.Tab.BOOKMARKS
                            DesktopNavDestination.SETTINGS -> MainComponent.Tab.SETTINGS
                        },
                    )
                },
            )
        }
        Box(
            modifier = Modifier.weight(1f),
        ) {
            AnimatedContent(
                targetState = activeTab,
                transitionSpec = {
                    fadeIn(animationSpec = effectsFadeSpec) togetherWith
                        fadeOut(animationSpec = effectsFadeSpec)
                },
                label = "TabTransition",
                modifier = Modifier.fillMaxSize(),
            ) { tabChild ->
                RootMainTabContent(
                    tabChild = tabChild,
                    mainComponent = mainComponent,
                    component = component,
                    saveableStateHolder = saveableStateHolder,
                    homeHazeState = homeHazeState,
                    searchHazeState = searchHazeState,
                    bookmarksHazeState = bookmarksHazeState,
                    settingsHazeState = settingsHazeState,
                )
            }
        }
    }
}

@Composable
private fun RootMainTabContent(
    tabChild: MainComponent.Child,
    mainComponent: MainComponent,
    component: RootComponent,
    saveableStateHolder: SaveableStateHolder,
    homeHazeState: HazeState,
    searchHazeState: HazeState,
    bookmarksHazeState: HazeState,
    settingsHazeState: HazeState,
) {
    val tabKey =
        when (tabChild) {
            is MainComponent.Child.Home -> MainComponent.Tab.HOME
            is MainComponent.Child.Search -> MainComponent.Tab.SEARCH
            is MainComponent.Child.Bookmarks -> MainComponent.Tab.BOOKMARKS
            is MainComponent.Child.Settings -> MainComponent.Tab.SETTINGS
        }
    saveableStateHolder.SaveableStateProvider(key = tabKey) {
        when (tabChild) {
            is MainComponent.Child.Home -> {
                CompositionLocalProvider(LocalHazeState provides homeHazeState) {
                    HomeContent(component = tabChild.component)
                }
            }

            is MainComponent.Child.Search -> {
                CompositionLocalProvider(LocalHazeState provides searchHazeState) {
                    SearchContent(component = tabChild.component)
                }
            }

            is MainComponent.Child.Bookmarks -> {
                CompositionLocalProvider(LocalHazeState provides bookmarksHazeState) {
                    BookmarksContent(component = tabChild.component)
                }
            }

            is MainComponent.Child.Settings -> {
                CompositionLocalProvider(LocalHazeState provides settingsHazeState) {
                    SettingsMainScreen(
                        component = tabChild.component,
                        onBack = { component.onBack() },
                        onNavigateToProviderSettings = { pId ->
                            mainComponent.onNavigateToProviderSettings(pId)
                        },
                        onNavigateToBookmarkImport = { component.navigateToBookmarkImport() },
                        onNavigateToMemoryManagement = { component.navigateToMemoryManagement() },
                        onNavigateToWebAuth = { provider, url ->
                            mainComponent.onNavigateToWebAuth(provider, url)
                        },
                        onNavigateToPlayerTest = {
                            component.navigateToPlayer(
                                animeId = 54856,
                                animeName = "Horimiya: Piece",
                                russianName = "Хоримия: Кусочек",
                                initialEpisode = 1,
                                kind = "tv",
                                status = "released",
                                totalEpisodes = 13,
                                episodesAired = 13,
                                isTestMode = true,
                            )
                        },
                    )
                }
            }
        }
    }
}
