package com.ineedmypills.zenith.navigation

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.router.slot.SlotNavigation
import com.arkivanov.decompose.router.slot.activate
import com.arkivanov.decompose.router.slot.childSlot
import com.arkivanov.decompose.router.slot.dismiss
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.router.stack.StackNavigation
import com.arkivanov.decompose.router.stack.childStack
import com.arkivanov.decompose.router.stack.navigate
import com.arkivanov.decompose.router.stack.pop
import com.arkivanov.decompose.router.stack.pushNew
import com.arkivanov.decompose.router.stack.replaceAll
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.ineedmypills.zenith.domain.model.AppPlatform
import com.ineedmypills.zenith.domain.model.NotificationActions.ACTION_OPEN_BOOKMARKS
import com.ineedmypills.zenith.domain.model.NotificationActions.ACTION_OPEN_DETAILS
import com.ineedmypills.zenith.domain.model.NotificationActions.ACTION_PLAY_EPISODE
import com.ineedmypills.zenith.domain.model.PlatformInfoProvider
import com.ineedmypills.zenith.domain.model.ThemeSettingsDelegate
import com.ineedmypills.zenith.domain.repository.AntiBotChallengeCoordinator
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.DriveSyncRepository
import com.ineedmypills.zenith.domain.repository.ExtensionRepoRepository
import com.ineedmypills.zenith.domain.service.ExternalUrlLauncher
import com.ineedmypills.zenith.feature.details.component.DefaultDetailsComponent
import com.ineedmypills.zenith.feature.onboarding.component.DefaultOnboardingComponent
import com.ineedmypills.zenith.feature.player.component.DefaultPlayerComponent
import com.ineedmypills.zenith.feature.settings.component.DefaultProviderSettingsComponent
import com.ineedmypills.zenith.feature.settings.component.DefaultSettingsComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import me.tatarka.inject.annotations.Assisted
import me.tatarka.inject.annotations.Inject

public class RootCoreDeps
    @Inject
    constructor(
        public val themeManager: ThemeSettingsDelegate,
        public val googleDriveManager: DriveSyncRepository,
        public val extensionRepoRepository: ExtensionRepoRepository,
        public val externalUrlLauncher: ExternalUrlLauncher,
        public val platformInfoProvider: PlatformInfoProvider,
        public val appDispatchers: AppDispatchers,
        public val antiBotChallengeCoordinator: AntiBotChallengeCoordinator? = null,
        public val providerRegistry: com.ineedmypills.zenith.domain.repository.ProviderRegistry? = null,
    )

public class RootFeatureFactories
    @Inject
    constructor(
        public val onboardingFactory: (ComponentContext) -> DefaultOnboardingComponent,
        public val mainFactory: MainFactory,
        public val detailsFactory: (ComponentContext) -> DefaultDetailsComponent,
        public val playerFactory: (ComponentContext) -> DefaultPlayerComponent,
        public val searchFactory: SearchFactory,
        public val providerSettingsFactory: (ComponentContext, providerId: String) -> DefaultProviderSettingsComponent,
        public val settingsFactory: (ComponentContext) -> DefaultSettingsComponent,
    )

public class RootEntityFactories
    @Inject
    constructor(
        public val characterFactory: CharacterFactory,
        public val personFactory: PersonFactory,
        public val mangaFactory: MangaFactory,
        public val webAuthFactory: WebAuthFactory,
        public val bookmarkImportFactory: BookmarkImportFactory,
        public val memoryManagementFactory: MemoryManagementFactory,
    )

public class DefaultRootComponent
    @Inject
    constructor(
        @Assisted componentContext: ComponentContext,
        @Assisted private val onBackCallback: () -> Unit,
        private val coreDeps: RootCoreDeps,
        private val featureFactories: RootFeatureFactories,
        private val entityFactories: RootEntityFactories,
        private val deepLinkRouter: DeepLinkRouter = DefaultDeepLinkRouter(),
    ) : RootComponent,
        ComponentContext by componentContext {
        private val scope = CoroutineScope(coreDeps.appDispatchers.main + SupervisorJob())
        private val navigation = StackNavigation<RootComponent.Config>()
        private val overlayNavigation = SlotNavigation<OverlayConfig>()

        private val isInitiallyReady =
            coreDeps.platformInfoProvider.platform == AppPlatform.Desktop || coreDeps.themeManager.isReady.value

        private val _isReady = MutableValue(isInitiallyReady)
        override val isReady: Value<Boolean> = _isReady
        override val antiBotChallengeCoordinator: AntiBotChallengeCoordinator? = coreDeps.antiBotChallengeCoordinator

        private val rootChildFactory =
            RootChildFactory(
                navigation = navigation,
                rootNavigator = this,
                featureFactories = featureFactories,
                entityFactories = entityFactories,
            )

        override val childStack: Value<ChildStack<RootComponent.Config, RootComponent.Child>> =
            childStack(
                source = navigation,
                serializer = RootComponent.Config.serializer(),
                initialConfiguration =
                    if (isInitiallyReady) {
                        resolveStartConfig()
                    } else {
                        RootComponent.Config.Splash
                    },
                handleBackButton = true,
                childFactory = rootChildFactory::createChild,
            )

        override val overlaySlot: Value<ChildSlot<OverlayConfig, OverlayChild>> =
            childSlot(
                source = overlayNavigation,
                serializer = OverlayConfig.serializer(),
                handleBackButton = true,
                key = "RootOverlaySlot",
            ) { config, _ ->
                when (config) {
                    OverlayConfig.CommandPalette -> OverlayChild.CommandPalette
                    OverlayConfig.ShortcutsCheatsheet -> OverlayChild.ShortcutsCheatsheet
                }
            }

        init {
            lifecycle.doOnDestroy {
                scope.cancel()
            }
            if (coreDeps.platformInfoProvider.platform == AppPlatform.Desktop || coreDeps.themeManager.isReady.value) {
                replaceSplashIfPresent()
                _isReady.value = true
            } else {
                scope.launch {
                    coreDeps.themeManager.isReady.first { it }
                    replaceSplashIfPresent()
                    _isReady.value = true
                }
            }
        }

        private fun resolveStartConfig(): RootComponent.Config =
            if (coreDeps.platformInfoProvider.platform == AppPlatform.Desktop ||
                coreDeps.themeManager.isOnboarded.value
            ) {
                RootComponent.Config.Main()
            } else {
                RootComponent.Config.Onboarding
            }

        private fun replaceSplashIfPresent() {
            val hasSplash = childStack.value.items.any { it.configuration is RootComponent.Config.Splash }
            if (!hasSplash) return
            val targetConfig = resolveStartConfig()
            navigation.navigate { stack ->
                resolveSplashReplacementStack(stack, targetConfig)
            }
        }

        override fun openCommandPalette() {
            overlayNavigation.activate(OverlayConfig.CommandPalette)
        }

        override fun openShortcutsDialog() {
            overlayNavigation.activate(OverlayConfig.ShortcutsCheatsheet)
        }

        override fun dismissOverlay() {
            overlayNavigation.dismiss()
        }

        override fun onBack(): Boolean {
            if (overlaySlot.value.child != null) {
                overlayNavigation.dismiss()
                return true
            }
            if (childStack.value.backStack.isNotEmpty()) {
                navigation.pop()
                return true
            }
            onBackCallback()
            return false
        }

        override fun navigateToMain(tab: MainComponent.Tab?) {
            dismissOverlay()
            val active = childStack.value.active.instance
            if (active is RootComponent.Child.Main) {
                if (tab != null) {
                    active.component.selectTab(tab)
                }
                return
            }
            navigation.replaceAll(RootComponent.Config.Main(tab ?: MainComponent.Tab.HOME))
        }

        override fun navigateToDetails(
            animeId: Int,
            transitionKey: String?,
            previewPoster: String?,
            previewName: String?,
        ) {
            dismissOverlay()
            navigation.pushNew(RootComponent.Config.Details(animeId, transitionKey, previewPoster, previewName))
        }

        override fun navigateToCharacter(characterId: Int) {
            dismissOverlay()
            navigation.pushNew(RootComponent.Config.Character(characterId))
        }

        override fun navigateToPerson(personId: Int) {
            dismissOverlay()
            navigation.pushNew(RootComponent.Config.Person(personId))
        }

        override fun navigateToManga(mangaId: Int) {
            dismissOverlay()
            navigation.pushNew(RootComponent.Config.Manga(mangaId))
        }

        override fun openExternalUrl(url: String) {
            coreDeps.externalUrlLauncher.openUrl(url)
        }

        override fun navigateToPlayer(
            animeId: Int,
            animeName: String,
            russianName: String?,
            initialEpisode: Int,
            kind: String?,
            status: String?,
            totalEpisodes: Int,
            episodesAired: Int?,
            isTestMode: Boolean,
            videoUrl: String?,
        ) {
            dismissOverlay()
            val newConfig =
                RootComponent.Config.Player(
                    animeId = animeId,
                    animeName = animeName,
                    russianName = russianName,
                    initialEpisode = initialEpisode,
                    kind = kind,
                    status = status,
                    totalEpisodes = totalEpisodes,
                    episodesAired = episodesAired,
                    isTestMode = isTestMode,
                    videoUrl = videoUrl,
                )
            navigation.navigate { stack ->
                stack.filter { it !is RootComponent.Config.Player } + newConfig
            }
        }

        override fun navigateToProviderSettings(providerId: String) {
            dismissOverlay()
            navigation.pushNew(RootComponent.Config.ProviderSettings(providerId))
        }

        override fun navigateToWebAuth(
            url: String,
            providerId: String
        ) {
            dismissOverlay()
            navigation.pushNew(RootComponent.Config.WebAuth(url, providerId))
        }

        override fun navigateToBookmarkImport() {
            dismissOverlay()
            navigation.pushNew(RootComponent.Config.BookmarkImport)
        }

        override fun navigateToMemoryManagement() {
            dismissOverlay()
            navigation.pushNew(RootComponent.Config.MemoryManagement)
        }

        override fun navigateToBookmarks() {
            dismissOverlay()
            val active = childStack.value.active.instance
            if (active is RootComponent.Child.Main) {
                active.component.selectTab(MainComponent.Tab.BOOKMARKS)
                return
            }
            navigation.replaceAll(RootComponent.Config.Main(MainComponent.Tab.BOOKMARKS))
        }

        override fun navigateToOnboarding() {
            dismissOverlay()
            navigation.pushNew(RootComponent.Config.Onboarding)
        }

        override fun handleOAuthResponse(responseUrl: String) {
            if (deepLinkRouter.parse(responseUrl) is DeepLinkTarget.OAuthCallback) {
                handleDeepLink(responseUrl)
                return
            }
            when (val activeChild = childStack.value.active.instance) {
                is RootComponent.Child.Onboarding -> {
                    activeChild.component.onIntent(
                        com.ineedmypills.zenith.feature.onboarding.store.OnboardingStore.Intent
                            .HandleGoogleAuth(responseUrl),
                    )
                }

                is RootComponent.Child.Main -> {
                    activeChild.component.handleOAuthResponse(responseUrl)
                }

                RootComponent.Child.Splash,
                is RootComponent.Child.Details,
                is RootComponent.Child.Player,
                is RootComponent.Child.WebAuth,
                is RootComponent.Child.ProviderSettings,
                is RootComponent.Child.Search,
                is RootComponent.Child.BookmarkImport,
                is RootComponent.Child.MemoryManagement,
                is RootComponent.Child.Character,
                is RootComponent.Child.Person,
                is RootComponent.Child.Manga,
                -> {
                    scope.launch {
                        coreDeps.googleDriveManager.handleAuthorizationResponse(responseUrl)
                    }
                }
            }
        }

        override fun handleNotification(
            action: String?,
            animeId: Int?,
            episodeNumber: Int?,
            title: String?,
        ) {
            scope.launch {
                if (coreDeps.platformInfoProvider.platform != AppPlatform.Desktop &&
                    !coreDeps.themeManager.isReady.value
                ) {
                    coreDeps.themeManager.isReady.first { it }
                }
                when {
                    action == ACTION_OPEN_BOOKMARKS -> {
                        navigateToBookmarks()
                    }

                    action == ACTION_PLAY_EPISODE && animeId != null -> {
                        val nonNullTitle = title.orEmpty()
                        navigateToPlayer(
                            animeId = animeId,
                            animeName = nonNullTitle,
                            russianName = nonNullTitle.ifBlank { null },
                            initialEpisode = episodeNumber ?: 1,
                            kind = null,
                            status = null,
                            totalEpisodes = episodeNumber ?: 1,
                            episodesAired = episodeNumber,
                            isTestMode = false,
                        )
                    }

                    (action == ACTION_OPEN_DETAILS || (action == null && animeId != null)) && animeId != null -> {
                        val nonNullTitle = title.orEmpty()
                        navigateToDetails(
                            animeId = animeId,
                            transitionKey = null,
                            previewPoster = null,
                            previewName = nonNullTitle.ifBlank { null },
                        )
                    }
                }
            }
        }

        override fun handleDeepLink(uri: String): Boolean =
            deepLinkRouter.route(
                uriString = uri,
                rootComponent = this,
                onAddRepository = { repoUrl ->
                    scope.launch {
                        coreDeps.extensionRepoRepository.addRepository(repoUrl)
                    }
                },
                onOAuthCallback = { providerId, params ->
                    scope.launch(coreDeps.appDispatchers.io) {
                        coreDeps.providerRegistry?.handleOAuthCallback(
                            com.ineedmypills.zenith.provider.model.ProviderId(providerId),
                            params,
                        )
                    }
                },
            )
    }

internal fun resolveSplashReplacementStack(
    stack: List<RootComponent.Config>,
    targetConfig: RootComponent.Config,
): List<RootComponent.Config> {
    if (stack.none { it is RootComponent.Config.Splash }) {
        return stack
    }
    val withoutSplash = stack.filterNot { it is RootComponent.Config.Splash }
    return when {
        withoutSplash.isEmpty() -> listOf(targetConfig)
        withoutSplash.any { it == targetConfig } -> withoutSplash
        else -> listOf(targetConfig) + withoutSplash
    }
}
