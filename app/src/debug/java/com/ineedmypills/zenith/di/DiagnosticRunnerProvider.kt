package com.ineedmypills.zenith.di

import android.content.Context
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
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.DiagnosticSuiteRunner
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.domain.repository.ProviderRegistry
import com.ineedmypills.zenith.domain.usecase.player.ResolveEpisodeUrlUseCase
import io.ktor.client.HttpClient
import okio.Path.Companion.toPath

public fun createDiagnosticSuiteRunner(
    client: HttpClient,
    playerSettings: PlayerSettingsRepository,
    appDispatchers: AppDispatchers,
    resolveEpisodeUrlUseCase: ResolveEpisodeUrlUseCase,
    context: Context,
    providerRegistry: ProviderRegistry,
): DiagnosticSuiteRunner {
    val prober = HeadlessMediaProbeEngine(client)
    val metadataProber = DiagnosticMetadataProber(providerRegistry, playerSettings)
    val postersProber = DiagnosticPostersProber(client, providerRegistry, playerSettings)
    val timecodesProber = DiagnosticTimecodesProber(providerRegistry)
    val subtitlesProber = DiagnosticSubtitlesProber(null)
    val torrentsProber = DiagnosticTorrentsProber(playerSettings, null)
    val sourcesProber = DiagnosticSourcesProber(resolveEpisodeUrlUseCase, prober)
    val shaderLibrary =
        com.ineedmypills.zenith.feature.player.player.mpv.MpvShaderLibrary(
            targetDir = context.filesDir.absolutePath.toPath() / "shaders",
            sourceProvider = { fileName ->
                runCatching {
                    context.assets
                        .open("shaders/$fileName")
                        .bufferedReader()
                        .use { it.readText() }
                }.getOrNull()
            },
            isMobile = true,
        )
    val shaderProber =
        com.ineedmypills.zenith.feature.player.diagnostics.DefaultShaderDiagnosticsProber(
            shaderMapProvider = { shaderLibrary.getShaderMap() },
            appliedShaderProvider = { name, strength -> shaderLibrary.resolve(name, strength) },
            isMobilePlatform = true,
        )
    val playerProber = DiagnosticPlayerProber(playerSettings, shaderProber)

    return DefaultDiagnosticSuiteRunner(
        probers = DiagnosticProbers(
            metadata = metadataProber,
            posters = postersProber,
            timecodes = timecodesProber,
            subtitles = subtitlesProber,
            torrents = torrentsProber,
            sources = sourcesProber,
            player = playerProber,
        ),
        resolveEpisodeUrlUseCase = resolveEpisodeUrlUseCase,
        headlessMediaProbeEngine = prober,
        appDispatchers = appDispatchers,
    )
}
