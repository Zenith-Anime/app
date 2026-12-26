package com.ineedmypills.zenith.feature.player.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.domain.model.AppPlatform
import com.ineedmypills.zenith.domain.model.EffectInteractionReason
import com.ineedmypills.zenith.domain.model.EffectInteractionResolution
import com.ineedmypills.zenith.domain.model.EnhancerEngine
import com.ineedmypills.zenith.domain.model.InterpolationAvailabilityValidator
import com.ineedmypills.zenith.domain.model.InterpolationConflictResolution
import com.ineedmypills.zenith.domain.model.InterpolationEngine
import com.ineedmypills.zenith.domain.model.VideoEffectInteractionConfig
import com.ineedmypills.zenith.domain.model.VideoEffectInteractionValidator
import com.ineedmypills.zenith.feature.player.component.PlayerComponent
import com.ineedmypills.zenith.ui.LocalPlatformInfoProvider
import com.ineedmypills.zenith.ui.components.EffectConflictBanner
import com.ineedmypills.zenith.ui.components.EffectInteractionBanner
import com.ineedmypills.zenith.ui.components.ExpressiveSectionHeader
import com.ineedmypills.zenith.ui.components.rememberIsMobile
import com.ineedmypills.zenith.ui.components.rememberVulkanSupported
import com.ineedmypills.zenith.ui.format.localizedActionLabel
import com.ineedmypills.zenith.ui.format.localizedMessage
import com.ineedmypills.zenith.ui.format.localizedSolution
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.interpolation_action_disable
import zenith.core.ui.generated.resources.interpolation_action_switch_to_auto_copy
import zenith.core.ui.generated.resources.interpolation_engine_mpv
import zenith.core.ui.generated.resources.interpolation_engine_mpv_desc
import zenith.core.ui.generated.resources.interpolation_engine_mvtools
import zenith.core.ui.generated.resources.interpolation_engine_mvtools_desc
import zenith.core.ui.generated.resources.interpolation_engine_off
import zenith.core.ui.generated.resources.interpolation_engine_off_desc
import zenith.core.ui.generated.resources.interpolation_engine_rife
import zenith.core.ui.generated.resources.interpolation_engine_rife_desc
import zenith.core.ui.generated.resources.interpolation_switch_to_hw_plus
import zenith.core.ui.generated.resources.player_interpolation_engine_title

private data class EngineItem(val engine: InterpolationEngine, val title: String, val description: String,)

@Composable
internal fun PlayerInterpolationEngineSection(
    component: PlayerComponent,
    modifier: Modifier = Modifier,
) {
    val settings = component.playerSettingsManager
    val activeEngine by settings.activeInterpolationEngine.collectAsState()
    val mpvConfig by settings.mpvTemporalConfig.collectAsState()
    val mvToolsConfig by settings.mvToolsConfig.collectAsState()
    val rifeConfig by settings.rifeConfig.collectAsState()
    val decoderType by settings.decoderType.collectAsState()
    val vsStatus by settings.vapourSynthStatus.collectAsState()
    val anime4kType by settings.anime4kType.collectAsState()
    val anime4kMode by settings.anime4kMode.collectAsState()
    val isMobile = rememberIsMobile()
    val isDesktop = LocalPlatformInfoProvider.current.platform == AppPlatform.Desktop
    val isVulkanSupported = rememberVulkanSupported()
    val effectiveDecoderType = if (isDesktop && decoderType == "mediacodec") "auto" else decoderType
    val isSoftwareRenderTier by component.player.isSoftwareRenderTier.collectAsState()
    val playbackStats by component.player.playbackStats.collectAsState()
    val runtimeConflict by component.player.interpolationConflict.collectAsState()
    val activeVo = playbackStats.vo.takeIf { it.isNotBlank() }

    val activeAvailability =
        InterpolationAvailabilityValidator.checkEngine(
            engine = activeEngine,
            decoderType = effectiveDecoderType,
            isMobile = isMobile,
            vsStatus = vsStatus,
            isVulkanHardwareSupported = isVulkanSupported,
            isSoftwareRenderTier = isSoftwareRenderTier,
            activeVo = activeVo,
            rifeModel = rifeConfig.model,
            rifeCustomVpyPath = rifeConfig.customVpyPath,
        )
    val effectiveConflict = runtimeConflict ?: activeAvailability.takeIf { !it.isAvailable }
    val isActiveEngineAvailable = effectiveConflict == null

    val deviceCapabilities = com.ineedmypills.zenith.ui.compatibility.LocalDeviceCapabilities.current
    val showVapourSynth = deviceCapabilities.platform == com.ineedmypills.zenith.domain.model.AppPlatform.Desktop
    val engines = buildList {
        add(
            EngineItem(
                InterpolationEngine.OFF,
                stringResource(Res.string.interpolation_engine_off),
                stringResource(Res.string.interpolation_engine_off_desc),
            ),
        )
        add(
            EngineItem(
                InterpolationEngine.MPV_TEMPORAL,
                stringResource(Res.string.interpolation_engine_mpv),
                stringResource(Res.string.interpolation_engine_mpv_desc),
            ),
        )
        if (showVapourSynth) {
            add(
                EngineItem(
                    InterpolationEngine.MOTION_OPTICAL_FLOW,
                    stringResource(Res.string.interpolation_engine_mvtools),
                    stringResource(Res.string.interpolation_engine_mvtools_desc),
                ),
            )
            add(
                EngineItem(
                    InterpolationEngine.AI_RIFE,
                    stringResource(Res.string.interpolation_engine_rife),
                    stringResource(Res.string.interpolation_engine_rife_desc),
                ),
            )
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        ExpressiveSectionHeader(
            text = stringResource(Res.string.player_interpolation_engine_title),
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            engines.forEachIndexed { index, item ->
                val availability = InterpolationAvailabilityValidator.checkEngine(
                    engine = item.engine,
                    decoderType = effectiveDecoderType,
                    isMobile = isMobile,
                    vsStatus = vsStatus,
                    isVulkanHardwareSupported = isVulkanSupported,
                    isSoftwareRenderTier = isSoftwareRenderTier,
                    activeVo = activeVo,
                    rifeModel = rifeConfig.model,
                    rifeCustomVpyPath = rifeConfig.customVpyPath,
                )
                val isSelected = activeEngine == item.engine
                val isEnabled = availability.isAvailable
                val disabledReason = availability.reason?.localizedMessage()
                val disabledSolution = availability.resolution?.localizedSolution()
                val errorText = if (!isEnabled && disabledReason != null) {
                    if (disabledSolution != null) "$disabledReason $disabledSolution" else disabledReason
                } else {
                    null
                }

                PlayerExpressiveOptionRow(
                    selected = isSelected,
                    enabled = isEnabled,
                    title = item.title,
                    subtitle = item.description,
                    errorText = errorText,
                    index = index,
                    count = engines.size,
                    onClick = { settings.setInterpolationEngine(item.engine) },
                )
            }
        }

        val conflictReason = effectiveConflict?.reason?.localizedMessage()
        if (conflictReason != null) {
            val conflictResolution = effectiveConflict.resolution
            val primaryAction: Pair<String, () -> Unit>? =
                when (conflictResolution) {
                    InterpolationConflictResolution.SWITCH_TO_HW_COPY -> {
                        val targetDecoder = if (isDesktop) "auto-copy" else "mediacodec-copy"
                        val label =
                            if (isDesktop) {
                                stringResource(Res.string.interpolation_action_switch_to_auto_copy)
                            } else {
                                stringResource(Res.string.interpolation_switch_to_hw_plus)
                            }
                        label to {
                            settings.setDecoderType(targetDecoder)
                            component.player.updateDecoder(targetDecoder)
                        }
                    }

                    InterpolationConflictResolution.USE_MPV_TEMPORAL ->
                        stringResource(Res.string.interpolation_engine_mpv) to {
                            settings.setInterpolationEngine(InterpolationEngine.MPV_TEMPORAL)
                        }

                    InterpolationConflictResolution.USE_VAPOURSYNTH_OR_DISABLE,
                    InterpolationConflictResolution.INSTALL_VAPOURSYNTH,
                    InterpolationConflictResolution.INSTALL_MVTOOLS,
                    InterpolationConflictResolution.INSTALL_RIFE,
                    InterpolationConflictResolution.CHECK_GPU_DRIVERS,
                    InterpolationConflictResolution.DISABLE_INTERPOLATION,
                    null,
                    -> null
                }
            val secondaryAction: Pair<String, () -> Unit>? =
                if (activeEngine != InterpolationEngine.OFF) {
                    stringResource(Res.string.interpolation_action_disable) to {
                        settings.setInterpolationEngine(InterpolationEngine.OFF)
                    }
                } else {
                    null
                }

            Spacer(modifier = Modifier.height(12.dp))
            EffectConflictBanner(
                reason = conflictReason,
                solution = conflictResolution?.localizedSolution(),
                primaryActionLabel = primaryAction?.first,
                onPrimaryAction = primaryAction?.second,
                secondaryActionLabel = secondaryAction?.first,
                onSecondaryAction = secondaryAction?.second,
            )
        }

        AnimatedVisibility(
            visible = activeEngine == InterpolationEngine.MPV_TEMPORAL && isActiveEngineAvailable,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            MpvTemporalOptionsCard(
                config = mpvConfig,
                onConfigChange = { settings.setMpvTemporalConfig(it) },
                modifier = Modifier.padding(top = 12.dp),
            )
        }

        AnimatedVisibility(
            visible = activeEngine == InterpolationEngine.MOTION_OPTICAL_FLOW && isActiveEngineAvailable,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            MvToolsOptionsCard(
                config = mvToolsConfig,
                onConfigChange = { settings.setMvToolsConfig(it) },
                modifier = Modifier.padding(top = 12.dp),
            )
        }

        AnimatedVisibility(
            visible = activeEngine == InterpolationEngine.AI_RIFE && isActiveEngineAvailable,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            RifeOptionsCard(
                config = rifeConfig,
                onConfigChange = { settings.setRifeConfig(it) },
                modifier = Modifier.padding(top = 12.dp),
            )
        }

        if (isActiveEngineAvailable && activeEngine != InterpolationEngine.OFF) {
            val interpolationIssues =
                VideoEffectInteractionValidator
                    .analyze(
                        VideoEffectInteractionConfig(
                            anime4kType = anime4kType,
                            anime4kMode = anime4kMode,
                            krigBilateralEnabled = false,
                            casSharpenEnabled = false,
                            interpolationEngine = activeEngine,
                            mpvHighQualityScaling = false,
                            debandingEnabled = false,
                            isMobile = isMobile,
                        ),
                    ).filter { issue ->
                        issue.reason == EffectInteractionReason.HEAVY_UPSCALER_WITH_RIFE_GPU_OVERLOAD ||
                            issue.reason == EffectInteractionReason.UPSCALER_WITH_INTERPOLATION_HIGH_LOAD
                    }
            interpolationIssues.forEach { issue ->
                Spacer(modifier = Modifier.height(12.dp))
                EffectInteractionBanner(
                    severity = issue.severity,
                    reason = issue.reason.localizedMessage(),
                    solution = issue.resolution.localizedSolution(),
                    actionLabel = issue.resolution.localizedActionLabel(),
                    onAction = {
                        when (issue.resolution) {
                            EffectInteractionResolution.SWITCH_TO_LIGHTER_UPSCALER -> {
                                settings.setAnime4kType(EnhancerEngine.RAVU.rawId)
                                component.player.updateAnime4kPreset(EnhancerEngine.RAVU.rawId, anime4kMode)
                            }

                            EffectInteractionResolution.DISABLE_INTERPOLATION -> {
                                settings.setInterpolationEngine(InterpolationEngine.OFF)
                            }

                            EffectInteractionResolution.DISABLE_AMD_CAS,
                            EffectInteractionResolution.DISABLE_KRIG_BILATERAL,
                            EffectInteractionResolution.DISABLE_HQ_SCALING,
                            EffectInteractionResolution.DISABLE_ANTIRINGING,
                            EffectInteractionResolution.DISABLE_DEBANDING,
                            EffectInteractionResolution.DISABLE_AMBIENT_MODE,
                            EffectInteractionResolution.SWITCH_ARTCNN_TO_C4F16,
                            EffectInteractionResolution.SWITCH_ANIME4K_TO_OPTIMAL,
                            EffectInteractionResolution.RESET_MPV_SHARPNESS,
                            -> Unit
                        }
                    },
                )
            }
        }
    }
}
