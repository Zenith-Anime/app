package com.ineedmypills.zenith.feature.bookmarks.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.ineedmypills.zenith.domain.model.Anime
import com.ineedmypills.zenith.domain.model.BookmarkItem
import com.ineedmypills.zenith.domain.model.CanonicalAnimeFixtures
import com.ineedmypills.zenith.domain.model.GraphQLPoster
import com.ineedmypills.zenith.feature.bookmarks.component.BookmarksComponent
import com.ineedmypills.zenith.feature.bookmarks.store.BookmarksStore
import com.ineedmypills.zenith.ui.components.ZenithPosterDefaults
import com.ineedmypills.zenith.ui.components.ZenithScaffold
import com.ineedmypills.zenith.ui.components.ZenithSkeletonBox
import com.ineedmypills.zenith.ui.components.ZenithSkeletonContainer
import com.ineedmypills.zenith.ui.components.ZenithSkeletonTransition
import com.ineedmypills.zenith.ui.components.zenithFocusRing
import com.ineedmypills.zenith.ui.components.zenithPointerHand
import com.ineedmypills.zenith.ui.layout.LocalZenithWidthSizeClass
import com.ineedmypills.zenith.ui.layout.ZenithWidthSizeClass
import com.ineedmypills.zenith.ui.layout.horizontalMargin
import com.ineedmypills.zenith.ui.preview.PreviewFormFactors
import com.ineedmypills.zenith.ui.theme.LocalEmphasizedTypography
import com.ineedmypills.zenith.ui.theme.ZenithTheme
import com.ineedmypills.zenith.ui.theme.zenithMotion
import com.ineedmypills.zenith.ui.theme.zenithShapes
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.action_browse_catalog
import zenith.core.ui.generated.resources.action_cancel
import zenith.core.ui.generated.resources.bookmarks_empty
import zenith.core.ui.generated.resources.bookmarks_favorite_remove_confirm_action
import zenith.core.ui.generated.resources.bookmarks_favorite_remove_confirm_message
import zenith.core.ui.generated.resources.bookmarks_favorite_remove_confirm_title
import zenith.core.ui.generated.resources.bookmarks_favorites_empty
import zenith.core.ui.generated.resources.error_loading
import zenith.core.ui.generated.resources.nothing_found
import zenith.core.ui.generated.resources.retry
import zenith.core.ui.generated.resources.status_all
import zenith.core.ui.generated.resources.status_completed
import zenith.core.ui.generated.resources.status_dropped
import zenith.core.ui.generated.resources.status_favorites
import zenith.core.ui.generated.resources.status_on_hold
import zenith.core.ui.generated.resources.status_planned
import zenith.core.ui.generated.resources.status_watching
import androidx.compose.foundation.lazy.items as listItems

internal fun bookmarksGridMinSize(widthSizeClass: ZenithWidthSizeClass): Dp =
    when (widthSizeClass) {
        ZenithWidthSizeClass.Compact -> 156.dp

        ZenithWidthSizeClass.Medium -> 172.dp

        ZenithWidthSizeClass.Expanded -> 184.dp

        ZenithWidthSizeClass.Large,
        ZenithWidthSizeClass.ExtraLarge,
        -> 200.dp
    }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalSharedTransitionApi::class)
@Composable
public fun BookmarksScreen(
    component: BookmarksComponent,
    state: BookmarksStore.State,
    isLowPerf: Boolean,
    modifier: Modifier = Modifier,
) {
    val categories =
        listOf(
            "all" to stringResource(Res.string.status_all),
            "favorites" to stringResource(Res.string.status_favorites),
            "watching" to stringResource(Res.string.status_watching),
            "planned" to stringResource(Res.string.status_planned),
            "completed" to stringResource(Res.string.status_completed),
            "dropped" to stringResource(Res.string.status_dropped),
            "on_hold" to stringResource(Res.string.status_on_hold),
        )

    val initialIndex =
        remember {
            categories.indexOfFirst { it.first == state.selectedStatus }.coerceAtLeast(0)
        }
    val pagerState =
        rememberPagerState(
            initialPage = initialIndex,
            pageCount = { categories.size },
        )
    val coroutineScope = rememberCoroutineScope()
    val widthSizeClass = LocalZenithWidthSizeClass.current
    val motion = MaterialTheme.zenithMotion
    var pendingFavoriteRemoval by remember { mutableStateOf<BookmarkItem?>(null) }

    LaunchedEffect(pagerState.currentPage) {
        val targetCode = categories[pagerState.currentPage].first
        if (state.selectedStatus != targetCode) {
            component.onIntent(BookmarksStore.Intent.FilterByStatus(targetCode))
        }
    }

    LaunchedEffect(state.selectedStatus) {
        val targetIndex = categories.indexOfFirst { it.first == state.selectedStatus }
        if (targetIndex >= 0 && pagerState.currentPage != targetIndex) {
            pagerState.animateScrollToPage(targetIndex, animationSpec = motion.defaultSpatial())
        }
    }

    ZenithScaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            BookmarksHeader(
                categories = categories.toImmutableList(),
                selectedTabIndex = pagerState.currentPage,
                bookmarks = state.bookmarks,
                favoriteIds = state.favoriteIds,
                isListView = state.isListView,
                onToggleViewMode = { isList ->
                    component.onIntent(BookmarksStore.Intent.SetListView(isList))
                },
                onTabSelect = { index ->
                    coroutineScope.launch {
                        pagerState.animateScrollToPage(index, animationSpec = motion.defaultSpatial())
                    }
                },
                isLowPerf = isLowPerf,
            )
        },
    ) { padding ->
        val bottomPadding by animateDpAsState(
            targetValue = com.ineedmypills.zenith.ui.layout
                .zenithBottomContentPadding(),
            animationSpec = motion.defaultSpatial(),
            label = "bookmarks_bottom_padding",
        )
        val horizontalPadding by animateDpAsState(
            targetValue = widthSizeClass.horizontalMargin,
            animationSpec = motion.defaultSpatial(),
            label = "bookmarks_horizontal_padding",
        )
        val safeTopPadding = (padding.calculateTopPadding() + 8.dp).coerceAtLeast(0.dp)
        val safeBottomPadding = bottomPadding.coerceAtLeast(0.dp)
        val safeHorizontalPadding = horizontalPadding.coerceAtLeast(0.dp)
        val gridMinSize = bookmarksGridMinSize(widthSizeClass)

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val categoryCode = categories[page].first
            val pageBookmarks =
                remember(state.bookmarks, state.favoriteIds, categoryCode) {
                    val filtered =
                        when (categoryCode) {
                            "all" -> state.bookmarks
                            "favorites" -> state.bookmarks.filter { it.anime.id in state.favoriteIds }
                            else -> state.bookmarks.filter { it.status == categoryCode }
                        }
                    if (categoryCode == "favorites" || state.favoriteIds.isEmpty()) {
                        filtered
                    } else {
                        filtered.sortedByDescending { it.anime.id in state.favoriteIds }
                    }
                }

            BookmarksPagerPageContent(
                state = state,
                categoryCode = categoryCode,
                pageBookmarksCount = pageBookmarks.size,
                isLowPerf = isLowPerf,
                gridMinSize = gridMinSize,
                safeTopPadding = safeTopPadding,
                safeBottomPadding = safeBottomPadding,
                safeHorizontalPadding = safeHorizontalPadding,
                onRetry = { component.onIntent(BookmarksStore.Intent.LoadBookmarks) },
                onBrowseCatalog = component::onNavigateToSearch,
                onShowAll = {
                    coroutineScope.launch {
                        pagerState.animateScrollToPage(0, animationSpec = motion.defaultSpatial())
                    }
                },
                listContent = {
                    BookmarksViewModeContent(
                        state = state,
                        pageBookmarks = pageBookmarks.toImmutableList(),
                        gridMinSize = gridMinSize,
                        safeTopPadding = safeTopPadding,
                        safeBottomPadding = safeBottomPadding,
                        safeHorizontalPadding = safeHorizontalPadding,
                        isLowPerf = isLowPerf,
                        onRetry = { component.onIntent(BookmarksStore.Intent.LoadBookmarks) },
                        onAnimeClick = component::onAnimeClick,
                        onToggleFavorite = { item, isFavorite ->
                            if (isFavorite) {
                                pendingFavoriteRemoval = item
                            } else {
                                component.onIntent(BookmarksStore.Intent.ToggleFavorite(item.anime.id))
                            }
                        },
                    )
                },
            )
        }
    }

    pendingFavoriteRemoval?.let { target ->
        val title = target.anime.russian?.takeIf { it.isNotBlank() } ?: target.anime.name
        AlertDialog(
            onDismissRequest = { pendingFavoriteRemoval = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.BookmarkBorder,
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                )
            },
            iconContentColor = MaterialTheme.colorScheme.secondary,
            title = {
                Text(
                    text = stringResource(Res.string.bookmarks_favorite_remove_confirm_title),
                    style = LocalEmphasizedTypography.current.headlineSmall,
                )
            },
            text = {
                Text(
                    text = stringResource(Res.string.bookmarks_favorite_remove_confirm_message, title),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        component.onIntent(BookmarksStore.Intent.ToggleFavorite(target.anime.id))
                        pendingFavoriteRemoval = null
                    },
                ) {
                    Text(text = stringResource(Res.string.bookmarks_favorite_remove_confirm_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingFavoriteRemoval = null }) {
                    Text(text = stringResource(Res.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun BookmarksSkeletonGrid(
    isLowPerf: Boolean,
    gridMinSize: Dp,
    contentPadding: PaddingValues,
) {
    ZenithSkeletonContainer(
        loading = true,
        isLowPerf = isLowPerf,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = gridMinSize),
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            userScrollEnabled = false,
            modifier = Modifier.fillMaxSize(),
        ) {
            items(count = 12, key = { it }) {
                ZenithSkeletonBox(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(ZenithPosterDefaults.ASPECT_RATIO),
                    shape = MaterialTheme.shapes.large,
                )
            }
        }
    }
}

@Composable
private fun BookmarksSkeletonList(
    isLowPerf: Boolean,
    contentPadding: PaddingValues,
) {
    ZenithSkeletonContainer(
        loading = true,
        isLowPerf = isLowPerf,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            userScrollEnabled = false,
            modifier = Modifier.fillMaxSize(),
        ) {
            items(count = 8, key = { it }) {
                BookmarkSkeletonCard()
            }
        }
    }
}

@Composable
private fun io.github.kmpbits.skeletal.SkeletalScope.BookmarkSkeletonCard() {
    Surface(
        shape = MaterialTheme.zenithShapes.largeIncreased,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ZenithSkeletonBox(
                modifier =
                    Modifier
                        .width(68.dp)
                        .aspectRatio(ZenithPosterDefaults.ASPECT_RATIO),
                shape = MaterialTheme.shapes.medium,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ZenithSkeletonBox(
                    modifier = Modifier.fillMaxWidth(0.72f).height(18.dp),
                    shape = MaterialTheme.shapes.extraSmall,
                )
                ZenithSkeletonBox(
                    modifier = Modifier.fillMaxWidth(0.45f).height(14.dp),
                    shape = MaterialTheme.shapes.extraSmall,
                )
                ZenithSkeletonBox(
                    modifier = Modifier.width(72.dp).height(22.dp),
                    shape = CircleShape,
                )
            }
            ZenithSkeletonBox(
                modifier = Modifier.size(32.dp),
                shape = CircleShape,
            )
        }
    }
}

@Composable
private fun BookmarksErrorState(
    error: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.testTag("bookmarks_error_state"),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 400.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BookmarksErrorIcon()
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
            BookmarksRetryButton(onRetry = onRetry)
        }
    }
}

@Composable
private fun BookmarksErrorIcon(modifier: Modifier = Modifier) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = modifier.size(64.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(32.dp),
            )
        }
    }
}

@Composable
private fun BookmarksRetryButton(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val retryInteraction = remember { MutableInteractionSource() }
    Button(
        onClick = onRetry,
        interactionSource = retryInteraction,
        modifier =
            modifier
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

private enum class BookmarksPageDisplayMode {
    LOADING_LIST,
    LOADING_GRID,
    ERROR,
    EMPTY,
    PAGE_EMPTY,
    CONTENT,
}

@Composable
private fun BookmarksPagerPageContent(
    state: BookmarksStore.State,
    categoryCode: String,
    pageBookmarksCount: Int,
    isLowPerf: Boolean,
    gridMinSize: androidx.compose.ui.unit.Dp,
    safeTopPadding: androidx.compose.ui.unit.Dp,
    safeBottomPadding: androidx.compose.ui.unit.Dp,
    safeHorizontalPadding: androidx.compose.ui.unit.Dp,
    onRetry: () -> Unit,
    onBrowseCatalog: () -> Unit,
    onShowAll: () -> Unit,
    listContent: @Composable () -> Unit,
) {
    val pageMode =
        when {
            state.isLoading && state.bookmarks.isEmpty() && state.isListView -> BookmarksPageDisplayMode.LOADING_LIST
            state.isLoading && state.bookmarks.isEmpty() -> BookmarksPageDisplayMode.LOADING_GRID
            state.error != null && state.bookmarks.isEmpty() -> BookmarksPageDisplayMode.ERROR
            state.bookmarks.isEmpty() -> BookmarksPageDisplayMode.EMPTY
            pageBookmarksCount == 0 -> BookmarksPageDisplayMode.PAGE_EMPTY
            else -> BookmarksPageDisplayMode.CONTENT
        }
    ZenithSkeletonTransition(
        targetState = pageMode,
        isLowPerf = isLowPerf,
        modifier = Modifier.fillMaxSize(),
        label = "bookmarks_page_transition",
    ) { mode ->
        when (mode) {
            BookmarksPageDisplayMode.LOADING_LIST -> {
                BookmarksSkeletonList(
                    isLowPerf = isLowPerf,
                    contentPadding =
                        PaddingValues(
                            start = safeHorizontalPadding,
                            end = safeHorizontalPadding,
                            top = safeTopPadding,
                            bottom = safeBottomPadding,
                        ),
                )
            }

            BookmarksPageDisplayMode.LOADING_GRID -> {
                BookmarksSkeletonGrid(
                    isLowPerf = isLowPerf,
                    gridMinSize = gridMinSize,
                    contentPadding =
                        PaddingValues(
                            start = safeHorizontalPadding,
                            end = safeHorizontalPadding,
                            top = safeTopPadding,
                            bottom = safeBottomPadding,
                        ),
                )
            }

            BookmarksPageDisplayMode.ERROR -> {
                BookmarksErrorState(
                    error = state.error.orEmpty(),
                    onRetry = onRetry,
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(
                                top = safeTopPadding,
                                bottom = safeBottomPadding,
                                start = safeHorizontalPadding,
                                end = safeHorizontalPadding,
                            ),
                )
            }

            BookmarksPageDisplayMode.EMPTY -> {
                BookmarkEmptyState(
                    text = stringResource(Res.string.bookmarks_empty),
                    actionLabel = stringResource(Res.string.action_browse_catalog),
                    onActionClick = onBrowseCatalog,
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(
                                top = safeTopPadding,
                                bottom = safeBottomPadding,
                                start = safeHorizontalPadding,
                                end = safeHorizontalPadding,
                            ),
                )
            }

            BookmarksPageDisplayMode.PAGE_EMPTY -> {
                val emptyText =
                    if (categoryCode == "favorites") {
                        stringResource(Res.string.bookmarks_favorites_empty)
                    } else {
                        stringResource(Res.string.nothing_found)
                    }
                BookmarkEmptyState(
                    text = emptyText,
                    actionLabel = stringResource(Res.string.status_all),
                    onActionClick = onShowAll,
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .padding(
                                top = safeTopPadding,
                                bottom = safeBottomPadding,
                                start = safeHorizontalPadding,
                                end = safeHorizontalPadding,
                            ),
                )
            }

            BookmarksPageDisplayMode.CONTENT -> listContent()
        }
    }
}

@Composable
private fun BookmarksInlineErrorBanner(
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
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
            )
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
                Text(
                    text = stringResource(Res.string.retry),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    }
}

@PreviewFormFactors
@Composable
private fun BookmarksScreenFormFactorPreview() {
    val sampleBookmarks =
        persistentListOf(
            BookmarkItem(anime = CanonicalAnimeFixtures.HORIMIYA, status = "watching"),
            BookmarkItem(anime = CanonicalAnimeFixtures.NEVERLAND, status = "completed"),
            BookmarkItem(anime = CanonicalAnimeFixtures.BOCCHI, status = "planned"),
        )
    val sampleState =
        BookmarksStore.State(
            bookmarks = sampleBookmarks,
            selectedStatus = "all",
            resolvedPosters =
                persistentMapOf(
                    CanonicalAnimeFixtures.HORIMIYA.id to CanonicalAnimeFixtures.HORIMIYA.displayPoster.orEmpty(),
                    CanonicalAnimeFixtures.NEVERLAND.id to CanonicalAnimeFixtures.NEVERLAND.displayPoster.orEmpty(),
                    CanonicalAnimeFixtures.BOCCHI.id to CanonicalAnimeFixtures.BOCCHI.displayPoster.orEmpty(),
                ),
        )
    val previewComponent =
        remember(sampleState) {
            object : BookmarksComponent {
                override val models: Value<BookmarksStore.State> = MutableValue(sampleState)
                override val labels: Flow<BookmarksStore.Label> = emptyFlow()

                override fun onIntent(intent: BookmarksStore.Intent) = Unit

                override fun onNavigateToSettings() = Unit

                override fun onNavigateToSearch() = Unit

                override fun onAnimeClick(
                    anime: Anime,
                    transitionKey: String,
                ) = Unit
            }
        }
    ZenithTheme {
        BookmarksScreen(
            component = previewComponent,
            state = sampleState,
            isLowPerf = true,
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun BookmarksViewModeContent(
    state: BookmarksStore.State,
    pageBookmarks: kotlinx.collections.immutable.ImmutableList<BookmarkItem>,
    gridMinSize: androidx.compose.ui.unit.Dp,
    safeTopPadding: androidx.compose.ui.unit.Dp,
    safeBottomPadding: androidx.compose.ui.unit.Dp,
    safeHorizontalPadding: androidx.compose.ui.unit.Dp,
    isLowPerf: Boolean,
    onRetry: () -> Unit,
    onAnimeClick: (Anime, String) -> Unit,
    onToggleFavorite: (BookmarkItem, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val motion = MaterialTheme.zenithMotion
    SharedTransitionLayout(
        modifier = modifier.fillMaxSize(),
    ) {
        AnimatedContent(
            targetState = state.isListView,
            transitionSpec = {
                fadeIn(motion.defaultEffects()).togetherWith(fadeOut(motion.fastEffects()))
            },
            label = "bookmarks_view_mode_morph",
            modifier = Modifier.fillMaxSize(),
        ) { isListMode ->
            val viewModeScope = this@SharedTransitionLayout
            val viewModeVisibility = this@AnimatedContent
            if (isListMode) {
                val uniqueBookmarks = pageBookmarks.distinctBy { it.anime.id }
                LazyColumn(
                    contentPadding =
                        PaddingValues(
                            start = safeHorizontalPadding,
                            end = safeHorizontalPadding,
                            top = safeTopPadding,
                            bottom = safeBottomPadding,
                        ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (state.error != null) {
                        item(key = "bookmarks_inline_error") {
                            BookmarksInlineErrorBanner(
                                message = state.error,
                                onRetry = onRetry,
                            )
                        }
                    }

                    listItems(
                        items = uniqueBookmarks,
                        key = { it.anime.id },
                        contentType = { "bookmark_list_item" },
                    ) { item ->
                        val transitionKey = "bookmarks_${item.anime.id}"
                        val customPoster = state.resolvedPosters[item.anime.id]
                        val isFavorite = item.anime.id in state.favoriteIds
                        BookmarkListItem(
                            anime = item.anime,
                            status = item.status,
                            posterUrl = customPoster,
                            transitionKey = transitionKey,
                            isFavorite = isFavorite,
                            viewModeSharedTransitionScope = viewModeScope,
                            viewModeAnimatedVisibilityScope = viewModeVisibility,
                            onClick = {
                                onAnimeClick(
                                    item.anime.copy(
                                        poster =
                                            GraphQLPoster(
                                                originalUrl = customPoster,
                                                previewUrl = customPoster,
                                            ),
                                    ),
                                    transitionKey,
                                )
                            },
                            onToggleFavorite = { onToggleFavorite(item, isFavorite) },
                            modifier =
                                Modifier.animateItem(
                                    placementSpec = motion.defaultSpatial(),
                                    fadeInSpec = motion.fastEffects(),
                                    fadeOutSpec = motion.fastEffects(),
                                ),
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = gridMinSize),
                    contentPadding =
                        PaddingValues(
                            start = safeHorizontalPadding,
                            end = safeHorizontalPadding,
                            top = safeTopPadding,
                            bottom = safeBottomPadding,
                        ),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (state.error != null) {
                        item(
                            key = "bookmarks_inline_error",
                            span = { GridItemSpan(maxLineSpan) },
                        ) {
                            BookmarksInlineErrorBanner(
                                message = state.error,
                                onRetry = onRetry,
                            )
                        }
                    }

                    val uniqueBookmarks = pageBookmarks.distinctBy { it.anime.id }
                    items(
                        items = uniqueBookmarks,
                        key = { it.anime.id },
                        contentType = { "bookmark_grid_item" },
                    ) { item ->
                        val transitionKey = "bookmarks_${item.anime.id}"
                        val customPoster = state.resolvedPosters[item.anime.id]
                        val isResolving = !state.resolvedPosters.containsKey(item.anime.id)
                        val isFavorite = item.anime.id in state.favoriteIds
                        BookmarkGridCard(
                            anime = item.anime,
                            status = item.status,
                            posterUrl = customPoster,
                            transitionKey = transitionKey,
                            isFavorite = isFavorite,
                            isLoading = isResolving,
                            isLowPerf = isLowPerf,
                            viewModeSharedTransitionScope = viewModeScope,
                            viewModeAnimatedVisibilityScope = viewModeVisibility,
                            onClick = {
                                onAnimeClick(
                                    item.anime.copy(
                                        poster =
                                            GraphQLPoster(
                                                originalUrl = customPoster,
                                                previewUrl = customPoster,
                                            ),
                                    ),
                                    transitionKey,
                                )
                            },
                            onToggleFavorite = { onToggleFavorite(item, isFavorite) },
                            modifier =
                                Modifier.animateItem(
                                    placementSpec = motion.defaultSpatial(),
                                    fadeInSpec = motion.fastEffects(),
                                    fadeOutSpec = motion.fastEffects(),
                                ),
                        )
                    }
                }
            }
        }
    }
}
