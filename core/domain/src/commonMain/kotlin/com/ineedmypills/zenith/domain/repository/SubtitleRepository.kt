package com.ineedmypills.zenith.domain.repository

import com.ineedmypills.zenith.domain.model.ExternalSubtitle

public interface SubtitleRepository {
    public suspend fun searchSubtitles(
        query: String,
        languages: String = "ru,en",
        episodeNumber: Int? = null,
        seasonNumber: Int? = null,
    ): List<ExternalSubtitle>

    public suspend fun getDownloadLink(fileId: String): String?

    public suspend fun resolveSubtitleTrack(subtitle: ExternalSubtitle): String? =
        subtitle.directUrl?.takeIf { url ->
            url.isNotBlank() &&
                subtitle.headers.isEmpty() &&
                subtitle.inlineContent.isNullOrBlank() &&
                !url.startsWith("data:", ignoreCase = true)
        } ?: getDownloadLink(subtitle.fileId)
}
