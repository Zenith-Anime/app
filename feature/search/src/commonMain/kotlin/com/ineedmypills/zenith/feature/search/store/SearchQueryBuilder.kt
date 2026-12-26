package com.ineedmypills.zenith.feature.search.store

import com.ineedmypills.zenith.domain.model.Anime
import com.ineedmypills.zenith.domain.model.AnimeTitleMatcher
import com.ineedmypills.zenith.feature.search.SearchFilters
import com.ineedmypills.zenith.feature.search.domain.KeyboardLayoutTranslator

public object SearchQueryBuilder {
    public fun buildQueries(query: String): List<String> {
        val queries = mutableListOf<String>()
        if (query.isNotBlank()) {
            queries.add(query)
            val swapped = KeyboardLayoutTranslator.translate(query)
            if (swapped != query) {
                queries.add(swapped)
            }
        }
        return queries
    }

    public fun buildQueryParams(
        activeFilters: SearchFilters,
        maxRatingVal: String,
        showHentaiVal: Boolean,
    ): QueryParams {
        val ratingParam =
            activeFilters.rating ?: if (maxRatingVal.isBlank() || maxRatingVal == "rx" || maxRatingVal == "r_plus") {
            null
        } else {
            val allowedRatings = mutableListOf<String>()
            val allRatings = listOf("g", "pg", "pg_13", "r", "r_plus", "rx")
            for (r in allRatings) {
                allowedRatings.add(r)
                if (r == maxRatingVal) break
            }
            allowedRatings.joinToString(",")
        }
        val censoredParam = !showHentaiVal
        val genreParam =
            if (activeFilters.selectedGenres.isNotEmpty()) {
                activeFilters.selectedGenres.joinToString(
                    ",",
                )
            } else {
                null
            }
        return QueryParams(
            rating = ratingParam,
            censored = censoredParam,
            genre = genreParam,
            kind = activeFilters.kind,
            status = activeFilters.status,
            order = activeFilters.order,
        )
    }

    public fun filterLocalCandidates(
        localCandidates: List<Anime>,
        query: String,
        queries: List<String>,
        activeFilters: SearchFilters,
        ratingParam: String?,
    ): List<Anime> {
        if (query.isBlank()) return emptyList()
        return localCandidates.filter { anime ->
            matchesFilters(anime, activeFilters) && AnimeTitleMatcher.getSimilarityScore(anime, queries) >= 0.4
        }
    }

    private fun matchesFilters(
        anime: Anime,
        activeFilters: SearchFilters,
    ): Boolean {
        val hasRequiredGenres =
            activeFilters.selectedGenres.isEmpty() ||
                anime.genres
                    ?.map { it.id }
                    ?.toSet()
                    .orEmpty()
                    .containsAll(activeFilters.selectedGenres)
        val matchesKind = activeFilters.kind == null || anime.kind == activeFilters.kind
        val matchesStatus = activeFilters.status == null || anime.status == activeFilters.status
        val matchesRating = activeFilters.rating == null || anime.rating == activeFilters.rating
        return hasRequiredGenres && matchesKind && matchesStatus && matchesRating
    }

    public fun combineAndSort(
        remoteResults: List<Anime>,
        filteredLocal: List<Anime>,
        query: String,
        queries: List<String>,
    ): List<Anime> {
        val combinedList = (remoteResults + filteredLocal).distinctBy { it.id }
        return if (query.isNotBlank() && queries.isNotEmpty()) {
            combinedList.sortedByDescending { AnimeTitleMatcher.getSimilarityScore(it, queries) }
        } else {
            combinedList
        }
    }

    public data class QueryParams(
        val rating: String?,
        val censored: Boolean,
        val genre: String?,
        val kind: String?,
        val status: String?,
        val order: String?,
    )
}
