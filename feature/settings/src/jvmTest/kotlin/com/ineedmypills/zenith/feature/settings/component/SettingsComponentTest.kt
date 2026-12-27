@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.ineedmypills.zenith.feature.settings.component

import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.ineedmypills.zenith.domain.model.AppBuildInfo
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.DiagnosticSuiteRunner
import com.ineedmypills.zenith.domain.repository.ReportExportRepository
import com.ineedmypills.zenith.domain.testing.FakeAnimeRepository
import com.ineedmypills.zenith.domain.testing.FakeAuthRepository
import com.ineedmypills.zenith.domain.testing.FakeClipboardService
import com.ineedmypills.zenith.domain.testing.FakeDriveSyncRepository
import com.ineedmypills.zenith.domain.testing.FakeNetworkDiagnosticsRepository
import com.ineedmypills.zenith.domain.testing.FakeNotificationSettingsRepository
import com.ineedmypills.zenith.domain.testing.FakePlayerSettingsRepository
import com.ineedmypills.zenith.domain.testing.FakeProviderRegistry
import com.ineedmypills.zenith.domain.testing.FakeThemeSettingsDelegate
import com.ineedmypills.zenith.feature.settings.store.SettingsStore
import com.ineedmypills.zenith.feature.settings.store.SettingsStoreFactory
import com.ineedmypills.zenith.feature.settings.store.SettingsStoreFactoryDependencies
import com.ineedmypills.zenith.ui.permission.NotificationPermissionManager
import com.ineedmypills.zenith.ui.system.SystemStatusManager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class SettingsComponentTest {
    private val testDispatcher = StandardTestDispatcher()

    private val testAppDispatchers =
        object : AppDispatchers {
            override val main: CoroutineDispatcher = testDispatcher
            override val io: CoroutineDispatcher = testDispatcher
            override val default: CoroutineDispatcher = testDispatcher
            override val unconfined: CoroutineDispatcher = testDispatcher
        }

    private lateinit var playerSettings: FakePlayerSettingsRepository
    private lateinit var authRepository: FakeAuthRepository
    private lateinit var driveSyncRepository: FakeDriveSyncRepository
    private lateinit var diagnosticsRepository: FakeNetworkDiagnosticsRepository
    private lateinit var themeDelegate: FakeThemeSettingsDelegate
    private lateinit var clipboardService: FakeClipboardService
    private lateinit var notificationSettings: FakeNotificationSettingsRepository
    private lateinit var animeRepository: FakeAnimeRepository
    private lateinit var storeFactory: SettingsStoreFactory
    private lateinit var depsFactory: SettingsComponentDepsFactory

    private val fakeDiagnosticRunner = object : DiagnosticSuiteRunner {
        override fun runDiagnostics(
            targetGroup: com.ineedmypills.zenith.domain.model.DiagnosticGroup,
            animeId: Int,
            animeTitleEn: String,
            animeTitleRu: String,
        ): kotlinx.coroutines.flow.Flow<com.ineedmypills.zenith.domain.model.DiagnosticSuiteProgress> = kotlinx.coroutines.flow.emptyFlow()

        override suspend fun probeSpecificEpisode(
            animeId: Int,
            sourceName: String,
            translationName: String?,
            episodeNumber: Int,
            customUrl: String?,
        ): com.ineedmypills.zenith.domain.model.DiagnosticItemResult =
            com.ineedmypills.zenith.domain.model.DiagnosticItemResult(
                id = "probe-1",
                name = sourceName,
                category = com.ineedmypills.zenith.domain.model.DiagnosticCategory.MEDIA_SOURCES,
                playbackStatus = com.ineedmypills.zenith.domain.model.PlaybackStatus.PLAYING,
                latencyMs = 50L,
                endpointOrUrl = "https://example.com",
                details = "OK",
            )
    }

    private val fakeReportExporter = object : ReportExportRepository {
        override suspend fun exportReport(
            fileName: String,
            content: String,
            mimeType: String
        ): String? = "/path/to/$fileName"
    }

    private val fakePermissionManager = object : NotificationPermissionManager {
        override fun isPermissionGranted(): Boolean = true

        override fun isChannelBlocked(channelId: String): Boolean = false

        override fun openSystemNotificationSettings() {}

        override fun openChannelNotificationSettings(channelId: String) {}
    }

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)

        playerSettings = FakePlayerSettingsRepository()
        authRepository = FakeAuthRepository()
        driveSyncRepository = FakeDriveSyncRepository()
        diagnosticsRepository = FakeNetworkDiagnosticsRepository()
        themeDelegate = FakeThemeSettingsDelegate()
        clipboardService = FakeClipboardService()
        notificationSettings = FakeNotificationSettingsRepository()
        animeRepository = FakeAnimeRepository()

        val storeDeps =
            SettingsStoreFactoryDependencies(
                storeFactory = DefaultStoreFactory(),
                playerSettingsManager = playerSettings,
                authManager = authRepository,
                googleDriveManager = driveSyncRepository,
                networkDiagnosticsManager = diagnosticsRepository,
                appDispatchers = testAppDispatchers,
            )
        storeFactory = SettingsStoreFactory(deps = storeDeps)

        depsFactory =
            SettingsComponentDepsFactory(
                core =
                    SettingsCoreDeps(
                        playerSettingsRepository = playerSettings,
                        themeManager = themeDelegate,
                        googleDriveManager = driveSyncRepository,
                        systemStatusManager = SystemStatusManager(),
                        appDispatchers = testAppDispatchers,
                    ),
                diagnostics =
                    SettingsDiagnosticDeps(
                        diagnosticSuiteRunner = fakeDiagnosticRunner,
                        reportExportRepository = fakeReportExporter,
                        animeRepository = animeRepository,
                        clipboardService = clipboardService,
                    ),
                notifications =
                    SettingsNotificationDeps(
                        notificationSettingsRepository = notificationSettings,
                        notificationPermissionManager = fakePermissionManager,
                    ),
                providers =
                    SettingsProviderDeps(
                        providerRegistry = FakeProviderRegistry(),
                        providerLoader =
                            com.ineedmypills.zenith.domain.testing
                                .FakeProviderLoader(),
                        extensionRepoRepository =
                            com.ineedmypills.zenith.domain.testing
                                .FakeExtensionRepoRepository(),
                        providerCatalogRepository =
                            com.ineedmypills.zenith.domain.testing
                                .FakeProviderCatalogRepository(),
                        providerSettingsRepository =
                            com.ineedmypills.zenith.domain.testing
                                .FakeProviderSettingsRepository(),
                    ),
            )
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun models_reactivelyBindsToSettingsStore() =
        runTest(testDispatcher) {
            val lifecycle = LifecycleRegistry()
            val context = DefaultComponentContext(lifecycle)
            lifecycle.resume()

            val component =
                DefaultSettingsComponent(
                    componentContext = context,
                    storeFactory = storeFactory,
                    deps = depsFactory,
                )

            testDispatcher.scheduler.advanceUntilIdle()

            val state = component.models.value
            assertFalse(state.isGoogleLoggedIn)
            assertEquals(0, state.providerStatuses.size)

            component.onIntent(SettingsStore.Intent.CheckProviderStatus("ProviderA", "https://example.com"))
            testDispatcher.scheduler.advanceUntilIdle()

            assertEquals(1, component.models.value.providerStatuses.size)

            lifecycle.destroy()
        }

    @Test
    fun copyToClipboard_invokesClipboardService() =
        runTest(testDispatcher) {
            val lifecycle = LifecycleRegistry()
            val context = DefaultComponentContext(lifecycle)
            lifecycle.resume()

            val component =
                DefaultSettingsComponent(
                    componentContext = context,
                    storeFactory = storeFactory,
                    deps = depsFactory,
                )

            component.copyToClipboard("Test export text", "TestLabel")

            assertEquals("Test export text", clipboardService.lastCopiedText)
            assertEquals("TestLabel", clipboardService.lastCopiedLabel)

            lifecycle.destroy()
        }

    @Test
    fun dependencies_areDirectlyExposed() =
        runTest(testDispatcher) {
            val lifecycle = LifecycleRegistry()
            val context = DefaultComponentContext(lifecycle)
            lifecycle.resume()

            val component =
                DefaultSettingsComponent(
                    componentContext = context,
                    storeFactory = storeFactory,
                    deps = depsFactory,
                )

            assertEquals(playerSettings, component.playerSettingsManager)
            assertEquals(themeDelegate, component.themeManager)
            assertEquals(driveSyncRepository, component.googleDriveManager)
            assertEquals(clipboardService, component.clipboardService)
            assertEquals(notificationSettings, component.notificationSettingsRepository)

            lifecycle.destroy()
        }

    @Test
    fun childStack_navigatesToSection_andPopsOnBack() =
        runTest(testDispatcher) {
            val lifecycle = LifecycleRegistry()
            val context = DefaultComponentContext(lifecycle)
            lifecycle.resume()

            val component =
                DefaultSettingsComponent(
                    componentContext = context,
                    storeFactory = storeFactory,
                    deps = depsFactory,
                )

            assertEquals(SettingsComponent.Child.Main, component.childStack.value.active.instance)
            assertEquals(0, component.childStack.value.backStack.size)

            component.onSelectSection(com.ineedmypills.zenith.feature.settings.ui.SettingsSection.PLAYER)
            assertEquals(
                SettingsComponent.Child.Section(com.ineedmypills.zenith.feature.settings.ui.SettingsSection.PLAYER),
                component.childStack.value.active.instance,
            )
            assertEquals(1, component.childStack.value.backStack.size)

            component.onBack()
            assertEquals(SettingsComponent.Child.Main, component.childStack.value.active.instance)
            assertEquals(0, component.childStack.value.backStack.size)

            lifecycle.destroy()
        }

    @Test
    fun diagnosticReport_buildsSanitizedMarkdown_andExportsToStorage() =
        runTest(testDispatcher) {
            val lifecycle = LifecycleRegistry()
            val context = DefaultComponentContext(lifecycle)
            lifecycle.resume()

            val component =
                DefaultSettingsComponent(
                    componentContext = context,
                    storeFactory = storeFactory,
                    deps = depsFactory,
                )

            val report = component.buildSessionDiagnosticReport()
            kotlin.test.assertTrue(report.contains("# Zenith Diagnostic Report"))
            kotlin.test.assertTrue(report.contains(AppBuildInfo.DISPLAY_VERSION))

            val exportedPath = component.exportSessionDiagnosticReport()
            kotlin.test.assertTrue(exportedPath != null && exportedPath.contains("zenith-session-report-"))

            lifecycle.destroy()
        }
}
