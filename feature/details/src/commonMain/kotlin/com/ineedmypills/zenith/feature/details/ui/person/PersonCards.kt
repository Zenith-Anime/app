package com.ineedmypills.zenith.feature.details.ui.person

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.ineedmypills.zenith.domain.model.PersonVoiceRole
import com.ineedmypills.zenith.domain.model.PersonWork
import com.ineedmypills.zenith.ui.components.zenithFocusRing
import com.ineedmypills.zenith.ui.components.zenithPointerHand
import com.ineedmypills.zenith.ui.theme.nestedCornerShape
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.entity_character
import zenith.core.ui.generated.resources.no_cover
import zenith.core.ui.generated.resources.person_in_anime

@Composable
internal fun VoiceRoleCard(
    role: PersonVoiceRole,
    onCharacterClick: () -> Unit,
    onAnimeClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = MaterialTheme.shapes.large
    val innerShape = nestedCornerShape(outerRadius = 16.dp, padding = 10.dp)

    OutlinedCard(
        modifier = modifier.fillMaxWidth(),
        shape = cardShape,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VoiceRoleEntityRow(
                imageUrl = role.characterImageUrl,
                contentDescription = role.characterName,
                title = role.characterRussian ?: role.characterName,
                subtitle = stringResource(Res.string.entity_character),
                subtitleColor = MaterialTheme.colorScheme.primary,
                shape = innerShape,
                onClick = onCharacterClick,
                modifier = Modifier.weight(1f),
            )

            Spacer(modifier = Modifier.width(8.dp))

            VoiceRoleEntityRow(
                imageUrl = role.animePosterUrl,
                contentDescription = role.animeName,
                title = role.animeRussian ?: role.animeName,
                subtitle = stringResource(Res.string.person_in_anime),
                subtitleColor = MaterialTheme.colorScheme.onSurfaceVariant,
                shape = innerShape,
                onClick = onAnimeClick,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun VoiceRoleEntityRow(
    imageUrl: String?,
    contentDescription: String,
    title: String,
    subtitle: String,
    subtitleColor: Color,
    shape: Shape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .zenithFocusRing(
                shape = shape,
                interactionSource = interactionSource,
                focusable = false,
            ).clip(shape)
            .zenithPointerHand()
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick,
            ),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.size(48.dp, 60.dp),
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            val fallbackPainter = painterResource(Res.drawable.no_cover)
            AsyncImage(
                model = imageUrl,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                error = fallbackPainter,
                fallback = fallbackPainter,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = subtitleColor,
            )
        }
    }
}

@Composable
internal fun PersonWorkCard(
    work: PersonWork,
    onAnimeClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = MaterialTheme.shapes.large
    val innerShape = nestedCornerShape(outerRadius = 16.dp, padding = 10.dp)
    val cardInteraction = remember { MutableInteractionSource() }

    OutlinedCard(
        onClick = onAnimeClick,
        interactionSource = cardInteraction,
        modifier =
            modifier
                .fillMaxWidth()
                .zenithPointerHand()
                .zenithFocusRing(
                    shape = cardShape,
                    interactionSource = cardInteraction,
                    focusable = false,
                ),
        shape = cardShape,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(48.dp, 64.dp),
                shape = innerShape,
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                val fallbackPainter = painterResource(Res.drawable.no_cover)
                AsyncImage(
                    model = work.animePosterUrl,
                    contentDescription = work.animeName,
                    contentScale = ContentScale.Crop,
                    error = fallbackPainter,
                    fallback = fallbackPainter,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = work.animeRussian ?: work.animeName,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val role = work.role
                if (!role.isNullOrBlank()) {
                    Text(
                        text = role,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}
