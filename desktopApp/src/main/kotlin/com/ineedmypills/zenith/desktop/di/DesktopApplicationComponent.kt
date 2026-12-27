package com.ineedmypills.zenith.desktop.di

import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.ineedmypills.zenith.data.AuthManager
import com.ineedmypills.zenith.data.DesktopPlatformContext
import com.ineedmypills.zenith.data.GoogleDriveAuthSession
import com.ineedmypills.zenith.data.JvmGoogleDriveAuthSession
import com.ineedmypills.zenith.data.PlatformContext
import com.ineedmypills.zenith.data.PlayerSettingsManager
import com.ineedmypills.zenith.data.diagnostics.DefaultDiagnosticSuiteRunner
import com.ineedmypills.zenith.data.diagnostics.DiagnosticMetadataProber
import com.ineedmypills.zenith.data.diagnostics.DiagnosticPlayerProber
import com.ineedmypills.zenith.data.diagnostics.DiagnosticPostersProber
import com.ineedmypills.zenith.data.diagnostics.DiagnosticProbers
import com.ineedmypills.zenith.data.diagnostics.DiagnosticSourcesProber
import com.ineedmypills.zenith.data.diagnostics.DiagnosticSubtitlesProber
import com.ineedmypills.zenith.data.diagnostics.DiagnosticTimecodesProber
import com.ineedmypills.zenith.data.diagnostics.DiagnosticTorrentsProber
import com.ineedmypills.zenith.data.diagnostics.HeadlessMediaProbeEngine
import com.ineedmypills.zenith.data.filesDir
import com.ineedmypills.zenith.data.launcher.DesktopExternalUrlLauncher
import com.ineedmypills.zenith.data.launcher.JvmLauncherIconManager
import com.ineedmypills.zenith.data.local.ZenithDatabase
import com.ineedmypills.zenith.data.notification.AppNotificationManager
import com.ineedmypills.zenith.data.notification.DefaultAppNotificationManager
import com.ineedmypills.zenith.data.repository.DownloadNetworkObserverFactory
import com.ineedmypills.zenith.data.repository.JvmDownloadNetworkObserverFactory
import com.ineedmypills.zenith.data.service.JvmClipboardService
import com.ineedmypills.zenith.data.vpy.JvmVapourSynthEnvironmentProber
import com.ineedmypills.zenith.desktop.updater.NucleusAppUpdater
import com.ineedmypills.zenith.di.AppScope
import com.ineedmypills.zenith.di.ImageCacheDir
import com.ineedmypills.zenith.di.SharedComponent
import com.ineedmypills.zenith.di.SharedDataComponent
import com.ineedmypills.zenith.domain.model.VapourSynthEnvironmentProber
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.DiagnosticSuiteRunner
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.domain.repository.ProviderRegistry
import com.ineedmypills.zenith.domain.service.ClipboardService
import com.ineedmypills.zenith.domain.service.ExternalUrlLauncher
import com.ineedmypills.zenith.domain.service.LauncherIconManager
import com.ineedmypills.zenith.domain.usecase.player.ResolveEpisodeUrlUseCase
import com.ineedmypills.zenith.feature.player.diagnostics.DefaultShaderDiagnosticsProber
import com.ineedmypills.zenith.feature.player.player.DesktopZenithPlayer
import com.ineedmypills.zenith.feature.player.player.ZenithPlayer
import com.ineedmypills.zenith.feature.player.player.mpv.MpvShaderLibrary
import com.ineedmypills.zenith.navigation.di.NavigationComponent
import com.ineedmypills.zenith.ui.di.UiComponent
import com.ineedmypills.zenith.ui.haptic.HapticFeedbackManager
import com.ineedmypills.zenith.ui.haptic.JvmHapticFeedbackManager
import com.ineedmypills.zenith.ui.permission.JvmNotificationPermissionManager
import com.ineedmypills.zenith.ui.permission.NotificationPermissionManager
import com.ineedmypills.zenith.ui.system.SystemStatusManager
import com.ineedmypills.zenith.ui.theme.CoverColorCalculator
import com.ineedmypills.zenith.ui.theme.DefaultCoverColorCalculator
import com.ineedmypills.zenith.ui.updater.AppUpdater
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import me.tatarka.inject.annotations.Component
import me.tatarka.inject.annotations.Provides
import okio.Path.Companion.toPath
import java.io.File

@Component
@AppScope
public abstract class DesktopApplicationComponent :
    SharedComponent,
    SharedDataComponent,
    UiComponent,
    NavigationComponent {
    public abstract val diagnosticSuiteRunner: com.ineedmypills.zenith.domain.repository.DiagnosticSuiteRunner
    public abstract val appUpdater: AppUpdater

    @Provides
    @AppScope
    public fun provideHttpClientEngine(): HttpClientEngine =
        OkHttp.create {
            config {
                followRedirects(false)
                followSslRedirects(false)
            }
        }

    @Provides
    @AppScope
    public fun provideImageCacheDir(): ImageCacheDir {
        val userHome = System.getProperty("user.home", ".")
        return ImageCacheDir("$userHome/.zenith/cache/image_cache".toPath())
    }

    @Provides
    @AppScope
    public fun providePlatformContext(): PlatformContext = DesktopPlatformContext()

    @Provides
    @AppScope
    public fun provideCoilPlatformContext(): coil3.PlatformContext = coil3.PlatformContext.INSTANCE

    @Provides
    @AppScope
    public fun provideCoverColorCalculator(
        context: coil3.PlatformContext,
        appDispatchers: AppDispatchers,
    ): CoverColorCalculator = DefaultCoverColorCalculator(context, appDispatchers)

    @Provides
    @AppScope
    public fun provideRoomDatabaseBuilder(platformContext: PlatformContext): RoomDatabase.Builder<ZenithDatabase> {
        val dbFile = File(platformContext.filesDir.toFile(), "zenith.db")
        val dbDir = dbFile.parentFile
        if (dbDir != null && !dbDir.exists()) dbDir.mkdirs()
        return Room
            .databaseBuilder<ZenithDatabase>(
                name = dbFile.absolutePath,
            ).fallbackToDestructiveMigration(true)
    }

    @Provides
    @AppScope
    public fun provideExternalUrlLauncher(): ExternalUrlLauncher = DesktopExternalUrlLauncher()

    @Provides
    @AppScope
    public fun provideLauncherIconManager(): LauncherIconManager = JvmLauncherIconManager()

    @Provides
    @AppScope
    public fun provideAppUpdater(appDispatchers: AppDispatchers): AppUpdater = NucleusAppUpdater(appDispatchers)

    @Provides
    @AppScope
    public fun provideZenithPlayer(
        appDispatchers: AppDispatchers,
        playerSettings: PlayerSettingsRepository,
    ): ZenithPlayer = DesktopZenithPlayer(appDispatchers, playerSettings)

    @Provides
    @AppScope
    public fun providePlatformMediaSession(): com.ineedmypills.zenith.feature.player.session.PlatformMediaSession =
        com.ineedmypills.zenith.feature.player.session
            .createDesktopPlatformMediaSession()

    @Provides
    @AppScope
    public fun provideGoogleDriveAuthSession(
        platformContext: PlatformContext,
        httpClient: HttpClient,
        authManager: AuthManager,
        appDispatchers: AppDispatchers,
    ): GoogleDriveAuthSession =
        JvmGoogleDriveAuthSession(
            context = platformContext,
            httpClient = httpClient,
            authManager = authManager,
            appDispatchers = appDispatchers,
        )

    @Provides
    @AppScope
    public fun provideAppNotificationManager(): AppNotificationManager = DefaultAppNotificationManager()

    @Provides
    @AppScope
    public fun provideNotificationPermissionManager(): NotificationPermissionManager = JvmNotificationPermissionManager()

    @Provides
    @AppScope
    public fun provideHapticFeedbackManager(): HapticFeedbackManager = JvmHapticFeedbackManager()

    @Provides
    @AppScope
    public fun provideClipboardService(): ClipboardService = JvmClipboardService()

    @Provides
    @AppScope
    public fun provideDownloadNetworkObserverFactory(): DownloadNetworkObserverFactory = JvmDownloadNetworkObserverFactory()

    @Provides
    @AppScope
    public fun provideVapourSynthEnvironmentProber(
        appDispatchers: AppDispatchers,
    ): VapourSynthEnvironmentProber = JvmVapourSynthEnvironmentProber(appDispatchers)

    @Provides
    @AppScope
    public fun provideSystemStatusManager(): SystemStatusManager =
        SystemStatusManager(
            powerManagerProvider = { System.getProperty("zenith.lowPerf").equals("true", ignoreCase = true) },
            isDebug =
                System.getProperty("zenith.debug") == "true" ||
                    (
                        System.getProperty("zenith.release") != "true" &&
                        System.getProperty("jpackage.app-version") == null
                    ),
        )

    @Provides
    @AppScope
    public fun provideDiagnosticSuiteRunner(
        httpClient: HttpClient,
        playerSettingsManager: PlayerSettingsManager,
        providerRegistry: ProviderRegistry,
        resolveEpisodeUrlUseCase: ResolveEpisodeUrlUseCase,
        appDispatchers: AppDispatchers,
    ): DiagnosticSuiteRunner {
        val prober = HeadlessMediaProbeEngine(httpClient)
        val shaderLibrary =
            MpvShaderLibrary(
                targetDir = (System.getProperty("user.home", ".") + "/.zenith/shaders").toPath(),
                sourceProvider = { fileName ->
                    DesktopApplicationComponent::class.java.classLoader
                        ?.getResourceAsStream("shaders/$fileName")
                        ?.bufferedReader()
                        ?.use { it.readText() }
                },
                isMobile = false,
            )
        val shaderProber =
            DefaultShaderDiagnosticsProber(
                shaderMapProvider = { shaderLibrary.getShaderMap() },
                appliedShaderProvider = { name, strength -> shaderLibrary.resolve(name, strength) },
                isMobilePlatform = false,
            )
        val playerProber = DiagnosticPlayerProber(playerSettingsManager, shaderProber)
        return DefaultDiagnosticSuiteRunner(
            probers = DiagnosticProbers(
                metadata = DiagnosticMetadataProber(providerRegistry, playerSettingsManager),
                posters = DiagnosticPostersProber(httpClient, providerRegistry, playerSettingsManager),
                timecodes = DiagnosticTimecodesProber(providerRegistry),
                subtitles = DiagnosticSubtitlesProber(null),
                torrents = DiagnosticTorrentsProber(playerSettingsManager, null),
                sources = DiagnosticSourcesProber(resolveEpisodeUrlUseCase, prober),
                player = playerProber,
            ),
            resolveEpisodeUrlUseCase = resolveEpisodeUrlUseCase,
            headlessMediaProbeEngine = prober,
            appDispatchers = appDispatchers,
        )
    }

    public companion object
}

public fun createDesktopZenithDatabase(
    platformContext: PlatformContext,
    dbFile: File = File(platformContext.filesDir.toFile(), "zenith.db"),
): ZenithDatabase {
    val dbDir = dbFile.parentFile
    if (dbDir != null && !dbDir.exists()) dbDir.mkdirs()
    return Room
        .databaseBuilder<ZenithDatabase>(
            name = dbFile.absolutePath,
        ).setDriver(BundledSQLiteDriver())
        .fallbackToDestructiveMigration(true)
        .build()
}
