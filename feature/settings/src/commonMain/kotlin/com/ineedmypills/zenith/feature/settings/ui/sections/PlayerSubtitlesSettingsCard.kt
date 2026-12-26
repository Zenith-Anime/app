package com.ineedmypills.zenith.feature.settings.ui.sections

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.feature.settings.component.SettingsComponent
import com.ineedmypills.zenith.ui.components.ZenithTooltip
import com.ineedmypills.zenith.ui.components.zenithPointerHand
import com.ineedmypills.zenith.ui.theme.LocalEmphasizedTypography
import com.ineedmypills.zenith.ui.theme.zenithMotion
import kotlinx.collections.immutable.toImmutableList
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.subtitles_font_size
import zenith.core.ui.generated.resources.subtitles_font_size_percent
import zenith.core.ui.generated.resources.subtitles_lang_all
import zenith.core.ui.generated.resources.subtitles_lang_english
import zenith.core.ui.generated.resources.subtitles_lang_russian
import zenith.core.ui.generated.resources.subtitles_preferred_language
import zenith.core.ui.generated.resources.subtitles_reset
import zenith.core.ui.generated.resources.subtitles_title
import kotlin.math.roundToInt

@Composable
public fun PlayerSubtitlesSettingsCard(
    component: SettingsComponent,
    modifier: Modifier = Modifier,
) {
    val playerSettingsManager = component.playerSettingsManager
    val subtitleScale by playerSettingsManager.subtitleFontScale.collectAsState()
    val preferredLanguage by playerSettingsManager.preferredSubtitleLanguage.collectAsState()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PlayerSubtitlesHeaderRow(
            onReset = {
                playerSettingsManager.setSubtitleFontScale(1.0f)
                playerSettingsManager.setSubtitleDelay(0.0)
                playerSettingsManager.setPreferredSubtitleLanguage("ru")
            },
        )

        // Subtitle font scale slider
        SubtitleFontScaleSection(
            subtitleScale = subtitleScale,
            onScaleChange = { playerSettingsManager.setSubtitleFontScale(it) },
        )

        // Preferred subtitle language
        SubtitleLanguageSection(
            preferredLanguage = preferredLanguage,
            onLanguageSelect = { playerSettingsManager.setPreferredSubtitleLanguage(it) },
        )
    }
}

@Composable
private fun SubtitleLanguageSection(
    preferredLanguage: String,
    onLanguageSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 6.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.Language,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(Res.string.subtitles_preferred_language),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(start = 6.dp),
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(
                "ru" to stringResource(Res.string.subtitles_lang_russian),
                "en" to stringResource(Res.string.subtitles_lang_english),
                "ru,en" to stringResource(Res.string.subtitles_lang_all),
            ).forEach { (langCode, langLabel) ->
                FilterChip(
                    modifier = Modifier.zenithPointerHand(),
                    selected = preferredLanguage == langCode,
                    onClick = { onLanguageSelect(langCode) },
                    label = { Text(langLabel) },
                )
            }
        }
    }
}

@Composable
private fun PlayerSubtitlesHeaderRow(
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Outlined.Subtitles,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
            Text(
                text = stringResource(Res.string.subtitles_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 10.dp),
            )
        }

        val resetDesc = stringResource(Res.string.subtitles_reset)
        ZenithTooltip(text = resetDesc) {
            IconButton(
                onClick = onReset,
                modifier = Modifier.minimumInteractiveComponentSize().zenithPointerHand(),
            ) {
                Icon(
                    imageVector = Icons.Outlined.RestartAlt,
                    contentDescription = resetDesc,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun SubtitleFontScaleSection(
    subtitleScale: Float,
    onScaleChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        val motion = MaterialTheme.zenithMotion
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.FormatSize,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(Res.string.subtitles_font_size),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
            AnimatedContent(
                targetState = (subtitleScale * 100).roundToInt(),
                transitionSpec = {
                    (
                        fadeIn(motion.fastEffects()) +
                            slideInVertically(motion.fastSpatial()) { -it / 3 }
                    ) togetherWith (
                        fadeOut(motion.fastEffects()) +
                            slideOutVertically(motion.fastSpatial()) { it / 3 }
                    ) using SizeTransform(clip = false)
                },
                label = "subtitle_scale_percent",
            ) { percent ->
                Text(
                    text = stringResource(Res.string.subtitles_font_size_percent, percent),
                    style = LocalEmphasizedTypography.current.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        val subtitleSliderState = androidx.compose.runtime.remember {
            androidx.compose.material3.SliderState(
                value = subtitleScale,
                steps = 29,
                trackRange = 0.5f..2.0f,
            )
        }
        subtitleSliderState.value = subtitleScale
        Slider(
            state = subtitleSliderState,
            onValueChange = onScaleChange,
            modifier = Modifier.fillMaxWidth(),
        )
        val deviceCapabilities = com.ineedmypills.zenith.ui.compatibility.LocalDeviceCapabilities.current
        val subtitleAvailability = androidx.compose.runtime.remember(deviceCapabilities, subtitleScale) {
            com.ineedmypills.zenith.domain.model.OptionCompatibilityValidator.evaluate(
                optionId = com.ineedmypills.zenith.domain.model.AppOptionId.SUBTITLE_SCALE,
                capabilities = deviceCapabilities,
                providers = com.ineedmypills.zenith.domain.model.ProviderAvailability.NONE,
                input = com.ineedmypills.zenith.domain.model
                    .OptionCompatibilityInput(subtitleScale = subtitleScale),
            )
        }
        val advisories =
            (subtitleAvailability as? com.ineedmypills.zenith.domain.model.OptionAvailability.Available)?.advisories.orEmpty()
        if (advisories.isNotEmpty()) {
            com.ineedmypills.zenith.ui.compatibility.OptionAdvisoryBanner(
                advisories = advisories.toImmutableList(),
                onResolve = { res ->
                    if (res is com.ineedmypills.zenith.domain.model.OptionResolution.ReduceSubtitleScale) {
                        onScaleChange(1.0f)
                    }
                },
                modifier = Modifier.padding(top = 6.dp),
                testTag = "advisory_subtitle_scale",
            )
        }
    }
}
