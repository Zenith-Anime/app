package com.ineedmypills.zenith.di

import com.ineedmypills.zenith.data.AnimeSkipManager
import com.ineedmypills.zenith.data.AuthManager
import com.ineedmypills.zenith.data.DefaultAppDispatchers
import com.ineedmypills.zenith.data.GoogleDriveAuthSession
import com.ineedmypills.zenith.data.GoogleDriveManager
import com.ineedmypills.zenith.data.PlatformContext
import com.ineedmypills.zenith.data.PlayerSettingsManager
import com.ineedmypills.zenith.data.ThemeManager
import com.ineedmypills.zenith.data.loader.DefaultProviderLoader
import com.ineedmypills.zenith.data.local.dao.ZenithBookmarkDao
import com.ineedmypills.zenith.data.local.dao.ZenithSettingsDao
import com.ineedmypills.zenith.data.local.dao.ZenithWatchHistoryDao
import com.ineedmypills.zenith.data.network.DefaultAntiBotChallengeCoordinator
import com.ineedmypills.zenith.data.network.NetworkDiagnosticsManager
import com.ineedmypills.zenith.data.player.DynamicStreamProxy
import com.ineedmypills.zenith.data.quickjs.DefaultQuickJsRuntimePool
import com.ineedmypills.zenith.data.quickjs.QuickJsRuntimePool
import com.ineedmypills.zenith.data.repository.AnimeRepository
import com.ineedmypills.zenith.data.repository.BookmarkImportManagerImpl
import com.ineedmypills.zenith.data.repository.BookmarkRepositoryImpl
import com.ineedmypills.zenith.data.repository.CharacterRepositoryImpl
import com.ineedmypills.zenith.data.repository.CoverColorRepositoryImpl
import com.ineedmypills.zenith.data.repository.DefaultExtensionRepoRepository
import com.ineedmypills.zenith.data.repository.DefaultProviderCatalogRepository
import com.ineedmypills.zenith.data.repository.DefaultProviderRegistry
import com.ineedmypills.zenith.data.repository.DefaultProviderSettingsRepository
import com.ineedmypills.zenith.data.repository.DefaultReportExportRepositoryImpl
import com.ineedmypills.zenith.data.repository.DownloadRepositoryImpl
import com.ineedmypills.zenith.data.repository.MangaRepositoryImpl
import com.ineedmypills.zenith.data.repository.MirrorRepositoryImpl
import com.ineedmypills.zenith.data.repository.NotificationSettingsRepositoryImpl
import com.ineedmypills.zenith.data.repository.PersonRepositoryImpl
import com.ineedmypills.zenith.data.subtitles.CompositeSubtitleRepository
import com.ineedmypills.zenith.data.torrent.TorrentSearcher
import com.ineedmypills.zenith.data.usecase.anime.DefaultCheckAnimeUpdatesUseCase
import com.ineedmypills.zenith.data.usecase.player.DefaultResolveEpisodeUrlUseCase
import com.ineedmypills.zenith.domain.model.ThemeSettingsDelegate
import com.ineedmypills.zenith.domain.model.VapourSynthEnvironmentProber
import com.ineedmypills.zenith.domain.repository.AntiBotChallengeCoordinator
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.AuthRepository
import com.ineedmypills.zenith.domain.repository.BookmarkImportManager
import com.ineedmypills.zenith.domain.repository.BookmarkRepository
import com.ineedmypills.zenith.domain.repository.CharacterRepository
import com.ineedmypills.zenith.domain.repository.CoverColorRepository
import com.ineedmypills.zenith.domain.repository.DownloadRepository
import com.ineedmypills.zenith.domain.repository.DriveSyncRepository
import com.ineedmypills.zenith.domain.repository.ExtensionRepoRepository
import com.ineedmypills.zenith.domain.repository.MangaRepository
import com.ineedmypills.zenith.domain.repository.MirrorRepository
import com.ineedmypills.zenith.domain.repository.NetworkDiagnosticsRepository
import com.ineedmypills.zenith.domain.repository.NotificationSettingsRepository
import com.ineedmypills.zenith.domain.repository.PersonRepository
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.domain.repository.ProviderCatalogRepository
import com.ineedmypills.zenith.domain.repository.ProviderLoader
import com.ineedmypills.zenith.domain.repository.ProviderRegistry
import com.ineedmypills.zenith.domain.repository.ProviderSettingsRepository
import com.ineedmypills.zenith.domain.repository.ReportExportRepository
import com.ineedmypills.zenith.domain.repository.StorageManager
import com.ineedmypills.zenith.domain.repository.SubtitleRepository
import com.ineedmypills.zenith.domain.repository.TorrentClient
import com.ineedmypills.zenith.domain.service.LauncherIconManager
import com.ineedmypills.zenith.domain.usecase.anime.CheckAnimeUpdatesUseCase
import com.ineedmypills.zenith.domain.usecase.player.GroupSourcesUseCase
import com.ineedmypills.zenith.domain.usecase.player.ResolveEpisodeUrlUseCase
import com.ineedmypills.zenith.provider.DefaultStreamExtractorRegistry
import com.ineedmypills.zenith.provider.StreamExtractorRegistry
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.json.Json
import me.tatarka.inject.annotations.Inject
import me.tatarka.inject.annotations.Provides

@Inject
public data class GoogleDriveSyncDependencies(
    val authSession: GoogleDriveAuthSession,
    val authManager: AuthManager,
    val bookmarkDao: ZenithBookmarkDao,
    val watchHistoryDao: ZenithWatchHistoryDao,
    val settingsDao: ZenithSettingsDao,
    val client: HttpClient,
    val json: Json,
    val appDispatchers: AppDispatchers,
    val extensionRepoRepository: ExtensionRepoRepository,
)

@Inject
public data class PlayerSettingsRuntimeDeps(
    val applicationScope: CoroutineScope,
    val appDispatchers: AppDispatchers,
    val vapourSynthProber: VapourSynthEnvironmentProber,
)

@Inject
public data class ResolveEpisodeUrlRegistries(
    val providerRegistry: ProviderRegistry,
    val streamExtractorRegistry: StreamExtractorRegistry,
    val dynamicStreamProxy: DynamicStreamProxy,
)

@Inject
public data class ProviderLoaderSettings(
    val settingsRepository: ProviderSettingsRepository,
    val playerSettingsRepository: PlayerSettingsRepository,
)

@Inject
public data class ProviderLoaderRegistries(
    val providerRegistry: ProviderRegistry,
    val streamExtractorRegistry: StreamExtractorRegistry,
)

public interface SharedRepositoriesComponent :
    SharedSettingsBindingsComponent,
    SharedProviderBindingsComponent {
    public val themeManager: ThemeManager
    public val playerSettingsManager: PlayerSettingsManager
    public val googleDriveManager: GoogleDriveManager

    @Provides
    @AppScope
    public fun provideThemeSettingsDelegate(themeManager: ThemeManager): ThemeSettingsDelegate = themeManager

    @Provides
    @AppScope
    public fun provideThemeManager(
        launcherIconManager: LauncherIconManager,
        settingsDao: ZenithSettingsDao,
        playerSettingsManagerLazy: () -> PlayerSettingsManager,
        appDispatchers: AppDispatchers,
    ): ThemeManager = ThemeManager(launcherIconManager, settingsDao, playerSettingsManagerLazy, appDispatchers)

    @Provides
    @AppScope
    public fun provideCoverColorRepository(
        impl: CoverColorRepositoryImpl,
    ): CoverColorRepository = impl

    @Provides
    @AppScope
    public fun provideAuthManager(settingsDao: ZenithSettingsDao): AuthManager = AuthManager(settingsDao)

    @Provides
    @AppScope
    public fun provideGoogleDriveManager(
        deps: GoogleDriveSyncDependencies,
        themeManagerLazy: () -> ThemeManager,
        providerLoaderLazy: () -> ProviderLoader,
    ): GoogleDriveManager {
        val manager =
            GoogleDriveManager(
                authSession = deps.authSession,
                authManager = deps.authManager,
                bookmarkDao = deps.bookmarkDao,
                watchHistoryDao = deps.watchHistoryDao,
                settingsDao = deps.settingsDao,
                httpClient = deps.client,
                json = deps.json,
                appDispatchers = deps.appDispatchers,
                extensionRepoRepository = deps.extensionRepoRepository,
            )
        manager.setThemeSettingsDelegate { themeManagerLazy() }
        manager.setProviderLoader { providerLoaderLazy() }
        return manager
    }

    @Provides
    @AppScope
    public fun provideDomainAnimeRepository(
        impl: AnimeRepository,
    ): com.ineedmypills.zenith.domain.repository.AnimeRepository = impl

    @Provides
    @AppScope
    public fun provideCharacterRepository(
        httpClient: HttpClient,
        appDispatchers: AppDispatchers,
        providerRegistry: ProviderRegistry,
        playerSettingsManager: PlayerSettingsManager,
    ): CharacterRepository =
        CharacterRepositoryImpl(
            httpClient = httpClient,
            appDispatchers = appDispatchers,
            providerRegistry = providerRegistry,
            playerSettingsManager = playerSettingsManager,
        )

    @Provides
    @AppScope
    public fun providePersonRepository(
        httpClient: HttpClient,
        appDispatchers: AppDispatchers,
        providerRegistry: ProviderRegistry,
        playerSettingsManager: PlayerSettingsManager,
    ): PersonRepository =
        PersonRepositoryImpl(
            httpClient = httpClient,
            appDispatchers = appDispatchers,
            providerRegistry = providerRegistry,
            playerSettingsManager = playerSettingsManager,
        )

    @Provides
    @AppScope
    public fun provideMangaRepository(
        httpClient: HttpClient,
        appDispatchers: AppDispatchers,
        providerRegistry: ProviderRegistry,
        playerSettingsManager: PlayerSettingsManager,
    ): MangaRepository =
        MangaRepositoryImpl(
            httpClient = httpClient,
            appDispatchers = appDispatchers,
            providerRegistry = providerRegistry,
            playerSettingsManager = playerSettingsManager,
        )

    @Provides
    @AppScope
    public fun provideBookmarkRepository(impl: BookmarkRepositoryImpl): BookmarkRepository = impl

    @Provides
    @AppScope
    public fun provideAuthRepository(impl: AuthManager): AuthRepository = impl

    @Provides
    @AppScope
    public fun provideDriveSyncRepository(impl: GoogleDriveManager): DriveSyncRepository = impl

    @Provides
    @AppScope
    public fun provideAnimeSkipManager(
        impl: AnimeSkipManager,
    ): com.ineedmypills.zenith.domain.repository.AnimeSkipManager = impl

    @Provides
    @AppScope
    public fun provideAppDispatchers(impl: DefaultAppDispatchers): AppDispatchers = impl

    @Provides
    @AppScope
    public fun provideNetworkDiagnosticsRepository(impl: NetworkDiagnosticsManager): NetworkDiagnosticsRepository = impl

    @Provides
    @AppScope
    public fun provideReportExportRepository(
        impl: DefaultReportExportRepositoryImpl,
    ): ReportExportRepository = impl

    @Provides
    @AppScope
    public fun provideNotificationSettingsRepository(
        impl: NotificationSettingsRepositoryImpl,
    ): NotificationSettingsRepository = impl

    @Provides
    @AppScope
    public fun provideCheckAnimeUpdatesUseCase(
        impl: DefaultCheckAnimeUpdatesUseCase,
    ): CheckAnimeUpdatesUseCase = impl

    @Provides
    @AppScope
    public fun provideDownloadRepository(impl: DownloadRepositoryImpl): DownloadRepository = impl

    @Provides
    @AppScope
    public fun provideDomainStorageManager(
        impl: com.ineedmypills.zenith.data.StorageManager,
    ): StorageManager = impl

    @Provides
    @AppScope
    public fun provideSubtitleRepository(
        impl: CompositeSubtitleRepository,
    ): SubtitleRepository = impl

    @Provides
    @AppScope
    public fun provideMirrorRepository(
        impl: MirrorRepositoryImpl,
    ): MirrorRepository = impl

    @Provides
    @AppScope
    public fun provideBookmarkImportManager(
        impl: BookmarkImportManagerImpl,
    ): BookmarkImportManager = impl
}

public interface SharedSettingsBindingsComponent {
    @Provides
    @AppScope
    public fun providePreferencesDataStore(
        platformContext: PlatformContext,
        applicationScope: CoroutineScope,
    ): androidx.datastore.core.DataStore<com.ineedmypills.zenith.domain.model.AppPreferences> =
        com.ineedmypills.zenith.data.preferences.createPreferencesDataStore(
            platformContext = platformContext,
            scope = applicationScope,
        )

    @Provides
    @AppScope
    public fun providePlayerSettingsManager(
        dataStore: androidx.datastore.core.DataStore<com.ineedmypills.zenith.domain.model.AppPreferences>,
        watchHistoryDao: ZenithWatchHistoryDao,
        themeSettingsDelegate: ThemeSettingsDelegate,
        googleDriveManagerLazy: () -> GoogleDriveManager,
        runtimeDeps: PlayerSettingsRuntimeDeps,
    ): PlayerSettingsManager =
        PlayerSettingsManager(
            dataStore = dataStore,
            watchHistoryDao = watchHistoryDao,
            themeSettingsDelegateLazy = { themeSettingsDelegate },
            googleDriveManagerLazy = googleDriveManagerLazy,
            applicationScope = runtimeDeps.applicationScope,
            appDispatchers = runtimeDeps.appDispatchers,
            vapourSynthProber = runtimeDeps.vapourSynthProber,
        )

    @Provides
    @AppScope
    public fun providePlayerSettingsRepository(impl: PlayerSettingsManager): PlayerSettingsRepository = impl

    @Provides
    @AppScope
    public fun providePlaybackSettingsRepository(
        impl: PlayerSettingsRepository
    ): com.ineedmypills.zenith.domain.repository.PlaybackSettingsRepository = impl

    @Provides
    @AppScope
    public fun provideVideoQualitySettingsRepository(
        impl: PlayerSettingsRepository
    ): com.ineedmypills.zenith.domain.repository.VideoQualitySettingsRepository = impl

    @Provides
    @AppScope
    public fun provideAudioSettingsRepository(
        impl: PlayerSettingsRepository
    ): com.ineedmypills.zenith.domain.repository.AudioSettingsRepository = impl

    @Provides
    @AppScope
    public fun provideSubtitleSettingsRepository(
        impl: PlayerSettingsRepository
    ): com.ineedmypills.zenith.domain.repository.SubtitleSettingsRepository = impl

    @Provides
    @AppScope
    public fun provideNetworkSettingsRepository(
        impl: PlayerSettingsRepository
    ): com.ineedmypills.zenith.domain.repository.NetworkSettingsRepository = impl

    @Provides
    @AppScope
    public fun provideAppearanceSettingsRepository(
        impl: PlayerSettingsRepository
    ): com.ineedmypills.zenith.domain.repository.AppearanceSettingsRepository = impl

    @Provides
    @AppScope
    public fun provideSourceSettingsRepository(
        impl: PlayerSettingsRepository
    ): com.ineedmypills.zenith.domain.repository.SourceSettingsRepository = impl

    @Provides
    @AppScope
    public fun provideFeedbackSettingsRepository(
        impl: PlayerSettingsRepository
    ): com.ineedmypills.zenith.domain.repository.FeedbackSettingsRepository = impl
}

public interface SharedProviderBindingsComponent {
    @Provides
    @AppScope
    public fun provideResolveEpisodeUrlUseCase(
        repository: com.ineedmypills.zenith.domain.repository.AnimeRepository,
        torrentEngine: TorrentClient,
        appDispatchers: AppDispatchers,
        httpClient: HttpClient,
        registries: ResolveEpisodeUrlRegistries,
    ): ResolveEpisodeUrlUseCase =
        DefaultResolveEpisodeUrlUseCase(
            repository = repository,
            torrentEngine = torrentEngine,
            appDispatchers = appDispatchers,
            httpClient = httpClient,
            providerRegistry = registries.providerRegistry,
            streamExtractorRegistry = registries.streamExtractorRegistry,
            dynamicStreamProxy = registries.dynamicStreamProxy,
        )

    @Provides
    public fun provideGroupSourcesUseCase(
        playerSettingsManager: PlayerSettingsRepository,
        appDispatchers: AppDispatchers,
        providerRegistry: ProviderRegistry,
    ): GroupSourcesUseCase =
        GroupSourcesUseCase(
            playerSettingsManager = playerSettingsManager,
            appDispatchers = appDispatchers,
            providerRegistry = providerRegistry,
        )

    @Provides
    @AppScope
    public fun provideTorrentSearcher(
        settings: PlayerSettingsRepository,
        providerRegistry: ProviderRegistry,
    ): TorrentSearcher =
        TorrentSearcher(
            settings = settings,
            providerRegistry = providerRegistry,
        )

    @Provides
    @AppScope
    public fun provideProviderRegistry(
        client: HttpClient,
        settings: ProviderSettingsRepository,
    ): ProviderRegistry =
        DefaultProviderRegistry(
            initialProviders = emptyList(),
            client = client,
            settings = settings,
        )

    @Provides
    @AppScope
    public fun provideStreamExtractorRegistry(): StreamExtractorRegistry = DefaultStreamExtractorRegistry(emptyList())

    @Provides
    @AppScope
    public fun provideProviderSettingsRepository(
        impl: DefaultProviderSettingsRepository,
    ): ProviderSettingsRepository = impl

    @Provides
    @AppScope
    public fun provideProviderLoader(
        platformContext: PlatformContext,
        quickJsRuntimePool: QuickJsRuntimePool,
        httpClient: HttpClient,
        appDispatchers: AppDispatchers,
        settings: ProviderLoaderSettings,
        registries: ProviderLoaderRegistries,
        antiBotCoordinator: AntiBotChallengeCoordinator,
    ): ProviderLoader =
        DefaultProviderLoader(
            platformContext = platformContext,
            quickJsRuntimePool = quickJsRuntimePool,
            providerRegistry = registries.providerRegistry,
            httpClient = httpClient,
            appDispatchers = appDispatchers,
            settingsRepository = settings.settingsRepository,
            playerSettingsRepository = settings.playerSettingsRepository,
            streamExtractorRegistry = registries.streamExtractorRegistry,
            antiBotCoordinator = antiBotCoordinator,
        )

    @Provides
    @AppScope
    public fun provideAntiBotChallengeCoordinator(
        impl: DefaultAntiBotChallengeCoordinator,
    ): AntiBotChallengeCoordinator = impl

    @Provides
    @AppScope
    public fun provideExtensionRepoRepository(
        impl: DefaultExtensionRepoRepository,
    ): ExtensionRepoRepository = impl

    @Provides
    @AppScope
    public fun provideProviderCatalogRepository(
        impl: DefaultProviderCatalogRepository,
    ): ProviderCatalogRepository = impl

    @Provides
    @AppScope
    public fun provideQuickJsRuntimePool(
        appDispatchers: AppDispatchers,
        applicationScope: CoroutineScope,
    ): QuickJsRuntimePool =
        DefaultQuickJsRuntimePool(
            appDispatchers = appDispatchers,
            coroutineScope = applicationScope,
        )
}
