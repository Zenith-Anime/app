package com.ineedmypills.zenith.feature.details.ui.character

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.ineedmypills.zenith.domain.model.AnimeId
import com.ineedmypills.zenith.domain.model.Character
import com.ineedmypills.zenith.domain.model.PersonId
import com.ineedmypills.zenith.feature.details.component.CharacterComponent
import com.ineedmypills.zenith.feature.details.ui.DetailsEntityEmptyCard
import com.ineedmypills.zenith.feature.details.ui.DetailsEntityLoadingSkeleton
import com.ineedmypills.zenith.feature.details.ui.DetailsErrorCard
import com.ineedmypills.zenith.feature.details.ui.EntityScreenDisplayMode
import com.ineedmypills.zenith.ui.components.CatalogText
import com.ineedmypills.zenith.ui.components.ZenithSkeletonTransition
import com.ineedmypills.zenith.ui.components.ZenithTooltip
import com.ineedmypills.zenith.ui.components.zenithFocusRing
import com.ineedmypills.zenith.ui.components.zenithPointerHand
import com.ineedmypills.zenith.ui.layout.LocalZenithWidthSizeClass
import com.ineedmypills.zenith.ui.layout.horizontalMargin
import com.ineedmypills.zenith.ui.layout.isAtLeastExpandedWidth
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.back_content_description
import zenith.core.ui.generated.resources.character_roles_title
import zenith.core.ui.generated.resources.character_seiyuu_title
import zenith.core.ui.generated.resources.entity_also_known_as
import zenith.core.ui.generated.resources.entity_character
import zenith.core.ui.generated.resources.entity_details_description
import zenith.core.ui.generated.resources.error_loading
import zenith.core.ui.generated.resources.no_cover

@Composable
public fun CharacterScreen(
    component: CharacterComponent,
    modifier: Modifier = Modifier,
) {
    val state by component.models.subscribeAsState()
    val horizontalMargin = LocalZenithWidthSizeClass.current.horizontalMargin
    val title = state.character?.russian ?: state.character?.name ?: stringResource(Res.string.entity_character)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            CharacterTopBar(
                title = title,
                onBack = { component.onOutput(CharacterComponent.Output.NavigateBack) },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val character = state.character
            val displayMode =
                when {
                    state.isLoading -> EntityScreenDisplayMode.LOADING
                    state.error != null -> EntityScreenDisplayMode.ERROR
                    character != null -> EntityScreenDisplayMode.LOADED
                    else -> EntityScreenDisplayMode.EMPTY
                }
            ZenithSkeletonTransition(
                targetState = displayMode,
                modifier = Modifier.fillMaxSize(),
                label = "character_state_transition",
            ) { mode ->
                CharacterScreenBody(
                    mode = mode,
                    state = state,
                    component = component,
                    horizontalMargin = horizontalMargin,
                )
            }
        }
    }
}

@Composable
private fun CharacterScreenBody(
    mode: EntityScreenDisplayMode,
    state: com.ineedmypills.zenith.feature.details.store.CharacterStore.State,
    component: CharacterComponent,
    horizontalMargin: androidx.compose.ui.unit.Dp,
) {
    when (mode) {
        EntityScreenDisplayMode.LOADING -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter,
            ) {
                DetailsEntityLoadingSkeleton(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .widthIn(max = 1040.dp)
                            .padding(horizontal = horizontalMargin, vertical = 16.dp),
                )
            }
        }

        EntityScreenDisplayMode.ERROR -> {
            Box(
                modifier = Modifier.fillMaxSize().padding(horizontal = horizontalMargin),
                contentAlignment = Alignment.Center,
            ) {
                DetailsErrorCard(
                    error = state.error ?: stringResource(Res.string.error_loading),
                    onRetry = component::onRefresh,
                    modifier = Modifier.widthIn(max = 480.dp),
                )
            }
        }

        EntityScreenDisplayMode.LOADED -> {
            val loaded = state.character
            if (loaded != null) {
                CharacterLoadedContent(
                    character = loaded,
                    component = component,
                    horizontalMargin = horizontalMargin,
                )
            }
        }

        EntityScreenDisplayMode.EMPTY -> {
            Box(
                modifier = Modifier.fillMaxSize().padding(horizontal = horizontalMargin),
                contentAlignment = Alignment.Center,
            ) {
                DetailsEntityEmptyCard(
                    onRetry = component::onRefresh,
                    modifier = Modifier.widthIn(max = 480.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CharacterTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val backInteraction = remember { MutableInteractionSource() }
    TopAppBar(
        modifier = modifier,
        title = {
            Text(
                text = title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleMedium,
            )
        },
        navigationIcon = {
            val backLabel = stringResource(Res.string.back_content_description)
            ZenithTooltip(text = backLabel) {
                IconButton(
                    onClick = onBack,
                    interactionSource = backInteraction,
                    modifier =
                        Modifier
                            .zenithPointerHand()
                            .zenithFocusRing(
                                shape = CircleShape,
                                interactionSource = backInteraction,
                                focusable = false,
                            ),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = backLabel,
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    )
}

@Composable
private fun CharacterLoadedContent(
    character: Character,
    component: CharacterComponent,
    horizontalMargin: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().widthIn(max = 1040.dp),
            contentPadding = PaddingValues(horizontal = horizontalMargin, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            item {
                CharacterHeader(character = character)
            }

            item {
                CharacterContentSections(character = character, component = component)
            }
        }
    }
}

@Composable
private fun CharacterHeader(
    character: Character,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.size(118.dp, 165.dp),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceVariant,
        ) {
            val fallbackPainter = painterResource(Res.drawable.no_cover)
            AsyncImage(
                model = character.imageUrl,
                contentDescription = character.name,
                contentScale = ContentScale.Crop,
                error = fallbackPainter,
                fallback = fallbackPainter,
                modifier = Modifier.fillMaxSize(),
            )
        }

        CharacterNames(character = character, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun CharacterContentSections(
    character: Character,
    component: CharacterComponent,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        val description = character.description
        if (!description.isNullOrBlank()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(Res.string.entity_details_description),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                CatalogText(
                    text = description,
                    onTagAction = { tag -> handleCatalogTag(tag, component) },
                )
            }
        }

        if (character.seiyuu.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(Res.string.character_seiyuu_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(character.seiyuu, key = { it.id }) { seiyuu ->
                        SeiyuuCard(
                            seiyuu = seiyuu,
                            onClick = {
                                component.onOutput(CharacterComponent.Output.NavigateToPerson(PersonId(seiyuu.id)))
                            },
                        )
                    }
                }
            }
        }

        if (character.animes.isNotEmpty()) {
            val isExpanded = LocalZenithWidthSizeClass.current.isAtLeastExpandedWidth
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(Res.string.character_roles_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (isExpanded && character.animes.size > 1) {
                    character.animes.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            pair.forEach { animeRole ->
                                CharacterAnimeRow(
                                    animeRole = animeRole,
                                    onClick = {
                                        component.onOutput(CharacterComponent.Output.NavigateToAnime(AnimeId(animeRole.id)))
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    character.animes.forEach { animeRole ->
                        CharacterAnimeRow(
                            animeRole = animeRole,
                            onClick = {
                                component.onOutput(CharacterComponent.Output.NavigateToAnime(AnimeId(animeRole.id)))
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CharacterNames(
    character: Character,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = character.russian ?: character.name,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (character.russian != null && character.russian != character.name) {
            Text(
                text = character.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val japanese = character.japanese
        if (!japanese.isNullOrBlank()) {
            Text(
                text = japanese,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val altName = character.altName
        if (!altName.isNullOrBlank()) {
            Text(
                text = stringResource(Res.string.entity_also_known_as, altName),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
