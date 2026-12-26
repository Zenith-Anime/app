package com.ineedmypills.zenith.feature.onboarding.ui

import androidx.compose.animation.animateColor
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.domain.model.DarkModeConfig
import com.ineedmypills.zenith.domain.model.ThemeMode
import com.ineedmypills.zenith.ui.components.ZenithAppLogo
import com.ineedmypills.zenith.ui.components.zenithFocusRing
import com.ineedmypills.zenith.ui.components.zenithPointerHand
import com.ineedmypills.zenith.ui.theme.LocalEmphasizedTypography
import com.ineedmypills.zenith.ui.theme.LocalIsDarkTheme
import com.ineedmypills.zenith.ui.theme.LocalIsLowPerf
import com.ineedmypills.zenith.ui.theme.Purple40
import com.ineedmypills.zenith.ui.theme.Purple80
import com.ineedmypills.zenith.ui.theme.SegmentedListGap
import com.ineedmypills.zenith.ui.theme.ZenithEmerald
import com.ineedmypills.zenith.ui.theme.ZenithPrimary
import com.ineedmypills.zenith.ui.theme.animateSegmentedItemShape
import com.ineedmypills.zenith.ui.theme.nestedCornerShape
import com.ineedmypills.zenith.ui.theme.rememberExpressivePreviewSwatches
import com.ineedmypills.zenith.ui.theme.segmentedItemShape
import com.ineedmypills.zenith.ui.theme.zenithExpressivePress
import com.ineedmypills.zenith.ui.theme.zenithMotion
import com.ineedmypills.zenith.ui.theme.zenithShapes
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.onboarding_amoled
import zenith.core.ui.generated.resources.onboarding_amoled_desc
import zenith.core.ui.generated.resources.onboarding_amoled_zenith_recommended
import zenith.core.ui.generated.resources.onboarding_appearance
import zenith.core.ui.generated.resources.onboarding_appearance_subtitle
import zenith.core.ui.generated.resources.onboarding_color_scheme
import zenith.core.ui.generated.resources.onboarding_immersive
import zenith.core.ui.generated.resources.onboarding_immersive_desc
import zenith.core.ui.generated.resources.onboarding_preview_sample_chip
import zenith.core.ui.generated.resources.onboarding_preview_sample_subtitle
import zenith.core.ui.generated.resources.onboarding_preview_sample_title
import zenith.core.ui.generated.resources.onboarding_preview_title
import zenith.core.ui.generated.resources.onboarding_scheme_auto
import zenith.core.ui.generated.resources.onboarding_scheme_dark
import zenith.core.ui.generated.resources.onboarding_scheme_light
import zenith.core.ui.generated.resources.onboarding_theme_material
import zenith.core.ui.generated.resources.onboarding_theme_material_desc
import zenith.core.ui.generated.resources.onboarding_theme_standard
import zenith.core.ui.generated.resources.onboarding_theme_standard_desc
import zenith.core.ui.generated.resources.onboarding_theme_zenith
import zenith.core.ui.generated.resources.onboarding_theme_zenith_desc

private data class ThemeCardSpec(
    val mode: ThemeMode,
    val title: String,
    val description: String,
    val swatches: List<Color>,
)

@Composable
public fun AppearanceStep(
    currentMode: ThemeMode,
    isAmoled: Boolean,
    currentDarkConfig: DarkModeConfig,
    isImmersiveMode: Boolean,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDarkModeConfigChange: (DarkModeConfig) -> Unit,
    onAmoledModeChange: (Boolean) -> Unit,
    onImmersiveModeChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDarkThemeActive = LocalIsDarkTheme.current
    val motion = MaterialTheme.zenithMotion
    val deviceCapabilities = com.ineedmypills.zenith.ui.compatibility.LocalDeviceCapabilities.current
    val compatInput = remember(currentMode, currentDarkConfig, isDarkThemeActive, isAmoled, isImmersiveMode) {
        com.ineedmypills.zenith.domain.model.OptionCompatibilityInput(
            themeMode = currentMode,
            darkModeConfig = currentDarkConfig,
            systemDarkTheme = isDarkThemeActive,
            isAmoledEnabled = isAmoled,
            isImmersiveEnabled = isImmersiveMode,
        )
    }
    val effectiveSettings = remember(deviceCapabilities, compatInput) {
        com.ineedmypills.zenith.domain.model.OptionCompatibilityValidator.computeEffectiveSettings(
            capabilities = deviceCapabilities,
            providers = com.ineedmypills.zenith.domain.model.ProviderAvailability.NONE,
            input = compatInput,
        )
    }
    val expressiveAvailability = remember(deviceCapabilities, compatInput) {
        com.ineedmypills.zenith.domain.model.OptionCompatibilityValidator.evaluate(
            com.ineedmypills.zenith.domain.model.AppOptionId.THEME_EXPRESSIVE,
            deviceCapabilities,
            com.ineedmypills.zenith.domain.model.ProviderAvailability.NONE,
            compatInput,
        )
    }
    val amoledAvailability = remember(deviceCapabilities, compatInput) {
        com.ineedmypills.zenith.domain.model.OptionCompatibilityValidator.evaluate(
            com.ineedmypills.zenith.domain.model.AppOptionId.AMOLED_DARK,
            deviceCapabilities,
            com.ineedmypills.zenith.domain.model.ProviderAvailability.NONE,
            compatInput,
        )
    }
    val immersiveAvailability = remember(deviceCapabilities, compatInput) {
        com.ineedmypills.zenith.domain.model.OptionCompatibilityValidator.evaluate(
            com.ineedmypills.zenith.domain.model.AppOptionId.IMMERSIVE_THEME,
            deviceCapabilities,
            com.ineedmypills.zenith.domain.model.ProviderAvailability.NONE,
            compatInput,
        )
    }

    val zenithTitle = stringResource(Res.string.onboarding_theme_zenith)
    val materialTitle = stringResource(Res.string.onboarding_theme_material)
    val standardTitle = stringResource(Res.string.onboarding_theme_standard)
    val expressiveSwatches = rememberExpressivePreviewSwatches(isDarkThemeActive)

    val amoledEnabled = amoledAvailability is com.ineedmypills.zenith.domain.model.OptionAvailability.Available
    val amoledAlpha by animateFloatAsState(
        targetValue = if (amoledEnabled) 1f else 0.38f,
        animationSpec = motion.fastEffects(),
        label = "onboarding_amoled_alpha",
    )
    val immersiveEnabled = immersiveAvailability is com.ineedmypills.zenith.domain.model.OptionAvailability.Available
    val immersiveAlpha by animateFloatAsState(
        targetValue = if (immersiveEnabled) 1f else 0.38f,
        animationSpec = motion.fastEffects(),
        label = "onboarding_immersive_alpha",
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(
            text = stringResource(Res.string.onboarding_appearance),
            style = LocalEmphasizedTypography.current.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(Res.string.onboarding_appearance_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(20.dp))

        ThemeLivePreviewCard()

        Spacer(modifier = Modifier.height(20.dp))

        val themes =
            listOfNotNull(
                ThemeCardSpec(
                    mode = ThemeMode.ZENITH,
                    title = zenithTitle,
                    description = stringResource(Res.string.onboarding_theme_zenith_desc),
                    swatches =
                        if (isDarkThemeActive) {
                            listOf(ZenithPrimary, ZenithEmerald, Color(0xFF141414))
                        } else {
                            listOf(Color(0xFF0C8233), Color(0xFF057A55), Color(0xFFF6F6F3))
                        },
                ),
                if (expressiveAvailability is com.ineedmypills.zenith.domain.model.OptionAvailability.Available) {
                    ThemeCardSpec(
                        mode = ThemeMode.EXPRESSIVE,
                        title = materialTitle,
                        description = stringResource(Res.string.onboarding_theme_material_desc),
                        swatches = expressiveSwatches,
                    )
                } else {
                    null
                },
                ThemeCardSpec(
                    mode = ThemeMode.STANDARD,
                    title = standardTitle,
                    description = stringResource(Res.string.onboarding_theme_standard_desc),
                    swatches =
                        if (isDarkThemeActive) {
                            listOf(Purple80, Color(0xFFCCC2DC), Color(0xFF141218))
                        } else {
                            listOf(Purple40, Color(0xFF625B71), Color(0xFFFEF7FF))
                        },
                ),
            )

        Column(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(SegmentedListGap),
        ) {
            themes.forEachIndexed { index, spec ->
                val isSelected = currentMode == spec.mode
                val morphedShape = animateSegmentedItemShape(index, themes.size, selected = isSelected)
                OnboardingThemeCard(
                    title = spec.title,
                    description = spec.description,
                    swatches = spec.swatches.toImmutableList(),
                    selected = isSelected,
                    shape = morphedShape,
                    onClick = { onThemeModeChange(spec.mode) },
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        ColorSchemeSelectorCard(
            currentDarkConfig = currentDarkConfig,
            onDarkModeConfigChange = onDarkModeConfigChange,
        )

        Spacer(modifier = Modifier.height(14.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SegmentedListGap),
        ) {
            val amoledReason =
                if (currentMode == ThemeMode.ZENITH) {
                    stringResource(Res.string.onboarding_amoled_zenith_recommended)
                } else {
                    stringResource(Res.string.onboarding_amoled_desc)
                }
            AppearanceToggleCard(
                title = stringResource(Res.string.onboarding_amoled),
                description = amoledReason,
                checked = effectiveSettings.effectiveAmoled,
                enabled = amoledEnabled,
                alpha = amoledAlpha,
                shape = segmentedItemShape(0, 2),
                availability = amoledAvailability,
                noticeTestTag = "onboarding_notice_amoled",
                onToggle = onAmoledModeChange,
                onResolve = { res ->
                    if (res is com.ineedmypills.zenith.domain.model.OptionResolution.EnableDarkTheme) {
                        onDarkModeConfigChange(DarkModeConfig.DARK)
                    }
                },
            )

            AppearanceToggleCard(
                title = stringResource(Res.string.onboarding_immersive),
                description = stringResource(Res.string.onboarding_immersive_desc),
                checked = effectiveSettings.effectiveImmersive,
                enabled = immersiveEnabled,
                alpha = immersiveAlpha,
                shape = segmentedItemShape(1, 2),
                availability = immersiveAvailability,
                noticeTestTag = "onboarding_notice_immersive",
                onToggle = onImmersiveModeChange,
            )
        }
    }
}

@Composable
private fun ColorSchemeSelectorCard(
    currentDarkConfig: DarkModeConfig,
    onDarkModeConfigChange: (DarkModeConfig) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.zenithShapes.largeIncreased,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(Res.string.onboarding_color_scheme),
                style = LocalEmphasizedTypography.current.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            ColorSchemeSegmentedRow(
                currentDarkConfig = currentDarkConfig,
                onDarkModeConfigChange = onDarkModeConfigChange,
            )
        }
    }
}

@Composable
private fun ColorSchemeSegmentedRow(
    currentDarkConfig: DarkModeConfig,
    onDarkModeConfigChange: (DarkModeConfig) -> Unit,
) {
    val schemes =
        listOf(
            DarkModeConfig.LIGHT to stringResource(Res.string.onboarding_scheme_light),
            DarkModeConfig.DARK to stringResource(Res.string.onboarding_scheme_dark),
            DarkModeConfig.SYSTEM to stringResource(Res.string.onboarding_scheme_auto),
        )

    SingleChoiceSegmentedButtonRow(
        modifier = Modifier.fillMaxWidth(),
    ) {
        schemes.forEachIndexed { index, (config, label) ->
            val segmentShape = SegmentedButtonDefaults.itemShape(index = index, count = schemes.size)
            val segmentInteraction = remember { MutableInteractionSource() }
            val isSelected = currentDarkConfig == config
            SegmentedButton(
                selected = isSelected,
                onClick = { onDarkModeConfigChange(config) },
                shape = segmentShape,
                interactionSource = segmentInteraction,
                modifier =
                    Modifier
                        .minimumInteractiveComponentSize()
                        .zenithPointerHand()
                        .zenithFocusRing(
                            shape = segmentShape,
                            interactionSource = segmentInteraction,
                            focusable = false,
                        ),
                colors =
                    SegmentedButtonDefaults.colors(
                        activeContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        activeContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        inactiveContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        inactiveContentColor = MaterialTheme.colorScheme.onSurface,
                    ),
            ) {
                Text(
                    text = label,
                    style =
                        if (isSelected) {
                            LocalEmphasizedTypography.current.labelMedium
                        } else {
                            MaterialTheme.typography.labelMedium
                        },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun AppearanceToggleCard(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean,
    alpha: Float,
    shape: Shape,
    availability: com.ineedmypills.zenith.domain.model.OptionAvailability,
    noticeTestTag: String,
    onToggle: (Boolean) -> Unit,
    onResolve: (com.ineedmypills.zenith.domain.model.OptionResolution) -> Unit = {},
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column {
            ListItem(
                modifier =
                    Modifier
                        .alpha(alpha)
                        .heightIn(min = 56.dp)
                        .clip(shape)
                        .zenithPointerHand(enabled = enabled)
                        .zenithFocusRing(
                            shape = shape,
                            interactionSource = interactionSource,
                            enabled = enabled,
                            focusable = false,
                        ).toggleable(
                            value = checked,
                            enabled = enabled,
                            role = Role.Switch,
                            interactionSource = interactionSource,
                            indication = LocalIndication.current,
                            onValueChange = onToggle,
                        ),
                content = {
                    Text(
                        text = title,
                        style = LocalEmphasizedTypography.current.titleSmall,
                    )
                },
                supportingContent = {
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                trailingContent = {
                    Switch(
                        checked = checked,
                        enabled = enabled,
                        onCheckedChange = null,
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
            if (availability is com.ineedmypills.zenith.domain.model.OptionAvailability.Blocked) {
                com.ineedmypills.zenith.ui.compatibility.OptionBlockNotice(
                    availability = availability,
                    onResolve = onResolve,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    testTag = noticeTestTag,
                )
            }
        }
    }
}

@Composable
private fun ThemeLivePreviewCard() {
    val outerShape = MaterialTheme.zenithShapes.extraLarge
    val posterShape = nestedCornerShape(outerRadius = 28.dp, padding = 16.dp)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = outerShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(Res.string.onboarding_preview_title),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ThemePreviewPoster(shape = posterShape)
                ThemePreviewDetails(modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ThemePreviewPoster(shape: Shape) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.size(width = 56.dp, height = 74.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            ZenithAppLogo(
                size = 28.dp,
                containerColor = MaterialTheme.colorScheme.primary,
                iconColor = MaterialTheme.colorScheme.onPrimary,
            )
        }
    }
}

@Composable
private fun ThemePreviewDetails(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.onboarding_preview_sample_title),
                style = LocalEmphasizedTypography.current.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = MaterialTheme.zenithShapes.small,
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Text(
                    text = stringResource(Res.string.onboarding_preview_sample_chip),
                    style = LocalEmphasizedTypography.current.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }

        Text(
            text = stringResource(Res.string.onboarding_preview_sample_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        LinearProgressIndicator(
            progress = { 0.65f },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
    }
}

@Composable
private fun OnboardingThemeCard(
    title: String,
    description: String,
    swatches: ImmutableList<Color>,
    selected: Boolean,
    shape: Shape,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val motion = MaterialTheme.zenithMotion
    val reduceMotion = LocalIsLowPerf.current || motion.isReducedMotion
    val colorAnimSpec = if (reduceMotion) snap() else motion.fastEffects<Color>()
    val transition = updateTransition(targetState = selected, label = "OnboardingThemeCardTransition")

    val containerColor by transition.animateColor(
        transitionSpec = { colorAnimSpec },
        label = "OnboardingThemeCardContainerColor",
    ) { isSelected ->
        if (isSelected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        }
    }
    val titleColor by transition.animateColor(
        transitionSpec = { colorAnimSpec },
        label = "OnboardingThemeCardTitleColor",
    ) { isSelected ->
        if (isSelected) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurface
        }
    }
    val descColor by transition.animateColor(
        transitionSpec = { colorAnimSpec },
        label = "OnboardingThemeCardDescColor",
    ) { isSelected ->
        if (isSelected) {
            MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }
    }

    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .zenithExpressivePress(interactionSource)
                .clip(shape)
                .zenithPointerHand()
                .zenithFocusRing(
                    shape = shape,
                    interactionSource = interactionSource,
                    focusable = false,
                ).selectable(
                    selected = selected,
                    role = Role.RadioButton,
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    onClick = onClick,
                ),
        shape = shape,
        color = containerColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(
                selected = selected,
                onClick = null,
                colors =
                    RadioButtonDefaults.colors(
                        selectedColor = MaterialTheme.colorScheme.primary,
                        unselectedColor = MaterialTheme.colorScheme.outline,
                    ),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = LocalEmphasizedTypography.current.titleMedium,
                    color = titleColor,
                )
                if (description.isNotEmpty()) {
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = descColor,
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                swatches.forEach { swatchColor ->
                    Box(
                        modifier =
                            Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(swatchColor),
                    )
                }
            }
        }
    }
}
