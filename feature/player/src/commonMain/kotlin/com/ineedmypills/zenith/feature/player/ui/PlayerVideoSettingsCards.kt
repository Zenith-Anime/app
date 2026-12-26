package com.ineedmypills.zenith.feature.player.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.domain.model.AmbientLightMode
import com.ineedmypills.zenith.domain.model.BoundlessAmbientConfig
import com.ineedmypills.zenith.domain.model.BoundlessProjectionMode
import com.ineedmypills.zenith.ui.components.ExpressiveSectionHeader
import com.ineedmypills.zenith.ui.components.zenithFocusRing
import com.ineedmypills.zenith.ui.components.zenithPointerHand
import com.ineedmypills.zenith.ui.theme.zenithMotion
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.player_ambient_boundless_blur
import zenith.core.ui.generated.resources.player_ambient_boundless_desc
import zenith.core.ui.generated.resources.player_ambient_boundless_edge_offset
import zenith.core.ui.generated.resources.player_ambient_boundless_projection_2d
import zenith.core.ui.generated.resources.player_ambient_boundless_projection_3d
import zenith.core.ui.generated.resources.player_ambient_boundless_speed
import zenith.core.ui.generated.resources.player_ambient_boundless_vignette
import zenith.core.ui.generated.resources.player_ambient_intensity_title
import zenith.core.ui.generated.resources.player_ambient_mode_desc
import zenith.core.ui.generated.resources.player_ambient_mode_title
import zenith.core.ui.generated.resources.player_ambient_standard_desc
import zenith.core.ui.generated.resources.player_ambient_type_boundless
import zenith.core.ui.generated.resources.player_ambient_type_standard
import zenith.core.ui.generated.resources.player_ambient_type_youtube
import zenith.core.ui.generated.resources.player_ambient_youtube_desc
import zenith.core.ui.generated.resources.player_deband_light
import zenith.core.ui.generated.resources.player_deband_medium
import zenith.core.ui.generated.resources.player_deband_strong
import zenith.core.ui.generated.resources.player_shader_action_switch_to_hw_copy
import zenith.core.ui.generated.resources.player_tone_mapping_auto
import zenith.core.ui.generated.resources.player_tone_mapping_bt2446a
import zenith.core.ui.generated.resources.player_tone_mapping_mobius
import zenith.core.ui.generated.resources.player_tone_mapping_reinhard
import zenith.core.ui.generated.resources.player_tone_mapping_spline
import zenith.core.ui.generated.resources.player_video_debanding_desc
import zenith.core.ui.generated.resources.player_video_debanding_hw_warning
import zenith.core.ui.generated.resources.player_video_debanding_mode_title
import zenith.core.ui.generated.resources.player_video_debanding_title
import zenith.core.ui.generated.resources.player_video_tone_mapping_desc
import zenith.core.ui.generated.resources.player_video_tone_mapping_hw_warning
import zenith.core.ui.generated.resources.player_video_tone_mapping_title
import kotlin.math.roundToInt

@Composable
internal fun PlayerDebandingSection(
    debandingEnabled: Boolean,
    debandPreset: String,
    isHwDecoder: Boolean,
    onToggleDebanding: (Boolean) -> Unit,
    onPresetChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    onSwitchToHwPlus: (() -> Unit)? = null,
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .zenithFocusRing(shape = MaterialTheme.shapes.small, enabled = !isHwDecoder, focusable = false)
            .toggleable(
                value = debandingEnabled,
                enabled = !isHwDecoder,
                role = Role.Switch,
                onValueChange = onToggleDebanding,
            ).minimumInteractiveComponentSize()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(Res.string.player_video_debanding_title),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (!isHwDecoder) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(Res.string.player_video_debanding_desc),
                style = MaterialTheme.typography.bodySmall,
                color = if (!isHwDecoder) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
            )
            if (isHwDecoder) {
                HwDecoderWarning(
                    warningText = stringResource(Res.string.player_video_debanding_hw_warning),
                    onSwitchToHwPlus = onSwitchToHwPlus,
                )
            }
        }
        Spacer(modifier = Modifier.width(16.dp))
        Switch(
            checked = debandingEnabled,
            enabled = !isHwDecoder,
            onCheckedChange = null,
        )
    }

    if (debandingEnabled && !isHwDecoder) {
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = stringResource(Res.string.player_video_debanding_mode_title),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(6.dp))
        val debandPresets = listOf(
            "light" to Res.string.player_deband_light,
            "medium" to Res.string.player_deband_medium,
            "strong" to Res.string.player_deband_strong,
        )
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            debandPresets.forEach { (presetKey, labelRes) ->
                FilterChip(
                    selected = debandPreset == presetKey,
                    onClick = { onPresetChange(presetKey) },
                    label = {
                        Text(
                            text = stringResource(labelRes),
                            maxLines = 1,
                            softWrap = false,
                        )
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .zenithFocusRing(shape = MaterialTheme.shapes.small, focusable = false),
                )
            }
        }
    }
    }
}

@Composable
internal fun PlayerToneMappingCard(
    toneMappingAlgorithm: String,
    isHwDecoder: Boolean,
    onAlgorithmChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    onSwitchToHwPlus: (() -> Unit)? = null,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ExpressiveSectionHeader(
            text = stringResource(Res.string.player_video_tone_mapping_title),
        )

        PlayerSheetCard {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(Res.string.player_video_tone_mapping_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (!isHwDecoder) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f),
                )
                if (isHwDecoder) {
                    HwDecoderWarning(
                        warningText = stringResource(Res.string.player_video_tone_mapping_hw_warning),
                        onSwitchToHwPlus = onSwitchToHwPlus,
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                ToneMappingChipGroup(
                    toneMappingAlgorithm = toneMappingAlgorithm,
                    enabled = !isHwDecoder,
                    onSelect = onAlgorithmChange,
                )
            }
        }
    }
}

@Composable
private fun HwDecoderWarning(
    warningText: String,
    onSwitchToHwPlus: (() -> Unit)? = null,
) {
    Column(modifier = Modifier.padding(top = 4.dp)) {
        Text(
            text = warningText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
        if (onSwitchToHwPlus != null) {
            TextButton(
                onClick = onSwitchToHwPlus,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .zenithFocusRing(shape = MaterialTheme.shapes.small, focusable = false),
            ) {
                Text(text = stringResource(Res.string.player_shader_action_switch_to_hw_copy))
            }
        }
    }
}

@Composable
private fun ToneMappingChipGroup(
    toneMappingAlgorithm: String,
    enabled: Boolean,
    onSelect: (String) -> Unit,
) {
    val toneMappingAlgorithms = listOf(
        "auto" to Res.string.player_tone_mapping_auto,
        "spline" to Res.string.player_tone_mapping_spline,
        "bt.2446a" to Res.string.player_tone_mapping_bt2446a,
        "mobius" to Res.string.player_tone_mapping_mobius,
        "reinhard" to Res.string.player_tone_mapping_reinhard,
    )
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        toneMappingAlgorithms.forEach { (algoKey, labelRes) ->
            FilterChip(
                selected = toneMappingAlgorithm == algoKey,
                enabled = enabled,
                onClick = { onSelect(algoKey) },
                label = {
                    Text(
                        text = stringResource(labelRes),
                        maxLines = 1,
                        softWrap = false,
                    )
                },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .zenithFocusRing(
                        shape = MaterialTheme.shapes.small,
                        enabled = enabled,
                        focusable = false,
                    ),
            )
        }
    }
}

@Composable
internal fun PlayerAmbientModeCard(
    ambientEnabled: Boolean,
    ambientType: String,
    ambientIntensity: Float,
    boundlessConfig: BoundlessAmbientConfig,
    onToggleAmbient: (Boolean) -> Unit,
    onSelectAmbientType: (String) -> Unit,
    onAmbientIntensityChange: (Float) -> Unit,
    onBoundlessProjectionChange: (String) -> Unit,
    onBoundlessSpeedChange: (Float) -> Unit,
    onBoundlessBlurChange: (Float) -> Unit,
    onBoundlessEdgeOffsetChange: (Float) -> Unit,
    onBoundlessVignetteChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedMode = AmbientLightMode.fromRawId(ambientType)

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ExpressiveSectionHeader(
            text = stringResource(Res.string.player_ambient_mode_title),
        )

        PlayerSheetCard {
            AmbientModeCardContent(
                ambientEnabled = ambientEnabled,
                selectedMode = selectedMode,
                ambientIntensity = ambientIntensity,
                boundlessConfig = boundlessConfig,
                onToggleAmbient = onToggleAmbient,
                onSelectAmbientType = onSelectAmbientType,
                onAmbientIntensityChange = onAmbientIntensityChange,
                onBoundlessProjectionChange = onBoundlessProjectionChange,
                onBoundlessSpeedChange = onBoundlessSpeedChange,
                onBoundlessBlurChange = onBoundlessBlurChange,
                onBoundlessEdgeOffsetChange = onBoundlessEdgeOffsetChange,
                onBoundlessVignetteChange = onBoundlessVignetteChange,
            )
        }
    }
}

@Composable
private fun AmbientModeCardContent(
    ambientEnabled: Boolean,
    selectedMode: AmbientLightMode,
    ambientIntensity: Float,
    boundlessConfig: BoundlessAmbientConfig,
    onToggleAmbient: (Boolean) -> Unit,
    onSelectAmbientType: (String) -> Unit,
    onAmbientIntensityChange: (Float) -> Unit,
    onBoundlessProjectionChange: (String) -> Unit,
    onBoundlessSpeedChange: (Float) -> Unit,
    onBoundlessBlurChange: (Float) -> Unit,
    onBoundlessEdgeOffsetChange: (Float) -> Unit,
    onBoundlessVignetteChange: (Float) -> Unit,
) {
    val motion = MaterialTheme.zenithMotion
    Column(modifier = Modifier.padding(16.dp)) {
        AmbientModeToggleRow(
            ambientEnabled = ambientEnabled,
            onToggle = onToggleAmbient,
        )

        AnimatedVisibility(
            visible = ambientEnabled,
            enter = fadeIn(motion.fastEffects()) + expandVertically(motion.defaultSpatial()),
            exit = fadeOut(motion.fastEffects()) + shrinkVertically(motion.defaultSpatial()),
        ) {
            AmbientModeOptions(
                selectedMode = selectedMode,
                ambientIntensity = ambientIntensity,
                boundlessConfig = boundlessConfig,
                onSelectAmbientType = onSelectAmbientType,
                onAmbientIntensityChange = onAmbientIntensityChange,
                onBoundlessProjectionChange = onBoundlessProjectionChange,
                onBoundlessSpeedChange = onBoundlessSpeedChange,
                onBoundlessBlurChange = onBoundlessBlurChange,
                onBoundlessEdgeOffsetChange = onBoundlessEdgeOffsetChange,
                onBoundlessVignetteChange = onBoundlessVignetteChange,
            )
        }
    }
}

@Composable
private fun AmbientModeToggleRow(
    ambientEnabled: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .zenithPointerHand()
            .zenithFocusRing(shape = MaterialTheme.shapes.small, focusable = false)
            .toggleable(
                value = ambientEnabled,
                role = Role.Switch,
                onValueChange = onToggle,
            ).minimumInteractiveComponentSize()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(Res.string.player_ambient_mode_title),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(Res.string.player_ambient_mode_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Switch(
            checked = ambientEnabled,
            onCheckedChange = null,
        )
    }
}

@Composable
private fun AmbientModeOptions(
    selectedMode: AmbientLightMode,
    ambientIntensity: Float,
    boundlessConfig: BoundlessAmbientConfig,
    onSelectAmbientType: (String) -> Unit,
    onAmbientIntensityChange: (Float) -> Unit,
    onBoundlessProjectionChange: (String) -> Unit,
    onBoundlessSpeedChange: (Float) -> Unit,
    onBoundlessBlurChange: (Float) -> Unit,
    onBoundlessEdgeOffsetChange: (Float) -> Unit,
    onBoundlessVignetteChange: (Float) -> Unit,
) {
    val motion = MaterialTheme.zenithMotion
    Column {
        Spacer(modifier = Modifier.height(12.dp))

        AmbientModeSegmentedRow(
            selectedMode = selectedMode,
            onSelect = onSelectAmbientType,
        )

        Spacer(modifier = Modifier.height(8.dp))

        val modeDescRes = when (selectedMode) {
            AmbientLightMode.STANDARD -> Res.string.player_ambient_standard_desc
            AmbientLightMode.YOUTUBE -> Res.string.player_ambient_youtube_desc
            AmbientLightMode.BOUNDLESS -> Res.string.player_ambient_boundless_desc
        }
        Text(
            text = stringResource(modeDescRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.height(12.dp))

        AmbientLabeledSlider(
            label = "${stringResource(Res.string.player_ambient_intensity_title)}: ${(ambientIntensity * 100).roundToInt()}%",
            value = ambientIntensity,
            valueRange = 0.2f..1.0f,
            onValueChange = onAmbientIntensityChange,
        )

        AnimatedVisibility(
            visible = selectedMode == AmbientLightMode.BOUNDLESS,
            enter = fadeIn(motion.fastEffects()) + expandVertically(motion.defaultSpatial()),
            exit = fadeOut(motion.fastEffects()) + shrinkVertically(motion.defaultSpatial()),
        ) {
            BoundlessAmbientOptions(
                boundlessConfig = boundlessConfig,
                onProjectionChange = onBoundlessProjectionChange,
                onSpeedChange = onBoundlessSpeedChange,
                onBlurChange = onBoundlessBlurChange,
                onEdgeOffsetChange = onBoundlessEdgeOffsetChange,
                onVignetteChange = onBoundlessVignetteChange,
            )
        }
    }
}

@Composable
private fun AmbientModeSegmentedRow(
    selectedMode: AmbientLightMode,
    onSelect: (String) -> Unit,
) {
    val ambientModes = listOf(
        AmbientLightMode.STANDARD,
        AmbientLightMode.YOUTUBE,
        AmbientLightMode.BOUNDLESS,
    )
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
    ) {
        ambientModes.forEachIndexed { index, mode ->
            val isSelected = selectedMode == mode
            val labelRes = when (mode) {
                AmbientLightMode.STANDARD -> Res.string.player_ambient_type_standard
                AmbientLightMode.YOUTUBE -> Res.string.player_ambient_type_youtube
                AmbientLightMode.BOUNDLESS -> Res.string.player_ambient_type_boundless
            }
            val shape = SegmentedButtonDefaults.itemShape(index = index, count = ambientModes.size)
            SegmentedButton(
                selected = isSelected,
                onClick = { onSelect(mode.rawId) },
                shape = shape,
                colors = playerSheetSegmentedColors(),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .zenithPointerHand()
                    .zenithFocusRing(shape = shape, focusable = false),
            ) {
                Text(
                    text = stringResource(labelRes),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun BoundlessAmbientOptions(
    boundlessConfig: BoundlessAmbientConfig,
    onProjectionChange: (String) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onBlurChange: (Float) -> Unit,
    onEdgeOffsetChange: (Float) -> Unit,
    onVignetteChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Spacer(modifier = Modifier.height(4.dp))
        val projections = listOf(
            BoundlessProjectionMode.PERSPECTIVE_3D to Res.string.player_ambient_boundless_projection_3d,
            BoundlessProjectionMode.CARDINAL_2D to Res.string.player_ambient_boundless_projection_2d,
        )
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
        ) {
            projections.forEachIndexed { index, (projMode, labelRes) ->
                val shape = SegmentedButtonDefaults.itemShape(index = index, count = projections.size)
                SegmentedButton(
                    selected = boundlessConfig.projectionMode == projMode,
                    onClick = { onProjectionChange(projMode.rawId) },
                    shape = shape,
                    colors = playerSheetSegmentedColors(),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .zenithPointerHand()
                        .zenithFocusRing(shape = shape, focusable = false),
                ) {
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        AmbientLabeledSlider(
            label = "${stringResource(Res.string.player_ambient_boundless_speed)}: ${(boundlessConfig.speedPxPerFrame / 4f * 100).roundToInt()}%",
            value = boundlessConfig.speedPxPerFrame,
            valueRange = 1.0f..10.0f,
            onValueChange = onSpeedChange,
        )
        AmbientLabeledSlider(
            label = "${stringResource(Res.string.player_ambient_boundless_blur)}: ${boundlessConfig.blurDp.roundToInt()} dp",
            value = boundlessConfig.blurDp,
            valueRange = 0.0f..16.0f,
            onValueChange = onBlurChange,
        )
        AmbientLabeledSlider(
            label = "${stringResource(Res.string.player_ambient_boundless_edge_offset)}: ${(boundlessConfig.edgeOffsetFraction * 1000).roundToInt() / 10f}%",
            value = boundlessConfig.edgeOffsetFraction,
            valueRange = 0.0f..0.08f,
            onValueChange = onEdgeOffsetChange,
        )
        AmbientLabeledSlider(
            label = "${stringResource(Res.string.player_ambient_boundless_vignette)}: ${(boundlessConfig.vignetteStrength * 100).roundToInt()}%",
            value = boundlessConfig.vignetteStrength,
            valueRange = 0.0f..1.0f,
            onValueChange = onVignetteChange,
        )
    }
}

@Composable
private fun AmbientLabeledSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val sliderState = androidx.compose.runtime.remember {
            androidx.compose.material3.SliderState(
                value = value,
                trackRange = valueRange,
            )
        }
        sliderState.value = value
        Slider(
            state = sliderState,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth().zenithPointerHand(),
        )
    }
}
