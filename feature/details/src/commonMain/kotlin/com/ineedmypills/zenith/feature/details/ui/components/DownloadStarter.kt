package com.ineedmypills.zenith.feature.details.ui.components

import com.ineedmypills.zenith.domain.model.EpisodeSource
import com.ineedmypills.zenith.domain.model.VideoSource
import com.ineedmypills.zenith.domain.repository.DownloadRequest
import com.ineedmypills.zenith.provider.model.MediaId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal data class DownloadSelection(
    val seasons: List<SeasonItem>,
    val checkedEpisodes: Map<String, Boolean>,
    val selectedVoiceovers: Map<Int, String>,
    val selectedQualities: Map<Int, String?>,
    val seasonSources: Map<Int, List<VideoSource>>,
)

internal data class DownloadOverrides(
    val overrideVoiceovers: Map<String, String> = emptyMap(),
    val overrideQualities: Map<String, String> = emptyMap(),
    val skippedEpisodes: Set<String> = emptySet(),
)

internal object DownloadStarter {
    fun executeDownloads(
        scope: CoroutineScope,
        selection: DownloadSelection,
        overrides: DownloadOverrides,
        onAddDownload: suspend (DownloadRequest) -> Unit,
        onComplete: () -> Unit,
    ) {
        scope.launch {
            selection.seasons.forEach { season ->
                enqueueSeasonDownloads(
                    season = season,
                    selection = selection,
                    overrides = overrides,
                    onAddDownload = onAddDownload,
                )
            }
            onComplete()
        }
    }

    private suspend fun enqueueSeasonDownloads(
        season: SeasonItem,
        selection: DownloadSelection,
        overrides: DownloadOverrides,
        onAddDownload: suspend (DownloadRequest) -> Unit,
    ) {
        val defaultVoiceover = selection.selectedVoiceovers[season.id] ?: return
        val defaultQuality = selection.selectedQualities[season.id]
        val sourceList = selection.seasonSources[season.id] ?: return
        extractSelectedEpisodeNumbers(season.id, selection.checkedEpisodes).forEach { epNum ->
            val key = "${season.id}-$epNum"
            if (overrides.skippedEpisodes.contains(key)) return@forEach

            val voiceoverToUse = overrides.overrideVoiceovers[key] ?: defaultVoiceover
            val qualityToUse = overrides.overrideQualities[key] ?: defaultQuality
            val targetSource = sourceList.find { it.translationName == voiceoverToUse } ?: return@forEach
            val targetEpisode = targetSource.episodes.find { it.number == epNum } ?: return@forEach

            onAddDownload(
                DownloadRequest(
                    mediaId = MediaId(season.id.toString()),
                    episodeNumber = epNum,
                    animeName = season.name,
                    russianName = season.russian,
                    voiceoverName = voiceoverToUse,
                    sourceType = targetSource.providerId.value,
                    videoUrl = resolveEpisodeVideoUrl(targetEpisode, qualityToUse),
                ),
            )
        }
    }

    private fun extractSelectedEpisodeNumbers(
        seasonId: Int,
        checkedEpisodes: Map<String, Boolean>,
    ): List<Int> =
        checkedEpisodes
            .filter { (k, v) -> k.startsWith("$seasonId-") && v }
            .keys
            .mapNotNull { k -> k.split("-").getOrNull(1)?.toIntOrNull() }

    private fun resolveEpisodeVideoUrl(
        episode: EpisodeSource,
        quality: String?,
    ): String {
        val qualityMap = episode.quality.orEmpty()
        return quality?.let { qualityMap[it] }
            ?: qualityMap.values.firstOrNull()
            ?: episode.url
    }
}
