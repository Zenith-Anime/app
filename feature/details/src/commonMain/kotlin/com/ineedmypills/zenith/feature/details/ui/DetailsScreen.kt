package com.ineedmypills.zenith.feature.details.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.ineedmypills.zenith.domain.model.Anime
import com.ineedmypills.zenith.domain.model.DownloadItem
import com.ineedmypills.zenith.domain.model.Genre
import com.ineedmypills.zenith.domain.model.PlaybackMode
import com.ineedmypills.zenith.domain.model.SourceFetchResult
import com.ineedmypills.zenith.domain.model.Studio
import com.ineedmypills.zenith.domain.repository.DownloadRequest
import com.ineedmypills.zenith.feature.details.component.DetailsComponent
import com.ineedmypills.zenith.feature.details.store.DetailsStore
import com.ineedmypills.zenith.feature.details.ui.components.DownloadManagerPanel
import com.ineedmypills.zenith.feature.details.ui.components.FullScreenPosterDialog
import com.ineedmypills.zenith.ui.components.ZenithScaffold
import com.ineedmypills.zenith.ui.components.ZenithSkeletonContainer
import com.ineedmypills.zenith.ui.components.ZenithSkeletonTransition
import com.ineedmypills.zenith.ui.components.ZenithSplitButton
import com.ineedmypills.zenith.ui.components.zenithSkeletonOverlay
import com.ineedmypills.zenith.ui.layout.LocalZenithWidthSizeClass
import com.ineedmypills.zenith.ui.layout.horizontalMargin
import com.ineedmypills.zenith.ui.layout.isAtLeastExpandedWidth
import com.ineedmypills.zenith.ui.preview.PreviewFormFactors
import com.ineedmypills.zenith.ui.theme.LocalEmphasizedTypography
import com.ineedmypills.zenith.ui.theme.LocalIsLowPerf
import com.ineedmypills.zenith.ui.theme.ZenithTheme
import com.ineedmypills.zenith.ui.theme.zenithMotion
import io.github.kmpbits.skeletal.SkeletalScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.default_anime_title
import zenith.core.ui.generated.resources.soon
import zenith.core.ui.generated.resources.watch_button

internal val LocalDetailsViewportHeight: ProvidableCompositionLocal<Dp> = compositionLocalOf { 800.dp }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun DetailsScreen(
    animeId: Int,
    component: DetailsComponent,
    onBack: () -> Unit,
    onWatchClick: (Anime, Int, String?, Color?) -> Unit,
    onAnimeTagClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onCharacterClick: (Int) -> Unit = {},
    onPersonClick: (Int) -> Unit = {},
    onMangaClick: (Int) -> Unit = {},
    onExternalUrlClick: (String) -> Unit = {},
    transitionKey: String? = null,
    immersiveColor: Color? = null,
    previewAnime: Anime? = null,
    previewPoster: String? = null,
    onRelatedAnimeClick: ((Anime, String?) -> Unit)? = null,
    onOpenStore: () -> Unit = {},
) {
    val state by component.models.subscribeAsState()
    val isLowPerf = LocalIsLowPerf.current
    val downloadManagerSlot by component.downloadManagerSlot.subscribeAsState()

    val defaultTitle = stringResource(Res.string.default_anime_title)
    val isLoading = state.isLoading || (state.anime == null && previewAnime == null && state.error == null)
    val detail = state.anime ?: previewAnime ?: Anime(id = animeId, name = defaultTitle, russian = defaultTitle)
    val displayPoster = state.resolvedPosterUrl ?: previewPoster

    val isBookmarked = state.isBookmarked
    val bookmarkStatus = state.bookmarkStatus

    var showShareDialog by rememberSaveable { mutableStateOf(false) }
    var showFullScreenPoster by rememberSaveable { mutableStateOf(false) }
    var posterBounds by remember { mutableStateOf<Rect?>(null) }

    val detailPrimary = MaterialTheme.colorScheme.primary
    val onDetailPrimary = MaterialTheme.colorScheme.onPrimary
    val detailContainer = MaterialTheme.colorScheme.secondaryContainer

    ZenithSkeletonContainer(
        loading = isLoading,
        isLowPerf = isLowPerf,
        modifier = modifier.fillMaxSize(),
    ) {
        val scrollState = rememberScrollState()

        val motion = MaterialTheme.zenithMotion
        val uiAlpha by animateFloatAsState(
            targetValue = if (showFullScreenPoster) 0f else 1f,
            animationSpec = if (isLowPerf) snap() else motion.defaultEffects(),
            label = "details_ui_alpha",
        )

        DetailsScreenBody(
            animeId = animeId,
            detail = detail,
            state = state,
            component = component,
            displayPoster = displayPoster,
            previewAnime = previewAnime,
            previewPoster = previewPoster,
            isLoading = isLoading,
            isLowPerf = isLowPerf,
            detailPrimary = detailPrimary,
            onDetailPrimary = onDetailPrimary,
            detailContainer = detailContainer,
            isBookmarked = isBookmarked,
            bookmarkStatus = bookmarkStatus,
            uiAlpha = uiAlpha,
            transitionKey = transitionKey,
            immersiveColor = immersiveColor,
            scrollState = scrollState,
            showShareDialog = showShareDialog,
            showFullScreenPoster = showFullScreenPoster,
            isDownloadManagerOpen = downloadManagerSlot.child != null,
            onBack = onBack,
            onWatchClick = onWatchClick,
            onShareClick = { showShareDialog = true },
            onDismissShareDialog = { showShareDialog = false },
            onPosterClick = { showFullScreenPoster = true },
            onPosterBoundsChange = { posterBounds = it },
            onOpenStore = onOpenStore,
            onAnimeTagClick = onAnimeTagClick,
            onCharacterClick = onCharacterClick,
            onPersonClick = onPersonClick,
            onMangaClick = onMangaClick,
            onExternalUrlClick = onExternalUrlClick,
            onRelatedAnimeClick = onRelatedAnimeClick,
        )

        if (downloadManagerSlot.child != null) {
            DownloadManagerPanel(
                animeId = animeId,
                animeName = detail.name,
                russianName = detail.russian,
                mainPosterUrl = displayPoster,
                relatedAnimes = state.relatedAnime,
                component = component,
                onDismissRequest = { component.onDismissDownloadManager() },
                primaryColor = detailPrimary,
                relatedPosters = state.relatedPosters,
            )
        }

        FullScreenPosterDialog(
            visible = showFullScreenPoster,
            anime = detail,
            posterUrl = displayPoster,
            sourceBounds = posterBounds,
            onDismiss = { showFullScreenPoster = false },
        )
    }
}

@Composable
private fun SkeletalScope.DetailsScreenBody(
    animeId: Int,
    detail: Anime,
    state: DetailsStore.State,
    component: DetailsComponent,
    displayPoster: String?,
    previewAnime: Anime?,
    previewPoster: String?,
    isLoading: Boolean,
    isLowPerf: Boolean,
    detailPrimary: Color,
    onDetailPrimary: Color,
    detailContainer: Color,
    isBookmarked: Boolean,
    bookmarkStatus: String?,
    uiAlpha: Float,
    transitionKey: String?,
    immersiveColor: Color?,
    scrollState: ScrollState,
    showShareDialog: Boolean,
    showFullScreenPoster: Boolean,
    isDownloadManagerOpen: Boolean,
    onBack: () -> Unit,
    onWatchClick: (Anime, Int, String?, Color?) -> Unit,
    onShareClick: () -> Unit,
    onDismissShareDialog: () -> Unit,
    onPosterClick: () -> Unit,
    onPosterBoundsChange: (Rect) -> Unit,
    onOpenStore: () -> Unit,
    onAnimeTagClick: (Int) -> Unit,
    onCharacterClick: (Int) -> Unit,
    onPersonClick: (Int) -> Unit,
    onMangaClick: (Int) -> Unit,
    onExternalUrlClick: (String) -> Unit,
    onRelatedAnimeClick: ((Anime, String?) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthSizeClass = LocalZenithWidthSizeClass.current
        val isExpanded = widthSizeClass.isAtLeastExpandedWidth
        val horizontalMargin = widthSizeClass.horizontalMargin
        val isShortHeight = maxHeight < 620.dp
        val watchClick =
            remember(detail, displayPoster, immersiveColor) {
                { onWatchClick(detail, 1, displayPoster, immersiveColor) }
            }
        val isAnons = detail.status?.lowercase() == "anons"

        CompositionLocalProvider(LocalDetailsViewportHeight provides maxHeight) {
            ZenithScaffold(
                modifier = Modifier.fillMaxSize(),
            ) { padding ->
                DetailsScrollableContent(
                    animeId = animeId,
                    detail = detail,
                    state = state,
                    component = component,
                    displayPoster = displayPoster,
                    previewAnime = previewAnime,
                    previewPoster = previewPoster,
                    isExpanded = isExpanded,
                    isShortHeight = isShortHeight,
                    horizontalMargin = horizontalMargin,
                    bottomPadding = padding.calculateBottomPadding(),
                    isLoading = isLoading,
                    isLowPerf = isLowPerf,
                    detailPrimary = detailPrimary,
                    onDetailPrimary = onDetailPrimary,
                    detailContainer = detailContainer,
                    isBookmarked = isBookmarked,
                    bookmarkStatus = bookmarkStatus,
                    isAnons = isAnons,
                    uiAlpha = uiAlpha,
                    transitionKey = transitionKey,
                    immersiveColor = immersiveColor,
                    scrollState = scrollState,
                    showShareDialog = showShareDialog,
                    showFullScreenPoster = showFullScreenPoster,
                    isDownloadManagerOpen = isDownloadManagerOpen,
                    onBack = onBack,
                    onWatchClick = watchClick,
                    onShareClick = onShareClick,
                    onDismissShareDialog = onDismissShareDialog,
                    onPosterClick = onPosterClick,
                    onPosterBoundsChange = onPosterBoundsChange,
                    onOpenStore = onOpenStore,
                    onAnimeTagClick = onAnimeTagClick,
                    onCharacterClick = onCharacterClick,
                    onPersonClick = onPersonClick,
                    onMangaClick = onMangaClick,
                    onExternalUrlClick = onExternalUrlClick,
                    onRelatedAnimeClick = onRelatedAnimeClick,
                )
            }
        }
    }
}

@Composable
private fun SkeletalScope.DetailsScrollableContent(
    animeId: Int,
    detail: Anime,
    state: DetailsStore.State,
    component: DetailsComponent,
    displayPoster: String?,
    previewAnime: Anime?,
    previewPoster: String?,
    isExpanded: Boolean,
    isShortHeight: Boolean,
    horizontalMargin: Dp,
    bottomPadding: Dp,
    isLoading: Boolean,
    isLowPerf: Boolean,
    detailPrimary: Color,
    onDetailPrimary: Color,
    detailContainer: Color,
    isBookmarked: Boolean,
    bookmarkStatus: String?,
    isAnons: Boolean,
    uiAlpha: Float,
    transitionKey: String?,
    immersiveColor: Color?,
    scrollState: ScrollState,
    showShareDialog: Boolean,
    showFullScreenPoster: Boolean,
    isDownloadManagerOpen: Boolean,
    onBack: () -> Unit,
    onWatchClick: () -> Unit,
    onShareClick: () -> Unit,
    onDismissShareDialog: () -> Unit,
    onPosterClick: () -> Unit,
    onPosterBoundsChange: (Rect) -> Unit,
    onOpenStore: () -> Unit,
    onAnimeTagClick: (Int) -> Unit,
    onCharacterClick: (Int) -> Unit,
    onPersonClick: (Int) -> Unit,
    onMangaClick: (Int) -> Unit,
    onExternalUrlClick: (String) -> Unit,
    onRelatedAnimeClick: ((Anime, String?) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(bottom = bottomPadding)
                    .verticalScroll(scrollState, enabled = !showFullScreenPoster),
        ) {
            if (isExpanded) {
                DetailsDesktopLayout(
                    detail = detail,
                    state = state,
                    displayPoster = displayPoster,
                    isLoading = isLoading,
                    isLowPerf = isLowPerf,
                    detailPrimary = detailPrimary,
                    onDetailPrimary = onDetailPrimary,
                    detailContainer = detailContainer,
                    isBookmarked = isBookmarked,
                    bookmarkStatus = bookmarkStatus,
                    isAnons = isAnons,
                    uiAlpha = uiAlpha,
                    transitionKey = transitionKey,
                    scrollValue = { scrollState.value },
                    onBack = onBack,
                    showShareDialog = showShareDialog,
                    onShareClick = onShareClick,
                    onDismissShareDialog = onDismissShareDialog,
                    isDownloadManagerOpen = isDownloadManagerOpen,
                    onPosterClick = onPosterClick,
                    onPosterBoundsChange = onPosterBoundsChange,
                    onWatchClick = onWatchClick,
                    onOpenDownloadManager = { component.onOpenDownloadManager() },
                    onBookmarkStatusChange = { status ->
                        component.onIntent(DetailsStore.Intent.UpdateBookmarkStatus(detail, status))
                    },
                    onOpenStore = onOpenStore,
                    onAnimeTagClick = onAnimeTagClick,
                    onCharacterClick = onCharacterClick,
                    onPersonClick = onPersonClick,
                    onMangaClick = onMangaClick,
                    onExternalUrlClick = onExternalUrlClick,
                    onRelatedAnimeClick = onRelatedAnimeClick,
                    onRetry = {
                        component.onIntent(
                            DetailsStore.Intent.LoadDetails(
                                animeId = animeId,
                                previewAnime = previewAnime,
                                previewPoster = previewPoster,
                            ),
                        )
                    },
                    onSelectTorrentRelease = { release ->
                        component.onIntent(DetailsStore.Intent.SelectTorrentRelease(release))
                    },
                    onPlayTorrentEpisode = { targetAnime, epNum, release ->
                        component.onIntent(
                            DetailsStore.Intent.PlayTorrentEpisode(
                                anime = targetAnime,
                                episodeNumber = epNum,
                                release = release,
                            ),
                        )
                    },
                    onUpdateImmersiveColor =
                        if (immersiveColor == null) {
                            { url, color ->
                                component.onIntent(DetailsStore.Intent.UpdateImmersiveColor(url, color.value.toLong()))
                            }
                        } else {
                            null
                        },
                )
            } else {
                DetailsCompactLayout(
                    animeId = animeId,
                    detail = detail,
                    state = state,
                    component = component,
                    displayPoster = displayPoster,
                    previewAnime = previewAnime,
                    previewPoster = previewPoster,
                    isShortHeight = isShortHeight,
                    horizontalMargin = horizontalMargin,
                    isLoading = isLoading,
                    isLowPerf = isLowPerf,
                    detailPrimary = detailPrimary,
                    onDetailPrimary = onDetailPrimary,
                    detailContainer = detailContainer,
                    isBookmarked = isBookmarked,
                    bookmarkStatus = bookmarkStatus,
                    isAnons = isAnons,
                    uiAlpha = uiAlpha,
                    transitionKey = transitionKey,
                    immersiveColor = immersiveColor,
                    scrollValue = { scrollState.value },
                    showShareDialog = showShareDialog,
                    isDownloadManagerOpen = isDownloadManagerOpen,
                    onBack = onBack,
                    onWatchClick = onWatchClick,
                    onShareClick = onShareClick,
                    onDismissShareDialog = onDismissShareDialog,
                    onPosterClick = onPosterClick,
                    onPosterBoundsChange = onPosterBoundsChange,
                    onOpenStore = onOpenStore,
                    onAnimeTagClick = onAnimeTagClick,
                    onCharacterClick = onCharacterClick,
                    onPersonClick = onPersonClick,
                    onMangaClick = onMangaClick,
                    onExternalUrlClick = onExternalUrlClick,
                    onRelatedAnimeClick = onRelatedAnimeClick,
                )
            }
        }
    }
}

@Composable
private fun SkeletalScope.DetailsCompactLayout(
    animeId: Int,
    detail: Anime,
    state: DetailsStore.State,
    component: DetailsComponent,
    displayPoster: String?,
    previewAnime: Anime?,
    previewPoster: String?,
    isShortHeight: Boolean,
    horizontalMargin: Dp,
    isLoading: Boolean,
    isLowPerf: Boolean,
    detailPrimary: Color,
    onDetailPrimary: Color,
    detailContainer: Color,
    isBookmarked: Boolean,
    bookmarkStatus: String?,
    isAnons: Boolean,
    uiAlpha: Float,
    transitionKey: String?,
    immersiveColor: Color?,
    scrollValue: () -> Int,
    showShareDialog: Boolean,
    isDownloadManagerOpen: Boolean,
    onBack: () -> Unit,
    onWatchClick: () -> Unit,
    onShareClick: () -> Unit,
    onDismissShareDialog: () -> Unit,
    onPosterClick: () -> Unit,
    onPosterBoundsChange: (Rect) -> Unit,
    onOpenStore: () -> Unit,
    onAnimeTagClick: (Int) -> Unit,
    onCharacterClick: (Int) -> Unit,
    onPersonClick: (Int) -> Unit,
    onMangaClick: (Int) -> Unit,
    onExternalUrlClick: (String) -> Unit,
    onRelatedAnimeClick: ((Anime, String?) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        DetailsHeroHeader(
            scrollValue = scrollValue,
            displayPoster = displayPoster,
            animeId = animeId,
            animeName = detail.russian ?: detail.name,
            transitionKey = transitionKey,
            detailPrimary = detailPrimary,
            isLowPerf = isLowPerf,
            onBack = onBack,
            onShareClick = onShareClick,
            posterModifier =
                Modifier.zenithSkeletonOverlay(
                    scope = this@DetailsCompactLayout,
                    isLoading = isLoading && displayPoster.isNullOrBlank(),
                    shape = MaterialTheme.shapes.extraLarge,
                ),
            onPosterClick = onPosterClick,
            onPosterBoundsChange = onPosterBoundsChange,
            onUpdateImmersiveColor =
                if (immersiveColor == null) {
                    { url, color ->
                        component.onIntent(DetailsStore.Intent.UpdateImmersiveColor(url, color.value.toLong()))
                    }
                } else {
                    null
                },
        )

        DetailsCompactBody(
            animeId = animeId,
            detail = detail,
            state = state,
            component = component,
            previewAnime = previewAnime,
            previewPoster = previewPoster,
            isShortHeight = isShortHeight,
            horizontalMargin = horizontalMargin,
            isLoading = isLoading,
            isLowPerf = isLowPerf,
            detailPrimary = detailPrimary,
            onDetailPrimary = onDetailPrimary,
            detailContainer = detailContainer,
            isBookmarked = isBookmarked,
            bookmarkStatus = bookmarkStatus,
            isAnons = isAnons,
            uiAlpha = uiAlpha,
            showShareDialog = showShareDialog,
            isDownloadManagerOpen = isDownloadManagerOpen,
            onWatchClick = onWatchClick,
            onDismissShareDialog = onDismissShareDialog,
            onOpenStore = onOpenStore,
            onAnimeTagClick = onAnimeTagClick,
            onCharacterClick = onCharacterClick,
            onPersonClick = onPersonClick,
            onMangaClick = onMangaClick,
            onExternalUrlClick = onExternalUrlClick,
            onRelatedAnimeClick = onRelatedAnimeClick,
        )
    }
}

@Composable
private fun SkeletalScope.DetailsCompactBody(
    animeId: Int,
    detail: Anime,
    state: DetailsStore.State,
    component: DetailsComponent,
    previewAnime: Anime?,
    previewPoster: String?,
    isShortHeight: Boolean,
    horizontalMargin: Dp,
    isLoading: Boolean,
    isLowPerf: Boolean,
    detailPrimary: Color,
    onDetailPrimary: Color,
    detailContainer: Color,
    isBookmarked: Boolean,
    bookmarkStatus: String?,
    isAnons: Boolean,
    uiAlpha: Float,
    showShareDialog: Boolean,
    isDownloadManagerOpen: Boolean,
    onWatchClick: () -> Unit,
    onDismissShareDialog: () -> Unit,
    onOpenStore: () -> Unit,
    onAnimeTagClick: (Int) -> Unit,
    onCharacterClick: (Int) -> Unit,
    onPersonClick: (Int) -> Unit,
    onMangaClick: (Int) -> Unit,
    onExternalUrlClick: (String) -> Unit,
    onRelatedAnimeClick: ((Anime, String?) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .widthIn(max = 1040.dp)
                    .padding(horizontal = horizontalMargin)
                    .graphicsLayer { alpha = uiAlpha },
        ) {
            Text(
                text = detail.russian ?: detail.name,
                style =
                    if (isShortHeight) {
                        LocalEmphasizedTypography.current.headlineMedium
                    } else {
                        LocalEmphasizedTypography.current.headlineLarge
                    },
                color = MaterialTheme.colorScheme.onSurface,
                modifier =
                    Modifier.zenithSkeletonOverlay(
                        scope = this@DetailsCompactBody,
                        isLoading = isLoading,
                        shape = MaterialTheme.shapes.small,
                    ),
            )

            Spacer(modifier = Modifier.height(4.dp))

            val secondaryTitle =
                remember(detail) {
                    if (!detail.russian.isNullOrBlank() && detail.name != detail.russian) {
                        detail.name
                    } else {
                        ""
                    }
                }
            if (secondaryTitle.isNotEmpty()) {
                Text(
                    text = secondaryTitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium,
                    modifier =
                        Modifier.zenithSkeletonOverlay(
                            scope = this@DetailsCompactBody,
                            isLoading = isLoading,
                            shape = MaterialTheme.shapes.small,
                        ),
                )
            }

            Spacer(modifier = Modifier.height(if (isShortHeight) 16.dp else 24.dp))

            DetailsCompactBadgesBox(
                detail = detail,
                component = component,
                isLoading = isLoading,
                detailPrimary = detailPrimary,
                onDetailPrimary = onDetailPrimary,
                detailContainer = detailContainer,
                isBookmarked = isBookmarked,
                bookmarkStatus = bookmarkStatus,
                showShareDialog = showShareDialog,
                onDismissShareDialog = onDismissShareDialog,
            )

            Spacer(modifier = Modifier.height(if (isShortHeight) 16.dp else 28.dp))

            DetailsCompactPrimaryAction(
                isLoading = isLoading,
                isAnons = isAnons,
                hasVideoProvider = state.hasVideoProvider,
                isDownloadManagerOpen = isDownloadManagerOpen,
                detailPrimary = detailPrimary,
                onDetailPrimary = onDetailPrimary,
                onWatchClick = onWatchClick,
                onOpenDownloadManager = { component.onOpenDownloadManager() },
            )

            if (state.playbackMode == PlaybackMode.TORRENTS) {
                Spacer(modifier = Modifier.height(16.dp))
                DetailsTorrentReleasesSection(
                    anime = detail,
                    releases = state.torrentReleases,
                    selectedRelease = state.selectedTorrentRelease,
                    isLoading = state.isTorrentReleasesLoading,
                    onSelectRelease = { release ->
                        component.onIntent(DetailsStore.Intent.SelectTorrentRelease(release))
                    },
                    onPlayEpisode = { targetAnime, epNum, release ->
                        component.onIntent(
                            DetailsStore.Intent.PlayTorrentEpisode(
                                anime = targetAnime,
                                episodeNumber = epNum,
                                release = release,
                            ),
                        )
                    },
                )
            }

            if (!state.hasVideoProvider && !isAnons) {
                Spacer(modifier = Modifier.height(12.dp))
                DetailsMissingProviderCard(onOpenStore = onOpenStore)
            }

            val currentError = state.error
            val infoSectionMode =
                when {
                    isLoading && state.anime == null -> DetailsInfoSectionMode.LOADING
                    currentError != null && state.anime == null -> DetailsInfoSectionMode.ERROR
                    else -> DetailsInfoSectionMode.CONTENT
                }
            DetailsCompactInfoSection(
                infoSectionMode = infoSectionMode,
                isLowPerf = isLowPerf,
                detail = detail,
                state = state,
                detailPrimary = detailPrimary,
                error = currentError.orEmpty(),
                onRetry = {
                    component.onIntent(
                        DetailsStore.Intent.LoadDetails(
                            animeId = animeId,
                            previewAnime = previewAnime,
                            previewPoster = previewPoster,
                        ),
                    )
                },
                onAnimeTagClick = onAnimeTagClick,
                onCharacterClick = onCharacterClick,
                onPersonClick = onPersonClick,
                onMangaClick = onMangaClick,
                onExternalUrlClick = onExternalUrlClick,
                onRelatedAnimeClick = onRelatedAnimeClick,
            )
        }
    }
}

@Composable
private fun SkeletalScope.DetailsCompactInfoSection(
    infoSectionMode: DetailsInfoSectionMode,
    isLowPerf: Boolean,
    detail: Anime,
    state: DetailsStore.State,
    detailPrimary: Color,
    error: String,
    onRetry: () -> Unit,
    onAnimeTagClick: (Int) -> Unit,
    onCharacterClick: (Int) -> Unit,
    onPersonClick: (Int) -> Unit,
    onMangaClick: (Int) -> Unit,
    onExternalUrlClick: (String) -> Unit,
    onRelatedAnimeClick: ((Anime, String?) -> Unit)?,
) {
    ZenithSkeletonTransition(
        targetState = infoSectionMode,
        animateSize = true,
        isLowPerf = isLowPerf,
        modifier = Modifier.fillMaxWidth(),
        label = "details_info_transition",
    ) { mode ->
        when (mode) {
            DetailsInfoSectionMode.LOADING -> DetailsSkeletonLoading()

            DetailsInfoSectionMode.ERROR -> DetailsCompactErrorSection(error = error, onRetry = onRetry)

            DetailsInfoSectionMode.CONTENT ->
                DetailsAnimeInfoSection(
                    detail = detail,
                    state = state,
                    detailPrimary = detailPrimary,
                    isLowPerf = isLowPerf,
                    onAnimeTagClick = onAnimeTagClick,
                    onCharacterClick = onCharacterClick,
                    onPersonClick = onPersonClick,
                    onMangaClick = onMangaClick,
                    onExternalUrlClick = onExternalUrlClick,
                    onRelatedAnimeClick = onRelatedAnimeClick,
                )
        }
    }
}

@Composable
private fun DetailsCompactErrorSection(
    error: String,
    onRetry: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Spacer(modifier = Modifier.height(16.dp))
        DetailsErrorCard(error = error, onRetry = onRetry)
    }
}

@Composable
private fun SkeletalScope.DetailsCompactPrimaryAction(
    isLoading: Boolean,
    isAnons: Boolean,
    hasVideoProvider: Boolean,
    isDownloadManagerOpen: Boolean,
    detailPrimary: Color,
    onDetailPrimary: Color,
    onWatchClick: () -> Unit,
    onOpenDownloadManager: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .then(
                    if (isLoading) {
                        Modifier.fillMaxWidth().height(52.dp)
                    } else {
                        Modifier
                    },
                ).zenithSkeletonOverlay(
                    scope = this,
                    isLoading = isLoading,
                    shape = MaterialTheme.shapes.extraLarge,
                ),
    ) {
        if (isAnons) {
            Button(
                onClick = onWatchClick,
                modifier = Modifier.fillMaxWidth(),
                enabled = false,
                shape = CircleShape,
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = detailPrimary,
                        contentColor = onDetailPrimary,
                    ),
            ) {
                Text(
                    text = stringResource(Res.string.soon),
                    style = LocalEmphasizedTypography.current.labelLarge,
                )
            }
        } else {
            ZenithSplitButton(
                onClick = onWatchClick,
                onSecondaryClick = onOpenDownloadManager,
                text = stringResource(Res.string.watch_button),
                enabled = hasVideoProvider,
                expanded = isDownloadManagerOpen,
                modifier = Modifier.fillMaxWidth(),
                containerColor = detailPrimary,
                contentColor = onDetailPrimary,
            )
        }
    }
}

@PreviewFormFactors
@Composable
private fun DetailsScreenPreview() {
    val sampleAnime =
        Anime(
            id = 52991,
            name = "Sousou no Frieren",
            russian = "Провожающая в последний путь Фрирен",
            kind = "tv",
            score = "9.3",
            status = "released",
            episodes = 28,
            episodesAired = 28,
            description = "После победы над Королём демонов эльфийка-маг Фрирен отправляется в путешествие.",
            genres = listOf(Genre(1, "Adventure", "Приключения"), Genre(2, "Drama", "Драма"), Genre(3, "Fantasy", "Фэнтези")),
            studios = listOf(Studio(1, "Madhouse")),
        )
    val previewComponent =
        remember(sampleAnime) {
            object : DetailsComponent {
                override val models: Value<DetailsStore.State> =
                    MutableValue(
                        DetailsStore.State(
                            anime = sampleAnime,
                            isLoading = false,
                            hasVideoProvider = true,
                        ),
                    )
                override val downloadManagerSlot: Value<ChildSlot<*, DetailsComponent.DownloadManagerChild>> =
                    MutableValue(ChildSlot<Any, DetailsComponent.DownloadManagerChild>(null))
                override val feedbackSlot: Value<ChildSlot<*, DetailsComponent.FeedbackChild>> =
                    MutableValue(ChildSlot<Any, DetailsComponent.FeedbackChild>(null))
                override val labels: Flow<DetailsStore.Label> = emptyFlow()
                override val downloads: Flow<List<DownloadItem>> = emptyFlow()

                override suspend fun getSources(
                    animeId: Int,
                    animeName: String,
                    russianName: String?,
                ): SourceFetchResult = SourceFetchResult(emptyList(), hasFailures = false)

                override fun addDownload(request: DownloadRequest) {}

                override fun deleteDownload(
                    seasonId: Int,
                    episodeNumber: Int,
                ) {}

                override fun onOpenDownloadManager() {}

                override fun onDismissDownloadManager() {}

                override fun onOpenFeedback() {}

                override fun onDismissFeedback() {}

                override fun onIntent(intent: DetailsStore.Intent) {}
            }
        }
    ZenithTheme {
        DetailsScreen(
            animeId = sampleAnime.id,
            component = previewComponent,
            onBack = {},
            onWatchClick = { _, _, _, _ -> },
            onAnimeTagClick = {},
            previewAnime = sampleAnime,
        )
    }
}

@Composable
private fun SkeletalScope.DetailsCompactBadgesBox(
    detail: Anime,
    component: DetailsComponent,
    isLoading: Boolean,
    detailPrimary: Color,
    onDetailPrimary: Color,
    detailContainer: Color,
    isBookmarked: Boolean,
    bookmarkStatus: String?,
    showShareDialog: Boolean,
    onDismissShareDialog: () -> Unit,
) {
    Box(
        modifier =
            (if (isLoading) Modifier.fillMaxWidth().height(48.dp) else Modifier)
                .zenithSkeletonOverlay(
                    scope = this,
                    isLoading = isLoading,
                    shape = MaterialTheme.shapes.small,
                ),
    ) {
        DetailsBadgesSection(
            anime = detail,
            isBookmarked = isBookmarked,
            bookmarkStatus = bookmarkStatus,
            onBookmarkStatusChange = { status ->
                component.onIntent(DetailsStore.Intent.UpdateBookmarkStatus(detail, status))
            },
            detailPrimary = detailPrimary,
            onDetailPrimary = onDetailPrimary,
            detailContainer = detailContainer,
            showShareDialog = showShareDialog,
            onDismissShareDialog = onDismissShareDialog,
        )
    }
}
