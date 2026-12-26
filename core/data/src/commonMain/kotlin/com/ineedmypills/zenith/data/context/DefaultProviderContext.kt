package com.ineedmypills.zenith.data.context

import com.ineedmypills.zenith.data.network.HostFilterPlugin
import com.ineedmypills.zenith.data.network.ProviderResilienceConfig
import com.ineedmypills.zenith.data.network.ProviderResiliencePlugin
import com.ineedmypills.zenith.domain.repository.MirrorRepository
import com.ineedmypills.zenith.domain.repository.ProviderSettingsRepository
import com.ineedmypills.zenith.provider.StreamExtractorRegistry
import com.ineedmypills.zenith.provider.context.ProviderContext
import com.ineedmypills.zenith.provider.model.ProviderId
import com.ineedmypills.zenith.provider.model.ProviderMediaStream
import com.ineedmypills.zenith.provider.model.ProviderResult
import io.ktor.client.HttpClient

public class DefaultProviderContext(
    private val providerId: ProviderId,
    rawHttpClient: HttpClient,
    private val settingsRepository: ProviderSettingsRepository,
    private val mirrorRepository: MirrorRepository? = null,
    private val streamExtractorRegistry: StreamExtractorRegistry? = null,
    allowedHosts: List<String> = emptyList(),
    resilienceConfig: (ProviderResilienceConfig.() -> Unit)? = null,
) : ProviderContext {
    override val httpClient: HttpClient =
        rawHttpClient.config {
            install(HostFilterPlugin) {
                this.providerId = this@DefaultProviderContext.providerId
                this.allowedHosts = allowedHosts
            }
            install(ProviderResiliencePlugin) {
                this.providerId = this@DefaultProviderContext.providerId
                resilienceConfig?.invoke(this)
            }
        }

    override fun getSetting(key: String): String? = settingsRepository.getSetting(providerId, key)

    override fun setSetting(
        key: String,
        value: String?,
    ) {
        settingsRepository.setSetting(providerId, key, value)
    }

    override suspend fun getEffectiveMirror(): String = mirrorRepository?.getEffectiveMirror(providerId.value).orEmpty()

    override suspend fun resolveStream(
        url: String,
        referer: String?,
    ): ProviderResult<List<ProviderMediaStream>> =
        streamExtractorRegistry?.extract(url, referer, this)
            ?: super.resolveStream(url, referer)

    override suspend fun resolveStream(
        url: String,
        referer: String?,
        extractorName: String?,
    ): ProviderResult<List<ProviderMediaStream>> =
        streamExtractorRegistry?.extract(url, referer, this, extractorName)
            ?: super.resolveStream(url, referer, extractorName)
}
