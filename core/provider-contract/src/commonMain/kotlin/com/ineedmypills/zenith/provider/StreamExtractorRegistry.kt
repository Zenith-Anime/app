package com.ineedmypills.zenith.provider

import com.ineedmypills.zenith.provider.context.ProviderContext
import com.ineedmypills.zenith.provider.model.ProviderMediaStream
import com.ineedmypills.zenith.provider.model.ProviderResult
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

public interface StreamExtractorRegistry {
    public suspend fun extractors(): List<StreamExtractor>

    public suspend fun register(extractor: StreamExtractor)

    public suspend fun registerAll(extractors: Collection<StreamExtractor>)

    public suspend fun extract(
        url: String,
        referer: String? = null,
        context: ProviderContext? = null,
    ): ProviderResult<List<ProviderMediaStream>>

    public suspend fun extract(
        url: String,
        referer: String? = null,
        context: ProviderContext? = null,
        extractorName: String?,
    ): ProviderResult<List<ProviderMediaStream>> = extract(url, referer, context)
}

public class DefaultStreamExtractorRegistry(initialExtractors: Collection<StreamExtractor> = emptyList(),) :
    StreamExtractorRegistry {
    private val mutex = Mutex()
    private val extractorsList = initialExtractors.toMutableList()

    override suspend fun extractors(): List<StreamExtractor> = mutex.withLock { extractorsList.toList() }

    override suspend fun register(extractor: StreamExtractor) {
        mutex.withLock {
            extractorsList.add(extractor)
        }
    }

    override suspend fun registerAll(extractors: Collection<StreamExtractor>) {
        mutex.withLock {
            extractorsList.addAll(extractors)
        }
    }

    override suspend fun extract(
        url: String,
        referer: String?,
        context: ProviderContext?,
    ): ProviderResult<List<ProviderMediaStream>> = extract(url, referer, context, extractorName = null)

    override suspend fun extract(
        url: String,
        referer: String?,
        context: ProviderContext?,
        extractorName: String?,
    ): ProviderResult<List<ProviderMediaStream>> {
        val currentExtractors = mutex.withLock { extractorsList.toList() }
        val ordered =
            if (extractorName.isNullOrBlank()) {
                currentExtractors
            } else {
                val (preferred, rest) = currentExtractors.partition {
                    it.name.equals(extractorName, ignoreCase = true)
                }
                preferred + rest
            }
        var firstFailure: ProviderResult.Failure? = null
        for (extractor in ordered) {
            when (val attempt = tryExtractWith(extractor, url, referer, context)) {
                is ProviderResult.Success -> if (attempt.data.isNotEmpty()) return attempt
                is ProviderResult.Failure -> if (firstFailure == null) firstFailure = attempt
                null -> continue
            }
        }
        return firstFailure ?: ProviderResult.Failure("No matching extractor found for $url")
    }

    private suspend fun tryExtractWith(
        extractor: StreamExtractor,
        url: String,
        referer: String?,
        context: ProviderContext?,
    ): ProviderResult<List<ProviderMediaStream>>? =
        when (val match = extractor.canExtract(url)) {
            is ProviderResult.Success -> if (match.data) extractor.extract(url, referer, context) else null
            is ProviderResult.Failure -> match
        }
}
