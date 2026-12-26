package com.ineedmypills.zenith.feature.settings.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.ineedmypills.zenith.domain.model.StorageAnimeItem
import com.ineedmypills.zenith.ui.components.ZenithGlassCard
import com.ineedmypills.zenith.ui.components.ZenithTooltip
import com.ineedmypills.zenith.ui.components.zenithPointerHand
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.action_clear
import zenith.core.ui.generated.resources.memory_clear_covers_title
import zenith.core.ui.generated.resources.memory_clear_metadata_desc
import zenith.core.ui.generated.resources.memory_clear_metadata_title
import zenith.core.ui.generated.resources.memory_coil_cache_size_format
import zenith.core.ui.generated.resources.memory_delete_all
import zenith.core.ui.generated.resources.memory_delete_voiceover
import zenith.core.ui.generated.resources.memory_episodes_count_format
import zenith.core.ui.generated.resources.memory_size_format
import zenith.core.ui.generated.resources.memory_vo_episodes_size_format
import zenith.core.ui.generated.resources.no_cover

@Composable
internal fun MemoryQuickActionsSection(
    coilCacheBytes: Long,
    onClearCoilCache: () -> Unit,
    onClearMetadataCache: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ZenithGlassCard {
            ListItem(
                modifier = Modifier,
                leadingContent = null,
                trailingContent = {
                    TextButton(onClick = onClearCoilCache) {
                        Text(stringResource(Res.string.action_clear), color = MaterialTheme.colorScheme.error)
                    }
                },
                overlineContent = null,
                supportingContent = {
                    Text(stringResource(Res.string.memory_coil_cache_size_format, formatSize(coilCacheBytes)))
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                content = {
                    Text(stringResource(Res.string.memory_clear_covers_title), fontWeight = FontWeight.Bold)
                },
            )
        }

        ZenithGlassCard {
            ListItem(
                modifier = Modifier,
                leadingContent = null,
                trailingContent = {
                    TextButton(onClick = onClearMetadataCache) {
                        Text(stringResource(Res.string.action_clear), color = MaterialTheme.colorScheme.error)
                    }
                },
                overlineContent = null,
                supportingContent = { Text(stringResource(Res.string.memory_clear_metadata_desc)) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                content = {
                    Text(stringResource(Res.string.memory_clear_metadata_title), fontWeight = FontWeight.Bold)
                },
            )
        }
    }
}

@Composable
internal fun DownloadedAnimeCard(
    item: StorageAnimeItem,
    onDeleteAnime: (Int) -> Unit,
    onDeleteVoiceover: (animeId: Int, voiceoverName: String, quality: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    ZenithGlassCard(modifier = modifier) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
        ) {
            DownloadedAnimeHeaderRow(
                item = item,
                onDeleteAnime = { onDeleteAnime(item.id) },
            )

            if (item.voiceovers.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(8.dp))
                item.voiceovers.forEach { vo ->
                    DownloadedVoiceoverRow(
                        voiceoverName = vo.voiceoverName,
                        quality = vo.quality,
                        episodesCount = vo.episodesCount,
                        sizeBytes = vo.sizeBytes,
                        onDelete = { onDeleteVoiceover(item.id, vo.voiceoverName, vo.quality) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadedAnimeHeaderRow(
    item: StorageAnimeItem,
    onDeleteAnime: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val fallbackPainter = painterResource(Res.drawable.no_cover)
        AsyncImage(
            model = item.posterUrl,
            contentDescription = item.name,
            contentScale = ContentScale.Crop,
            error = fallbackPainter,
            fallback = fallbackPainter,
            modifier =
                Modifier
                    .size(width = 60.dp, height = 90.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
        )

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.russian ?: item.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(Res.string.memory_episodes_count_format, item.episodesCount),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(Res.string.memory_size_format, formatSize(item.sizeBytes)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        val deleteAllDesc = stringResource(Res.string.memory_delete_all)
        ZenithTooltip(text = deleteAllDesc) {
            IconButton(
                onClick = onDeleteAnime,
                modifier = Modifier.zenithPointerHand(),
                colors =
                    IconButtonDefaults.iconButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
            ) {
                Icon(Icons.Outlined.Delete, contentDescription = deleteAllDesc)
            }
        }
    }
}

@Composable
private fun DownloadedVoiceoverRow(
    voiceoverName: String,
    quality: String,
    episodesCount: Int,
    sizeBytes: Long,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "$voiceoverName ($quality)",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(Res.string.memory_vo_episodes_size_format, episodesCount, formatSize(sizeBytes)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        val deleteVoDesc = stringResource(Res.string.memory_delete_voiceover)
        ZenithTooltip(text = deleteVoDesc) {
            IconButton(
                onClick = onDelete,
                colors =
                    IconButtonDefaults.iconButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                modifier = Modifier.minimumInteractiveComponentSize().zenithPointerHand(),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = deleteVoDesc,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
