package com.ineedmypills.zenith.feature.settings.ui.categories

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.domain.model.DarkModeConfig
import com.ineedmypills.zenith.domain.model.ThemeMode
import com.ineedmypills.zenith.feature.settings.component.SettingsComponent
import com.ineedmypills.zenith.feature.settings.ui.SettingsCategoryTitle
import com.ineedmypills.zenith.feature.settings.ui.SettingsGroupCard
import com.ineedmypills.zenith.feature.settings.ui.SettingsGroupDivider
import com.ineedmypills.zenith.feature.settings.ui.SettingsHeader
import com.ineedmypills.zenith.feature.settings.ui.SettingsSegmentedButtonGroup
import com.ineedmypills.zenith.feature.settings.ui.SettingsToggleRow
import com.ineedmypills.zenith.ui.components.ZenithScaffold
import com.ineedmypills.zenith.ui.components.zenithPointerHand
import com.ineedmypills.zenith.ui.layout.LocalZenithWidthSizeClass
import com.ineedmypills.zenith.ui.layout.horizontalMargin
import com.ineedmypills.zenith.ui.theme.LocalIsDarkTheme
import com.ineedmypills.zenith.ui.theme.SegmentedListGap
import com.ineedmypills.zenith.ui.theme.segmentedItemShape
import com.ineedmypills.zenith.ui.theme.zenithMotion
import kotlinx.collections.immutable.toImmutableList
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.color_dark
import zenith.core.ui.generated.resources.color_light
import zenith.core.ui.generated.resources.color_system
import zenith.core.ui.generated.resources.section_appearance
import zenith.core.ui.generated.resources.setting_blur
import zenith.core.ui.generated.resources.setting_blur_cards
import zenith.core.ui.generated.resources.setting_blur_cards_desc
import zenith.core.ui.generated.resources.setting_blur_desc
import zenith.core.ui.generated.resources.setting_blur_panels
import zenith.core.ui.generated.resources.setting_blur_panels_desc
import zenith.core.ui.generated.resources.setting_color_scheme
import zenith.core.ui.generated.resources.settings_amoled_desc
import zenith.core.ui.generated.resources.settings_amoled_title
import zenith.core.ui.generated.resources.settings_amoled_zenith_recommended
import zenith.core.ui.generated.resources.settings_immersive_desc
import zenith.core.ui.generated.resources.settings_immersive_title
import zenith.core.ui.generated.resources.settings_theme_mode
import zenith.core.ui.generated.resources.theme_material
import zenith.core.ui.generated.resources.theme_standard
import zenith.core.ui.generated.resources.theme_zenith

@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun AppearanceCategory(
    component: SettingsComponent,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val themeManager = component.themeManager
    val systemStatusManager = component.systemStatusManager
    val currentThemeMode by themeManager.themeMode.collectAsState()
    val currentDarkConfig by themeManager.darkModeConfig.collectAsState()
    val isAmoled by themeManager.isAmoledMode.collectAsState()
    val isImmersive by themeManager.isImmersiveModeEnabled.collectAsState()
    val isBlurEnabled by themeManager.isBlurEnabled.collectAsState()
    val isBlurPanels by themeManager.isBlurPanelsEnabled.collectAsState()
    val isBlurCards by themeManager.isBlurCardsEnabled.collectAsState()
    val isPowerSave by systemStatusManager.isPowerSaveMode.collectAsState()
    val isDarkThemeActive = LocalIsDarkTheme.current
    val baseCapabilities = com.ineedmypills.zenith.ui.compatibility.LocalDeviceCapabilities.current
    val deviceCapabilities = remember(baseCapabilities, isPowerSave) {
        baseCapabilities.copy(isPowerSaveMode = isPowerSave || baseCapabilities.isPowerSaveMode)
    }
    val compatInput = remember(
        currentThemeMode,
        currentDarkConfig,
        isDarkThemeActive,
        isAmoled,
        isImmersive,
        isBlurEnabled,
    ) {
        com.ineedmypills.zenith.domain.model.OptionCompatibilityInput(
            themeMode = currentThemeMode,
            darkModeConfig = currentDarkConfig,
            systemDarkTheme = isDarkThemeActive,
            isAmoledEnabled = isAmoled,
            isImmersiveEnabled = isImmersive,
            isBlurEnabled = isBlurEnabled,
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
            optionId = com.ineedmypills.zenith.domain.model.AppOptionId.THEME_EXPRESSIVE,
            capabilities = deviceCapabilities,
            providers = com.ineedmypills.zenith.domain.model.ProviderAvailability.NONE,
            input = compatInput,
        )
    }
    val amoledAvailability = remember(deviceCapabilities, compatInput) {
        com.ineedmypills.zenith.domain.model.OptionCompatibilityValidator.evaluate(
            optionId = com.ineedmypills.zenith.domain.model.AppOptionId.AMOLED_DARK,
            capabilities = deviceCapabilities,
            providers = com.ineedmypills.zenith.domain.model.ProviderAvailability.NONE,
            input = compatInput,
        )
    }
    val immersiveAvailability = remember(deviceCapabilities, compatInput) {
        com.ineedmypills.zenith.domain.model.OptionCompatibilityValidator.evaluate(
            optionId = com.ineedmypills.zenith.domain.model.AppOptionId.IMMERSIVE_THEME,
            capabilities = deviceCapabilities,
            providers = com.ineedmypills.zenith.domain.model.ProviderAvailability.NONE,
            input = compatInput,
        )
    }
    val blurAvailability = remember(deviceCapabilities, compatInput) {
        com.ineedmypills.zenith.domain.model.OptionCompatibilityValidator.evaluate(
            optionId = com.ineedmypills.zenith.domain.model.AppOptionId.BLUR_GLASS,
            capabilities = deviceCapabilities,
            providers = com.ineedmypills.zenith.domain.model.ProviderAvailability.NONE,
            input = compatInput,
        )
    }
    val handleResolution: (com.ineedmypills.zenith.domain.model.OptionResolution) -> Unit = { res ->
        if (res is com.ineedmypills.zenith.domain.model.OptionResolution.EnableDarkTheme) {
            themeManager.setDarkModeConfig(DarkModeConfig.DARK)
        }
    }
    val widthSizeClass = LocalZenithWidthSizeClass.current
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val bottomSpacerHeight by animateDpAsState(
        targetValue = com.ineedmypills.zenith.ui.layout
            .zenithBottomContentPadding(),
        animationSpec = MaterialTheme.zenithMotion.defaultSpatial(),
        label = "appearance_bottom_spacer",
    )

    val isZenithMode = currentThemeMode == ThemeMode.ZENITH
    val zenithName = stringResource(Res.string.theme_zenith)
    val materialName = stringResource(Res.string.theme_material)
    val standardName = stringResource(Res.string.theme_standard)

    val amoledEnabled = amoledAvailability is com.ineedmypills.zenith.domain.model.OptionAvailability.Available
    val amoledAlpha by animateFloatAsState(
        targetValue = if (amoledEnabled) 1f else 0.38f,
        animationSpec = MaterialTheme.zenithMotion.fastEffects(),
        label = "amoled_alpha",
    )

    val immersiveEnabled = immersiveAvailability is com.ineedmypills.zenith.domain.model.OptionAvailability.Available
    val immersiveAlpha by animateFloatAsState(
        targetValue = if (immersiveEnabled) 1f else 0.38f,
        animationSpec = MaterialTheme.zenithMotion.fastEffects(),
        label = "immersive_alpha",
    )

    val blurMasterEnabled = blurAvailability is com.ineedmypills.zenith.domain.model.OptionAvailability.Available
    val blurChildrenEnabled = effectiveSettings.effectiveBlur && blurMasterEnabled
    val blurChildrenAlpha by animateFloatAsState(
        targetValue = if (blurChildrenEnabled) 1f else 0.38f,
        animationSpec = MaterialTheme.zenithMotion.fastEffects(),
        label = "blur_children_alpha",
    )

    val motion = MaterialTheme.zenithMotion

    ZenithScaffold(
        modifier = modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            SettingsHeader(
                title = stringResource(Res.string.section_appearance),
                onBack = onBack,
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .widthIn(max = 840.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = widthSizeClass.horizontalMargin),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Spacer(modifier = Modifier.height(padding.calculateTopPadding() + 8.dp))
                AppearanceThemeModeCard(
                    zenithName = zenithName,
                    materialName = materialName,
                    standardName = standardName,
                    expressiveAvailability = expressiveAvailability,
                    selectedThemeMode = effectiveSettings.effectiveThemeMode,
                    currentDarkConfig = currentDarkConfig,
                    motion = motion,
                    themeManager = themeManager,
                )

                Column(
                    verticalArrangement = Arrangement.spacedBy(SegmentedListGap),
                ) {
                    val amoledDesc =
                        if (isZenithMode) {
                            stringResource(Res.string.settings_amoled_zenith_recommended)
                        } else {
                            stringResource(Res.string.settings_amoled_desc)
                        }
                    AppearanceSegmentedToggleCard(
                        title = stringResource(Res.string.settings_amoled_title),
                        description = amoledDesc,
                        checked = effectiveSettings.effectiveAmoled,
                        enabled = amoledEnabled,
                        alpha = amoledAlpha,
                        shape = segmentedItemShape(0, 2),
                        availability = amoledAvailability,
                        noticeTestTag = "notice_amoled",
                        onToggle = { themeManager.setAmoledMode(it) },
                        onResolve = handleResolution,
                    )

                    AppearanceSegmentedToggleCard(
                        title = stringResource(Res.string.settings_immersive_title),
                        description = stringResource(Res.string.settings_immersive_desc),
                        checked = effectiveSettings.effectiveImmersive,
                        enabled = immersiveEnabled,
                        alpha = immersiveAlpha,
                        shape = segmentedItemShape(1, 2),
                        availability = immersiveAvailability,
                        noticeTestTag = "notice_immersive",
                        onToggle = { themeManager.setImmersiveModeEnabled(it) },
                        onResolve = null,
                    )
                }

                AppIconSelector(
                    themeManager = themeManager,
                )

                DefaultBookmarkTabSelector(
                    component = component,
                )

                AppearanceBlurSection(
                    blurAvailability = blurAvailability,
                    effectiveBlur = effectiveSettings.effectiveBlur,
                    blurMasterEnabled = blurMasterEnabled,
                    isBlurPanels = isBlurPanels,
                    isBlurCards = isBlurCards,
                    blurChildrenEnabled = blurChildrenEnabled,
                    blurChildrenAlpha = blurChildrenAlpha,
                    themeManager = themeManager,
                )

                Spacer(modifier = Modifier.height(bottomSpacerHeight + padding.calculateBottomPadding()))
            }
        }
    }
}

@Composable
private fun AppearanceThemeModeCard(
    zenithName: String,
    materialName: String,
    standardName: String,
    expressiveAvailability: com.ineedmypills.zenith.domain.model.OptionAvailability,
    selectedThemeMode: ThemeMode,
    currentDarkConfig: DarkModeConfig,
    motion: com.ineedmypills.zenith.ui.theme.ZenithMotionScheme,
    themeManager: com.ineedmypills.zenith.domain.model.ThemeSettingsDelegate,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = motion.defaultSpatial()),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            ThemeModeHeaderRow()

            SettingsSegmentedButtonGroup(
                options =
                    listOfNotNull(
                        ThemeMode.ZENITH to zenithName,
                        if (expressiveAvailability is com.ineedmypills.zenith.domain.model.OptionAvailability.Available) {
                            ThemeMode.EXPRESSIVE to materialName
                        } else {
                            null
                        },
                        ThemeMode.STANDARD to standardName,
                    ).toImmutableList(),
                selectedOption = selectedThemeMode,
                onOptionSelect = { themeManager.setThemeMode(it) },
            )
            if (expressiveAvailability is com.ineedmypills.zenith.domain.model.OptionAvailability.Blocked) {
                Spacer(modifier = Modifier.height(8.dp))
                com.ineedmypills.zenith.ui.compatibility.OptionBlockNotice(
                    availability = expressiveAvailability,
                    testTag = "notice_theme_expressive",
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = stringResource(Res.string.setting_color_scheme),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
            )

            val darkName = stringResource(Res.string.color_dark)
            val lightName = stringResource(Res.string.color_light)
            val autoName = stringResource(Res.string.color_system)

            SettingsSegmentedButtonGroup(
                options =
                    listOf(
                        DarkModeConfig.DARK to darkName,
                        DarkModeConfig.LIGHT to lightName,
                        DarkModeConfig.SYSTEM to autoName,
                    ).toImmutableList(),
                selectedOption = currentDarkConfig,
                onOptionSelect = { themeManager.setDarkModeConfig(it) },
            )
        }
    }
}

@Composable
private fun AppearanceBlurSection(
    blurAvailability: com.ineedmypills.zenith.domain.model.OptionAvailability,
    effectiveBlur: Boolean,
    blurMasterEnabled: Boolean,
    isBlurPanels: Boolean,
    isBlurCards: Boolean,
    blurChildrenEnabled: Boolean,
    blurChildrenAlpha: Float,
    themeManager: com.ineedmypills.zenith.domain.model.ThemeSettingsDelegate,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        SettingsCategoryTitle(
            text = stringResource(Res.string.setting_blur),
        )

        if (blurAvailability is com.ineedmypills.zenith.domain.model.OptionAvailability.Blocked) {
            com.ineedmypills.zenith.ui.compatibility.GroupBlockBanner(
                availability = blurAvailability,
                modifier = Modifier.padding(bottom = 8.dp),
                testTag = "notice_blur",
            )
        }

        SettingsGroupCard {
            SettingsToggleRow(
                title = stringResource(Res.string.setting_blur),
                subtitle = stringResource(Res.string.setting_blur_desc),
                icon = Icons.Outlined.BlurOn,
                checked = effectiveBlur,
                enabled = blurMasterEnabled,
                onCheckedChange = { themeManager.setBlurEnabled(it) },
            )
            SettingsGroupDivider()
            SettingsToggleRow(
                title = stringResource(Res.string.setting_blur_panels),
                subtitle = stringResource(Res.string.setting_blur_panels_desc),
                checked = isBlurPanels,
                enabled = blurChildrenEnabled,
                onCheckedChange = { themeManager.setBlurPanelsEnabled(it) },
                modifier = Modifier.alpha(blurChildrenAlpha),
            )
            SettingsGroupDivider()
            SettingsToggleRow(
                title = stringResource(Res.string.setting_blur_cards),
                subtitle = stringResource(Res.string.setting_blur_cards_desc),
                checked = isBlurCards,
                enabled = blurChildrenEnabled,
                onCheckedChange = { themeManager.setBlurCardsEnabled(it) },
                modifier = Modifier.alpha(blurChildrenAlpha),
            )
        }
    }
}

@Composable
private fun ThemeModeHeaderRow(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().padding(bottom = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(Res.string.settings_theme_mode),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf(
                MaterialTheme.colorScheme.primary,
                MaterialTheme.colorScheme.secondary,
                MaterialTheme.colorScheme.tertiary,
            ).forEach { swatchColor ->
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(swatchColor),
                )
            }
        }
    }
}

@Composable
private fun AppearanceSegmentedToggleCard(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean,
    alpha: Float,
    shape: androidx.compose.ui.graphics.Shape,
    availability: com.ineedmypills.zenith.domain.model.OptionAvailability,
    noticeTestTag: String,
    onToggle: (Boolean) -> Unit,
    onResolve: ((com.ineedmypills.zenith.domain.model.OptionResolution) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column {
            ListItem(
                modifier =
                    Modifier
                        .alpha(alpha)
                        .clip(shape)
                        .zenithPointerHand(enabled = enabled)
                        .toggleable(
                            value = checked,
                            enabled = enabled,
                            role = Role.Switch,
                            onValueChange = onToggle,
                        ),
                trailingContent = {
                    Switch(
                        checked = checked,
                        onCheckedChange = null,
                        enabled = enabled,
                    )
                },
                supportingContent = {
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                content = {
                    Text(title)
                },
            )
            if (availability is com.ineedmypills.zenith.domain.model.OptionAvailability.Blocked) {
                com.ineedmypills.zenith.ui.compatibility.OptionBlockNotice(
                    availability = availability,
                    onResolve = onResolve ?: {},
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    testTag = noticeTestTag,
                )
            }
        }
    }
}
