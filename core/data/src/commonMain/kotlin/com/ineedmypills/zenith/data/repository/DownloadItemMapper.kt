package com.ineedmypills.zenith.data.repository

import com.ineedmypills.zenith.data.local.DownloadEntity
import com.ineedmypills.zenith.domain.model.DownloadItem
import com.ineedmypills.zenith.domain.model.DownloadStatus
import com.ineedmypills.zenith.provider.model.MediaId

internal fun DownloadEntity.toDomain(): DownloadItem =
    DownloadItem(
        mediaId = MediaId(mediaId),
        episodeNumber = episodeNumber,
        animeName = animeName,
        russianName = russianName,
        voiceoverName = voiceoverName,
        sourceType = sourceType,
        videoUrl = videoUrl,
        localPath = localPath,
        status = runCatching { DownloadStatus.valueOf(status) }.getOrElse { DownloadStatus.FAILED },
        progress = progress,
        downloadedBytes = downloadedBytes,
        totalBytes = totalBytes,
        speedBytesPerSecond = speedBytesPerSecond,
        etaSeconds = etaSeconds,
        errorMessage = errorMessage,
        timestamp = timestamp,
    )
