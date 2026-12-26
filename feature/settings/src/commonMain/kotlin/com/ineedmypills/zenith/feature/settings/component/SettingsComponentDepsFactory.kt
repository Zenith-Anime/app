package com.ineedmypills.zenith.feature.settings.component

import com.ineedmypills.zenith.domain.model.ThemeSettingsDelegate
import com.ineedmypills.zenith.domain.repository.AnimeRepository
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.DiagnosticSuiteRunner
import com.ineedmypills.zenith.domain.repository.DriveSyncRepository
import com.ineedmypills.zenith.domain.repository.ExtensionRepoRepository
import com.ineedmypills.zenith.domain.repository.NotificationSettingsRepository
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.domain.repository.ProviderCatalogRepository
import com.ineedmypills.zenith.domain.repository.ProviderLoader
import com.ineedmypills.zenith.domain.repository.ProviderRegistry
import com.ineedmypills.zenith.domain.repository.ProviderSettingsRepository
import com.ineedmypills.zenith.domain.repository.ReportExportRepository
import com.ineedmypills.zenith.domain.service.ClipboardService
import com.ineedmypills.zenith.ui.permission.NotificationPermissionManager
import com.ineedmypills.zenith.ui.system.SystemStatusManager
import me.tatarka.inject.annotations.Inject

/** Core settings, theme, sync, system status, and dispatcher dependencies. */
public class SettingsCoreDeps
    @Inject
    constructor(
        public val playerSettingsRepository: PlayerSettingsRepository,
        public val themeManager: ThemeSettingsDelegate,
        public val googleDriveManager: DriveSyncRepository,
        public val systemStatusManager: SystemStatusManager,
        public val appDispatchers: AppDispatchers,
    )

/** Diagnostic, export, metadata, and clipboard dependencies for settings. */
public class SettingsDiagnosticDeps
    @Inject
    constructor(
        public val diagnosticSuiteRunner: DiagnosticSuiteRunner,
        public val reportExportRepository: ReportExportRepository,
        public val animeRepository: AnimeRepository,
        public val clipboardService: ClipboardService,
    )

/** Notification preferences and permission dependencies for settings. */
public class SettingsNotificationDeps
    @Inject
    constructor(
        public val notificationSettingsRepository: NotificationSettingsRepository,
        public val notificationPermissionManager: NotificationPermissionManager,
    )

/** Provider registry, plugin loader, catalog, and repository dependencies for settings. */
public class SettingsProviderDeps
    @Inject
    constructor(
        public val providerRegistry: ProviderRegistry,
        public val providerLoader: ProviderLoader,
        public val extensionRepoRepository: ExtensionRepoRepository,
        public val providerCatalogRepository: ProviderCatalogRepository,
        public val providerSettingsRepository: ProviderSettingsRepository,
    )

/**
 * Dependencies specifically for settings feature components.
 */
public class SettingsComponentDepsFactory
    @Inject
    constructor(
        public val core: SettingsCoreDeps,
        public val diagnostics: SettingsDiagnosticDeps,
        public val notifications: SettingsNotificationDeps,
        public val providers: SettingsProviderDeps,
    ) {
        public val playerSettingsRepository: PlayerSettingsRepository get() = core.playerSettingsRepository
        public val themeManager: ThemeSettingsDelegate get() = core.themeManager
        public val googleDriveManager: DriveSyncRepository get() = core.googleDriveManager
        public val systemStatusManager: SystemStatusManager get() = core.systemStatusManager
        public val appDispatchers: AppDispatchers get() = core.appDispatchers

        public val diagnosticSuiteRunner: DiagnosticSuiteRunner get() = diagnostics.diagnosticSuiteRunner
        public val reportExportRepository: ReportExportRepository get() = diagnostics.reportExportRepository
        public val animeRepository: AnimeRepository get() = diagnostics.animeRepository
        public val clipboardService: ClipboardService get() = diagnostics.clipboardService

        public val notificationSettingsRepository: NotificationSettingsRepository
            get() = notifications.notificationSettingsRepository
        public val notificationPermissionManager: NotificationPermissionManager
            get() = notifications.notificationPermissionManager

        public val providerRegistry: ProviderRegistry get() = providers.providerRegistry
        public val providerLoader: ProviderLoader get() = providers.providerLoader
        public val extensionRepoRepository: ExtensionRepoRepository get() = providers.extensionRepoRepository
        public val providerCatalogRepository: ProviderCatalogRepository get() = providers.providerCatalogRepository
        public val providerSettingsRepository: ProviderSettingsRepository get() = providers.providerSettingsRepository
    }
