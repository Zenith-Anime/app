package com.ineedmypills.zenith.data.repository

import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.data.local.PosterCacheEntity
import com.ineedmypills.zenith.data.local.dao.ZenithAnimeCacheDao
import com.ineedmypills.zenith.di.AppScope
import com.ineedmypills.zenith.domain.model.Anime
import com.ineedmypills.zenith.domain.model.ResolvedPoster
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.domain.repository.ProviderRegistry
import com.ineedmypills.zenith.provider.PosterSourceProvider
import com.ineedmypills.zenith.provider.model.MediaId
import com.ineedmypills.zenith.provider.model.MediaRef
import com.ineedmypills.zenith.provider.model.ProviderId
import com.ineedmypills.zenith.provider.model.ProviderResult
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerializationException
import me.tatarka.inject.annotations.Inject
import okio.IOException

@AppScope
public class AnimePosterResolver
    @Inject
    constructor(
        private val providerRegistry: ProviderRegistry,
        private val playerSettingsManager: PlayerSettingsRepository,
        private val animeCacheDao: ZenithAnimeCacheDao,
        private val appDispatchers: AppDispatchers,
    ) {
        private val logger = Logger.withTag("AnimePosterResolver")

        public suspend fun resolvePosterChainWithProvider(
            anime: Anime,
            chain: List<String>,
        ): ResolvedPoster? =
            withContext(appDispatchers.io) {
                if (chain.isEmpty()) return@withContext null

                val now = kotlin.time.Clock.System
                    .now()
                    .toEpochMilliseconds()

                for (provider in chain) {
                    resolveSingleChainProvider(anime, provider, now)?.let { return@withContext it }
                }
                null
            }

        private suspend fun resolveSingleChainProvider(
            anime: Anime,
            provider: String,
            now: Long,
        ): ResolvedPoster? {
            val normalized = if (provider.equals("catalog", ignoreCase = true)) "Catalog" else provider
            if (isCatalogProvider(provider)) {
                val catalogPoster = anime.displayPoster?.takeIf { it.isNotBlank() } ?: return null
                cachePoster(anime.mediaId.value, catalogPoster, normalized, now)
                return ResolvedPoster(url = catalogPoster, provider = normalized)
            }

            val cached =
                try {
                    animeCacheDao.getPoster(anime.mediaId.value, normalized)
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (_: Exception) {
                    null
                }
            if (cached != null && (now - cached.timestamp) <= POSTER_TTL_MILLIS) {
                return ResolvedPoster(url = cached.url, provider = normalized)
            }

            val poster =
                getPoster(anime.id, anime.name, normalized)
                    ?: anime.russian?.takeIf { it.isNotBlank() }?.let { getPoster(anime.id, it, normalized) }
            return poster?.takeIf { it.isNotBlank() }?.let { ResolvedPoster(url = it, provider = normalized) }
        }

        public suspend fun resolvePosterChain(
            anime: Anime,
            chain: List<String>,
        ): String? = resolvePosterChainWithProvider(anime, chain)?.url

        public suspend fun getPoster(
            animeId: Int,
            name: String,
            provider: String,
        ): String? =
            withContext(appDispatchers.io) {
                if (isCatalogProvider(provider)) {
                    return@withContext resolveCatalogProviderPoster(provider, animeId)
                }

                val now = kotlin.time.Clock.System
                    .now()
                    .toEpochMilliseconds()
                val cached =
                    try {
                        animeCacheDao.getPoster(animeId.toString(), provider)
                    } catch (ce: kotlinx.coroutines.CancellationException) {
                        throw ce
                    } catch (_: Exception) {
                        null
                    }
                if (cached != null && (now - cached.timestamp) <= POSTER_TTL_MILLIS) {
                    return@withContext cached.url
                }

                val registeredProvider = findPosterProvider(provider)
                val url = registeredProvider?.let { fetchPosterFromProvider(it, animeId, name, provider) }
                if (url != null) {
                    val timestamp = kotlin.time.Clock.System
                        .now()
                        .toEpochMilliseconds()
                    cachePoster(animeId.toString(), url, provider, timestamp)
                }
                url
            }

        private fun isCatalogProvider(provider: String): Boolean =
            provider.equals("Catalog", ignoreCase = true) ||
                provider.equals(playerSettingsManager.metadataProvider.value, ignoreCase = true) ||
                providerRegistry.getCatalogProvider(ProviderId(provider)) != null

        private suspend fun resolveCatalogProviderPoster(
            provider: String,
            animeId: Int,
        ): String? {
            val selectedId =
                if (provider.equals("Catalog", ignoreCase = true)) {
                    playerSettingsManager.metadataProvider.value
                } else {
                    provider
                }
            val active = selectedId.takeIf(String::isNotBlank)?.let {
                providerRegistry.getCatalogProvider(ProviderId(it))
            }
            val details = active?.getDetails(MediaRef(MediaId(animeId.toString())))
            return (details as? ProviderResult.Success)?.data?.posterUrl
        }

        private fun findPosterProvider(provider: String): PosterSourceProvider? =
            providerRegistry.posterProviders().find { candidate ->
                candidate.manifest.id.value
                    .equals(provider, ignoreCase = true) ||
                    candidate.manifest.name.equals(provider, ignoreCase = true)
            }

        private suspend fun fetchPosterFromProvider(
            registeredProvider: PosterSourceProvider,
            animeId: Int,
            name: String,
            providerLabel: String,
        ): String? =
            try {
                val result =
                    withTimeoutOrNull(POSTER_TIMEOUT_MILLIS) {
                        registeredProvider.getPoster(
                            MediaRef(
                                id = MediaId(animeId.toString()),
                                title = name,
                            ),
                        )
                    }
                (result as? ProviderResult.Success)?.data
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                logPosterFailure(providerLabel, animeId, e)
                null
            } catch (e: SerializationException) {
                logPosterFailure(providerLabel, animeId, e)
                null
            } catch (e: ResponseException) {
                logPosterFailure(providerLabel, animeId, e)
                null
            } catch (e: IllegalArgumentException) {
                logPosterFailure(providerLabel, animeId, e)
                null
            } catch (e: IllegalStateException) {
                logPosterFailure(providerLabel, animeId, e)
                null
            }

        private fun logPosterFailure(
            providerLabel: String,
            animeId: Int,
            e: Throwable,
        ) {
            logger.w(e) { "Poster resolution failed for $providerLabel ($animeId): ${e.message.orEmpty()}" }
        }

        private suspend fun cachePoster(
            mediaId: String,
            url: String,
            provider: String,
            timestamp: Long,
        ) {
            try {
                animeCacheDao.insertPosterCache(
                    PosterCacheEntity(
                        mediaId = mediaId,
                        url = url,
                        provider = provider,
                        timestamp = timestamp,
                    ),
                )
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (ignored: Exception) {
                logger.w(ignored) { "Failed to cache poster for $provider ($mediaId)" }
            }
        }

        private companion object {
            private const val POSTER_TTL_MILLIS = 7 * 24 * 3600 * 1000L
            private const val POSTER_TIMEOUT_MILLIS = 3500L
        }
    }
