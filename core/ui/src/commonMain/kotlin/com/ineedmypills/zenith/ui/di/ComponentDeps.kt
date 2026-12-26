package com.ineedmypills.zenith.ui.di

import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.ui.system.SystemStatusManager
import me.tatarka.inject.annotations.Inject

/**
 * Common UI and infrastructure dependencies shared by Decompose components.
 */
public class ComponentDeps
    @Inject
    constructor(
        /** Repository for accessing player and application settings. */
        public val playerSettingsRepository: PlayerSettingsRepository,
        /** Manager for checking system and network status. */
        public val systemStatusManager: SystemStatusManager,
        /** Application Coroutine dispatchers. */
        public val appDispatchers: AppDispatchers,
    )
