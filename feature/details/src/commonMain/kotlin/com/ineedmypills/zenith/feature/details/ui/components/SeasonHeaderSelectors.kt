package com.ineedmypills.zenith.feature.details.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.domain.model.DubbingStudio
import com.ineedmypills.zenith.domain.model.TranslationType
import com.ineedmypills.zenith.domain.model.VideoSource
import com.ineedmypills.zenith.domain.model.episodeRangeSummary
import com.ineedmypills.zenith.ui.components.DubbingStudioLogo
import com.ineedmypills.zenith.ui.components.DubbingStudioLogos
import com.ineedmypills.zenith.ui.components.LocalizationEpisodeRangeBadge
import com.ineedmypills.zenith.ui.components.LocalizationTypeBadge
import com.ineedmypills.zenith.ui.components.zenithFocusRing
import com.ineedmypills.zenith.ui.components.zenithPointerHand
import com.ineedmypills.zenith.ui.theme.LocalEmphasizedTypography
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.season_selector_quality
import zenith.core.ui.generated.resources.season_selector_voiceover

@Composable
internal fun SeasonHeaderSelectors(
    sources: ImmutableList<VideoSource>,
    isLoading: Boolean,
    selectedVoiceover: String?,
    onVoiceoverSelect: (String) -> Unit,
    selectedQuality: String?,
    onQualitySelect: (String) -> Unit,
    balancedStudios: ImmutableMap<String, List<DubbingStudio>> = persistentMapOf(),
) {
    if (sources.isEmpty() || isLoading) return

    val selectedSource = sources.find { it.translationName == selectedVoiceover }
    val availableQualities =
        remember(selectedSource) {
            val sourceQualities = selectedSource?.qualities?.keys?.toList()
            val resolved =
                if (!sourceQualities.isNullOrEmpty()) {
                    sourceQualities
                } else {
                    selectedSource
                        ?.episodes
                        ?.firstOrNull()
                        ?.quality
                        ?.keys
                        ?.toList()
                        ?: listOf("1080p", "720p", "480p", "360p")
                }
            resolved.toImmutableList()
        }

    val currentOnQualitySelect by rememberUpdatedState(onQualitySelect)

    LaunchedEffect(availableQualities) {
        if (selectedQuality == null || !availableQualities.contains(selectedQuality)) {
            availableQualities.firstOrNull()?.let { currentOnQualitySelect(it) }
        }
    }

    val selectorShape = MaterialTheme.shapes.small
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(top = 4.dp),
    ) {
        VoiceoverSelector(
            sources = sources,
            selectedVoiceover = selectedVoiceover,
            balancedStudios = balancedStudios,
            selectorShape = selectorShape,
            onSelect = onVoiceoverSelect,
        )

        if (availableQualities.isNotEmpty()) {
            QualitySelector(
                availableQualities = availableQualities,
                selectedQuality = selectedQuality,
                selectorShape = selectorShape,
                onSelect = onQualitySelect,
            )
        }
    }
}

@Composable
private fun VoiceoverSelector(
    sources: ImmutableList<VideoSource>,
    selectedVoiceover: String?,
    balancedStudios: ImmutableMap<String, List<DubbingStudio>>,
    selectorShape: Shape,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedSource = sources.find { it.translationName == selectedVoiceover }
    val selectedRange = remember(selectedSource) { selectedSource?.episodeRangeSummary() }
    var voiceoverExpanded by rememberSaveable { mutableStateOf(false) }
    val voiceoverInteraction = remember { MutableInteractionSource() }

    Box(modifier = modifier) {
        Surface(
            onClick = { voiceoverExpanded = true },
            interactionSource = voiceoverInteraction,
            shape = selectorShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier =
                Modifier
                    .minimumInteractiveComponentSize()
                    .zenithPointerHand()
                    .zenithFocusRing(
                        shape = selectorShape,
                        interactionSource = voiceoverInteraction,
                        focusable = false,
                    ),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                if (selectedVoiceover != null) {
                    TranslationLogo(
                        translationName = selectedVoiceover,
                        studios = balancedStudios[selectedVoiceover].orEmpty().toImmutableList(),
                        size = 18.dp,
                        modifier = Modifier.padding(end = 6.dp),
                    )
                }
                Text(
                    text = selectedVoiceover ?: stringResource(Res.string.season_selector_voiceover),
                    style = MaterialTheme.typography.labelMedium,
                )
                if (selectedRange != null) {
                    Spacer(modifier = Modifier.width(6.dp))
                    LocalizationEpisodeRangeBadge(
                        summary = selectedRange,
                        emphasized = true,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
        DropdownMenu(
            expanded = voiceoverExpanded,
            onDismissRequest = { voiceoverExpanded = false },
        ) {
            sources.forEach { source ->
                VoiceoverDropdownItem(
                    source = source,
                    isSelected = source.translationName == selectedVoiceover,
                    studios = balancedStudios[source.translationName].orEmpty().toImmutableList(),
                    onClick = {
                        onSelect(source.translationName)
                        voiceoverExpanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun VoiceoverDropdownItem(
    source: VideoSource,
    isSelected: Boolean,
    studios: ImmutableList<DubbingStudio>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sourceRange = remember(source.episodes) { source.episodeRangeSummary() }
    DropdownMenuItem(
        leadingIcon = {
            TranslationLogo(
                translationName = source.translationName,
                studios = studios,
                size = 20.dp,
            )
        },
        text = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = source.translationName,
                    style =
                        if (isSelected) {
                            LocalEmphasizedTypography.current.bodyMedium
                        } else {
                            MaterialTheme.typography.bodyMedium
                        },
                )
                if (source.translationType != TranslationType.UNKNOWN) {
                    LocalizationTypeBadge(type = source.translationType)
                }
            }
        },
        trailingIcon =
            sourceRange?.let { range ->
                {
                    LocalizationEpisodeRangeBadge(
                        summary = range,
                        emphasized = isSelected,
                    )
                }
            },
        onClick = onClick,
        modifier = modifier.zenithPointerHand(),
    )
}

@Composable
private fun QualitySelector(
    availableQualities: ImmutableList<String>,
    selectedQuality: String?,
    selectorShape: Shape,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var qualityExpanded by rememberSaveable { mutableStateOf(false) }
    val qualityInteraction = remember { MutableInteractionSource() }

    Box(modifier = modifier) {
        Surface(
            onClick = { qualityExpanded = true },
            interactionSource = qualityInteraction,
            shape = selectorShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier =
                Modifier
                    .minimumInteractiveComponentSize()
                    .zenithPointerHand()
                    .zenithFocusRing(
                        shape = selectorShape,
                        interactionSource = qualityInteraction,
                        focusable = false,
                    ),
        ) {
            Text(
                text = selectedQuality ?: stringResource(Res.string.season_selector_quality),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
        DropdownMenu(
            expanded = qualityExpanded,
            onDismissRequest = { qualityExpanded = false },
        ) {
            availableQualities.forEach { qual ->
                DropdownMenuItem(
                    text = { Text(qual) },
                    onClick = {
                        onSelect(qual)
                        qualityExpanded = false
                    },
                    modifier = Modifier.zenithPointerHand(),
                )
            }
        }
    }
}

@Composable
private fun TranslationLogo(
    translationName: String,
    studios: ImmutableList<DubbingStudio>,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    if (studios.isNotEmpty()) {
        DubbingStudioLogos(
            studios = studios.toImmutableList(),
            size = size,
            modifier = modifier,
        )
    } else {
        DubbingStudioLogo(
            translationName = translationName,
            size = size,
            modifier = modifier,
        )
    }
}
