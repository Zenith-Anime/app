package com.ineedmypills.zenith.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.provider.model.localizedCons
import com.ineedmypills.zenith.provider.model.localizedDescription
import com.ineedmypills.zenith.provider.model.localizedHighlights
import com.ineedmypills.zenith.provider.model.localizedName
import com.ineedmypills.zenith.provider.model.localizedPros
import com.ineedmypills.zenith.ui.theme.nestedCornerShape
import com.ineedmypills.zenith.ui.theme.success
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.provider_fallback_drag_hint

public data class ProviderCardItem(
    val id: String,
    val title: String,
    val description: String,
    val pros: List<String>,
    val cons: List<String>,
    val highlights: List<String> = emptyList(),
    val isPrimaryOption: Boolean = false,
)

public fun com.ineedmypills.zenith.provider.model.PluginManifest.toCardItem(
    isPrimaryOption: Boolean = false,
    locale: String? = null,
): ProviderCardItem =
    ProviderCardItem(
        id = name,
        title = localizedName(locale),
        description = localizedDescription(locale),
        pros = localizedPros(locale),
        cons = localizedCons(locale),
        highlights = localizedHighlights(locale),
        isPrimaryOption = isPrimaryOption,
    )

@Composable
public fun ZenithProviderCard(
    item: ProviderCardItem,
    isSelected: Boolean,
    onSelectToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    showDragHandle: Boolean = true,
) {
    val cardOuterRadius = 28.dp
    val cardPadding = 16.dp
    val cardShape = MaterialTheme.shapes.extraLarge
    val innerChipShape = nestedCornerShape(outerRadius = cardOuterRadius, padding = cardPadding)
    val interactionSource = remember { MutableInteractionSource() }

    Card(
        modifier =
            modifier
                .fillMaxWidth()
                .zenithPointerHand()
                .zenithFocusRing(
                    shape = cardShape,
                    interactionSource = interactionSource,
                    focusable = false,
                ).clip(cardShape)
                .toggleable(
                    value = isSelected,
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    role = Role.Switch,
                    onValueChange = onSelectToggle,
                ),
        shape = cardShape,
        border = if (isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
        colors =
            CardDefaults.cardColors(
                containerColor =
                    if (isSelected) {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
            ),
    ) {
        Column(modifier = Modifier.padding(cardPadding)) {
            ProviderCardHeader(
                title = item.title,
                description = item.description,
                isSelected = isSelected,
                showDragHandle = showDragHandle,
            )

            if (item.highlights.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    item.highlights.forEach { highlight ->
                        ProviderHighlightChip(
                            highlight = highlight,
                            shape = innerChipShape,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (item.pros.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item.pros.forEach { pro ->
                        ProviderBulletRow(
                            text = pro,
                            icon = Icons.Outlined.AddCircleOutline,
                            iconTint = MaterialTheme.colorScheme.success,
                            textColor = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            if (item.cons.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item.cons.forEach { con ->
                        ProviderBulletRow(
                            text = con,
                            icon = Icons.Outlined.RemoveCircleOutline,
                            iconTint = MaterialTheme.colorScheme.error,
                            textColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProviderCardHeader(
    title: String,
    description: String,
    isSelected: Boolean,
    showDragHandle: Boolean,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (showDragHandle) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.List,
                contentDescription = stringResource(Res.string.provider_fallback_drag_hint),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 10.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = isSelected,
            onCheckedChange = null,
        )
    }
}

@Composable
private fun ProviderHighlightChip(
    highlight: String,
    shape: Shape,
) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        shape = shape,
    ) {
        Text(
            text = highlight,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun ProviderBulletRow(
    text: String,
    icon: ImageVector,
    iconTint: Color,
    textColor: Color,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = textColor,
        )
    }
}
