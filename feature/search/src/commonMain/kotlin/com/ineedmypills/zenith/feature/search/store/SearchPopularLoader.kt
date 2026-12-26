package com.ineedmypills.zenith.feature.search.store

import com.ineedmypills.zenith.domain.repository.AnimeRepository
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject

public class SearchPopularLoader
    @Inject
    constructor(
        private val repository: AnimeRepository,
        private val appDispatchers: AppDispatchers,
    ) {
        public fun prefetchPopular(scope: CoroutineScope) {
            scope.launch {
                try {
                    val popular = withContext(appDispatchers.io) { repository.getPopularCache() }
                    if (popular.isNullOrEmpty()) {
                        val results =
                            withContext(appDispatchers.io) {
                                repository.searchAnimes(
                                    query = "",
                                    limit = 50,
                                    page = 1,
                                    order = "popularity",
                                )
                            }
                        if (results.isNotEmpty()) {
                            withContext(appDispatchers.io) {
                                repository.setPopularCache(results)
                            }
                        }
                    }
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (_: Exception) {
                    // Suppress background errors
                }
            }
        }
    }
