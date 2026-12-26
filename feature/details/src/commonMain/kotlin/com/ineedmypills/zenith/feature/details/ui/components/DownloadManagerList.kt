package com.ineedmypills.zenith.feature.details.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.domain.model.DownloadItem
import com.ineedmypills.zenith.domain.model.DubbingStudio
import com.ineedmypills.zenith.domain.model.VideoSource
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import java.io.IOException

@Composable
internal fun DownloadManagerList(
    seasons: ImmutableList<SeasonItem>,
    expandedSeasons: ImmutableMap<Int, Boolean>,
    loadingSeasons: ImmutableMap<Int, Boolean>,
    seasonSources: ImmutableMap<Int, List<VideoSource>>,
    selectedVoiceovers: ImmutableMap<Int, String>,
    selectedQualities: ImmutableMap<Int, String>,
    checkedEpisodes: ImmutableMap<String, Boolean>,
    allDownloads: ImmutableList<DownloadItem>,
    getSeasonEpisodes: (Int) -> List<com.ineedmypills.zenith.domain.model.EpisodeSource>,
    getEpisodeKey: (Int, Int) -> String,
    scope: CoroutineScope,
    onExpandedChange: (Int, Boolean) -> Unit,
    onLoadingChange: (Int, Boolean) -> Unit,
    onSourcesLoad: (Int, List<VideoSource>) -> Unit,
    onVoiceoverSelect: (Int, String) -> Unit,
    onQualitySelect: (Int, String) -> Unit,
    onEpisodeCheck: (String, Boolean) -> Unit,
    onLoadSources: suspend (seasonId: Int, name: String, russian: String?) -> List<VideoSource>,
    onDeleteDownload: suspend (seasonId: Int, episodeNumber: Int) -> Unit,
    primaryColor: Color,
    modifier: Modifier = Modifier,
    balancedStudios: ImmutableMap<String, List<DubbingStudio>> = persistentMapOf(),
    onResolveStudios: suspend (List<VideoSource>) -> Unit = {},
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(seasons, key = { it.id }) { season ->
            SeasonCard(
                season = season,
                expanded = expandedSeasons[season.id] == true,
                onExpandToggle = {
                    val newExpanded = !(expandedSeasons[season.id] ?: false)
                    onExpandedChange(season.id, newExpanded)
                    if (newExpanded && !seasonSources.containsKey(season.id) && loadingSeasons[season.id] != true) {
                        onLoadingChange(season.id, true)
                        scope.launch {
                            try {
                                val streamingSources = onLoadSources(season.id, season.name, season.russian)
                                onSourcesLoad(season.id, streamingSources)
                                onResolveStudios(streamingSources)
                                resolvePreferredVoiceover(streamingSources)?.let {
                                    onVoiceoverSelect(season.id, it)
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: IOException) {
                                logSeasonSourceLoadError(season.id, e)
                            } catch (e: SerializationException) {
                                logSeasonSourceLoadError(season.id, e)
                            } catch (e: IllegalStateException) {
                                logSeasonSourceLoadError(season.id, e)
                            } catch (e: IllegalArgumentException) {
                                logSeasonSourceLoadError(season.id, e)
                            } finally {
                                onLoadingChange(season.id, false)
                            }
                        }
                    }
                },
                sources = seasonSources[season.id].orEmpty().toImmutableList(),
                isLoading = loadingSeasons[season.id] == true,
                selectedVoiceover = selectedVoiceovers[season.id],
                onVoiceoverSelect = { onVoiceoverSelect(season.id, it) },
                selectedQuality = selectedQualities[season.id],
                onQualitySelect = { onQualitySelect(season.id, it) },
                balancedStudios = balancedStudios,
                episodes = getSeasonEpisodes(season.id).toImmutableList(),
                checkedEpisodes = checkedEpisodes,
                onEpisodeCheck = { epNum, checked ->
                    onEpisodeCheck(getEpisodeKey(season.id, epNum), checked)
                },
                allDownloads = allDownloads,
                onCancelDownload = { epNum ->
                    scope.launch {
                        onDeleteDownload(season.id, epNum)
                    }
                },
                primaryColor = primaryColor,
            )
        }
    }
}

internal fun resolvePreferredVoiceover(streamingSources: List<VideoSource>): String? = streamingSources.firstOrNull()?.translationName

private fun logSeasonSourceLoadError(
    seasonId: Int,
    error: Throwable,
) {
    co.touchlab.kermit.Logger
        .withTag("DownloadManagerList")
        .w(error) { "Failed to load sources for season $seasonId" }
}
