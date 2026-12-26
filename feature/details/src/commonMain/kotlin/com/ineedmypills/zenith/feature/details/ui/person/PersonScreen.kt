package com.ineedmypills.zenith.feature.details.ui.person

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
import com.ineedmypills.zenith.domain.model.CharacterId
import com.ineedmypills.zenith.domain.model.Person
import com.ineedmypills.zenith.feature.details.component.PersonComponent
import com.ineedmypills.zenith.feature.details.ui.DetailsEntityEmptyCard
import com.ineedmypills.zenith.feature.details.ui.DetailsEntityLoadingSkeleton
import com.ineedmypills.zenith.feature.details.ui.DetailsErrorCard
import com.ineedmypills.zenith.feature.details.ui.EntityScreenDisplayMode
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
import zenith.core.ui.generated.resources.entity_person
import zenith.core.ui.generated.resources.error_loading
import zenith.core.ui.generated.resources.no_cover
import zenith.core.ui.generated.resources.person_birthday_short
import zenith.core.ui.generated.resources.person_roles_format
import zenith.core.ui.generated.resources.person_works_format

@Composable
public fun PersonScreen(
    component: PersonComponent,
    modifier: Modifier = Modifier,
) {
    val state by component.models.subscribeAsState()
    val horizontalMargin = LocalZenithWidthSizeClass.current.horizontalMargin
    val title = state.person?.russian ?: state.person?.name ?: stringResource(Res.string.entity_person)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            PersonTopBar(
                title = title,
                onBack = { component.onOutput(PersonComponent.Output.NavigateBack) },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val person = state.person
            val displayMode =
                when {
                    state.isLoading -> EntityScreenDisplayMode.LOADING
                    state.error != null -> EntityScreenDisplayMode.ERROR
                    person != null -> EntityScreenDisplayMode.LOADED
                    else -> EntityScreenDisplayMode.EMPTY
                }
            ZenithSkeletonTransition(
                targetState = displayMode,
                modifier = Modifier.fillMaxSize(),
                label = "person_state_transition",
            ) { mode ->
                PersonScreenBody(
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
private fun PersonScreenBody(
    mode: EntityScreenDisplayMode,
    state: com.ineedmypills.zenith.feature.details.store.PersonStore.State,
    component: PersonComponent,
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
            val loaded = state.person
            if (loaded != null) {
                PersonLoadedContent(
                    person = loaded,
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
private fun PersonTopBar(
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
private fun PersonLoadedContent(
    person: Person,
    component: PersonComponent,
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
                PersonHeader(person = person)
            }

            item {
                PersonContentSections(person = person, component = component)
            }
        }
    }
}

@Composable
private fun PersonHeader(
    person: Person,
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
                model = person.imageUrl,
                contentDescription = person.name,
                contentScale = ContentScale.Crop,
                error = fallbackPainter,
                fallback = fallbackPainter,
                modifier = Modifier.fillMaxSize(),
            )
        }

        PersonMetadata(person = person, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun PersonContentSections(
    person: Person,
    component: PersonComponent,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        if (person.voiceRoles.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(Res.string.person_roles_format, person.voiceRoles.size),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                person.voiceRoles.forEach { role ->
                    VoiceRoleCard(
                        role = role,
                        onCharacterClick = {
                            component.onOutput(PersonComponent.Output.NavigateToCharacter(CharacterId(role.characterId)))
                        },
                        onAnimeClick = {
                            component.onOutput(PersonComponent.Output.NavigateToAnime(AnimeId(role.animeId)))
                        },
                    )
                }
            }
        }

        if (person.works.isNotEmpty()) {
            val isExpanded = LocalZenithWidthSizeClass.current.isAtLeastExpandedWidth
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(Res.string.person_works_format, person.works.size),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (isExpanded && person.works.size > 1) {
                    person.works.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            pair.forEach { work ->
                                PersonWorkCard(
                                    work = work,
                                    onAnimeClick = {
                                        component.onOutput(PersonComponent.Output.NavigateToAnime(AnimeId(work.animeId)))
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
                    person.works.forEach { work ->
                        PersonWorkCard(
                            work = work,
                            onAnimeClick = {
                                component.onOutput(PersonComponent.Output.NavigateToAnime(AnimeId(work.animeId)))
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonMetadata(
    person: Person,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = person.russian ?: person.name,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (person.russian != null && person.russian != person.name) {
            Text(
                text = person.name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val jobTitle = person.jobTitle
        if (!jobTitle.isNullOrBlank()) {
            Text(
                text = jobTitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        val birthDate = person.birthDate
        if (!birthDate.isNullOrBlank()) {
            Text(
                text = stringResource(Res.string.person_birthday_short, birthDate),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
