package com.ineedmypills.zenith.data.paging

import androidx.paging.ExperimentalPagingApi
import androidx.paging.LoadType
import androidx.paging.PagingState
import androidx.paging.RemoteMediator
import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.data.local.AnimeCacheEntity
import com.ineedmypills.zenith.data.local.AnimeFtsEntity
import com.ineedmypills.zenith.data.local.dao.ZenithAnimeCacheDao
import com.ineedmypills.zenith.data.local.dao.ZenithAnimeFtsDao
import com.ineedmypills.zenith.data.repository.toAnime
import com.ineedmypills.zenith.provider.CatalogMediaItem
import com.ineedmypills.zenith.provider.CatalogProvider
import com.ineedmypills.zenith.provider.model.ProviderResult
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okio.IOException
import kotlin.time.Clock

@OptIn(ExperimentalPagingApi::class)
public class AnimeRemoteMediator(
    private val query: String,
    private val categoryType: String,
    private val catalogProvider: CatalogProvider,
    private val animeCacheDao: ZenithAnimeCacheDao,
    private val animeFtsDao: ZenithAnimeFtsDao,
    private val json: Json,
) : RemoteMediator<Int, AnimeCacheEntity>() {
    private val logger = Logger.withTag("AnimeRemoteMediator")

    override suspend fun load(
        loadType: LoadType,
        state: PagingState<Int, AnimeCacheEntity>,
    ): MediatorResult {
        val page = resolvePage(loadType, state) ?: return MediatorResult.Success(endOfPaginationReached = true)
        return try {
            val providerResult = catalogProvider.search(query = query, page = page, pageSize = state.config.pageSize)
            when (providerResult) {
                is ProviderResult.Success -> persistPage(loadType, providerResult.data.items, providerResult.data.hasNextPage)

                is ProviderResult.Failure -> {
                    logger.w { "Failed to load remote anime for query '$query': ${providerResult.message}" }
                    MediatorResult.Error(IllegalStateException(providerResult.message))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpRequestTimeoutException) {
            logAndReturnError(e)
        } catch (e: IOException) {
            logAndReturnError(e)
        } catch (e: ResponseException) {
            logAndReturnError(e)
        } catch (e: SerializationException) {
            logAndReturnError(e)
        } catch (e: IllegalStateException) {
            logAndReturnError(e)
        }
    }

    private fun resolvePage(
        loadType: LoadType,
        state: PagingState<Int, AnimeCacheEntity>,
    ): Int? =
        when (loadType) {
            LoadType.REFRESH -> 1

            LoadType.PREPEND -> null

            LoadType.APPEND ->
                if (state.lastItemOrNull() == null) {
                    1
                } else {
                    (state.pages.sumOf { it.data.size } / state.config.pageSize) + 1
                }
        }

    private suspend fun persistPage(
        loadType: LoadType,
        items: List<CatalogMediaItem>,
        hasNextPage: Boolean,
    ): MediatorResult {
        val now = Clock.System.now().toEpochMilliseconds()
        val animeList = items.map { it.toAnime() }
        val animeEntities =
            animeList.map { anime ->
                AnimeCacheEntity(
                    mediaId = anime.mediaId.value,
                    json = json.encodeToString(anime),
                    type = categoryType,
                    query = query,
                    timestamp = now,
                )
            }
        val ftsEntities =
            animeList.map { anime ->
                AnimeFtsEntity(
                    rowId = 0,
                    mediaId = anime.mediaId.value,
                    russian = anime.russian.orEmpty(),
                    english = anime.name,
                    romaji = "",
                    synonyms = anime.mediaRef.alternateTitles.joinToString(" "),
                    synopsis = anime.description.orEmpty(),
                )
            }
        if (loadType == LoadType.REFRESH) {
            animeCacheDao.clearAnimeCacheByType(categoryType)
        }
        if (animeEntities.isNotEmpty()) {
            animeCacheDao.insertAnimeCache(animeEntities)
            animeFtsDao.insertAll(ftsEntities)
        }
        return MediatorResult.Success(endOfPaginationReached = !hasNextPage || items.isEmpty())
    }

    private fun logAndReturnError(error: Throwable): MediatorResult {
        logger.e(error) { "Error in AnimeRemoteMediator for query '$query'" }
        return MediatorResult.Error(error)
    }
}
