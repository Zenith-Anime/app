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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.domain.model.AppPlatform
import com.ineedmypills.zenith.domain.model.PlaybackMode
import com.ineedmypills.zenith.feature.player.component.PlayerComponent
import com.ineedmypills.zenith.feature.player.model.VideoOptionsPersistence
import com.ineedmypills.zenith.feature.player.model.setDebandPreset
import com.ineedmypills.zenith.feature.player.model.setToneMappingAlgorithm
import com.ineedmypills.zenith.feature.player.store.PlayerStore
import com.ineedmypills.zenith.ui.LocalPlatformInfoProvider
import com.ineedmypills.zenith.ui.components.ExpressiveSectionHeader
import com.ineedmypills.zenith.ui.components.zenithFocusRing
import com.ineedmypills.zenith.ui.theme.LocalEmphasizedTypography
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.player_decoder_chip_auto
import zenith.core.ui.generated.resources.player_decoder_chip_hw
import zenith.core.ui.generated.resources.player_decoder_chip_hw_plus
import zenith.core.ui.generated.resources.player_decoder_chip_sw
import zenith.core.ui.generated.resources.player_video_decoder_auto
import zenith.core.ui.generated.resources.player_video_decoder_hw_copy
import zenith.core.ui.generated.resources.player_video_decoder_mediacodec
import zenith.core.ui.generated.resources.player_video_decoder_sw
import zenith.core.ui.generated.resources.player_video_decoder_type
import zenith.core.ui.generated.resources.player_video_decoding_title
import zenith.core.ui.generated.resources.player_video_quality_title
import zenith.core.ui.generated.resources.setting_skip_mode_smart
import zenith.core.ui.generated.resources.setting_skip_sources_hint
import zenith.core.ui.generated.resources.skip_timings_provider_missing_action
import zenith.core.ui.generated.resources.skip_timings_provider_missing_desc
import zenith.core.ui.generated.resources.skip_timings_provider_missing_title
import zenith.core.ui.generated.resources.skip_type_auto

@Composable
internal fun PlayerVideoSettingsTab(
    component: PlayerComponent,
    state: PlayerStore.State,
    modifier: Modifier = Modifier,
    onOpenStore: (() -> Unit)? = null,
) {
    val scrollState = rememberScrollState()
    val platform = LocalPlatformInfoProvider.current.platform
    val isDesktop = platform == AppPlatform.Desktop
    val debandingEnabled by component.playerSettingsManager.debandingEnabled.collectAsState()
    val decoderType by component.playerSettingsManager.decoderType.collectAsState()
    val isHwDecoder = !isDesktop && decoderType == "mediacodec"
    val hwPlusDecoderId = if (isDesktop) "auto-copy" else "mediacodec-copy"
    val switchToHwPlus = {
        component.playerSettingsManager.setDecoderType(hwPlusDecoderId)
        component.player.updateDecoder(hwPlusDecoderId)
    }
    val defaultShaders by component.playerSettingsManager.defaultShaders.collectAsState()
    val debandPreset = VideoOptionsPersistence.readDebandPreset(defaultShaders)
    val toneMappingAlgorithm = VideoOptionsPersistence.readToneMappingAlgorithm(defaultShaders)
    val ambientEnabled by component.playerSettingsManager.ambientModeEnabled.collectAsState()
    val ambientIntensity by component.playerSettingsManager.ambientModeIntensity.collectAsState()
    val ambientType by component.playerSettingsManager.ambientModeType.collectAsState()
    val boundlessProjectionMode by component.playerSettingsManager.boundlessProjectionMode.collectAsState()
    val boundlessSpeed by component.playerSettingsManager.boundlessSpeed.collectAsState()
    val boundlessBlurDp by component.playerSettingsManager.boundlessBlurDp.collectAsState()
    val boundlessEdgeOffset by component.playerSettingsManager.boundlessEdgeOffset.collectAsState()
    val boundlessVignette by component.playerSettingsManager.boundlessVignette.collectAsState()
    val boundlessConfig = com.ineedmypills.zenith.domain.model.BoundlessAmbientConfig(
        projectionMode = com.ineedmypills.zenith.domain.model.BoundlessProjectionMode
            .fromRawId(boundlessProjectionMode),
        speedPxPerFrame = boundlessSpeed,
        blurDp = boundlessBlurDp,
        edgeOffsetFraction = boundlessEdgeOffset,
        vignetteStrength = boundlessVignette,
    )
    val skipOpeningEnabled by component.playerSettingsManager.skipOpeningEnabled.collectAsState()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.playbackMode == PlaybackMode.STREAMING && state.resolvedQualities.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ExpressiveSectionHeader(
                    text = stringResource(Res.string.player_video_quality_title),
                )

                val sortedQualities = remember(state.resolvedQualities) {
                    state.resolvedQualities.entries.sortedBy { (resolution, _) ->
                        com.ineedmypills.zenith.domain.model
                            .parseQualityRank(resolution)
                    }
                }
                val cleanResolvedRes = state.resolvedResolution?.removeSuffix("p")?.trim()

                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    sortedQualities.forEachIndexed { index, (resolution, url) ->
                        val cleanRes = resolution.removeSuffix("p").trim()
                        val isSelected = cleanRes.equals(cleanResolvedRes, ignoreCase = true) ||
                            (cleanResolvedRes == null && index == 0)
                        val formattedResolution = if (cleanRes.equals("auto", ignoreCase = true)) {
                            stringResource(Res.string.skip_type_auto)
                        } else if (cleanRes.isNotEmpty() && cleanRes.all { it.isDigit() }) {
                            "${cleanRes}p"
                        } else {
                            resolution
                        }
                        PlayerExpressivePillOption(
                            selected = isSelected,
                            label = formattedResolution,
                            onClick = {
                                component.onIntent(
                                    PlayerStore.Intent.ChangeQuality(
                                        resolution = cleanRes,
                                        url = url,
                                        currentPositionMs = component.player.currentPosition.value,
                                    ),
                                )
                            },
                        )
                    }
                }
            }
        }

        VideoDecodingSection(
            isDesktop = isDesktop,
            decoderType = decoderType,
            debandingEnabled = debandingEnabled,
            debandPreset = debandPreset,
            isHwDecoder = isHwDecoder,
            onSelectDecoder = { id ->
                component.playerSettingsManager.setDecoderType(id)
                component.player.updateDecoder(id)
            },
            onToggleDebanding = { enabled ->
                component.playerSettingsManager.setDebandingEnabled(enabled)
                component.player.updateDebanding(enabled, debandPreset)
            },
            onDebandPresetChange = { presetKey ->
                component.playerSettingsManager.setDebandPreset(presetKey)
                component.player.updateDebanding(true, presetKey)
            },
            onSwitchToHwPlus = switchToHwPlus,
        )

        PlayerToneMappingCard(
            toneMappingAlgorithm = toneMappingAlgorithm,
            isHwDecoder = isHwDecoder,
            onAlgorithmChange = { algoKey ->
                component.playerSettingsManager.setToneMappingAlgorithm(algoKey)
                component.player.updateToneMapping(algoKey)
            },
            onSwitchToHwPlus = switchToHwPlus,
        )

        PlayerInterpolationEngineSection(component = component)

        PlayerAmbientModeCard(
            ambientEnabled = ambientEnabled,
            ambientType = ambientType,
            ambientIntensity = ambientIntensity,
            boundlessConfig = boundlessConfig,
            onToggleAmbient = { component.playerSettingsManager.setAmbientModeEnabled(it) },
            onSelectAmbientType = { component.playerSettingsManager.setAmbientModeType(it) },
            onAmbientIntensityChange = { component.playerSettingsManager.setAmbientModeIntensity(it) },
            onBoundlessProjectionChange = { component.playerSettingsManager.setBoundlessProjectionMode(it) },
            onBoundlessSpeedChange = { component.playerSettingsManager.setBoundlessSpeed(it) },
            onBoundlessBlurChange = { component.playerSettingsManager.setBoundlessBlurDp(it) },
            onBoundlessEdgeOffsetChange = { component.playerSettingsManager.setBoundlessEdgeOffset(it) },
            onBoundlessVignetteChange = { component.playerSettingsManager.setBoundlessVignette(it) },
        )

        SmartSkipSection(
            skipOpeningEnabled = skipOpeningEnabled,
            hasSkipTimingsProvider = state.hasSkipTimingsProvider,
            onToggleSkip = { component.playerSettingsManager.setSkipOpeningEnabled(it) },
            onOpenStore = onOpenStore,
        )
    }
}

@Composable
private fun VideoDecodingSection(
    isDesktop: Boolean,
    decoderType: String,
    debandingEnabled: Boolean,
    debandPreset: String,
    isHwDecoder: Boolean,
    onSelectDecoder: (String) -> Unit,
    onToggleDebanding: (Boolean) -> Unit,
    onDebandPresetChange: (String) -> Unit,
    onSwitchToHwPlus: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ExpressiveSectionHeader(
            text = stringResource(Res.string.player_video_decoding_title),
        )

        Text(
            text = stringResource(Res.string.player_video_decoder_type),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp),
        )

        val decoderOptions = if (isDesktop) {
            listOf(
                "auto" to
                    (
                        stringResource(Res.string.player_decoder_chip_auto) to
                        stringResource(Res.string.player_video_decoder_auto)
                    ),
                "auto-copy" to
                    (
                        stringResource(Res.string.player_decoder_chip_hw_plus) to
                        stringResource(Res.string.player_video_decoder_hw_copy)
                    ),
                "no" to
                    (
                        stringResource(Res.string.player_decoder_chip_sw) to
                        stringResource(Res.string.player_video_decoder_sw)
                    ),
            )
        } else {
            listOf(
                "auto" to
                    (
                        stringResource(Res.string.player_decoder_chip_auto) to
                        stringResource(Res.string.player_video_decoder_auto)
                    ),
                "mediacodec-copy" to
                    (
                        stringResource(Res.string.player_decoder_chip_hw_plus) to
                        stringResource(Res.string.player_video_decoder_hw_copy)
                    ),
                "mediacodec" to
                    (
                        stringResource(Res.string.player_decoder_chip_hw) to
                        stringResource(Res.string.player_video_decoder_mediacodec)
                    ),
                "no" to
                    (
                        stringResource(Res.string.player_decoder_chip_sw) to
                        stringResource(Res.string.player_video_decoder_sw)
                    ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            decoderOptions.forEachIndexed { index, (id, texts) ->
                val isSelected = decoderType == id ||
                    (isDesktop && id == "auto-copy" && decoderType == "mediacodec-copy") ||
                    (isDesktop && id == "auto" && decoderType == "mediacodec")
                PlayerExpressiveOptionRow(
                    selected = isSelected,
                    title = texts.first,
                    subtitle = texts.second,
                    index = index,
                    count = decoderOptions.size,
                    onClick = { onSelectDecoder(id) },
                )
            }
        }

        PlayerSheetCard {
            Column(modifier = Modifier.padding(16.dp)) {
                PlayerDebandingSection(
                    debandingEnabled = debandingEnabled,
                    debandPreset = debandPreset,
                    isHwDecoder = isHwDecoder,
                    onToggleDebanding = onToggleDebanding,
                    onPresetChange = onDebandPresetChange,
                    onSwitchToHwPlus = onSwitchToHwPlus,
                )
            }
        }
    }
}

@Composable
private fun SmartSkipSection(
    skipOpeningEnabled: Boolean,
    hasSkipTimingsProvider: Boolean,
    onToggleSkip: (Boolean) -> Unit,
    onOpenStore: (() -> Unit)? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ExpressiveSectionHeader(
            text = stringResource(Res.string.setting_skip_mode_smart),
        )

        PlayerSheetCard {
            SmartSkipCardContent(
                skipOpeningEnabled = skipOpeningEnabled,
                hasSkipTimingsProvider = hasSkipTimingsProvider,
                onToggleSkip = onToggleSkip,
                onOpenStore = onOpenStore,
            )
        }
    }
}

@Composable
private fun SmartSkipCardContent(
    skipOpeningEnabled: Boolean,
    hasSkipTimingsProvider: Boolean,
    onToggleSkip: (Boolean) -> Unit,
    onOpenStore: (() -> Unit)? = null,
) {
    Column(modifier = Modifier.padding(16.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .zenithFocusRing(
                    shape = RoundedCornerShape(12.dp),
                    enabled = hasSkipTimingsProvider,
                    focusable = false,
                ).toggleable(
                    value = skipOpeningEnabled && hasSkipTimingsProvider,
                    enabled = hasSkipTimingsProvider,
                    role = Role.Switch,
                    onValueChange = onToggleSkip,
                ).minimumInteractiveComponentSize()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(Res.string.setting_skip_mode_smart),
                    style = LocalEmphasizedTypography.current.titleSmall,
                    color = if (hasSkipTimingsProvider) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    },
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(Res.string.setting_skip_sources_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (hasSkipTimingsProvider) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                    },
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Switch(
                checked = skipOpeningEnabled && hasSkipTimingsProvider,
                enabled = hasSkipTimingsProvider,
                onCheckedChange = null,
            )
        }

        if (!hasSkipTimingsProvider) {
            Spacer(modifier = Modifier.height(12.dp))
            MissingSkipProviderCard(onOpenStore = onOpenStore)
        }
    }
}

@Composable
private fun MissingSkipProviderCard(
    onOpenStore: (() -> Unit)? = null,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = stringResource(Res.string.skip_timings_provider_missing_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(Res.string.skip_timings_provider_missing_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            if (onOpenStore != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = onOpenStore,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(Res.string.skip_timings_provider_missing_action))
                }
            }
        }
    }
}
