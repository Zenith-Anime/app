package com.ineedmypills.zenith.data

import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.data.repository.toAniSkipResult
import com.ineedmypills.zenith.di.AppScope
import com.ineedmypills.zenith.domain.model.AniSkipResult
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.domain.repository.ProviderRegistry
import com.ineedmypills.zenith.provider.model.MediaId
import com.ineedmypills.zenith.provider.model.MediaRef
import com.ineedmypills.zenith.provider.model.ProviderId
import com.ineedmypills.zenith.provider.model.ProviderResult
import io.ktor.client.plugins.ResponseException
import io.ktor.util.collections.ConcurrentMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerializationException
import me.tatarka.inject.annotations.Inject
import okio.IOException

@AppScope
public class AnimeSkipManager
    @Inject
    constructor(
        private val playerSettingsManager: PlayerSettingsRepository,
        private val providerRegistry: ProviderRegistry,
    ) : com.ineedmypills.zenith.domain.repository.AnimeSkipManager {
        private val logger = Logger.withTag("AnimeSkipManager")
        private val cache = ConcurrentMap<String, Deferred<List<AniSkipResult>>>()

        override suspend fun getSkipTimes(
            malId: Int,
            episodeNumber: Int,
            episodeLength: Double?,
            animeId: Int,
            translationName: String?,
        ): List<AniSkipResult> {
            val providersToTry = resolveProvidersToTry()
            logger.d { "Fetching skip times for MAL ID: $malId, EP: $episodeNumber. Chain: $providersToTry" }

            for (provider in providersToTry) {
                val cacheKey = "${provider}_${malId}_$episodeNumber"
                val results =
                    coroutineScope {
                        val deferred =
                            cache.getOrPut(cacheKey) {
                                async {
                                    fetchFromProvider(
                                        provider = provider,
                                        malId = malId,
                                        episodeNumber = episodeNumber,
                                        episodeLength = episodeLength,
                                        animeId = animeId,
                                        translationName = translationName,
                                    )
                                }
                            }
                        deferred.await()
                    }
                if (results.isNotEmpty()) {
                    logger.d { "[$provider] Found ${results.size} skip segments" }
                    return results
                }
            }
            return emptyList()
        }

        private fun resolveProvidersToTry(): List<String> {
            val primaryProvider = playerSettingsManager.skipProvider.value
            val activeSkips = playerSettingsManager.activeSkipProviders.value
            val fallbackOrder = playerSettingsManager.skipFallbackOrder.value
            val activeOrdered = fallbackOrder.filter { activeSkips.contains(it) }
            return if (activeSkips.contains(primaryProvider)) {
                (listOf(primaryProvider) + activeOrdered).distinct()
            } else {
                activeOrdered.distinct()
            }
        }

        private suspend fun fetchFromProvider(
            provider: String,
            malId: Int,
            episodeNumber: Int,
            episodeLength: Double?,
            animeId: Int,
            translationName: String?,
        ): List<AniSkipResult> {
            val registeredSkip =
                providerRegistry.skipProviders().find { candidate ->
                    candidate.manifest.name.equals(provider, ignoreCase = true) ||
                        candidate.manifest.id.value
                            .equals(provider, ignoreCase = true)
                }
            if (registeredSkip == null) {
                logger.w { "Unknown skip provider: $provider" }
                return emptyList()
            }
            return try {
                val mediaRef =
                    MediaRef(
                        id = MediaId(animeId.toString()),
                        externalIds = mapOf(ProviderId("mal") to malId.toString()),
                    )
                val res = registeredSkip.getSkipTimes(mediaRef, episodeNumber, episodeLength, translationName)
                if (res is ProviderResult.Success) res.data.map { it.toAniSkipResult() } else emptyList()
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                logSkipError(provider, e)
            } catch (e: ResponseException) {
                logSkipError(provider, e)
            } catch (e: SerializationException) {
                logSkipError(provider, e)
            } catch (e: IllegalStateException) {
                logSkipError(provider, e)
            }
        }

        private fun logSkipError(
            provider: String,
            error: Throwable,
        ): List<AniSkipResult> {
            logger.e(error) { "[$provider] Failed to fetch skip times" }
            return emptyList()
        }
    }
