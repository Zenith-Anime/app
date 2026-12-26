package com.ineedmypills.zenith.feature.details.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.state.ToggleableState
import com.ineedmypills.zenith.domain.model.EpisodeSource
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap

@Composable
internal fun DownloadManagerBulkBar(
    seasons: ImmutableList<SeasonItem>,
    checkedEpisodes: ImmutableMap<String, Boolean>,
    getSeasonEpisodes: (Int) -> List<EpisodeSource>,
    getEpisodeKey: (Int, Int) -> String,
    detectConflicts: () -> List<DownloadConflict>,
    onToggleAllEpisodes: (Boolean) -> Unit,
    onShowConflicts: (List<DownloadConflict>) -> Unit,
    startDownloads: () -> Unit,
    primaryColor: Color,
) {
    val totalEpisodesCount = seasons.sumOf { getSeasonEpisodes(it.id).size }
    val checkedEpisodesCount =
        seasons.sumOf { season ->
            getSeasonEpisodes(season.id).count { ep ->
                checkedEpisodes[getEpisodeKey(season.id, ep.number)] == true
            }
        }

    val allSeasonsState =
        when {
            checkedEpisodesCount == 0 -> ToggleableState.Off
            checkedEpisodesCount == totalEpisodesCount && totalEpisodesCount > 0 -> ToggleableState.On
            else -> ToggleableState.Indeterminate
        }

    DownloadAllSeasonsBar(
        allSeasonsState = allSeasonsState,
        checkedEpisodesCount = checkedEpisodesCount,
        totalEpisodesCount = totalEpisodesCount,
        onToggleAll = {
            onToggleAllEpisodes(allSeasonsState != ToggleableState.On)
        },
        onStartDownloads = {
            val conflicts = detectConflicts()
            if (conflicts.isNotEmpty()) {
                onShowConflicts(conflicts)
            } else {
                startDownloads()
            }
        },
        primaryColor = primaryColor,
    )
}
