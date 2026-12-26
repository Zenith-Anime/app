package com.ineedmypills.zenith.feature.settings.ui.sections

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.domain.model.AmbientLightMode
import com.ineedmypills.zenith.domain.model.BoundlessProjectionMode
import com.ineedmypills.zenith.feature.settings.component.SettingsComponent
import com.ineedmypills.zenith.ui.components.DialogOption
import com.ineedmypills.zenith.ui.components.ZenithRadioDialog
import com.ineedmypills.zenith.ui.components.zenithFocusRing
import com.ineedmypills.zenith.ui.components.zenithPointerHand
import com.ineedmypills.zenith.ui.theme.zenithMotion
import kotlinx.collections.immutable.toImmutableList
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
import zenith.core.ui.generated.resources.player_audio_normalization_desc
import zenith.core.ui.generated.resources.player_audio_normalization_title
import zenith.core.ui.generated.resources.player_shader_action_switch_to_hw_copy
import zenith.core.ui.generated.resources.player_shader_engine_hw_disabled_warning
import zenith.core.ui.generated.resources.player_video_debanding_desc
import zenith.core.ui.generated.resources.player_video_debanding_title
import zenith.core.ui.generated.resources.player_video_decoder_type
import zenith.core.ui.generated.resources.settings_player_current_decoder_format
import zenith.core.ui.generated.resources.settings_player_playback_desc
import zenith.core.ui.generated.resources.settings_section_player_title
import kotlin.math.roundToInt

@Composable
internal fun PlayerVideoProcessingSettings(
    component: SettingsComponent,
    modifier: Modifier = Modifier,
) {
    val motion = MaterialTheme.zenithMotion
    val deviceCapabilities = com.ineedmypills.zenith.ui.compatibility.LocalDeviceCapabilities.current
    val mpvAvailability = remember(deviceCapabilities) {
        com.ineedmypills.zenith.domain.model.OptionCompatibilityValidator.evaluate(
            optionId = com.ineedmypills.zenith.domain.model.AppOptionId.MPV_ENGINE_SECTION,
            capabilities = deviceCapabilities,
            providers = com.ineedmypills.zenith.domain.model.ProviderAvailability.NONE,
            input = com.ineedmypills.zenith.domain.model
                .OptionCompatibilityInput(),
        )
    }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (mpvAvailability is com.ineedmypills.zenith.domain.model.OptionAvailability.Blocked) {
            com.ineedmypills.zenith.ui.compatibility.GroupBlockBanner(
                availability = mpvAvailability,
                testTag = "notice_mpv_missing",
            )
        }
        Surface(
            modifier = Modifier.fillMaxWidth().animateContentSize(motion.defaultSpatial()),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Anime4kSettingsSection(
                component = component,
                modifier = Modifier.padding(vertical = 12.dp),
            )
        }

        Surface(
            modifier = Modifier.fillMaxWidth().animateContentSize(motion.defaultSpatial()),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            PlayerDecoderAndAudioCard(component = component)
        }

        Surface(
            modifier = Modifier.fillMaxWidth().animateContentSize(motion.defaultSpatial()),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            ColorCorrectionSettingsSection(
                component = component,
                modifier = Modifier.padding(vertical = 12.dp),
            )
        }

        Surface(
            modifier = Modifier.fillMaxWidth().animateContentSize(motion.defaultSpatial()),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            MpvDeepSettingsSection(
                component = component,
                modifier = Modifier.padding(vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun PlayerDecoderAndAudioCard(component: SettingsComponent) {
    val playerSettingsManager = component.playerSettingsManager
    val motion = MaterialTheme.zenithMotion
    val currentDecoder by playerSettingsManager.decoderType.collectAsState()
    val deviceCapabilities = com.ineedmypills.zenith.ui.compatibility.LocalDeviceCapabilities.current
    val decoderOptions = remember(deviceCapabilities.platform) {
        if (deviceCapabilities.platform == com.ineedmypills.zenith.domain.model.AppPlatform.Desktop) {
            listOf(
                DialogOption("auto", "Auto", "Automatic hardware/software decoding"),
                DialogOption("auto-copy", "HW+", "Hardware decode with copy-back for shaders & filters"),
                DialogOption("no", "SW", "Software CPU decoding"),
            )
        } else {
            listOf(
                DialogOption("auto", "Auto", "Automatic"),
                DialogOption("mediacodec-copy", "HW+", "Hardware+ (Copy)"),
                DialogOption("mediacodec", "HW", "Direct MediaCodec"),
                DialogOption("no", "SW", "Software"),
            )
        }
    }
    val currentDecoderTitle = decoderOptions.find { it.id == currentDecoder }?.title ?: "Auto"
    val isDecoderDialogVisible = remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.Settings,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = stringResource(Res.string.settings_section_player_title),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Text(
            text = stringResource(Res.string.settings_player_playback_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
        )

        ListItem(
            modifier = Modifier
                .clip(MaterialTheme.shapes.medium)
                .zenithPointerHand()
                .clickable { isDecoderDialogVisible.value = true },
            content = { Text(stringResource(Res.string.player_video_decoder_type)) },
            supportingContent = {
                Text(stringResource(Res.string.settings_player_current_decoder_format, currentDecoderTitle))
            },
            trailingContent = {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )

        if (isDecoderDialogVisible.value) {
            ZenithRadioDialog(
                title = stringResource(Res.string.player_video_decoder_type),
                options = decoderOptions.toImmutableList(),
                selectedOptionId = currentDecoder,
                onOptionSelect = { playerSettingsManager.setDecoderType(it) },
                onDismissRequest = { isDecoderDialogVisible.value = false },
            )
        }

        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        )

        val isDirectHw = currentDecoder == "mediacodec"
        val isDebandingEnabled by playerSettingsManager.debandingEnabled.collectAsState()
        val debandingAlpha by animateFloatAsState(
            targetValue = if (isDirectHw) 0.38f else 1f,
            animationSpec = motion.fastEffects(),
            label = "debanding_alpha",
        )
        ListItem(
            modifier = Modifier
                .alpha(debandingAlpha)
                .clip(MaterialTheme.shapes.medium)
                .zenithPointerHand(enabled = !isDirectHw)
                .toggleable(
                    value = isDebandingEnabled,
                    enabled = !isDirectHw,
                    role = Role.Switch,
                    onValueChange = { playerSettingsManager.setDebandingEnabled(it) },
                ),
            content = { Text(stringResource(Res.string.player_video_debanding_title)) },
            supportingContent = {
                Text(
                    text = if (isDirectHw) {
                        stringResource(Res.string.player_shader_engine_hw_disabled_warning)
                    } else {
                        stringResource(Res.string.player_video_debanding_desc)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isDirectHw) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            },
            trailingContent = {
                Switch(
                    checked = isDebandingEnabled,
                    onCheckedChange = null,
                    enabled = !isDirectHw,
                )
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
        AnimatedVisibility(
            visible = isDirectHw,
            enter = fadeIn(motion.fastEffects()) + androidx.compose.animation.expandVertically(motion.defaultSpatial()),
            exit = fadeOut(motion.fastEffects()) + androidx.compose.animation.shrinkVertically(motion.defaultSpatial()),
        ) {
            OutlinedButton(
                onClick = { playerSettingsManager.setDecoderType("mediacodec-copy") },
                shape = CircleShape,
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .defaultMinSize(minHeight = 44.dp)
                    .zenithPointerHand(),
            ) {
                Text(stringResource(Res.string.player_shader_action_switch_to_hw_copy))
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        )

        val isVolumeNormEnabled by playerSettingsManager.volumeNormalization.collectAsState()
        ListItem(
            modifier = Modifier
                .clip(MaterialTheme.shapes.medium)
                .zenithPointerHand()
                .toggleable(
                    value = isVolumeNormEnabled,
                    role = Role.Switch,
                    onValueChange = { playerSettingsManager.setVolumeNormalization(it) },
                ),
            content = { Text(stringResource(Res.string.player_audio_normalization_title)) },
            supportingContent = {
                Text(
                    stringResource(Res.string.player_audio_normalization_desc),
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            trailingContent = { Switch(checked = isVolumeNormEnabled, onCheckedChange = null) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )

        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        )

        val isAmbientEnabled by playerSettingsManager.ambientModeEnabled.collectAsState()
        val ambientIntensity by playerSettingsManager.ambientModeIntensity.collectAsState()
        val ambientType by playerSettingsManager.ambientModeType.collectAsState()
        val selectedAmbientMode = AmbientLightMode.fromRawId(ambientType)
        val boundlessProjectionRaw by playerSettingsManager.boundlessProjectionMode.collectAsState()
        val boundlessProjection = BoundlessProjectionMode.fromRawId(boundlessProjectionRaw)
        val boundlessSpeed by playerSettingsManager.boundlessSpeed.collectAsState()
        val boundlessBlurDp by playerSettingsManager.boundlessBlurDp.collectAsState()
        val boundlessEdgeOffset by playerSettingsManager.boundlessEdgeOffset.collectAsState()
        val boundlessVignette by playerSettingsManager.boundlessVignette.collectAsState()
        ListItem(
            modifier = Modifier
                .clip(MaterialTheme.shapes.medium)
                .zenithPointerHand()
                .toggleable(
                    value = isAmbientEnabled,
                    role = Role.Switch,
                    onValueChange = { playerSettingsManager.setAmbientModeEnabled(it) },
                ),
            content = { Text(stringResource(Res.string.player_ambient_mode_title)) },
            supportingContent = {
                Text(
                    stringResource(Res.string.player_ambient_mode_desc),
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            trailingContent = { Switch(checked = isAmbientEnabled, onCheckedChange = null) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
        AnimatedVisibility(
            visible = isAmbientEnabled,
            enter = fadeIn(motion.fastEffects()) + androidx.compose.animation.expandVertically(motion.defaultSpatial()),
            exit = fadeOut(motion.fastEffects()) + androidx.compose.animation.shrinkVertically(motion.defaultSpatial()),
        ) {
            AmbientLightSettingsContent(
                selectedAmbientMode = selectedAmbientMode,
                ambientIntensity = ambientIntensity,
                boundlessProjection = boundlessProjection,
                boundlessSpeed = boundlessSpeed,
                boundlessBlurDp = boundlessBlurDp,
                boundlessEdgeOffset = boundlessEdgeOffset,
                boundlessVignette = boundlessVignette,
                motion = motion,
                playerSettingsManager = playerSettingsManager,
            )
        }
    }
}

@Composable
private fun AmbientLightSettingsContent(
    selectedAmbientMode: AmbientLightMode,
    ambientIntensity: Float,
    boundlessProjection: BoundlessProjectionMode,
    boundlessSpeed: Float,
    boundlessBlurDp: Float,
    boundlessEdgeOffset: Float,
    boundlessVignette: Float,
    motion: com.ineedmypills.zenith.ui.theme.ZenithMotionScheme,
    playerSettingsManager: com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val modes = listOf(
            AmbientLightMode.STANDARD to Res.string.player_ambient_type_standard,
            AmbientLightMode.YOUTUBE to Res.string.player_ambient_type_youtube,
            AmbientLightMode.BOUNDLESS to Res.string.player_ambient_type_boundless,
        )
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
        ) {
            modes.forEachIndexed { index, (mode, labelRes) ->
                val shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size)
                SegmentedButton(
                    selected = selectedAmbientMode == mode,
                    onClick = { playerSettingsManager.setAmbientModeType(mode.rawId) },
                    shape = shape,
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

        val descRes = when (selectedAmbientMode) {
            AmbientLightMode.STANDARD -> Res.string.player_ambient_standard_desc
            AmbientLightMode.YOUTUBE -> Res.string.player_ambient_youtube_desc
            AmbientLightMode.BOUNDLESS -> Res.string.player_ambient_boundless_desc
        }
        Text(
            text = stringResource(descRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        val intensityPercent = (ambientIntensity * 100).roundToInt()
        val intensityTitle = stringResource(Res.string.player_ambient_intensity_title)
        AnimatedContent(
            targetState = intensityPercent,
            transitionSpec = {
                (
                    fadeIn(motion.fastEffects()) +
                        slideInVertically(motion.fastSpatial()) { -it / 4 }
                ) togetherWith (
                    fadeOut(motion.fastEffects()) +
                        slideOutVertically(motion.fastSpatial()) { it / 4 }
                ) using SizeTransform(clip = false)
            },
            label = "ambient_intensity_label",
        ) { percent ->
            Text(
                text = "$intensityTitle: $percent%",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        val ambientSliderState = remember {
            androidx.compose.material3.SliderState(
                value = ambientIntensity,
                trackRange = 0.2f..1.0f,
            )
        }
        ambientSliderState.value = ambientIntensity
        Slider(
            state = ambientSliderState,
            onValueChange = { playerSettingsManager.setAmbientModeIntensity(it) },
            modifier = Modifier.zenithPointerHand(),
        )

        AnimatedVisibility(
            visible = selectedAmbientMode == AmbientLightMode.BOUNDLESS,
            enter = fadeIn(motion.fastEffects()) + androidx.compose.animation.expandVertically(motion.defaultSpatial()),
            exit = fadeOut(motion.fastEffects()) + androidx.compose.animation.shrinkVertically(motion.defaultSpatial()),
        ) {
            BoundlessAmbientSettingsSection(
                boundlessProjection = boundlessProjection,
                boundlessSpeed = boundlessSpeed,
                boundlessBlurDp = boundlessBlurDp,
                boundlessEdgeOffset = boundlessEdgeOffset,
                boundlessVignette = boundlessVignette,
                playerSettingsManager = playerSettingsManager,
            )
        }
    }
}

@Composable
private fun BoundlessAmbientSettingsSection(
    boundlessProjection: BoundlessProjectionMode,
    boundlessSpeed: Float,
    boundlessBlurDp: Float,
    boundlessEdgeOffset: Float,
    boundlessVignette: Float,
    playerSettingsManager: com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Spacer(modifier = Modifier.height(2.dp))
        val projections = listOf(
            BoundlessProjectionMode.PERSPECTIVE_3D to Res.string.player_ambient_boundless_projection_3d,
            BoundlessProjectionMode.CARDINAL_2D to Res.string.player_ambient_boundless_projection_2d,
        )
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
        ) {
            projections.forEachIndexed { index, (projMode, labelRes) ->
                val shape = SegmentedButtonDefaults.itemShape(index = index, count = projections.size)
                SegmentedButton(
                    selected = boundlessProjection == projMode,
                    onClick = { playerSettingsManager.setBoundlessProjectionMode(projMode.rawId) },
                    shape = shape,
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

        SettingsAmbientSlider(
            label = "${stringResource(Res.string.player_ambient_boundless_speed)}: ${(boundlessSpeed / 4f * 100).roundToInt()}%",
            value = boundlessSpeed,
            valueRange = 1.0f..10.0f,
            onValueChange = { playerSettingsManager.setBoundlessSpeed(it) },
        )
        SettingsAmbientSlider(
            label = "${stringResource(Res.string.player_ambient_boundless_blur)}: ${boundlessBlurDp.roundToInt()} dp",
            value = boundlessBlurDp,
            valueRange = 0.0f..16.0f,
            onValueChange = { playerSettingsManager.setBoundlessBlurDp(it) },
        )
        SettingsAmbientSlider(
            label = "${stringResource(Res.string.player_ambient_boundless_edge_offset)}: ${(boundlessEdgeOffset * 1000).roundToInt() / 10f}%",
            value = boundlessEdgeOffset,
            valueRange = 0.0f..0.08f,
            onValueChange = { playerSettingsManager.setBoundlessEdgeOffset(it) },
        )
        SettingsAmbientSlider(
            label = "${stringResource(Res.string.player_ambient_boundless_vignette)}: ${(boundlessVignette * 100).roundToInt()}%",
            value = boundlessVignette,
            valueRange = 0.0f..1.0f,
            onValueChange = { playerSettingsManager.setBoundlessVignette(it) },
        )
    }
}

@Composable
private fun SettingsAmbientSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val sliderState = remember {
            androidx.compose.material3.SliderState(
                value = value,
                trackRange = valueRange,
            )
        }
        sliderState.value = value
        Slider(
            state = sliderState,
            onValueChange = onValueChange,
            modifier = Modifier.zenithPointerHand(),
        )
    }
}
