package com.ineedmypills.zenith.domain.model

import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

public data class IntSpan(public val start: Int, public val endInclusive: Int,) {
    public val count: Int
        get() = (endInclusive - start + 1).coerceAtLeast(0)
}

public data class EpisodeRangeSummary(
    public val minEpisode: Int,
    public val maxEpisode: Int,
    public val totalLocalizedCount: Int,
    public val spans: ImmutableList<IntSpan>,
) {
    public val isSingleEpisode: Boolean
        get() = totalLocalizedCount == 1 && minEpisode == maxEpisode

    public val isContiguous: Boolean
        get() = spans.size == 1 && spans.first().count == totalLocalizedCount

    public fun formatRangeText(maxDetailedSpans: Int = 2): String {
        if (spans.size <= maxDetailedSpans) {
            return spans.joinToString(separator = ", ") { span ->
                if (span.start == span.endInclusive) {
                    "${span.start}"
                } else {
                    "${span.start}–${span.endInclusive}"
                }
            }
        }
        return "$minEpisode–$maxEpisode"
    }
}

public fun summarizeEpisodeNumbers(numbers: Iterable<Int>): EpisodeRangeSummary? {
    val sorted = numbers.filter { number -> number >= 0 }.distinct().sorted()
    if (sorted.isEmpty()) return null

    val spans = mutableListOf<IntSpan>()
    var rangeStart = sorted.first()
    var rangeEnd = rangeStart

    for (index in 1 until sorted.size) {
        val current = sorted[index]
        if (current == rangeEnd + 1) {
            rangeEnd = current
        } else {
            spans.add(IntSpan(start = rangeStart, endInclusive = rangeEnd))
            rangeStart = current
            rangeEnd = current
        }
    }
    spans.add(IntSpan(start = rangeStart, endInclusive = rangeEnd))

    return EpisodeRangeSummary(
        minEpisode = sorted.first(),
        maxEpisode = sorted.last(),
        totalLocalizedCount = sorted.size,
        spans = spans.toImmutableList(),
    )
}

public fun VideoSource.episodeRangeSummary(): EpisodeRangeSummary? = summarizeEpisodeNumbers(
    episodes.map { episode ->
    episode.number
}
)

public fun TranslationGroup.episodeRangeSummary(): EpisodeRangeSummary? = summarizeEpisodeNumbers(
    players.flatMap { player ->
    player.episodes.map { episode -> episode.number }
}
)

public fun Iterable<VideoSource>.episodeRangeSummary(): EpisodeRangeSummary? = summarizeEpisodeNumbers(
    flatMap { source ->
    source.episodes.map { episode -> episode.number }
}
)

public fun Iterable<TranslationGroup>.groupEpisodeRangeSummary(): EpisodeRangeSummary? =
    summarizeEpisodeNumbers(
        flatMap { group ->
            group.players.flatMap { player ->
                player.episodes.map { episode -> episode.number }
            }
        },
    )
