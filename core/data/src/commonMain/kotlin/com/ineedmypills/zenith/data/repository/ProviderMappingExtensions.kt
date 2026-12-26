package com.ineedmypills.zenith.data.repository

import com.ineedmypills.zenith.domain.model.AniSkipResult
import com.ineedmypills.zenith.domain.model.EpisodeSource
import com.ineedmypills.zenith.domain.model.ExternalSubtitle
import com.ineedmypills.zenith.domain.model.Interval
import com.ineedmypills.zenith.domain.model.TranslationType
import com.ineedmypills.zenith.domain.model.VideoSource
import com.ineedmypills.zenith.provider.model.ProviderEpisode
import com.ineedmypills.zenith.provider.model.ProviderId
import com.ineedmypills.zenith.provider.model.ProviderSubtitle
import com.ineedmypills.zenith.provider.model.ProviderTranslationType
import com.ineedmypills.zenith.provider.model.ProviderVideoSource
import com.ineedmypills.zenith.provider.model.SkipInterval

public fun ProviderVideoSource.toVideoSource(providerId: ProviderId): VideoSource =
    VideoSource(
        name = name,
        translationName = translationName,
        translationType = translationType.toDomainTranslationType(),
        providerId = providerId,
        episodes = episodes.map { it.toEpisodeSource(fallbackProviderId = providerId) },
        qualities = qualities,
    )

public fun VideoSource.toProviderVideoSource(): ProviderVideoSource =
    ProviderVideoSource(
        name = name,
        translationName = translationName,
        translationType = translationType.toProviderTranslationType(),
        episodes = episodes.map { it.toProviderEpisode() },
        qualities = qualities,
    )

public fun ProviderEpisode.toEpisodeSource(fallbackProviderId: ProviderId = ProviderId("")): EpisodeSource =
    EpisodeSource(
        number = number,
        url = url,
        quality = quality,
        providerId = providerId ?: fallbackProviderId,
        season = season,
    )

public fun EpisodeSource.toProviderEpisode(): ProviderEpisode =
    ProviderEpisode(
        number = number,
        url = url,
        quality = quality,
        providerId = providerId,
        season = season,
    )

public fun ProviderTranslationType.toDomainTranslationType(): TranslationType =
    when (this) {
        ProviderTranslationType.DUB -> TranslationType.DUB
        ProviderTranslationType.SUB -> TranslationType.SUB
        ProviderTranslationType.VO -> TranslationType.VO
        ProviderTranslationType.ORIGINAL -> TranslationType.ORIGINAL
        ProviderTranslationType.UNKNOWN -> TranslationType.UNKNOWN
    }

public fun TranslationType.toProviderTranslationType(): ProviderTranslationType =
    when (this) {
        TranslationType.DUB -> ProviderTranslationType.DUB
        TranslationType.SUB -> ProviderTranslationType.SUB
        TranslationType.VO -> ProviderTranslationType.VO
        TranslationType.ORIGINAL -> ProviderTranslationType.ORIGINAL
        TranslationType.UNKNOWN -> ProviderTranslationType.UNKNOWN
    }

public fun ProviderSubtitle.toExternalSubtitle(): ExternalSubtitle =
    ExternalSubtitle(
        fileId = fileId,
        language = language,
        releaseName = releaseName,
        isHearingImpaired = isHearingImpaired,
        isAiTranslated = isAiTranslated,
        downloadCount = downloadCount,
        directUrl = directUrl,
        provider = provider,
        headers = headers,
        inlineContent = inlineContent,
        format = format,
    )

public fun ExternalSubtitle.toProviderSubtitle(): ProviderSubtitle =
    ProviderSubtitle(
        fileId = fileId,
        language = language,
        releaseName = releaseName,
        isHearingImpaired = isHearingImpaired,
        isAiTranslated = isAiTranslated,
        downloadCount = downloadCount,
        directUrl = directUrl,
        provider = provider,
        headers = headers,
        inlineContent = inlineContent,
        format = format,
    )

public fun SkipInterval.toAniSkipResult(): AniSkipResult =
    AniSkipResult(
        interval = Interval(startTime = startTime, endTime = endTime),
        skipType = skipType,
        episodeLength = episodeLength,
        start = startTime,
        end = endTime,
    )
