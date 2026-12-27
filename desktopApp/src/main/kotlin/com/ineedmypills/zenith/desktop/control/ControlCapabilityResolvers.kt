package com.ineedmypills.zenith.desktop.control

import com.ineedmypills.zenith.provider.BalancerProvider
import com.ineedmypills.zenith.provider.CatalogProvider
import com.ineedmypills.zenith.provider.MediaSourceProvider
import com.ineedmypills.zenith.provider.PosterSourceProvider
import com.ineedmypills.zenith.provider.SkipTimingsProvider
import com.ineedmypills.zenith.provider.StreamExtractorProvider
import com.ineedmypills.zenith.provider.SubtitleSourceProvider
import com.ineedmypills.zenith.provider.TorrentSourceProvider
import com.ineedmypills.zenith.provider.model.MediaRef
import com.ineedmypills.zenith.provider.model.ProviderResult
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject

internal object ControlCapabilityResolvers {
    suspend fun resolveMedia(
        provider: MediaSourceProvider,
        idStr: String,
        animeId: Int,
        ref: MediaRef,
    ): JsonObject =
        buildJsonObject {
            put("providerId", JsonPrimitive(idStr))
            put("type", JsonPrimitive("MEDIA_SOURCE"))
            put("animeId", JsonPrimitive(animeId))
            when (val res = provider.getSources(ref)) {
                is ProviderResult.Success -> {
                    put("status", JsonPrimitive("success"))
                    put("sourcesCount", JsonPrimitive(res.data.size))
                }

                is ProviderResult.Failure -> {
                    put("status", JsonPrimitive("failure"))
                    put("error", JsonPrimitive(res.message))
                }
            }
        }

    suspend fun resolveTorrent(
        provider: TorrentSourceProvider,
        idStr: String,
        ref: MediaRef,
    ): JsonObject =
        buildJsonObject {
            put("providerId", JsonPrimitive(idStr))
            put("type", JsonPrimitive("TORRENT_SOURCE"))
            when (val res = provider.search(ref)) {
                is ProviderResult.Success -> {
                    put("status", JsonPrimitive("success"))
                    put("count", JsonPrimitive(res.data.size))
                }

                is ProviderResult.Failure -> {
                    put("status", JsonPrimitive("failure"))
                    put("error", JsonPrimitive(res.message))
                }
            }
        }

    suspend fun resolveCatalog(
        provider: CatalogProvider,
        idStr: String,
        title: String,
    ): JsonObject =
        buildJsonObject {
            put("providerId", JsonPrimitive(idStr))
            put("type", JsonPrimitive("CATALOG"))
            when (val res = provider.search(title, 1, 10, emptyMap())) {
                is ProviderResult.Success -> {
                    put("status", JsonPrimitive("success"))
                    put("count", JsonPrimitive(res.data.items.size))
                }

                is ProviderResult.Failure -> {
                    put("status", JsonPrimitive("failure"))
                    put("error", JsonPrimitive(res.message))
                }
            }
        }

    suspend fun resolveSkip(
        provider: SkipTimingsProvider,
        idStr: String,
        ref: MediaRef,
    ): JsonObject =
        buildJsonObject {
            put("providerId", JsonPrimitive(idStr))
            put("type", JsonPrimitive("SKIP_TIMINGS"))
            when (val res = provider.getSkipTimes(ref, 1, 1420.0, null)) {
                is ProviderResult.Success -> {
                    put("status", JsonPrimitive("success"))
                    put("count", JsonPrimitive(res.data.size))
                }

                is ProviderResult.Failure -> {
                    put("status", JsonPrimitive("failure"))
                    put("error", JsonPrimitive(res.message))
                }
            }
        }

    suspend fun resolveSubtitle(
        provider: SubtitleSourceProvider,
        idStr: String,
        title: String,
    ): JsonObject =
        buildJsonObject {
            put("providerId", JsonPrimitive(idStr))
            put("type", JsonPrimitive("SUBTITLES"))
            when (val res = provider.searchSubtitles(title, "ru,en", 1, 1)) {
                is ProviderResult.Success -> {
                    put("status", JsonPrimitive("success"))
                    put("count", JsonPrimitive(res.data.size))
                }

                is ProviderResult.Failure -> {
                    put("status", JsonPrimitive("failure"))
                    put("error", JsonPrimitive(res.message))
                }
            }
        }

    suspend fun resolvePoster(
        provider: PosterSourceProvider,
        idStr: String,
        ref: MediaRef,
    ): JsonObject =
        buildJsonObject {
            put("providerId", JsonPrimitive(idStr))
            put("type", JsonPrimitive("POSTER_SOURCE"))
            when (val res = provider.getPoster(ref)) {
                is ProviderResult.Success -> {
                    put("status", JsonPrimitive("success"))
                    put("hasPoster", JsonPrimitive(res.data != null))
                }

                is ProviderResult.Failure -> {
                    put("status", JsonPrimitive("failure"))
                    put("error", JsonPrimitive(res.message))
                }
            }
        }

    suspend fun resolveBalancer(
        provider: BalancerProvider,
        idStr: String,
    ): JsonObject =
        buildJsonObject {
            val sample = listOf("AniLibria", "Studio Band", "SHIZA Project")
            put("providerId", JsonPrimitive(idStr))
            put("type", JsonPrimitive("BALANCER"))
            when (val res = provider.resolveTranslations(sample)) {
                is ProviderResult.Success -> {
                    put("status", JsonPrimitive("success"))
                    put("count", JsonPrimitive(res.data.size))
                }

                is ProviderResult.Failure -> {
                    put("status", JsonPrimitive("failure"))
                    put("error", JsonPrimitive(res.message))
                }
            }
        }

    fun resolveStreamExtractor(
        provider: StreamExtractorProvider,
        idStr: String,
    ): JsonObject =
        buildJsonObject {
            val extractors = provider.streamExtractors()
            put("providerId", JsonPrimitive(idStr))
            put("type", JsonPrimitive("STREAM_EXTRACTOR"))
            put("status", JsonPrimitive(if (extractors.isNotEmpty()) "success" else "failure"))
            put("count", JsonPrimitive(extractors.size))
        }
}
