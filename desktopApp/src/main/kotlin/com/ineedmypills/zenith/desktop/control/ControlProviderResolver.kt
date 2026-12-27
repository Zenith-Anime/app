package com.ineedmypills.zenith.desktop.control

import com.ineedmypills.zenith.domain.repository.ProviderRegistry
import com.ineedmypills.zenith.provider.BalancerProvider
import com.ineedmypills.zenith.provider.CatalogProvider
import com.ineedmypills.zenith.provider.ImportProvider
import com.ineedmypills.zenith.provider.MediaSourceProvider
import com.ineedmypills.zenith.provider.PosterSourceProvider
import com.ineedmypills.zenith.provider.SkipTimingsProvider
import com.ineedmypills.zenith.provider.StreamExtractorProvider
import com.ineedmypills.zenith.provider.SubtitleSourceProvider
import com.ineedmypills.zenith.provider.TorrentSourceProvider
import com.ineedmypills.zenith.provider.ZenithProvider
import com.ineedmypills.zenith.provider.model.MediaId
import com.ineedmypills.zenith.provider.model.MediaRef
import com.ineedmypills.zenith.provider.model.ProviderCapability
import com.ineedmypills.zenith.provider.model.ProviderId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

internal class ControlProviderResolver(private val providerRegistry: ProviderRegistry,) {
    suspend fun resolve(params: JsonObject): JsonObject {
        val providerIdStr = requireNotNull(params["providerId"]?.jsonPrimitive?.content) { "Missing 'providerId'" }
        val id = ProviderId(providerIdStr)
        val rawProvider = requireNotNull(providerRegistry.getProvider(id)) {
            "Media provider '$providerIdStr' not registered"
        }

        val animeId = params["animeId"]?.jsonPrimitive?.intOrNull ?: 54856
        val title = params["title"]?.jsonPrimitive?.content ?: params["query"]?.jsonPrimitive?.content ?: "Horimiya"
        val mediaRef = MediaRef(MediaId(animeId.toString()), title = title)

        val supportedCapabilities = getSupportedCapabilities(rawProvider, id)
        val requestedCapStr = params["capability"]?.jsonPrimitive?.content?.trim()

        val ctx = ProviderResolveContext(
            rawProvider = rawProvider,
            id = id,
            providerIdStr = providerIdStr,
            animeId = animeId,
            mediaRef = mediaRef,
            title = title,
        )
        return if (requestedCapStr != null) {
            resolveExplicitCapability(requestedCapStr, ctx, supportedCapabilities)
        } else {
            resolveAllCapabilities(ctx, supportedCapabilities)
        }
    }

    private data class ProviderResolveContext(
        val rawProvider: ZenithProvider,
        val id: ProviderId,
        val providerIdStr: String,
        val animeId: Int,
        val mediaRef: MediaRef,
        val title: String,
    )

    private suspend fun resolveExplicitCapability(
        requestedCapStr: String,
        ctx: ProviderResolveContext,
        supportedCapabilities: List<ProviderCapability>,
    ): JsonObject {
        val targetCap = ProviderCapability.entries.firstOrNull { capability ->
            capability.name.equals(requestedCapStr, ignoreCase = true) ||
                capability.name.replace("_", "").equals(requestedCapStr.replace("_", ""), ignoreCase = true)
        }
        if (targetCap == null || targetCap !in supportedCapabilities) {
            return buildJsonObject {
                put("providerId", JsonPrimitive(ctx.providerIdStr))
                put("type", JsonPrimitive(requestedCapStr))
                put("status", JsonPrimitive("failure"))
                put("error", JsonPrimitive("Capability '$requestedCapStr' not supported by provider '${ctx.providerIdStr}'"))
            }
        }
        return resolveCapability(targetCap, ctx)
            ?: buildJsonObject {
                put("providerId", JsonPrimitive(ctx.providerIdStr))
                put("type", JsonPrimitive(targetCap.name))
                put("status", JsonPrimitive("failure"))
                put("error", JsonPrimitive("Provider does not implement $targetCap interface"))
            }
    }

    private suspend fun resolveAllCapabilities(
        ctx: ProviderResolveContext,
        supportedCapabilities: List<ProviderCapability>,
    ): JsonObject {
        val results = coroutineScope {
            supportedCapabilities
                .map { cap ->
                    async {
                        resolveCapability(cap, ctx)?.let { cap.name to it }
                    }
                }.awaitAll()
                .filterNotNull()
                .toMap()
        }

        if (results.isEmpty()) {
            return buildJsonObject {
                put("providerId", JsonPrimitive(ctx.providerIdStr))
                put("type", JsonPrimitive("GENERIC"))
                put("status", JsonPrimitive("success"))
            }
        }

        if (results.size == 1) {
            return results.values.first()
        }

        val allSuccess = results.values.all { it["status"]?.jsonPrimitive?.content == "success" }
        return buildJsonObject {
            put("providerId", JsonPrimitive(ctx.providerIdStr))
            put("type", JsonPrimitive("MULTI"))
            put("status", JsonPrimitive(if (allSuccess) "success" else "failure"))
            put("capabilities", buildJsonArray { results.values.forEach { add(it) } })
            put("results", buildJsonObject { results.forEach { (name, obj) -> put(name, obj) } })
        }
    }

    private fun getSupportedCapabilities(
        rawProvider: ZenithProvider,
        id: ProviderId,
    ): List<ProviderCapability> {
        val declared = rawProvider.manifest.capabilities.toList()
        if (declared.isNotEmpty()) return declared
        return listOfNotNull(
            ProviderCapability.MEDIA_SOURCE.takeIf {
                rawProvider is MediaSourceProvider || providerRegistry.getMediaProvider(id) != null
            },
            ProviderCapability.TORRENT_SOURCE.takeIf {
                rawProvider is TorrentSourceProvider || providerRegistry.getTorrentProvider(id) != null
            },
            ProviderCapability.CATALOG.takeIf {
                rawProvider is CatalogProvider ||
                providerRegistry.getCatalogProvider(id) != null
            },
            ProviderCapability.SKIP_TIMINGS.takeIf {
                rawProvider is SkipTimingsProvider || providerRegistry.getSkipProvider(id) != null
            },
            ProviderCapability.SUBTITLES.takeIf {
                rawProvider is SubtitleSourceProvider || providerRegistry.getSubtitleProvider(id) != null
            },
            ProviderCapability.POSTER_SOURCE.takeIf {
                rawProvider is PosterSourceProvider || providerRegistry.getPosterProvider(id) != null
            },
            ProviderCapability.IMPORT.takeIf { rawProvider is ImportProvider },
            ProviderCapability.BALANCER.takeIf { rawProvider is BalancerProvider },
            ProviderCapability.STREAM_EXTRACTOR.takeIf { rawProvider is StreamExtractorProvider },
        )
    }

    private suspend fun resolveCapability(
        capability: ProviderCapability,
        ctx: ProviderResolveContext,
    ): JsonObject? =
        try {
            dispatchCapability(capability, ctx)
        } catch (e: CancellationException) {
            throw e
        } catch (expectedException: Exception) {
            buildJsonObject {
                put("providerId", JsonPrimitive(ctx.providerIdStr))
                put("type", JsonPrimitive(capability.name))
                put("status", JsonPrimitive("failure"))
                put("error", JsonPrimitive(expectedException.message ?: "Capability resolution failed"))
            }
        }

    private suspend fun dispatchCapability(
        capability: ProviderCapability,
        ctx: ProviderResolveContext,
    ): JsonObject? =
        when (capability) {
            ProviderCapability.MEDIA_SOURCE ->
                (providerRegistry.getMediaProvider(ctx.id) ?: ctx.rawProvider as? MediaSourceProvider)
                    ?.let { ControlCapabilityResolvers.resolveMedia(it, ctx.providerIdStr, ctx.animeId, ctx.mediaRef) }

            ProviderCapability.TORRENT_SOURCE ->
                (providerRegistry.getTorrentProvider(ctx.id) ?: ctx.rawProvider as? TorrentSourceProvider)
                    ?.let { ControlCapabilityResolvers.resolveTorrent(it, ctx.providerIdStr, ctx.mediaRef) }

            ProviderCapability.CATALOG ->
                (providerRegistry.getCatalogProvider(ctx.id) ?: ctx.rawProvider as? CatalogProvider)
                    ?.let { ControlCapabilityResolvers.resolveCatalog(it, ctx.providerIdStr, ctx.title) }

            ProviderCapability.SKIP_TIMINGS ->
                (providerRegistry.getSkipProvider(ctx.id) ?: ctx.rawProvider as? SkipTimingsProvider)
                    ?.let { ControlCapabilityResolvers.resolveSkip(it, ctx.providerIdStr, ctx.mediaRef) }

            ProviderCapability.SUBTITLES ->
                (providerRegistry.getSubtitleProvider(ctx.id) ?: ctx.rawProvider as? SubtitleSourceProvider)
                    ?.let { ControlCapabilityResolvers.resolveSubtitle(it, ctx.providerIdStr, ctx.title) }

            ProviderCapability.POSTER_SOURCE ->
                (providerRegistry.getPosterProvider(ctx.id) ?: ctx.rawProvider as? PosterSourceProvider)
                    ?.let { ControlCapabilityResolvers.resolvePoster(it, ctx.providerIdStr, ctx.mediaRef) }

            ProviderCapability.IMPORT ->
                (ctx.rawProvider as? ImportProvider)?.let { importProvider ->
                    buildJsonObject {
                        put("providerId", JsonPrimitive(ctx.providerIdStr))
                        put("type", JsonPrimitive("IMPORT"))
                        put("status", JsonPrimitive("success"))
                        put("supportedExtensionsCount", JsonPrimitive(importProvider.supportedExtensions.size))
                    }
                }

            ProviderCapability.BALANCER ->
                (ctx.rawProvider as? BalancerProvider)?.let {
                    ControlCapabilityResolvers.resolveBalancer(it, ctx.providerIdStr)
                }

            ProviderCapability.STREAM_EXTRACTOR ->
                (ctx.rawProvider as? StreamExtractorProvider)?.let {
                    ControlCapabilityResolvers.resolveStreamExtractor(it, ctx.providerIdStr)
                }

            ProviderCapability.CATALOG_ENTITIES,
            ProviderCapability.TRACKER,
            ProviderCapability.UNKNOWN -> null
        }
}
