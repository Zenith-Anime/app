package com.ineedmypills.zenith.data.repository

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import com.ineedmypills.zenith.data.model.MangaDto
import com.ineedmypills.zenith.data.model.toDomain
import com.ineedmypills.zenith.di.AppScope
import com.ineedmypills.zenith.domain.model.DomainError
import com.ineedmypills.zenith.domain.model.Manga
import com.ineedmypills.zenith.domain.model.RelatedAnime
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.MangaRepository
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.domain.repository.ProviderRegistry
import com.ineedmypills.zenith.provider.model.ProviderResult
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.util.collections.ConcurrentMap
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import me.tatarka.inject.annotations.Inject

@AppScope
@Inject
public class MangaRepositoryImpl(
    private val httpClient: HttpClient,
    private val appDispatchers: AppDispatchers,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    },
    private val baseUrl: String? = null,
    private val providerRegistry: ProviderRegistry? = null,
    private val playerSettingsManager: PlayerSettingsRepository? = null,
) : MangaRepository {
    private val cache = ConcurrentMap<Int, Manga>()

    override suspend fun getManga(id: Int): Either<DomainError, Manga> =
        withContext(appDispatchers.io) {
            cache[id]?.let { return@withContext it.right() }

            for (provider in resolveOrderedCatalogEntitiesProviders(providerRegistry, playerSettingsManager)) {
                val result = provider.getManga(id.toString())
                if (result is ProviderResult.Success) {
                    val domain = result.data.toDomain(provider.manifest.id)
                    cache[id] = domain
                    return@withContext domain.right()
                }
            }

            val endpointBase = baseUrl?.trimEnd('/') ?: return@withContext DomainError
                .NotFound(
                    message = "No metadata catalog configured for manga $id",
                ).left()

            runCatalogNetworkCall("Failed to fetch manga $id") {
                val mangaElement =
                    withTimeout(12_000L) {
                        httpClient.get("$endpointBase/api/mangas/$id").body<JsonElement>()
                    }
                val dto = json.decodeFromJsonElement<MangaDto>(mangaElement)

                val relatedAnime =
                    try {
                        val relatedElement =
                            withTimeout(12_000L) {
                                httpClient.get("$endpointBase/api/mangas/$id/related").body<JsonElement>()
                            }
                        val relatedList = json.decodeFromJsonElement<List<RelatedAnime>>(relatedElement)
                        relatedList.filter { it.anime != null }.toImmutableList()
                    } catch (ce: kotlinx.coroutines.CancellationException) {
                        throw ce
                    } catch (_: Exception) {
                        emptyList<RelatedAnime>().toImmutableList()
                    }

                dto.toDomain(relatedAnime).also { cache[id] = it }
            }
        }
}
