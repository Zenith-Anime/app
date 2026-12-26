package com.ineedmypills.zenith.feature.player.ui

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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.domain.model.InterpolationTargetFps
import com.ineedmypills.zenith.domain.model.MpvTemporalConfig
import com.ineedmypills.zenith.domain.model.MpvTemporalTscale
import com.ineedmypills.zenith.domain.model.MvToolsConfig
import com.ineedmypills.zenith.domain.model.MvToolsPreset
import com.ineedmypills.zenith.domain.model.RifeConfig
import com.ineedmypills.zenith.domain.model.RifeModel
import com.ineedmypills.zenith.ui.components.zenithFocusRing
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.interpolation_mvtools_preset_anime
import zenith.core.ui.generated.resources.interpolation_mvtools_preset_balanced
import zenith.core.ui.generated.resources.interpolation_mvtools_preset_max
import zenith.core.ui.generated.resources.interpolation_mvtools_preset_title
import zenith.core.ui.generated.resources.interpolation_rife_model_anime
import zenith.core.ui.generated.resources.interpolation_rife_model_lite
import zenith.core.ui.generated.resources.interpolation_rife_model_title
import zenith.core.ui.generated.resources.interpolation_rife_model_v4
import zenith.core.ui.generated.resources.interpolation_rife_scdetect_desc
import zenith.core.ui.generated.resources.interpolation_rife_scdetect_title
import zenith.core.ui.generated.resources.interpolation_target_fps_2x
import zenith.core.ui.generated.resources.interpolation_target_fps_60
import zenith.core.ui.generated.resources.interpolation_target_fps_title
import zenith.core.ui.generated.resources.interpolation_tscale_clamp_desc
import zenith.core.ui.generated.resources.interpolation_tscale_clamp_title
import zenith.core.ui.generated.resources.interpolation_tscale_title
import zenith.core.ui.generated.resources.settings_mpv_interpolation_mode_linear
import zenith.core.ui.generated.resources.settings_mpv_interpolation_mode_mitchell
import zenith.core.ui.generated.resources.settings_mpv_interpolation_mode_oversample
import zenith.core.ui.generated.resources.settings_mpv_interpolation_mode_sphinx

@Composable
internal fun MpvTemporalOptionsCard(
    config: MpvTemporalConfig,
    onConfigChange: (MpvTemporalConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    PlayerSheetCard(modifier = modifier) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(Res.string.interpolation_tscale_title),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(6.dp))
            TscaleModeChipGroup(
                selectedMode = config.tscale,
                onSelect = { onConfigChange(config.copy(tscale = it)) },
            )

            Spacer(modifier = Modifier.height(16.dp))

            InterpolationToggleRow(
                title = stringResource(Res.string.interpolation_tscale_clamp_title),
                description = stringResource(Res.string.interpolation_tscale_clamp_desc),
                checked = config.tscaleClamp,
                onToggle = { onConfigChange(config.copy(tscaleClamp = it)) },
            )
        }
    }
}

@Composable
internal fun MvToolsOptionsCard(
    config: MvToolsConfig,
    onConfigChange: (MvToolsConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    PlayerSheetCard(modifier = modifier) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(Res.string.interpolation_target_fps_title),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(6.dp))
            TargetFpsSegmentedRow(
                selectedFps = config.targetFps,
                onSelect = { onConfigChange(config.copy(targetFps = it)) },
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = stringResource(Res.string.interpolation_mvtools_preset_title),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(6.dp))
            MvToolsPresetChipGroup(
                selectedPreset = config.preset,
                onSelect = { onConfigChange(config.copy(preset = it)) },
            )
        }
    }
}

@Composable
internal fun RifeOptionsCard(
    config: RifeConfig,
    onConfigChange: (RifeConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    PlayerSheetCard(modifier = modifier) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(Res.string.interpolation_target_fps_title),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(6.dp))
            TargetFpsSegmentedRow(
                selectedFps = config.targetFps,
                onSelect = { onConfigChange(config.copy(targetFps = it)) },
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = stringResource(Res.string.interpolation_rife_model_title),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(6.dp))
            RifeModelSegmentedRow(
                selectedModel = config.model,
                onSelect = { onConfigChange(config.copy(model = it)) },
            )

            Spacer(modifier = Modifier.height(16.dp))

            InterpolationToggleRow(
                title = stringResource(Res.string.interpolation_rife_scdetect_title),
                description = stringResource(Res.string.interpolation_rife_scdetect_desc),
                checked = config.sceneDetect,
                onToggle = { onConfigChange(config.copy(sceneDetect = it)) },
            )
        }
    }
}

@Composable
private fun TscaleModeChipGroup(
    selectedMode: MpvTemporalTscale,
    onSelect: (MpvTemporalTscale) -> Unit,
) {
    val tscaleModes = listOf(
        MpvTemporalTscale.OVERSAMPLE to Res.string.settings_mpv_interpolation_mode_oversample,
        MpvTemporalTscale.SPHINX to Res.string.settings_mpv_interpolation_mode_sphinx,
        MpvTemporalTscale.MITCHELL to Res.string.settings_mpv_interpolation_mode_mitchell,
        MpvTemporalTscale.LINEAR to Res.string.settings_mpv_interpolation_mode_linear,
    )
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        tscaleModes.forEach { (mode, labelRes) ->
            FilterChip(
                selected = selectedMode == mode,
                onClick = { onSelect(mode) },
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

@Composable
private fun MvToolsPresetChipGroup(
    selectedPreset: MvToolsPreset,
    onSelect: (MvToolsPreset) -> Unit,
) {
    val presets = listOf(
        MvToolsPreset.BALANCED to Res.string.interpolation_mvtools_preset_balanced,
        MvToolsPreset.ANIME_SMOOTH to Res.string.interpolation_mvtools_preset_anime,
        MvToolsPreset.MAX_SMOOTH to Res.string.interpolation_mvtools_preset_max,
    )
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        presets.forEach { (preset, labelRes) ->
            FilterChip(
                selected = selectedPreset == preset,
                onClick = { onSelect(preset) },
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

@Composable
private fun TargetFpsSegmentedRow(
    selectedFps: InterpolationTargetFps,
    onSelect: (InterpolationTargetFps) -> Unit,
) {
    val targetFpsOptions = listOf(
        InterpolationTargetFps.FPS_2X to Res.string.interpolation_target_fps_2x,
        InterpolationTargetFps.FPS_60 to Res.string.interpolation_target_fps_60,
    )
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
    ) {
        targetFpsOptions.forEachIndexed { index, (fps, labelRes) ->
            val shape = SegmentedButtonDefaults.itemShape(index = index, count = targetFpsOptions.size)
            SegmentedButton(
                selected = selectedFps == fps,
                onClick = { onSelect(fps) },
                shape = shape,
                colors = playerSheetSegmentedColors(),
                modifier = Modifier.zenithFocusRing(shape = shape, focusable = false),
            ) {
                Text(text = stringResource(labelRes), maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun RifeModelSegmentedRow(
    selectedModel: RifeModel,
    onSelect: (RifeModel) -> Unit,
) {
    val models = listOf(
        RifeModel.RIFE_ANIME to Res.string.interpolation_rife_model_anime,
        RifeModel.RIFE_V4_6 to Res.string.interpolation_rife_model_v4,
        RifeModel.RIFE_LITE to Res.string.interpolation_rife_model_lite,
    )
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .fillMaxWidth()
            .selectableGroup(),
    ) {
        models.forEachIndexed { index, (model, labelRes) ->
            val shape = SegmentedButtonDefaults.itemShape(index = index, count = models.size)
            SegmentedButton(
                selected = selectedModel == model,
                onClick = { onSelect(model) },
                shape = shape,
                colors = playerSheetSegmentedColors(),
                modifier = Modifier.zenithFocusRing(shape = shape, focusable = false),
            ) {
                Text(text = stringResource(labelRes), maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun InterpolationToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .zenithFocusRing(shape = MaterialTheme.shapes.small, focusable = false)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onToggle,
            ).minimumInteractiveComponentSize()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
        )
    }
}
