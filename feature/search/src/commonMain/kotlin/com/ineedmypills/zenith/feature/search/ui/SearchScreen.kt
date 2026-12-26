package com.ineedmypills.zenith.feature.search.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.ineedmypills.zenith.domain.model.Anime
import com.ineedmypills.zenith.domain.model.CanonicalAnimeFixtures
import com.ineedmypills.zenith.domain.model.GraphQLPoster
import com.ineedmypills.zenith.feature.search.component.SearchComponent
import com.ineedmypills.zenith.feature.search.store.SearchStore
import com.ineedmypills.zenith.ui.components.CatalogProviderMissingPlaceholder
import com.ineedmypills.zenith.ui.components.ZenithScaffold
import com.ineedmypills.zenith.ui.components.ZenithSkeletonTransition
import com.ineedmypills.zenith.ui.components.zenithFocusRing
import com.ineedmypills.zenith.ui.components.zenithPointerHand
import com.ineedmypills.zenith.ui.layout.LocalZenithWidthSizeClass
import com.ineedmypills.zenith.ui.layout.ZenithWidthSizeClass
import com.ineedmypills.zenith.ui.layout.horizontalMargin
import com.ineedmypills.zenith.ui.preview.PreviewFormFactors
import com.ineedmypills.zenith.ui.theme.ZenithTheme
import com.ineedmypills.zenith.ui.theme.zenithMotion
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.error_loading
import zenith.core.ui.generated.resources.filter_reset_short
import zenith.core.ui.generated.resources.nothing_found
import zenith.core.ui.generated.resources.retry
import zenith.core.ui.generated.resources.search_anime_placeholder

internal enum class SearchDisplayMode {
    CATALOG_MISSING,
    LOADING,
    INITIAL,
    ERROR,
    EMPTY,
    RESULTS,
}

internal fun resolveSearchDisplayMode(state: SearchStore.State): SearchDisplayMode =
    when {
        state.isCatalogMissing -> SearchDisplayMode.CATALOG_MISSING
        state.isLoading && state.searchResults.isEmpty() -> SearchDisplayMode.LOADING
        state.error != null && state.searchResults.isEmpty() -> SearchDisplayMode.ERROR
        state.isInitial -> SearchDisplayMode.INITIAL
        state.hasSearched && state.searchResults.isEmpty() -> SearchDisplayMode.EMPTY
        state.searchResults.isNotEmpty() -> SearchDisplayMode.RESULTS
        else -> SearchDisplayMode.INITIAL
    }

internal fun searchGridMinSize(widthSizeClass: ZenithWidthSizeClass): Dp =
    when (widthSizeClass) {
        ZenithWidthSizeClass.Compact -> 340.dp

        ZenithWidthSizeClass.Medium -> 300.dp

        ZenithWidthSizeClass.Expanded,
        ZenithWidthSizeClass.Large,
        ZenithWidthSizeClass.ExtraLarge,
        -> 360.dp
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun SearchScreen(
    component: SearchComponent,
    state: SearchStore.State,
    isLowPerf: Boolean,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf(state.query) }
    LaunchedEffect(state.query) {
        if (query != state.query) {
            query = state.query
        }
    }
    val filtersSlot by component.filtersSlot.subscribeAsState()

    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden)
    val widthSizeClass = LocalZenithWidthSizeClass.current
    val motion = MaterialTheme.zenithMotion

    val activeFilters = state.filters
    val filterActive =
        activeFilters.selectedGenres.isNotEmpty() ||
            activeFilters.kind != null ||
            activeFilters.status != null ||
            activeFilters.order != "popularity"

    ZenithScaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            SearchHeader(
                query = query,
                onQueryChange = { newQuery ->
                    query = newQuery
                    component.onIntent(SearchStore.Intent.Search(newQuery))
                },
                filterActive = filterActive,
                onOpenFilters = { component.onOpenFilters() },
                selectedGenres = activeFilters.selectedGenres,
                onToggleGenre = { component.onIntent(SearchStore.Intent.ToggleGenre(it)) },
                isLowPerf = isLowPerf,
            )
        },
    ) { padding ->
        val bottomPadding by animateDpAsState(
            targetValue = com.ineedmypills.zenith.ui.layout
                .zenithBottomContentPadding(),
            animationSpec = motion.defaultSpatial(),
            label = "search_bottom_padding",
        )
        val horizontalPadding by animateDpAsState(
            targetValue = widthSizeClass.horizontalMargin,
            animationSpec = motion.defaultSpatial(),
            label = "search_horizontal_padding",
        )
        val gridMinSize = searchGridMinSize(widthSizeClass)
        val displayMode = resolveSearchDisplayMode(state)
        val safeTopPadding = (padding.calculateTopPadding() + 8.dp).coerceAtLeast(0.dp)
        val safeBottomPadding = bottomPadding.coerceAtLeast(0.dp)
        val safeHorizontalPadding = horizontalPadding.coerceAtLeast(0.dp)

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            ZenithSkeletonTransition(
                targetState = displayMode,
                isLowPerf = isLowPerf,
                modifier = Modifier.fillMaxSize(),
                label = "search_state_transition",
            ) { mode ->
                SearchDisplayModeContent(
                    mode = mode,
                    component = component,
                    state = state,
                    query = query,
                    filterActive = filterActive,
                    isLowPerf = isLowPerf,
                    gridMinSize = gridMinSize,
                    basePadding = padding,
                    safeTopPadding = safeTopPadding,
                    safeBottomPadding = safeBottomPadding,
                    safeHorizontalPadding = safeHorizontalPadding,
                    onResetQuery = { query = "" },
                )
            }
        }
    }

    if (filtersSlot.child != null) {
        SearchFiltersSheet(
            component = component,
            state = state,
            sheetState = sheetState,
            onDismissRequest = { component.onDismissFilters() },
        )
    }
}

@Composable
private fun SearchDisplayModeContent(
    mode: SearchDisplayMode,
    component: SearchComponent,
    state: SearchStore.State,
    query: String,
    filterActive: Boolean,
    isLowPerf: Boolean,
    gridMinSize: androidx.compose.ui.unit.Dp,
    basePadding: PaddingValues,
    safeTopPadding: androidx.compose.ui.unit.Dp,
    safeBottomPadding: androidx.compose.ui.unit.Dp,
    safeHorizontalPadding: androidx.compose.ui.unit.Dp,
    onResetQuery: () -> Unit,
) {
    val statePadding =
        Modifier
            .fillMaxSize()
            .padding(
                top = safeTopPadding,
                bottom = safeBottomPadding,
                start = safeHorizontalPadding,
                end = safeHorizontalPadding,
            )
    when (mode) {
        SearchDisplayMode.CATALOG_MISSING -> {
            CatalogProviderMissingPlaceholder(
                onOpenStore = component::onOpenSettings,
                modifier = Modifier.fillMaxSize().padding(basePadding),
            )
        }

        SearchDisplayMode.LOADING -> {
            SearchSkeletonLoading(
                isLowPerf = isLowPerf,
                minColumnSize = gridMinSize,
                contentPadding =
                    PaddingValues(
                        top = safeTopPadding,
                        bottom = safeBottomPadding,
                        start = safeHorizontalPadding,
                        end = safeHorizontalPadding,
                    ),
            )
        }

        SearchDisplayMode.INITIAL -> {
            SearchPromptState(modifier = statePadding)
        }

        SearchDisplayMode.ERROR -> {
            SearchErrorState(
                error = state.error.orEmpty(),
                onRetry = { component.onIntent(SearchStore.Intent.Search(query)) },
                modifier = statePadding,
            )
        }

        SearchDisplayMode.EMPTY -> {
            SearchEmptyResultsState(
                showReset = filterActive || query.isNotBlank(),
                onReset = {
                    onResetQuery()
                    component.onIntent(SearchStore.Intent.ResetFilters)
                    component.onIntent(SearchStore.Intent.Search(""))
                },
                modifier = statePadding,
            )
        }

        SearchDisplayMode.RESULTS -> {
            SearchResultsGrid(
                component = component,
                state = state,
                query = query,
                gridMinSize = gridMinSize,
                basePadding = basePadding,
                safeTopPadding = safeTopPadding,
                safeBottomPadding = safeBottomPadding,
                safeHorizontalPadding = safeHorizontalPadding,
            )
        }
    }
}

@Composable
private fun SearchResultsGrid(
    component: SearchComponent,
    state: SearchStore.State,
    query: String,
    gridMinSize: androidx.compose.ui.unit.Dp,
    basePadding: PaddingValues,
    safeTopPadding: androidx.compose.ui.unit.Dp,
    safeBottomPadding: androidx.compose.ui.unit.Dp,
    safeHorizontalPadding: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    val motion = MaterialTheme.zenithMotion
    Box(modifier = modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = gridMinSize),
            contentPadding =
                PaddingValues(
                    top = safeTopPadding,
                    bottom = safeBottomPadding,
                    start = safeHorizontalPadding,
                    end = safeHorizontalPadding,
                ),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (state.error != null) {
                item(
                    key = "search_inline_error",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    SearchInlineErrorBanner(
                        message = state.error,
                        onRetry = { component.onIntent(SearchStore.Intent.Search(query)) },
                    )
                }
            }
            val uniqueResults = state.searchResults.distinctBy { it.id }
            items(
                items = uniqueResults,
                key = { it.id },
            ) { anime ->
                val isResolving = !state.resolvedPosters.containsKey(anime.id)
                val posterUrl = state.resolvedPosters[anime.id]?.takeIf { it.isNotBlank() }
                Box(
                    modifier =
                        Modifier.animateItem(
                            placementSpec = motion.defaultSpatial(),
                            fadeInSpec = motion.fastEffects(),
                            fadeOutSpec = motion.fastEffects(),
                        ),
                ) {
                    AnimeSearchItem(
                        anime = anime,
                        posterUrl = posterUrl,
                        transitionKey = "search_${anime.id}",
                        isLoading = isResolving,
                        onClick = {
                            component.onAnimeClick(
                                anime.copy(
                                    poster =
                                        GraphQLPoster(
                                            originalUrl = posterUrl,
                                            previewUrl = posterUrl,
                                        ),
                                ),
                                "search_${anime.id}",
                            )
                        },
                    )
                }
            }
        }

        if (state.isLoading) {
            LinearProgressIndicator(
                trackColor = MaterialTheme.colorScheme.secondaryContainer,
                strokeCap = StrokeCap.Round,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(top = basePadding.calculateTopPadding().coerceAtLeast(0.dp)),
            )
        }
    }
}

@Composable
private fun SearchPromptState(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.testTag("search_initial_state"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 360.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SearchStateIconBadge(
                icon = Icons.Rounded.Search,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                iconTint = MaterialTheme.colorScheme.primary,
                iconSize = 30.dp,
            )
            Text(
                text = stringResource(Res.string.search_anime_placeholder),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun SearchErrorState(
    error: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val retryInteraction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier.testTag("search_error_state"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 400.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SearchStateIconBadge(
                icon = Icons.Rounded.ErrorOutline,
                containerColor = MaterialTheme.colorScheme.errorContainer,
                iconTint = MaterialTheme.colorScheme.onErrorContainer,
                iconSize = 32.dp,
            )
            Text(
                text = stringResource(Res.string.error_loading),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            if (error.isNotBlank()) {
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onRetry,
                interactionSource = retryInteraction,
                modifier =
                    Modifier
                        .minimumInteractiveComponentSize()
                        .zenithPointerHand()
                        .zenithFocusRing(
                            shape = MaterialTheme.shapes.large,
                            interactionSource = retryInteraction,
                            focusable = false,
                        ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = stringResource(Res.string.retry))
            }
        }
    }
}

@Composable
private fun SearchEmptyResultsState(
    showReset: Boolean,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val resetInteraction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier.testTag("search_empty_state"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 360.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SearchStateIconBadge(
                icon = Icons.Rounded.SearchOff,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                iconSize = 30.dp,
            )
            Text(
                text = stringResource(Res.string.nothing_found),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (showReset) {
                OutlinedButton(
                    onClick = onReset,
                    interactionSource = resetInteraction,
                    modifier =
                        Modifier
                            .minimumInteractiveComponentSize()
                            .zenithPointerHand()
                            .zenithFocusRing(
                                shape = MaterialTheme.shapes.large,
                                interactionSource = resetInteraction,
                                focusable = false,
                            ),
                ) {
                    Text(text = stringResource(Res.string.filter_reset_short))
                }
            }
        }
    }
}

@Composable
private fun SearchStateIconBadge(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    containerColor: androidx.compose.ui.graphics.Color,
    iconTint: androidx.compose.ui.graphics.Color,
    iconSize: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CircleShape,
        color = containerColor,
        modifier = modifier.size(64.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

@Composable
private fun SearchInlineErrorBanner(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val retryInteraction = remember { MutableInteractionSource() }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Text(
                text = message.ifBlank { stringResource(Res.string.error_loading) },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onRetry,
                interactionSource = retryInteraction,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .zenithPointerHand()
                    .zenithFocusRing(shape = MaterialTheme.shapes.large, interactionSource = retryInteraction, focusable = false),
            ) {
                Text(text = stringResource(Res.string.retry), color = MaterialTheme.colorScheme.onErrorContainer)
            }
        }
    }
}

@PreviewFormFactors
@Composable
private fun SearchScreenFormFactorPreview() {
    val sampleResults =
        persistentListOf(
            CanonicalAnimeFixtures.HORIMIYA,
            CanonicalAnimeFixtures.NEVERLAND,
            CanonicalAnimeFixtures.BOCCHI,
        )
    val sampleState =
        SearchStore.State(
            searchResults = sampleResults,
            resolvedPosters =
                persistentMapOf(
                    CanonicalAnimeFixtures.HORIMIYA.id to CanonicalAnimeFixtures.HORIMIYA.displayPoster.orEmpty(),
                    CanonicalAnimeFixtures.NEVERLAND.id to CanonicalAnimeFixtures.NEVERLAND.displayPoster.orEmpty(),
                    CanonicalAnimeFixtures.BOCCHI.id to CanonicalAnimeFixtures.BOCCHI.displayPoster.orEmpty(),
                ),
            query = "Bocchi",
            hasSearched = true,
        )
    val previewComponent =
        remember(sampleState) {
            object : SearchComponent {
                override val models: Value<SearchStore.State> = MutableValue(sampleState)
                override val filtersSlot: Value<ChildSlot<*, SearchComponent.FiltersChild>> =
                    MutableValue(ChildSlot<Any, SearchComponent.FiltersChild>(null))

                override fun onIntent(intent: SearchStore.Intent) = Unit

                override fun onOpenFilters() = Unit

                override fun onDismissFilters() = Unit

                override fun onOpenSettings() = Unit

                override fun onAnimeClick(
                    anime: Anime,
                    transitionKey: String,
                ) = Unit
            }
        }
    ZenithTheme {
        SearchScreen(
            component = previewComponent,
            state = sampleState,
            isLowPerf = true,
        )
    }
}
