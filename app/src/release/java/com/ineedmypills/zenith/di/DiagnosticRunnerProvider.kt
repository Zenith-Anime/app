package com.ineedmypills.zenith.di

import android.content.Context
import com.ineedmypills.zenith.data.diagnostics.NoOpDiagnosticSuiteRunner
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.DiagnosticSuiteRunner
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.domain.repository.ProviderRegistry
import com.ineedmypills.zenith.domain.usecase.player.ResolveEpisodeUrlUseCase
import io.ktor.client.HttpClient

public fun createDiagnosticSuiteRunner(
    client: HttpClient,
    playerSettings: PlayerSettingsRepository,
    appDispatchers: AppDispatchers,
    resolveEpisodeUrlUseCase: ResolveEpisodeUrlUseCase,
    context: Context,
    providerRegistry: ProviderRegistry,
): DiagnosticSuiteRunner = NoOpDiagnosticSuiteRunner()
