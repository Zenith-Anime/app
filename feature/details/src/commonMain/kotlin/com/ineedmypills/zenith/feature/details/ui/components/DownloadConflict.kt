package com.ineedmypills.zenith.feature.details.ui.components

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.ui.components.zenithFocusRing
import com.ineedmypills.zenith.ui.components.zenithPointerHand
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.action_cancel
import zenith.core.ui.generated.resources.action_download
import zenith.core.ui.generated.resources.download_conflict_alternative_format
import zenith.core.ui.generated.resources.download_conflict_no_voiceovers
import zenith.core.ui.generated.resources.download_conflict_quality_unavailable
import zenith.core.ui.generated.resources.download_conflict_skip_format
import zenith.core.ui.generated.resources.download_conflict_title
import zenith.core.ui.generated.resources.download_conflict_voiceover_unavailable

internal sealed interface DownloadConflict {
    val seasonId: Int
    val episodeNumber: Int

    data class MissingVoiceover(
        override val seasonId: Int,
        override val episodeNumber: Int,
        val requestedVoiceover: String,
        val availableVoiceovers: List<String>,
    ) : DownloadConflict

    data class MissingQuality(
        override val seasonId: Int,
        override val episodeNumber: Int,
        val requestedQuality: String,
        val availableQualities: List<String>,
    ) : DownloadConflict
}

@Composable
internal fun DownloadConflictDialog(
    conflicts: ImmutableList<DownloadConflict>,
    onConfirm: (
        resolvedVoiceovers: Map<String, String>,
        resolvedQualities: Map<String, String>,
        skippedEpisodes: Set<String>,
    ) -> Unit,
    onDismiss: () -> Unit,
    primaryColor: Color,
) {
    val resolvedVoiceovers = remember { mutableStateMapOf<String, String>() }
    val resolvedQualities = remember { mutableStateMapOf<String, String>() }
    val skippedEpisodes =
        rememberSaveable(
            stateSaver =
                Saver(
                    save = { it.toList() },
                    restore = { it.toSet() },
                ),
        ) { mutableStateOf(emptySet<String>()) }

    val confirmInteraction = remember { MutableInteractionSource() }
    val dismissInteraction = remember { MutableInteractionSource() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(Res.string.download_conflict_title),
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 300.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(
                    items = conflicts,
                    key = { "${it.seasonId}-${it.episodeNumber}-${it::class.simpleName.orEmpty()}" },
                ) { conflict ->
                    val key = "${conflict.seasonId}-${conflict.episodeNumber}"
                    val isSkipped = skippedEpisodes.value.contains(key)
                    val resolvedValue =
                        when (conflict) {
                            is DownloadConflict.MissingVoiceover -> resolvedVoiceovers[key]
                            is DownloadConflict.MissingQuality -> resolvedQualities[key]
                        }
                    DownloadConflictItemCard(
                        conflict = conflict,
                        conflictKey = key,
                        isSkipped = isSkipped,
                        resolvedValue = resolvedValue,
                        onSkipChange = { checked ->
                            skippedEpisodes.value =
                                if (checked) {
                                    skippedEpisodes.value + key
                                } else {
                                    skippedEpisodes.value - key
                                }
                        },
                        onResolve = { value ->
                            when (conflict) {
                                is DownloadConflict.MissingVoiceover -> resolvedVoiceovers[key] = value
                                is DownloadConflict.MissingQuality -> resolvedQualities[key] = value
                            }
                        },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(resolvedVoiceovers.toMap(), resolvedQualities.toMap(), skippedEpisodes.value)
                },
                interactionSource = confirmInteraction,
                modifier =
                    Modifier
                        .zenithPointerHand()
                        .zenithFocusRing(
                            shape = CircleShape,
                            interactionSource = confirmInteraction,
                            focusable = false,
                        ),
            ) {
                Text(stringResource(Res.string.action_download))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                interactionSource = dismissInteraction,
                modifier =
                    Modifier
                        .zenithPointerHand()
                        .zenithFocusRing(
                            shape = CircleShape,
                            interactionSource = dismissInteraction,
                            focusable = false,
                        ),
            ) {
                Text(stringResource(Res.string.action_cancel))
            }
        },
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )
}

@Composable
private fun DownloadConflictItemCard(
    conflict: DownloadConflict,
    conflictKey: String,
    isSkipped: Boolean,
    resolvedValue: String?,
    onSkipChange: (Boolean) -> Unit,
    onResolve: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val skipInteraction = remember(conflictKey) { MutableInteractionSource() }
    Card(
        modifier = modifier.fillMaxWidth(),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .zenithFocusRing(
                            shape = MaterialTheme.shapes.small,
                            interactionSource = skipInteraction,
                            focusable = false,
                        ).clip(MaterialTheme.shapes.small)
                        .zenithPointerHand()
                        .toggleable(
                            value = isSkipped,
                            role = Role.Checkbox,
                            interactionSource = skipInteraction,
                            indication = ripple(),
                            onValueChange = onSkipChange,
                        ).padding(horizontal = 4.dp),
            ) {
                Checkbox(
                    checked = isSkipped,
                    onCheckedChange = null,
                )
                Text(
                    text = stringResource(Res.string.download_conflict_skip_format, conflict.episodeNumber),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            if (!isSkipped) {
                DownloadConflictResolution(
                    conflict = conflict,
                    conflictKey = conflictKey,
                    resolvedValue = resolvedValue,
                    onResolve = onResolve,
                )
            }
        }
    }
}

@Composable
private fun DownloadConflictResolution(
    conflict: DownloadConflict,
    conflictKey: String,
    resolvedValue: String?,
    onResolve: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        when (conflict) {
            is DownloadConflict.MissingVoiceover -> {
                Text(
                    text = stringResource(
                        Res.string.download_conflict_voiceover_unavailable,
                        conflict.requestedVoiceover,
                        conflict.episodeNumber,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(modifier = Modifier.height(4.dp))
                if (conflict.availableVoiceovers.isNotEmpty()) {
                    ConflictAlternativeSelector(
                        conflictKey = conflictKey,
                        options = conflict.availableVoiceovers.toImmutableList(),
                        resolvedValue = resolvedValue,
                        onSelect = onResolve,
                    )
                } else {
                    Text(
                        text = stringResource(Res.string.download_conflict_no_voiceovers),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            is DownloadConflict.MissingQuality -> {
                Text(
                    text = stringResource(
                        Res.string.download_conflict_quality_unavailable,
                        conflict.requestedQuality,
                        conflict.episodeNumber,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(modifier = Modifier.height(4.dp))
                if (conflict.availableQualities.isNotEmpty()) {
                    ConflictAlternativeSelector(
                        conflictKey = conflictKey,
                        options = conflict.availableQualities.toImmutableList(),
                        resolvedValue = resolvedValue,
                        onSelect = onResolve,
                    )
                }
            }
        }
    }
}

@Composable
private fun ConflictAlternativeSelector(
    conflictKey: String,
    options: ImmutableList<String>,
    resolvedValue: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val interactionSource = remember(conflictKey) { MutableInteractionSource() }
    val selected = resolvedValue ?: options.first()
    val currentOnSelect by rememberUpdatedState(onSelect)

    LaunchedEffect(Unit) {
        if (resolvedValue == null) {
            currentOnSelect(selected)
        }
    }

    Box(modifier = modifier) {
        Surface(
            onClick = { expanded = true },
            interactionSource = interactionSource,
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .zenithPointerHand()
                    .zenithFocusRing(
                        shape = MaterialTheme.shapes.small,
                        interactionSource = interactionSource,
                        focusable = false,
                    ),
        ) {
            Text(
                text = stringResource(Res.string.download_conflict_alternative_format, selected),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(10.dp),
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    },
                    modifier = Modifier.zenithPointerHand(),
                )
            }
        }
    }
}
