package com.ineedmypills.zenith.feature.player.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.domain.model.PlaybackMode
import com.ineedmypills.zenith.domain.model.TranslationGroup
import com.ineedmypills.zenith.domain.model.TranslationType
import com.ineedmypills.zenith.domain.model.VideoSource
import com.ineedmypills.zenith.domain.model.episodeRangeSummary
import com.ineedmypills.zenith.domain.model.groupEpisodeRangeSummary
import com.ineedmypills.zenith.feature.player.component.PlayerComponent
import com.ineedmypills.zenith.feature.player.store.PlayerStore
import com.ineedmypills.zenith.ui.components.DubbingStudioLogo
import com.ineedmypills.zenith.ui.components.DubbingStudioLogos
import com.ineedmypills.zenith.ui.components.ExpressiveSectionHeader
import com.ineedmypills.zenith.ui.components.LocalizationEpisodeRangeBadge
import com.ineedmypills.zenith.ui.components.LocalizationTypeBadge
import com.ineedmypills.zenith.ui.components.LocalizationTypeSummaryChip
import com.ineedmypills.zenith.ui.components.formatEpisodeRangeLabel
import com.ineedmypills.zenith.ui.components.zenithFocusRing
import com.ineedmypills.zenith.ui.components.zenithPointerHand
import com.ineedmypills.zenith.ui.theme.LocalEmphasizedTypography
import com.ineedmypills.zenith.ui.theme.zenithMotion
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.player_audio_detecting_tracks
import zenith.core.ui.generated.resources.player_audio_effects_title
import zenith.core.ui.generated.resources.player_audio_embedded_tracks_title
import zenith.core.ui.generated.resources.player_audio_normalization_desc
import zenith.core.ui.generated.resources.player_audio_normalization_title
import zenith.core.ui.generated.resources.player_audio_section_title
import zenith.core.ui.generated.resources.player_audio_stream_source
import zenith.core.ui.generated.resources.player_audio_subtitles_count_format
import zenith.core.ui.generated.resources.player_audio_subtitles_not_found
import zenith.core.ui.generated.resources.player_audio_track_format
import zenith.core.ui.generated.resources.player_audio_voiceover_count_format
import zenith.core.ui.generated.resources.player_audio_voiceover_not_found

@Composable
internal fun PlayerAudioSettingsTab(
    component: PlayerComponent,
    state: PlayerStore.State,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    val volumeNorm by component.playerSettingsManager.volumeNormalization.collectAsState()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.playbackMode == PlaybackMode.STREAMING) {
            StreamingAudioSection(
                translationGroups = state.translationGroups.toImmutableList(),
                selectedTranslation = state.selectedTranslation,
                selectedPlayer = state.selectedPlayer,
                onSelectTranslation = { group ->
                    component.onIntent(
                        PlayerStore.Intent.SelectTranslation(
                            translation = group,
                            currentPositionMs = component.player.currentPosition.value,
                        ),
                    )
                },
                onSelectPlayer = { player ->
                    component.onIntent(
                        PlayerStore.Intent.SelectPlayer(
                            player = player,
                            currentPositionMs = component.player.currentPosition.value,
                        ),
                    )
                },
            )
        } else {
            EmbeddedAudioTracksSection(component = component)
        }

        AudioEffectsSection(
            volumeNorm = volumeNorm,
            onToggleVolumeNorm = { enabled ->
                component.playerSettingsManager.setVolumeNormalization(enabled)
                component.player.updateVolumeNormalization(enabled)
            },
        )
    }
}

@Composable
private fun StreamingAudioSection(
    translationGroups: ImmutableList<TranslationGroup>,
    selectedTranslation: TranslationGroup?,
    selectedPlayer: VideoSource?,
    onSelectTranslation: (TranslationGroup) -> Unit,
    onSelectPlayer: (VideoSource) -> Unit,
) {
    val dubGroups = remember(translationGroups) {
        translationGroups.filter { it.type != TranslationType.SUB }.toImmutableList()
    }
    val subGroups = remember(translationGroups) {
        translationGroups.filter { it.type == TranslationType.SUB }.toImmutableList()
    }
    val hasBothTabs = subGroups.isNotEmpty() && dubGroups.isNotEmpty()

    var selectedTab by remember(selectedTranslation) {
        mutableIntStateOf(
            if (selectedTranslation?.type == TranslationType.SUB && subGroups.isNotEmpty()) 1 else 0,
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ExpressiveSectionHeader(
            text = stringResource(Res.string.player_audio_section_title),
        )

        TranslationTypeSummaryRow(
            translationGroups = translationGroups,
            hasBothTabs = hasBothTabs,
            selectedTab = selectedTab,
            onSelectTab = { selectedTab = it },
        )

        if (hasBothTabs) {
            TranslationModeSegmentedRow(
                dubCount = dubGroups.size,
                subCount = subGroups.size,
                selectedTab = selectedTab,
                onSelectTab = { selectedTab = it },
            )
        }

        val activeGroups = if (selectedTab == 1 && subGroups.isNotEmpty()) subGroups else dubGroups
        if (activeGroups.isEmpty()) {
            PlayerSheetCard {
                Text(
                    text = if (selectedTab == 1) {
                        stringResource(Res.string.player_audio_subtitles_not_found)
                    } else {
                        stringResource(Res.string.player_audio_voiceover_not_found)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                activeGroups.forEachIndexed { index, group ->
                    TranslationGroupRow(
                        group = group,
                        isSelected = group.name == selectedTranslation?.name,
                        index = index,
                        count = activeGroups.size,
                        selectedPlayer = selectedPlayer,
                        onSelectTranslation = { onSelectTranslation(group) },
                        onSelectPlayer = onSelectPlayer,
                    )
                }
            }
        }
    }
}

@Composable
private fun TranslationTypeSummaryRow(
    translationGroups: ImmutableList<TranslationGroup>,
    hasBothTabs: Boolean,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
) {
    val typeSummaries = remember(translationGroups) {
        val typeOrder = listOf(
            TranslationType.DUB,
            TranslationType.VO,
            TranslationType.SUB,
            TranslationType.ORIGINAL,
        )
        typeOrder.mapNotNull { type ->
            val groupsOfType = translationGroups.filter { group -> group.type == type }
            val summary = groupsOfType.groupEpisodeRangeSummary() ?: return@mapNotNull null
            type to summary
        }
    }

    if (typeSummaries.isNotEmpty()) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            typeSummaries.forEach { (type, summary) ->
                val targetTab = if (type == TranslationType.SUB) 1 else 0
                LocalizationTypeSummaryChip(
                    type = type,
                    summary = summary,
                    selected = hasBothTabs && selectedTab == targetTab,
                    onClick = if (hasBothTabs) {
                        { onSelectTab(targetTab) }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

@Composable
private fun TranslationModeSegmentedRow(
    dubCount: Int,
    subCount: Int,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
    ) {
        val dubShape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
        val subShape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
        val segmentedColors = playerSheetSegmentedColors()
        SegmentedButton(
            selected = selectedTab == 0,
            onClick = { onSelectTab(0) },
            shape = dubShape,
            colors = segmentedColors,
            modifier = Modifier.zenithFocusRing(shape = dubShape, focusable = false),
            label = {
                Text(
                    text = stringResource(Res.string.player_audio_voiceover_count_format, dubCount),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            },
        )
        SegmentedButton(
            selected = selectedTab == 1,
            onClick = { onSelectTab(1) },
            shape = subShape,
            colors = segmentedColors,
            modifier = Modifier.zenithFocusRing(shape = subShape, focusable = false),
            label = {
                Text(
                    text = stringResource(Res.string.player_audio_subtitles_count_format, subCount),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            },
        )
    }
}

@Composable
private fun EmbeddedAudioTracksSection(
    component: PlayerComponent,
) {
    val audioTracks by component.player.audioTracks.collectAsState()

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ExpressiveSectionHeader(
            text = stringResource(Res.string.player_audio_embedded_tracks_title),
        )

        if (audioTracks.isEmpty()) {
            PlayerSheetCard {
                Text(
                    text = stringResource(Res.string.player_audio_detecting_tracks),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                audioTracks.forEachIndexed { index, track ->
                    PlayerExpressiveOptionRow(
                        selected = track.isSelected,
                        title = track.name.ifBlank {
                            stringResource(Res.string.player_audio_track_format, track.index)
                        },
                        index = index,
                        count = audioTracks.size,
                        onClick = { component.player.selectAudioTrack(track.index) },
                    )
                }
            }
        }
    }
}

@Composable
private fun AudioEffectsSection(
    volumeNorm: Boolean,
    onToggleVolumeNorm: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ExpressiveSectionHeader(
            text = stringResource(Res.string.player_audio_effects_title),
        )

        PlayerSheetCard {
            VolumeNormalizationRow(
                volumeNorm = volumeNorm,
                onToggle = onToggleVolumeNorm,
            )
        }
    }
}

@Composable
private fun VolumeNormalizationRow(
    volumeNorm: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .zenithPointerHand()
            .zenithFocusRing(shape = RoundedCornerShape(20.dp), focusable = false)
            .toggleable(
                value = volumeNorm,
                role = Role.Switch,
                onValueChange = onToggle,
            ).minimumInteractiveComponentSize()
            .padding(16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(Res.string.player_audio_normalization_title),
                style = LocalEmphasizedTypography.current.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(Res.string.player_audio_normalization_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Switch(
            checked = volumeNorm,
            onCheckedChange = null,
        )
    }
}

@Composable
private fun TranslationGroupRow(
    group: TranslationGroup,
    isSelected: Boolean,
    index: Int,
    count: Int,
    selectedPlayer: VideoSource?,
    onSelectTranslation: () -> Unit,
    onSelectPlayer: (VideoSource) -> Unit,
) {
    val motion = MaterialTheme.zenithMotion
    val usesHaze = LocalPlayerSheetUsesHaze.current

    val targetContainerColor = when {
        isSelected && usesHaze -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.88f)
        isSelected -> MaterialTheme.colorScheme.secondaryContainer
        else -> playerSheetCardColor()
    }
    val containerColor by animateColorAsState(
        targetValue = targetContainerColor,
        animationSpec = motion.fastEffects(),
        label = "TranslationRowContainerColor",
    )
    val titleColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
        animationSpec = motion.fastEffects(),
        label = "TranslationRowTitleColor",
    )
    val topRadius by animateDpAsState(
        targetValue = when {
            count <= 1 || index == 0 -> 20.dp
            isSelected -> 16.dp
            else -> 4.dp
        },
        animationSpec = motion.fastSpatial(),
        label = "TranslationRowTopRadius",
    )
    val bottomRadius by animateDpAsState(
        targetValue = when {
            count <= 1 || index == count - 1 -> 20.dp
            isSelected -> 16.dp
            else -> 4.dp
        },
        animationSpec = motion.fastSpatial(),
        label = "TranslationRowBottomRadius",
    )
    val shape = RoundedCornerShape(
        topStart = topRadius,
        topEnd = topRadius,
        bottomStart = bottomRadius,
        bottomEnd = bottomRadius,
    )
    val border = if (isSelected) {
        BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    } else {
        playerSheetCardBorder()
    }

    Surface(
        shape = shape,
        color = containerColor,
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            TranslationGroupHeaderRow(
                group = group,
                isSelected = isSelected,
                shape = shape,
                containerColor = containerColor,
                titleColor = titleColor,
                onSelectTranslation = onSelectTranslation,
            )

            AnimatedVisibility(visible = isSelected && group.players.size > 1) {
                TranslationPlayersList(
                    players = group.players.toImmutableList(),
                    selectedPlayer = selectedPlayer,
                    usesHaze = usesHaze,
                    onSelectPlayer = onSelectPlayer,
                )
            }
        }
    }
}

@Composable
private fun TranslationGroupHeaderRow(
    group: TranslationGroup,
    isSelected: Boolean,
    shape: RoundedCornerShape,
    containerColor: Color,
    titleColor: Color,
    onSelectTranslation: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .zenithPointerHand()
            .zenithFocusRing(shape = shape, focusable = false)
            .selectable(
                selected = isSelected,
                role = Role.RadioButton,
                onClick = onSelectTranslation,
            ).minimumInteractiveComponentSize()
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        if (group.studios.isNotEmpty()) {
            DubbingStudioLogos(
                studios = group.studios.toImmutableList(),
                size = 34.dp,
                cutoutColor = containerColor,
            )
        } else {
            DubbingStudioLogo(
                translationName = group.name,
                size = 34.dp,
                cutoutColor = containerColor,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        TranslationGroupInfoColumn(
            group = group,
            isSelected = isSelected,
            titleColor = titleColor,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        RadioButton(
            selected = isSelected,
            onClick = null,
            colors = RadioButtonDefaults.colors(
                selectedColor = MaterialTheme.colorScheme.primary,
                unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        )
    }
}

@Composable
private fun TranslationGroupInfoColumn(
    group: TranslationGroup,
    isSelected: Boolean,
    titleColor: Color,
    modifier: Modifier = Modifier,
) {
    val providers = remember(group.players) {
        group.players.map { it.name.ifBlank { it.providerId.value } }.distinct()
    }
    val episodeSummary = remember(group.players) { group.episodeRangeSummary() }

    Column(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = group.name,
                style = if (isSelected) {
                    LocalEmphasizedTypography.current.titleSmall
                } else {
                    MaterialTheme.typography.titleSmall
                },
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            LocalizationTypeBadge(group.type)
        }

        Spacer(modifier = Modifier.height(4.dp))

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (episodeSummary != null) {
                LocalizationEpisodeRangeBadge(
                    summary = episodeSummary,
                    emphasized = isSelected,
                )
            }
            providers.forEach { providerName ->
                ProviderBadge(name = providerName)
            }
        }
    }
}

@Composable
private fun TranslationPlayersList(
    players: ImmutableList<VideoSource>,
    selectedPlayer: VideoSource?,
    usesHaze: Boolean,
    onSelectPlayer: (VideoSource) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, bottom = 12.dp, top = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(
                    alpha = if (usesHaze) 0.55f else 0.85f,
                ),
            ).selectableGroup()
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(Res.string.player_audio_stream_source),
            style = LocalEmphasizedTypography.current.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
        players.forEach { player ->
            val isPlayerSelected = selectedPlayer != null &&
                selectedPlayer.name == player.name &&
                selectedPlayer.providerId == player.providerId
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .zenithPointerHand()
                    .zenithFocusRing(shape = RoundedCornerShape(8.dp), focusable = false)
                    .selectable(
                        selected = isPlayerSelected,
                        role = Role.RadioButton,
                        onClick = { onSelectPlayer(player) },
                    ).minimumInteractiveComponentSize()
                    .padding(vertical = 4.dp, horizontal = 6.dp),
            ) {
                RadioButton(
                    selected = isPlayerSelected,
                    onClick = null,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = player.name.ifBlank { player.providerId.value },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (isPlayerSelected) FontWeight.Bold else FontWeight.Normal,
                    color = if (isPlayerSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.weight(1f))
                val playerRange = remember(player.episodes) { player.episodeRangeSummary() }
                if (playerRange != null) {
                    Text(
                        text = formatEpisodeRangeLabel(playerRange),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProviderBadge(name: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
