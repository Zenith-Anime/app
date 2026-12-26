package com.ineedmypills.zenith.feature.onboarding.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.domain.model.EnhancerEngine
import com.ineedmypills.zenith.domain.model.ShaderAvailabilityValidator
import com.ineedmypills.zenith.ui.components.rememberVulkanSupported
import com.ineedmypills.zenith.ui.components.zenithFocusRing
import com.ineedmypills.zenith.ui.components.zenithPointerHand
import com.ineedmypills.zenith.ui.format.localizedMessage
import com.ineedmypills.zenith.ui.theme.LocalEmphasizedTypography
import com.ineedmypills.zenith.ui.theme.LocalIsLowPerf
import com.ineedmypills.zenith.ui.theme.SegmentedListGap
import com.ineedmypills.zenith.ui.theme.animateSegmentedItemShape
import com.ineedmypills.zenith.ui.theme.zenithExpressivePress
import com.ineedmypills.zenith.ui.theme.zenithMotion
import com.ineedmypills.zenith.ui.theme.zenithShapes
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.enhancer_engine_anime4k
import zenith.core.ui.generated.resources.enhancer_engine_anime4k_desc
import zenith.core.ui.generated.resources.enhancer_engine_anime4k_ultra
import zenith.core.ui.generated.resources.enhancer_engine_anime4k_ultra_desc
import zenith.core.ui.generated.resources.enhancer_engine_artcnn
import zenith.core.ui.generated.resources.enhancer_engine_artcnn_desc
import zenith.core.ui.generated.resources.enhancer_engine_off
import zenith.core.ui.generated.resources.enhancer_engine_off_desc
import zenith.core.ui.generated.resources.enhancer_engine_ravu
import zenith.core.ui.generated.resources.enhancer_engine_ravu_desc
import zenith.core.ui.generated.resources.onboarding_shaders_hw_warning
import zenith.core.ui.generated.resources.onboarding_switch_to_hw_plus

private data class EngineItem(val engine: EnhancerEngine, val titleRes: StringResource, val descRes: StringResource,)

private val engineOptions = listOf(
    EngineItem(EnhancerEngine.OFF, Res.string.enhancer_engine_off, Res.string.enhancer_engine_off_desc),
    EngineItem(EnhancerEngine.ART_CNN, Res.string.enhancer_engine_artcnn, Res.string.enhancer_engine_artcnn_desc),
    EngineItem(EnhancerEngine.ANIME4K_ULTRA, Res.string.enhancer_engine_anime4k_ultra, Res.string.enhancer_engine_anime4k_ultra_desc),
    EngineItem(EnhancerEngine.ANIME4K, Res.string.enhancer_engine_anime4k, Res.string.enhancer_engine_anime4k_desc),
    EngineItem(EnhancerEngine.RAVU, Res.string.enhancer_engine_ravu, Res.string.enhancer_engine_ravu_desc),
)

@Composable
public fun PlayerStepEnhancerSection(
    activeEngine: EnhancerEngine,
    isHwDecoder: Boolean,
    onEngineSelect: (String) -> Unit,
    onSwitchToHwPlus: () -> Unit,
    modifier: Modifier = Modifier,
    useGpuNext: Boolean = false,
    useVulkan: Boolean = false,
) {
    val isVulkanSupported = rememberVulkanSupported()
    val effectiveDecoder = if (isHwDecoder) "mediacodec" else "hw+"
    val motion = MaterialTheme.zenithMotion
    val reduceMotion = LocalIsLowPerf.current || motion.isReducedMotion
    val fadeSpec = if (reduceMotion) snap() else motion.fastEffects<Float>()
    val expandSpec = if (reduceMotion) snap() else motion.defaultSpatial<IntSize>()

    Column(modifier = modifier.fillMaxWidth()) {
        AnimatedVisibility(
            visible = isHwDecoder,
            enter = fadeIn(fadeSpec) + expandVertically(expandSpec),
            exit = fadeOut(fadeSpec) + shrinkVertically(expandSpec),
        ) {
            HwDecoderWarningCard(onSwitchToHwPlus = onSwitchToHwPlus)
        }

        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(SegmentedListGap),
        ) {
            engineOptions.forEachIndexed { index, item ->
                val availability =
                    ShaderAvailabilityValidator.checkEngine(
                        engine = item.engine,
                        decoderType = effectiveDecoder,
                        useGpuNext = useGpuNext,
                        useVulkan = useVulkan,
                        isVulkanHardwareSupported = isVulkanSupported,
                    )
                EnhancerEngineOptionRow(
                    item = item,
                    index = index,
                    totalCount = engineOptions.size,
                    isSelected = activeEngine == item.engine,
                    isEnabled = availability.isAvailable,
                    isHwDecoder = isHwDecoder,
                    reasonText = availability.reason?.localizedMessage(),
                    reduceMotion = reduceMotion,
                    onSelect = { onEngineSelect(item.engine.rawId) },
                )
            }
        }
    }
}

@Composable
private fun HwDecoderWarningCard(
    onSwitchToHwPlus: () -> Unit,
) {
    val switchInteraction = remember { MutableInteractionSource() }
    val buttonShape = CircleShape

    Surface(
        shape = MaterialTheme.zenithShapes.large,
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(top = 1.dp).size(18.dp),
                )
                Text(
                    text = stringResource(Res.string.onboarding_shaders_hw_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onSwitchToHwPlus,
                interactionSource = switchInteraction,
                shape = buttonShape,
                modifier =
                    Modifier
                        .heightIn(min = 48.dp)
                        .zenithExpressivePress(switchInteraction)
                        .zenithPointerHand()
                        .zenithFocusRing(
                            shape = buttonShape,
                            interactionSource = switchInteraction,
                            focusable = false,
                        ),
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
            ) {
                Text(
                    text = stringResource(Res.string.onboarding_switch_to_hw_plus),
                    style = LocalEmphasizedTypography.current.labelMedium,
                )
            }
        }
    }
}

@Composable
private fun EnhancerEngineOptionRow(
    item: EngineItem,
    index: Int,
    totalCount: Int,
    isSelected: Boolean,
    isEnabled: Boolean,
    isHwDecoder: Boolean,
    reasonText: String?,
    reduceMotion: Boolean,
    onSelect: () -> Unit,
) {
    val motion = MaterialTheme.zenithMotion
    val colorAnimSpec = if (reduceMotion) snap() else motion.fastEffects<Color>()
    val interactionSource = remember { MutableInteractionSource() }
    val itemShape = animateSegmentedItemShape(index, totalCount, selected = isSelected)
    val selectionTransition =
        updateTransition(
            targetState = isSelected && isEnabled,
            label = "EnhancerItemTransition$index",
        )
    val containerColor by selectionTransition.animateColor(
        transitionSpec = { colorAnimSpec },
        label = "EnhancerItemBg$index",
    ) { active ->
        if (active) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        }
    }

    Surface(
        shape = itemShape,
        color = containerColor,
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .zenithExpressivePress(interactionSource, enabled = isEnabled)
                .clip(itemShape)
                .zenithPointerHand(enabled = isEnabled)
                .zenithFocusRing(
                    shape = itemShape,
                    interactionSource = interactionSource,
                    enabled = isEnabled,
                    focusable = false,
                ).selectable(
                    selected = isSelected,
                    enabled = isEnabled,
                    role = Role.RadioButton,
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    onClick = onSelect,
                ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            RadioButton(
                selected = isSelected,
                enabled = isEnabled,
                onClick = null,
                colors =
                    RadioButtonDefaults.colors(
                        selectedColor = MaterialTheme.colorScheme.primary,
                        unselectedColor = MaterialTheme.colorScheme.outline,
                    ),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = stringResource(item.titleRes),
                    style =
                        if (isSelected) {
                            LocalEmphasizedTypography.current.bodyMedium
                        } else {
                            MaterialTheme.typography.bodyMedium
                        },
                    color =
                        when {
                            !isEnabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                            isSelected -> MaterialTheme.colorScheme.onSecondaryContainer
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                )
                Text(
                    text = stringResource(item.descRes),
                    style = MaterialTheme.typography.bodySmall,
                    color =
                        when {
                            !isEnabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                            isSelected -> MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                )
                EnhancerReasonText(
                    visible = !isEnabled && !isHwDecoder && !reasonText.isNullOrBlank(),
                    reasonText = reasonText.orEmpty(),
                    reduceMotion = reduceMotion,
                )
            }
        }
    }
}

@Composable
private fun EnhancerReasonText(
    visible: Boolean,
    reasonText: String,
    reduceMotion: Boolean,
) {
    val motion = MaterialTheme.zenithMotion
    val fadeSpec = if (reduceMotion) snap() else motion.fastEffects<Float>()
    val expandSpec = if (reduceMotion) snap() else motion.defaultSpatial<IntSize>()

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(fadeSpec) + expandVertically(expandSpec),
        exit = fadeOut(fadeSpec) + shrinkVertically(expandSpec),
    ) {
        Text(
            text = reasonText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}
