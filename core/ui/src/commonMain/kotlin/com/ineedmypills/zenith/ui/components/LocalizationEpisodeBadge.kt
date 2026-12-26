package com.ineedmypills.zenith.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.domain.model.EpisodeRangeSummary
import com.ineedmypills.zenith.domain.model.TranslationType
import com.ineedmypills.zenith.ui.theme.CornerExtraSmall
import com.ineedmypills.zenith.ui.theme.CornerSmall
import com.ineedmypills.zenith.ui.theme.LocalEmphasizedTypography
import com.ineedmypills.zenith.ui.theme.LocalIsLowPerf
import com.ineedmypills.zenith.ui.theme.zenithMotion
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.episode_single_number_format
import zenith.core.ui.generated.resources.episodes_count_format
import zenith.core.ui.generated.resources.episodes_range_format
import zenith.core.ui.generated.resources.episodes_range_with_count_format
import zenith.core.ui.generated.resources.player_audio_tag_dub
import zenith.core.ui.generated.resources.player_audio_tag_original
import zenith.core.ui.generated.resources.player_audio_tag_subtitles
import zenith.core.ui.generated.resources.player_audio_tag_voiceover

@Composable
public fun formatEpisodeRangeLabel(summary: EpisodeRangeSummary): String =
    when {
        summary.isSingleEpisode && summary.minEpisode == 1 ->
            stringResource(Res.string.episodes_count_format, 1)

        summary.isSingleEpisode ->
            stringResource(Res.string.episode_single_number_format, summary.minEpisode)

        summary.isContiguous && summary.minEpisode == 1 ->
            stringResource(Res.string.episodes_range_format, "${summary.minEpisode}–${summary.maxEpisode}")

        else ->
            stringResource(
                Res.string.episodes_range_with_count_format,
                summary.formatRangeText(),
                summary.totalLocalizedCount,
            )
    }

@Composable
public fun LocalizationEpisodeRangeBadge(
    summary: EpisodeRangeSummary,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
    containerColor: Color =
        if (emphasized) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
    contentColor: Color =
        if (emphasized) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
) {
    val motion = MaterialTheme.zenithMotion
    val reduceMotion = LocalIsLowPerf.current || motion.isReducedMotion
    val colorSpec = if (reduceMotion) snap() else motion.fastEffects<Color>()

    val animatedContainerColor by animateColorAsState(
        targetValue = containerColor,
        animationSpec = colorSpec,
        label = "LocalizationEpisodeRangeBadgeContainer",
    )
    val animatedContentColor by animateColorAsState(
        targetValue = contentColor,
        animationSpec = colorSpec,
        label = "LocalizationEpisodeRangeBadgeContent",
    )

    val labelText = formatEpisodeRangeLabel(summary)
    val baseStyle =
        if (emphasized) {
            LocalEmphasizedTypography.current.labelSmall
        } else {
            MaterialTheme.typography.labelSmall
        }

    Box(
        modifier =
            modifier
                .clip(CircleShape)
                .background(animatedContainerColor)
                .padding(horizontal = 8.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = labelText,
            style = baseStyle.copy(fontFeatureSettings = "tnum"),
            color = animatedContentColor,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
public fun LocalizationTypeBadge(
    type: TranslationType,
    modifier: Modifier = Modifier,
) {
    val (label, containerColor, contentColor) =
        when (type) {
            TranslationType.DUB ->
                Triple(
                    stringResource(Res.string.player_audio_tag_dub),
                    MaterialTheme.colorScheme.tertiaryContainer,
                    MaterialTheme.colorScheme.onTertiaryContainer,
                )

            TranslationType.VO ->
                Triple(
                    stringResource(Res.string.player_audio_tag_voiceover),
                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.80f),
                    MaterialTheme.colorScheme.onSurface,
                )

            TranslationType.SUB ->
                Triple(
                    stringResource(Res.string.player_audio_tag_subtitles),
                    MaterialTheme.colorScheme.secondaryContainer,
                    MaterialTheme.colorScheme.onSecondaryContainer,
                )

            TranslationType.ORIGINAL ->
                Triple(
                    stringResource(Res.string.player_audio_tag_original),
                    MaterialTheme.colorScheme.primaryContainer,
                    MaterialTheme.colorScheme.onPrimaryContainer,
                )

            TranslationType.UNKNOWN -> return
        }

    Box(
        modifier =
            modifier
                .clip(CornerExtraSmall)
                .background(containerColor)
                .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = contentColor,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
public fun LocalizationTypeSummaryChip(
    type: TranslationType,
    summary: EpisodeRangeSummary,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val (typeLabel, containerColor, contentColor) =
        when (type) {
            TranslationType.DUB ->
                Triple(
                    stringResource(Res.string.player_audio_tag_dub),
                    MaterialTheme.colorScheme.tertiaryContainer,
                    MaterialTheme.colorScheme.onTertiaryContainer,
                )

            TranslationType.VO ->
                Triple(
                    stringResource(Res.string.player_audio_tag_voiceover),
                    MaterialTheme.colorScheme.secondaryContainer,
                    MaterialTheme.colorScheme.onSecondaryContainer,
                )

            TranslationType.SUB ->
                Triple(
                    stringResource(Res.string.player_audio_tag_subtitles),
                    MaterialTheme.colorScheme.surfaceContainerHighest,
                    MaterialTheme.colorScheme.onSurface,
                )

            TranslationType.ORIGINAL ->
                Triple(
                    stringResource(Res.string.player_audio_tag_original),
                    MaterialTheme.colorScheme.primaryContainer,
                    MaterialTheme.colorScheme.onPrimaryContainer,
                )

            TranslationType.UNKNOWN -> return
        }

    val rangeLabel = formatEpisodeRangeLabel(summary)
    val border =
        if (selected) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
        } else {
            null
        }

    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = typeLabel,
                style = LocalEmphasizedTypography.current.labelSmall,
                color = contentColor,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = "·",
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.7f),
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = rangeLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = contentColor,
                maxLines = 1,
                softWrap = false,
            )
        }
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = CornerSmall,
            color = containerColor,
            contentColor = contentColor,
            border = border,
            modifier = modifier.zenithPointerHand(),
            content = content,
        )
    } else {
        Surface(
            shape = CornerSmall,
            color = containerColor,
            contentColor = contentColor,
            border = border,
            modifier = modifier,
            content = content,
        )
    }
}
