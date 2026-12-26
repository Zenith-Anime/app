package com.ineedmypills.zenith.data.diagnostics

import com.ineedmypills.zenith.data.context.DefaultProviderContext
import com.ineedmypills.zenith.domain.model.DiagnosticCategory
import com.ineedmypills.zenith.domain.model.DiagnosticItemResult
import com.ineedmypills.zenith.domain.model.PlaybackStatus
import com.ineedmypills.zenith.domain.repository.ProviderRegistry
import com.ineedmypills.zenith.domain.repository.ProviderSettingsRepository
import com.ineedmypills.zenith.provider.model.ProviderTestResult
import io.ktor.client.HttpClient
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.TimeSource

public class DiagnosticProvidersProber(
    private val providerRegistry: ProviderRegistry,
    private val httpClient: HttpClient,
    private val settingsRepository: ProviderSettingsRepository,
) {
    public suspend fun probeAllProviders(output: MutableList<DiagnosticItemResult>) {
        providerRegistry.providers.value.forEach { provider ->
            output.add(probeSingleProvider(provider))
        }
    }

    private suspend fun probeSingleProvider(
        provider: com.ineedmypills.zenith.provider.ZenithProvider,
    ): DiagnosticItemResult {
        val context = DefaultProviderContext(provider.manifest.id, httpClient, settingsRepository)
        val mark = TimeSource.Monotonic.markNow()
        val testResult =
            withTimeoutOrNull(5000L) {
                try {
                    provider.test(context)
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (ignored: Exception) {
                    ProviderTestResult.Failure(ignored.message ?: "Unknown error")
                }
            } ?: ProviderTestResult.Failure("Timeout (>5000ms)")

        val elapsedMs = mark.elapsedNow().inWholeMilliseconds
        val actualLatency =
            if (testResult is ProviderTestResult.Success && testResult.latencyMs > 0) {
                testResult.latencyMs
            } else {
                elapsedMs
            }

        return DiagnosticItemResult(
            id = "provider_${provider.manifest.id.value}",
            name = "${provider.manifest.name} (v${provider.manifest.version})",
            category = DiagnosticCategory.PROVIDERS,
            playbackStatus =
                if (testResult is ProviderTestResult.Success) {
                    PlaybackStatus.PLAYING
                } else {
                    PlaybackStatus.FAILED_HTTP_ERROR
                },
            latencyMs = actualLatency,
            endpointOrUrl = provider.manifest.homepage ?: provider.manifest.id.value,
            details =
                when (testResult) {
                    is ProviderTestResult.Success -> testResult.message
                    is ProviderTestResult.Failure -> testResult.error
                },
            errorExplanation = if (testResult is ProviderTestResult.Failure) testResult.message else null,
        )
    }
}
