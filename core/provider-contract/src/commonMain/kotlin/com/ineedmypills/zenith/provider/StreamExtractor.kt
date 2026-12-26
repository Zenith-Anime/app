package com.ineedmypills.zenith.provider

import com.ineedmypills.zenith.provider.context.ProviderContext
import com.ineedmypills.zenith.provider.model.ProviderMediaStream
import com.ineedmypills.zenith.provider.model.ProviderResult

public interface StreamExtractor {
    public val name: String

    public suspend fun canExtract(url: String): ProviderResult<Boolean>

    public suspend fun extract(
        url: String,
        referer: String? = null,
        context: ProviderContext? = null,
    ): ProviderResult<List<ProviderMediaStream>>
}

public interface StreamExtractorProvider {
    public fun streamExtractors(): List<StreamExtractor>
}
