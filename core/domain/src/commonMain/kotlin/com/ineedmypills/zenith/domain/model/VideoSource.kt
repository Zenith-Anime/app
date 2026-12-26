package com.ineedmypills.zenith.domain.model

import com.ineedmypills.zenith.provider.model.ProviderId
import com.ineedmypills.zenith.provider.model.ProviderTranslationType
import com.ineedmypills.zenith.provider.model.ProviderVideoSource
import kotlinx.serialization.Serializable

public data class SourceFetchResult(val sources: List<VideoSource>, val hasFailures: Boolean,)

@Serializable
public enum class TranslationType {
    DUB,
    VO,
    SUB,
    ORIGINAL,
    UNKNOWN,
}

@Serializable
public data class VideoSource(
    val name: String = "",
    val translationName: String = "",
    val translationType: TranslationType = TranslationType.VO,
    val providerId: ProviderId = ProviderId(""),
    val episodes: List<EpisodeSource> = emptyList(),
    val qualities: Map<String, String>? = null,
    val tracker: String? = null,
    val infoHash: String? = null,
    val size: Long? = null,
    val seeders: Int? = null,
    val tags: List<TorrentTitleParser.Tag> = emptyList(),
    val quality: String? = null,
) {
    val isTorrent: Boolean
        get() = tracker != null || infoHash != null || seeders != null || providerId.value == "torrent"
}

public fun ProviderTranslationType.toDomainTranslationType(): TranslationType =
    when (this) {
        ProviderTranslationType.DUB -> TranslationType.DUB
        ProviderTranslationType.VO -> TranslationType.VO
        ProviderTranslationType.SUB -> TranslationType.SUB
        ProviderTranslationType.ORIGINAL -> TranslationType.ORIGINAL
        ProviderTranslationType.UNKNOWN -> TranslationType.UNKNOWN
    }

public fun ProviderVideoSource.toVideoSource(providerId: ProviderId): VideoSource =
    VideoSource(
        name = name,
        translationName = translationName,
        translationType = when (translationType) {
            ProviderTranslationType.DUB -> TranslationType.DUB
            ProviderTranslationType.VO -> TranslationType.VO
            ProviderTranslationType.SUB -> TranslationType.SUB
            ProviderTranslationType.ORIGINAL -> TranslationType.ORIGINAL
            ProviderTranslationType.UNKNOWN -> TranslationType.UNKNOWN
        },
        providerId = providerId,
        episodes = episodes.map { ep ->
            EpisodeSource(
                number = ep.number,
                url = ep.url,
                quality = ep.quality,
                providerId = ep.providerId ?: providerId,
                season = ep.season,
            )
        },
        qualities = qualities,
    )

@Serializable
public data class EpisodeSource(
    val number: Int = 0,
    val url: String = "",
    val quality: Map<String, String>? = null,
    val providerId: ProviderId = ProviderId(""),
    val season: Int? = null,
)

public fun parseQualityRank(quality: String?): Int {
    if (quality == null) return 0
    val lower = quality.lowercase().trim()
    return when {
        "2160" in lower || "4k" in lower -> 2160
        "1440" in lower || "2k" in lower -> 1440
        "1080" in lower -> 1080
        "720" in lower -> 720
        "480" in lower -> 480
        "360" in lower -> 360
        "auto" in lower -> 1
        else -> lower.filter { it.isDigit() }.toIntOrNull() ?: 0
    }
}
