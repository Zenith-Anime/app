package com.ineedmypills.zenith.domain.usecase.bookmark

import com.ineedmypills.zenith.domain.model.Anime
import com.ineedmypills.zenith.domain.model.AnimeTitleMatcher
import me.tatarka.inject.annotations.Inject

@Inject
public class BookmarkCandidateRanker {
    public fun pickBestCandidate(
        candidates: List<Anime>,
        targetNames: List<String>,
        targetSeason: Int?,
        sessionImportedIds: Set<Int>,
    ): Anime? {
        if (candidates.isEmpty()) return null

        val normTargetNames = targetNames.map { normalize(it) }.filter { it.isNotEmpty() }
        var bestAnime: Anime? = null
        var highestScore = Int.MIN_VALUE

        for (candidate in candidates) {
            if (candidate.id in sessionImportedIds) continue
            val score = scoreCandidate(candidate, normTargetNames, targetSeason) ?: continue
            if (score > highestScore && score >= 100) {
                highestScore = score
                bestAnime = candidate
            }
        }

        return bestAnime
    }

    private fun scoreCandidate(
        candidate: Anime,
        normTargetNames: List<String>,
        targetSeason: Int?,
    ): Int? {
        val candOrig = normalize(candidate.name)
        val candRus = candidate.russian?.let(::normalize).orEmpty()
        val titleScore = computeTitleMatchScore(candOrig, candRus, normTargetNames) ?: return null
        val candSeason = extractSeasonNumber(candidate.russian.orEmpty()) ?: extractSeasonNumber(candidate.name)
        return titleScore + computeSeasonScore(candSeason, targetSeason)
    }

    private fun computeTitleMatchScore(
        candOrig: String,
        candRus: String,
        normTargetNames: List<String>,
    ): Int? {
        val isExact = normTargetNames.any { it.isNotEmpty() && (it == candRus || it == candOrig) }
        if (isExact) return 500
        val isSub = normTargetNames.any { target ->
            target.isNotEmpty() &&
                (isSubstringMatch(candRus, target) || isSubstringMatch(candOrig, target))
        }
        return if (isSub) 150 else null
    }

    private fun isSubstringMatch(
        candidateName: String,
        targetName: String,
    ): Boolean =
        candidateName.isNotEmpty() && (candidateName.contains(targetName) || targetName.contains(candidateName))

    private fun computeSeasonScore(
        candSeason: Int?,
        targetSeason: Int?,
    ): Int =
        when {
            targetSeason == null -> if (candSeason != null && candSeason > 1) -200 else 50
            candSeason == targetSeason -> 200
            candSeason != null -> -300
            else -> -50
        }

    public fun extractSeasonNumber(title: String): Int? = AnimeTitleMatcher.extractSeasonNumber(title)

    public fun normalize(text: String): String =
        text
            .lowercase()
            .replace(Regex("""[^\p{L}\p{Nd}\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
}
