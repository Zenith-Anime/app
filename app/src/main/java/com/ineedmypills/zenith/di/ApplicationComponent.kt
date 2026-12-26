package com.ineedmypills.zenith.di

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.ineedmypills.zenith.data.AndroidGoogleDriveAuthSession
import com.ineedmypills.zenith.data.AuthManager
import com.ineedmypills.zenith.data.GoogleDriveAuthSession
import com.ineedmypills.zenith.data.PlatformContext
import com.ineedmypills.zenith.data.launcher.AndroidExternalUrlLauncher
import com.ineedmypills.zenith.data.launcher.AndroidLauncherIconManager
import com.ineedmypills.zenith.data.local.ZenithDatabase
import com.ineedmypills.zenith.data.notification.AndroidAppNotificationManager
import com.ineedmypills.zenith.data.notification.AppNotificationManager
import com.ineedmypills.zenith.data.repository.AndroidDownloadNetworkObserverFactory
import com.ineedmypills.zenith.data.repository.DownloadNetworkObserverFactory
import com.ineedmypills.zenith.data.vpy.AndroidVapourSynthEnvironmentProber
import com.ineedmypills.zenith.domain.model.AppPlatform
import com.ineedmypills.zenith.domain.model.PlatformInfoProvider
import com.ineedmypills.zenith.domain.model.VapourSynthEnvironmentProber
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.NotificationSettingsRepository
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.domain.service.ExternalUrlLauncher
import com.ineedmypills.zenith.domain.service.LauncherIconManager
import com.ineedmypills.zenith.feature.player.player.AndroidZenithPlayer
import com.ineedmypills.zenith.feature.player.player.ZenithPlayer
import com.ineedmypills.zenith.navigation.di.NavigationComponent
import com.ineedmypills.zenith.ui.di.UiComponent
import com.ineedmypills.zenith.ui.permission.NotificationPermissionManager
import com.ineedmypills.zenith.ui.theme.CoverColorCalculator
import com.ineedmypills.zenith.ui.theme.DefaultCoverColorCalculator
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.cio.CIO
import me.tatarka.inject.annotations.Component
import me.tatarka.inject.annotations.Provides
import okio.Path.Companion.toPath

@Component
@AppScope
public abstract class ApplicationComponent(@get:Provides public val context: Context,) :
    SharedComponent,
    SharedDataComponent,
    UiComponent,
    NavigationComponent {
    public abstract val tvChannelManager: com.ineedmypills.zenith.tv.TvChannelManager

    @Provides
    @AppScope
    public fun provideHttpClientEngine(): HttpClientEngine = CIO.create()

    @Provides
    @AppScope
    public fun provideImageCacheDir(context: Context): ImageCacheDir =
        ImageCacheDir(
            context.cacheDir
                .resolve("image_cache")
                .absolutePath
                .toPath(),
        )

    @Provides
    @AppScope
    public fun providePlatformContext(context: Context): PlatformContext = context

    @Provides
    @AppScope
    public fun provideCoilPlatformContext(context: Context): coil3.PlatformContext = context

    @Provides
    @AppScope
    public fun provideRoomDatabaseBuilder(context: Context): RoomDatabase.Builder<ZenithDatabase> {
        val dbFile = context.getDatabasePath("zenith.db")
        val dbDir = dbFile.parentFile
        if (dbDir != null && !dbDir.exists()) dbDir.mkdirs()
        return Room
            .databaseBuilder<ZenithDatabase>(
                context = context,
                name = dbFile.absolutePath,
            ).fallbackToDestructiveMigration(true)
    }

    @Provides
    @AppScope
    public fun provideLauncherIconManager(
        context: PlatformContext,
    ): LauncherIconManager = AndroidLauncherIconManager(context)

    @Provides
    @AppScope
    public fun provideExternalUrlLauncher(context: Context): ExternalUrlLauncher = AndroidExternalUrlLauncher(context)

    @Provides
    @AppScope
    public fun provideCoverColorCalculator(
        context: coil3.PlatformContext,
        appDispatchers: AppDispatchers,
    ): CoverColorCalculator = DefaultCoverColorCalculator(context, appDispatchers)

    @Provides
    @AppScope
    public fun provideGoogleDriveAuthSession(
        context: PlatformContext,
        httpClient: HttpClient,
        authManager: AuthManager,
        appDispatchers: AppDispatchers,
    ): GoogleDriveAuthSession =
        AndroidGoogleDriveAuthSession(
            context = context,
            httpClient = httpClient,
            authManager = authManager,
            appDispatchers = appDispatchers,
        )

    @Provides
    @AppScope
    public fun provideAppNotificationManager(
        context: Context,
        notificationSettingsRepository: NotificationSettingsRepository,
        appDispatchers: AppDispatchers,
    ): AppNotificationManager =
        AndroidAppNotificationManager(
            context = context,
            notificationSettingsRepository = notificationSettingsRepository,
            appDispatchers = appDispatchers,
        )

    @Provides
    @AppScope
    public fun provideNotificationPermissionManager(
        context: Context,
    ): NotificationPermissionManager =
        com.ineedmypills.zenith.ui.permission
            .AndroidNotificationPermissionManager(context)

    @Provides
    @AppScope
    public fun provideVapourSynthEnvironmentProber(): VapourSynthEnvironmentProber = AndroidVapourSynthEnvironmentProber()

    @Provides
    @AppScope
    public fun provideHapticFeedbackManager(
        context: Context,
        notificationSettingsRepository: NotificationSettingsRepository,
    ): com.ineedmypills.zenith.ui.haptic.HapticFeedbackManager =
        com.ineedmypills.zenith.ui.haptic
            .AndroidHapticFeedbackManager(context, notificationSettingsRepository)

    @Provides
    @AppScope
    public fun provideClipboardService(
        context: Context,
    ): com.ineedmypills.zenith.domain.service.ClipboardService =
        com.ineedmypills.zenith.data.service
            .AndroidClipboardService(context)

    @Provides
    @AppScope
    public fun provideDiagnosticSuiteRunner(
        client: HttpClient,
        playerSettings: PlayerSettingsRepository,
        appDispatchers: AppDispatchers,
        resolveEpisodeUrlUseCase: com.ineedmypills.zenith.domain.usecase.player.ResolveEpisodeUrlUseCase,
        context: Context,
        providerRegistry: com.ineedmypills.zenith.domain.repository.ProviderRegistry,
    ): com.ineedmypills.zenith.domain.repository.DiagnosticSuiteRunner =
        createDiagnosticSuiteRunner(
            client = client,
            playerSettings = playerSettings,
            appDispatchers = appDispatchers,
            resolveEpisodeUrlUseCase = resolveEpisodeUrlUseCase,
            context = context,
            providerRegistry = providerRegistry,
        )

    @Provides
    @AppScope
    public fun provideZenithPlayer(
        context: Context,
        appDispatchers: AppDispatchers,
        playerSettings: PlayerSettingsRepository,
    ): ZenithPlayer = AndroidZenithPlayer(context, appDispatchers, playerSettings)

    @Provides
    @AppScope
    public fun providePlatformMediaSession(
        context: Context,
        appDispatchers: AppDispatchers,
    ): com.ineedmypills.zenith.feature.player.session.PlatformMediaSession =
        com.ineedmypills.zenith.feature.player.ui
            .AndroidPlatformMediaSession(context, appDispatchers)

    @Provides
    @AppScope
    public fun provideDownloadNetworkObserverFactory(
        context: PlatformContext,
    ): DownloadNetworkObserverFactory = AndroidDownloadNetworkObserverFactory(context)

    @Provides
    @AppScope
    override fun providePlatformInfoProvider(): PlatformInfoProvider = AndroidPlatformInfoProvider(context)

    @Provides
    @AppScope
    public fun provideTvChannelManager(
        context: Context,
        platformInfoProvider: PlatformInfoProvider,
        bookmarkRepository: com.ineedmypills.zenith.domain.repository.BookmarkRepository,
        watchHistoryDao: com.ineedmypills.zenith.data.local.dao.ZenithWatchHistoryDao,
        animeCacheDao: com.ineedmypills.zenith.data.local.dao.ZenithAnimeCacheDao,
    ): com.ineedmypills.zenith.tv.TvChannelManager =
        com.ineedmypills.zenith.tv
            .TvChannelManager(context, platformInfoProvider, bookmarkRepository, watchHistoryDao, animeCacheDao)

    @Provides
    @AppScope
    override fun provideStoreFactory(): StoreFactory = createStoreFactory()
}

private class AndroidPlatformInfoProvider(private val context: Context,) : PlatformInfoProvider {
    private val isTv: Boolean by lazy {
        val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? android.app.UiModeManager
        uiModeManager?.currentModeType == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION ||
            context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)
    }

    override val platform: AppPlatform
        get() = if (isTv) AppPlatform.AndroidTV else AppPlatform.Android

    override fun getRunningPlatformName(): String = if (isTv) "Android TV" else "Android"
}
