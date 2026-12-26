package com.ineedmypills.zenith.feature.settings.ui.provider

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.domain.model.MirrorEvaluation
import com.ineedmypills.zenith.feature.settings.component.ProviderSettingsComponent
import com.ineedmypills.zenith.provider.model.ProviderMirrorSpec
import com.ineedmypills.zenith.ui.components.ZenithGlassCard
import com.ineedmypills.zenith.ui.components.ZenithSelectableItem
import com.ineedmypills.zenith.ui.components.ZenithTooltip
import com.ineedmypills.zenith.ui.components.zenithPointerHand
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.provider_mirrors_auto_active_badge
import zenith.core.ui.generated.resources.provider_mirrors_auto_active_format
import zenith.core.ui.generated.resources.provider_mirrors_auto_select_desc
import zenith.core.ui.generated.resources.provider_mirrors_auto_select_title
import zenith.core.ui.generated.resources.provider_mirrors_available_title
import zenith.core.ui.generated.resources.provider_mirrors_check_availability
import zenith.core.ui.generated.resources.provider_mirrors_choose_or_enter
import zenith.core.ui.generated.resources.provider_mirrors_custom_url_label
import zenith.core.ui.generated.resources.provider_mirrors_latency_format
import zenith.core.ui.generated.resources.provider_mirrors_manual_title
import zenith.core.ui.generated.resources.provider_mirrors_official_badge
import zenith.core.ui.generated.resources.provider_mirrors_offline_status
import zenith.core.ui.generated.resources.provider_mirrors_title

@Composable
public fun UnifiedMirrorSettingsCard(
    component: ProviderSettingsComponent,
    modifier: Modifier = Modifier,
    providerId: String = component.providerId,
    title: String = stringResource(Res.string.provider_mirrors_title),
) {
    val coroutineScope = rememberCoroutineScope()
    val isAutoMirror by component.isAutoMirror().collectAsState(initial = true)
    val manualMirror by component.getManualMirror().collectAsState(initial = null)
    val evaluations by component.observeMirrorEvaluations().collectAsState()
    val mirrors = remember(providerId) { component.getMirrors() }

    var isProbing by remember { mutableStateOf(false) }

    LaunchedEffect(providerId) {
        if (evaluations.isEmpty() && mirrors.isNotEmpty()) {
            isProbing = true
            component.probeMirrors(forceRefresh = false)
            isProbing = false
        }
    }

    val evaluationsMap = remember(evaluations) { evaluations.associateBy { it.url } }
    val bestMirror = remember(evaluations) { evaluations.firstOrNull { it.isOnline } }

    val isStandardManual = mirrors.any { it.url.equals(manualMirror, ignoreCase = true) }
    var isCustomManualInput by remember(manualMirror) {
        mutableStateOf(!manualMirror.isNullOrBlank() && !isStandardManual)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )

            val checkDesc = stringResource(Res.string.provider_mirrors_check_availability)
            ZenithTooltip(text = checkDesc) {
                IconButton(
                    onClick = {
                        coroutineScope.launch {
                            isProbing = true
                            component.probeMirrors(forceRefresh = true)
                            isProbing = false
                        }
                    },
                    enabled = !isProbing,
                    modifier = Modifier.zenithPointerHand(enabled = !isProbing),
                ) {
                    if (isProbing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = checkDesc,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        // Auto Mirror Switch Card
        MirrorAutoSelectCard(
            isAutoMirror = isAutoMirror,
            bestMirror = bestMirror,
            onToggle = { component.setAutoMirror(it) },
        )

        // Detailed Mirror Pool List Card
        MirrorPoolListCard(
            mirrors = mirrors.toImmutableList(),
            evaluationsMap = evaluationsMap.toImmutableMap(),
            bestMirror = bestMirror,
            manualMirror = manualMirror,
            isAutoMirror = isAutoMirror,
            isCustomManualInput = isCustomManualInput,
            onSelectMirror = { url ->
                component.setManualMirror(url)
                isCustomManualInput = false
            },
            onSelectCustomManual = { isCustomManualInput = true },
            onCustomUrlChange = { component.setManualMirror(it) },
        )
    }
}

@Composable
private fun MirrorAutoSelectCard(
    isAutoMirror: Boolean,
    bestMirror: MirrorEvaluation?,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    ZenithGlassCard(modifier = modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        ListItem(
            modifier = Modifier.clickable { onToggle(!isAutoMirror) },
            leadingContent = {
                Icon(
                    imageVector = Icons.Outlined.Sync,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            trailingContent = {
                Switch(
                    checked = isAutoMirror,
                    onCheckedChange = onToggle,
                )
            },
            content = {
                Text(
                    text = stringResource(Res.string.provider_mirrors_auto_select_title),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                )
            },
            supportingContent = {
                Text(
                    text = if (isAutoMirror && bestMirror != null) {
                        stringResource(Res.string.provider_mirrors_auto_active_format, bestMirror.displayName, bestMirror.latencyMs)
                    } else {
                        stringResource(Res.string.provider_mirrors_auto_select_desc)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
    }
}

@Composable
private fun MirrorBadgePill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    isBold: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraSmall,
        color = containerColor,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isBold) FontWeight.Bold else null,
            color = contentColor,
            modifier = Modifier.padding(
                horizontal = if (isBold) 6.dp else 4.dp,
                vertical = if (isBold) 2.dp else 1.dp,
            ),
        )
    }
}

@Composable
private fun MirrorPoolListCard(
    mirrors: kotlinx.collections.immutable.ImmutableList<ProviderMirrorSpec>,
    evaluationsMap: kotlinx.collections.immutable.ImmutableMap<String, MirrorEvaluation>,
    bestMirror: MirrorEvaluation?,
    manualMirror: String?,
    isAutoMirror: Boolean,
    isCustomManualInput: Boolean,
    onSelectMirror: (String) -> Unit,
    onSelectCustomManual: () -> Unit,
    onCustomUrlChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    ZenithGlassCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .selectableGroup(),
        ) {
            Text(
                text = if (isAutoMirror) {
                    stringResource(Res.string.provider_mirrors_available_title)
                } else {
                    stringResource(Res.string.provider_mirrors_choose_or_enter)
                },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp),
            )

            mirrors.forEach { mirror ->
                val eval = evaluationsMap[mirror.url]
                val isBest = isAutoMirror && bestMirror?.url == mirror.url
                val isSelectedManual =
                    !isAutoMirror && !isCustomManualInput && manualMirror.equals(mirror.url, ignoreCase = true)
                val isHighlighted = if (isAutoMirror) isBest else isSelectedManual

                MirrorListItem(
                    mirror = mirror,
                    evaluation = eval,
                    isSelected = isHighlighted,
                    isAutoMode = isAutoMirror,
                    isBestInAuto = isBest,
                    onClick = {
                        if (!isAutoMirror) {
                            onSelectMirror(mirror.url)
                        }
                    },
                )
            }

            if (!isAutoMirror) {
                Spacer(modifier = Modifier.height(6.dp))

                ZenithSelectableItem(
                    selected = isCustomManualInput,
                    onClick = onSelectCustomManual,
                    label = stringResource(Res.string.provider_mirrors_manual_title),
                    modifier = Modifier.padding(vertical = 4.dp),
                )

                AnimatedVisibility(visible = isCustomManualInput) {
                    OutlinedTextField(
                        value = manualMirror.orEmpty(),
                        onValueChange = onCustomUrlChange,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        placeholder = { Text(mirrors.firstOrNull()?.url ?: "https://...") },
                        label = { Text(stringResource(Res.string.provider_mirrors_custom_url_label)) },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        singleLine = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun MirrorListItem(
    mirror: ProviderMirrorSpec,
    evaluation: MirrorEvaluation?,
    isSelected: Boolean,
    isAutoMode: Boolean,
    isBestInAuto: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = !isAutoMode,
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        shape = MaterialTheme.shapes.medium,
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else Color.Transparent,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            MirrorInfoColumn(
                mirror = mirror,
                isSelected = isSelected,
                isBestInAuto = isBestInAuto,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (evaluation == null) {
                    Text(
                        text = "-",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else if (!evaluation.isOnline) {
                    Text(
                        text = stringResource(Res.string.provider_mirrors_offline_status),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else {
                    val latency = evaluation.latencyMs
                    val pingColor = when {
                        latency < 150 -> MaterialTheme.colorScheme.primary
                        latency < 400 -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.error
                    }
                    Text(
                        text = stringResource(Res.string.provider_mirrors_latency_format, latency),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = pingColor,
                    )
                }

                if (isSelected && !isAutoMode) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                    )
                }
            }
        }
    }
}

@Composable
private fun MirrorInfoColumn(
    mirror: ProviderMirrorSpec,
    isSelected: Boolean,
    isBestInAuto: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = mirror.displayName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )

            if (mirror.isOfficial) {
                MirrorBadgePill(
                    text = stringResource(Res.string.provider_mirrors_official_badge),
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    isBold = false,
                )
            }

            if (isBestInAuto) {
                MirrorBadgePill(
                    text = stringResource(Res.string.provider_mirrors_auto_active_badge),
                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    contentColor = MaterialTheme.colorScheme.primary,
                    isBold = true,
                )
            }
        }

        mirror.description?.let { desc ->
            Text(
                text = desc,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            )
        }
    }
}
