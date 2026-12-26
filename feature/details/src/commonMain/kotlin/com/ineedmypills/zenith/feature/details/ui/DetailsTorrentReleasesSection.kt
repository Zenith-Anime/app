package com.ineedmypills.zenith.feature.details.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.domain.model.Anime
import com.ineedmypills.zenith.domain.model.TranslationType
import com.ineedmypills.zenith.domain.model.VideoSource
import com.ineedmypills.zenith.domain.model.episodeRangeSummary
import com.ineedmypills.zenith.ui.components.LocalizationEpisodeRangeBadge
import com.ineedmypills.zenith.ui.components.LocalizationTypeBadge
import com.ineedmypills.zenith.ui.components.ZenithSkeletonBox
import com.ineedmypills.zenith.ui.components.ZenithSkeletonContainer
import com.ineedmypills.zenith.ui.components.ZenithSkeletonTransition
import com.ineedmypills.zenith.ui.components.zenithFocusRing
import com.ineedmypills.zenith.ui.components.zenithPointerHand
import com.ineedmypills.zenith.ui.theme.SeedHealthGreenContainer
import com.ineedmypills.zenith.ui.theme.SeedHealthGreenContent
import com.ineedmypills.zenith.ui.theme.SeedHealthRedContainer
import com.ineedmypills.zenith.ui.theme.SeedHealthRedContent
import com.ineedmypills.zenith.ui.theme.SeedHealthYellowContainer
import com.ineedmypills.zenith.ui.theme.SeedHealthYellowContent
import com.ineedmypills.zenith.ui.theme.zenithMotion
import kotlinx.collections.immutable.ImmutableList
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.episodes_in_release
import zenith.core.ui.generated.resources.episodes_in_release_range
import zenith.core.ui.generated.resources.seeds_short
import zenith.core.ui.generated.resources.torrent_releases_empty
import zenith.core.ui.generated.resources.torrent_releases_title

@Composable
internal fun DetailsTorrentReleasesSection(
    anime: Anime,
    releases: ImmutableList<VideoSource>,
    selectedRelease: VideoSource?,
    isLoading: Boolean,
    onSelectRelease: (VideoSource?) -> Unit,
    onPlayEpisode: (Anime, Int, VideoSource) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.torrent_releases_title),
                style = MaterialTheme.typography.titleMedium,
            )
            if (releases.isNotEmpty()) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Text(
                        text = releases.size.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        val torrentMode =
            when {
                isLoading -> 0
                releases.isEmpty() -> 1
                else -> 2
            }
        ZenithSkeletonTransition(
            targetState = torrentMode,
            animateSize = true,
            modifier = Modifier.fillMaxWidth(),
            label = "torrent_releases_transition",
        ) { mode ->
            when (mode) {
                0 -> DetailsTorrentReleasesLoadingSkeleton()

                1 -> DetailsTorrentReleasesEmptyCard()

                else -> DetailsTorrentReleasesList(
                    anime = anime,
                    releases = releases,
                    selectedRelease = selectedRelease,
                    onSelectRelease = onSelectRelease,
                    onPlayEpisode = onPlayEpisode,
                )
            }
        }
    }
}

@Composable
private fun TorrentReleaseItemCard(
    release: VideoSource,
    isSelected: Boolean,
    onCardClick: () -> Unit,
    onPlayEpisode: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = MaterialTheme.shapes.medium
    val cardInteraction = remember { MutableInteractionSource() }
    val motion = MaterialTheme.zenithMotion
    ElevatedCard(
        shape = cardShape,
        modifier = modifier
            .fillMaxWidth()
            .zenithFocusRing(
                shape = cardShape,
                interactionSource = cardInteraction,
                focusable = false,
            ).clip(cardShape)
            .zenithPointerHand()
            .clickable(
                interactionSource = cardInteraction,
                indication = ripple(),
                onClick = onCardClick,
            ),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = release.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = if (isSelected) 4 else 2,
                overflow = TextOverflow.Ellipsis,
            )

            TorrentReleaseBadgesRow(
                release = release,
                isSelected = isSelected,
            )

            AnimatedVisibility(
                visible = isSelected,
                enter = expandVertically(motion.defaultSpatial()) + fadeIn(motion.defaultEffects()),
                exit = shrinkVertically(motion.defaultSpatial()) + fadeOut(motion.fastEffects()),
            ) {
                TorrentReleaseEpisodesPanel(
                    release = release,
                    onPlayEpisode = onPlayEpisode,
                )
            }
        }
    }
}

@Composable
private fun TorrentReleaseBadgesRow(
    release: VideoSource,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
) {
    val releaseRange = remember(release.episodes) { release.episodeRangeSummary() }
    Row(
        modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SeedHealthBadge(seeders = release.seeders ?: 0)

        val quality = release.quality
        if (quality != null) {
            Surface(
                shape = MaterialTheme.shapes.extraSmall,
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Text(
                    text = quality,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }

        val formattedSize = formatFileSize(release.size)
        if (formattedSize != null) {
            Surface(
                shape = MaterialTheme.shapes.extraSmall,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
            ) {
                Text(
                    text = formattedSize,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }

        if (release.translationType != TranslationType.UNKNOWN) {
            LocalizationTypeBadge(type = release.translationType)
        }

        if (releaseRange != null) {
            LocalizationEpisodeRangeBadge(
                summary = releaseRange,
                emphasized = isSelected,
            )
        }

        if (release.translationName.isNotBlank()) {
            Surface(
                shape = MaterialTheme.shapes.extraSmall,
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Text(
                    text = release.translationName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun TorrentReleaseEpisodesPanel(
    release: VideoSource,
    onPlayEpisode: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val releaseRange = remember(release.episodes) { release.episodeRangeSummary() }
    Column(
        modifier = modifier.fillMaxWidth().padding(top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text =
                if (releaseRange != null) {
                    stringResource(
                        Res.string.episodes_in_release_range,
                        releaseRange.formatRangeText(),
                        releaseRange.totalLocalizedCount,
                    )
                } else {
                    stringResource(Res.string.episodes_in_release, release.episodes.size)
                },
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (release.episodes.isEmpty()) {
                TorrentEpisodeButton(
                    episodeNumber = 1,
                    onClick = { onPlayEpisode(1) },
                )
            } else {
                release.episodes.forEach { episode ->
                    TorrentEpisodeButton(
                        episodeNumber = episode.number,
                        onClick = { onPlayEpisode(episode.number) },
                    )
                }
            }
        }
    }
}

@Composable
private fun TorrentEpisodeButton(
    episodeNumber: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val epInteraction = remember { MutableInteractionSource() }
    FilledTonalButton(
        onClick = onClick,
        interactionSource = epInteraction,
        modifier =
            modifier
                .zenithPointerHand()
                .zenithFocusRing(
                    shape = CircleShape,
                    interactionSource = epInteraction,
                    focusable = false,
                ),
    ) {
        Text(
            text = "$episodeNumber",
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
private fun SeedHealthBadge(
    seeders: Int,
    modifier: Modifier = Modifier,
) {
    val (containerColor, contentColor) = when {
        seeders > 20 -> SeedHealthGreenContainer to SeedHealthGreenContent
        seeders >= 5 -> SeedHealthYellowContainer to SeedHealthYellowContent
        else -> SeedHealthRedContainer to SeedHealthRedContent
    }

    Surface(
        shape = MaterialTheme.shapes.extraSmall,
        color = containerColor,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.CloudDownload,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(12.dp),
            )
            Text(
                text = stringResource(Res.string.seeds_short, seeders),
                style = MaterialTheme.typography.labelSmall,
                color = contentColor,
            )
        }
    }
}

private fun formatFileSize(bytes: Long?): String? {
    if (bytes == null || bytes <= 0L) return null
    val gb = bytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
    if (gb >= 1.0) {
        val rounded = (gb * 10).toLong() / 10.0
        return "$rounded GB"
    }
    val mb = bytes.toDouble() / (1024.0 * 1024.0)
    return "${mb.toLong()} MB"
}

@Composable
private fun DetailsTorrentReleasesLoadingSkeleton() {
    ZenithSkeletonContainer(
        loading = true,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            repeat(2) {
                DetailsTorrentReleaseSkeletonCard()
            }
        }
    }
}

@Composable
private fun io.github.kmpbits.skeletal.SkeletalScope.DetailsTorrentReleaseSkeletonCard() {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ZenithSkeletonBox(
                modifier = Modifier.fillMaxWidth(0.75f).height(18.dp),
                shape = MaterialTheme.shapes.extraSmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ZenithSkeletonBox(
                    modifier = Modifier.width(64.dp).height(22.dp),
                    shape = CircleShape,
                )
                ZenithSkeletonBox(
                    modifier = Modifier.width(52.dp).height(22.dp),
                    shape = CircleShape,
                )
                ZenithSkeletonBox(
                    modifier = Modifier.width(48.dp).height(22.dp),
                    shape = CircleShape,
                )
            }
            ZenithSkeletonBox(
                modifier = Modifier.fillMaxWidth(0.45f).height(14.dp),
                shape = MaterialTheme.shapes.extraSmall,
            )
        }
    }
}

@Composable
private fun DetailsTorrentReleasesEmptyCard() {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.CloudOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(Res.string.torrent_releases_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DetailsTorrentReleasesList(
    anime: Anime,
    releases: ImmutableList<VideoSource>,
    selectedRelease: VideoSource?,
    onSelectRelease: (VideoSource?) -> Unit,
    onPlayEpisode: (Anime, Int, VideoSource) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        releases.forEach { release ->
            val isSelected = selectedRelease == release
            TorrentReleaseItemCard(
                release = release,
                isSelected = isSelected,
                onCardClick = { onSelectRelease(if (isSelected) null else release) },
                onPlayEpisode = { epNum -> onPlayEpisode(anime, epNum, release) },
            )
        }
    }
}
