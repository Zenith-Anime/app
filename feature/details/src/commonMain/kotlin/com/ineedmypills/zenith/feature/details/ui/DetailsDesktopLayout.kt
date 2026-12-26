package com.ineedmypills.zenith.feature.details.ui

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.ineedmypills.zenith.domain.model.Anime
import com.ineedmypills.zenith.domain.model.PlaybackMode
import com.ineedmypills.zenith.domain.model.VideoSource
import com.ineedmypills.zenith.feature.details.store.DetailsStore
import com.ineedmypills.zenith.ui.components.ZenithAnimePoster
import com.ineedmypills.zenith.ui.components.ZenithPosterDefaults
import com.ineedmypills.zenith.ui.components.ZenithSkeletonTransition
import com.ineedmypills.zenith.ui.components.ZenithSplitButton
import com.ineedmypills.zenith.ui.components.ZenithTooltip
import com.ineedmypills.zenith.ui.components.zenithFocusRing
import com.ineedmypills.zenith.ui.components.zenithPointerHand
import com.ineedmypills.zenith.ui.components.zenithSkeletonOverlay
import com.ineedmypills.zenith.ui.layout.LocalWindowSizeClass
import com.ineedmypills.zenith.ui.layout.LocalZenithWidthSizeClass
import com.ineedmypills.zenith.ui.layout.horizontalMargin
import com.ineedmypills.zenith.ui.layout.isCompactHeight
import com.ineedmypills.zenith.ui.motion.LocalNavAnimatedContentScope
import com.ineedmypills.zenith.ui.motion.LocalSharedTransitionScope
import com.ineedmypills.zenith.ui.theme.LocalEmphasizedTypography
import com.ineedmypills.zenith.ui.theme.PaletteExtractor
import com.ineedmypills.zenith.ui.theme.zenithMotion
import io.github.kmpbits.skeletal.SkeletalScope
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.back_content_description
import zenith.core.ui.generated.resources.share_content_description
import zenith.core.ui.generated.resources.soon
import zenith.core.ui.generated.resources.watch_button

/**
 * Desktop cinema 2-column layout for the anime details screen.
 *
 * Glassmorphism dose cap: Adheres strictly to the R-10 maximum of 1-2 blurred chrome surfaces.
 * The layout uses a single background blurred poster with a gradient scrim, while all content cards,
 * sidebars, and actions use non-blurred solid surfaces (Surface/Card tokens) without stacking haze effects.
 */
@Composable
public fun SkeletalScope.DetailsDesktopLayout(
    detail: Anime,
    state: DetailsStore.State,
    displayPoster: String?,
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
    scrollValue: () -> Int,
    onBack: () -> Unit,
    showShareDialog: Boolean,
    onShareClick: () -> Unit,
    onDismissShareDialog: () -> Unit,
    isDownloadManagerOpen: Boolean,
    onPosterClick: () -> Unit,
    onWatchClick: () -> Unit,
    onOpenDownloadManager: () -> Unit,
    onBookmarkStatusChange: (String?) -> Unit,
    onOpenStore: () -> Unit,
    onAnimeTagClick: (Int) -> Unit,
    onCharacterClick: (Int) -> Unit,
    onPersonClick: (Int) -> Unit,
    onMangaClick: (Int) -> Unit,
    onExternalUrlClick: (String) -> Unit,
    onRelatedAnimeClick: ((Anime, String?) -> Unit)?,
    onRetry: () -> Unit,
    onSelectTorrentRelease: (VideoSource?) -> Unit,
    onPlayTorrentEpisode: (Anime, Int, VideoSource) -> Unit,
    onUpdateImmersiveColor: ((String, Color) -> Unit)?,
    modifier: Modifier = Modifier,
    onPosterBoundsChange: (Rect) -> Unit = {},
) {
    val widthSizeClass = LocalZenithWidthSizeClass.current
    val windowSizeClass = LocalWindowSizeClass.current
    val viewportHeight = LocalDetailsViewportHeight.current
    val isShortHeight = shouldUseShortHeightDetailsLayout(viewportHeight, windowSizeClass.isCompactHeight)

    val horizontalMargin = widthSizeClass.horizontalMargin
    val leftColumnWidth = calculateDesktopLeftColumnWidth(viewportHeight, isShortHeight)

    Box(modifier = modifier.fillMaxWidth()) {
        DetailsDesktopBackdrop(
            displayPoster = displayPoster,
            isShortHeight = isShortHeight,
            isLowPerf = isLowPerf,
            scrollValue = scrollValue,
        )

        Column(modifier = Modifier.fillMaxWidth()) {
            DetailsDesktopTopBar(
                horizontalMargin = horizontalMargin,
                isShortHeight = isShortHeight,
                onBack = onBack,
                onShareClick = onShareClick,
            )

            DetailsDesktopBody(
                detail = detail,
                state = state,
                displayPoster = displayPoster,
                isLoading = isLoading,
                isLowPerf = isLowPerf,
                isShortHeight = isShortHeight,
                horizontalMargin = horizontalMargin,
                leftColumnWidth = leftColumnWidth,
                detailPrimary = detailPrimary,
                onDetailPrimary = onDetailPrimary,
                detailContainer = detailContainer,
                isBookmarked = isBookmarked,
                bookmarkStatus = bookmarkStatus,
                isAnons = isAnons,
                uiAlpha = uiAlpha,
                transitionKey = transitionKey,
                showShareDialog = showShareDialog,
                onDismissShareDialog = onDismissShareDialog,
                isDownloadManagerOpen = isDownloadManagerOpen,
                onPosterClick = onPosterClick,
                onPosterBoundsChange = onPosterBoundsChange,
                onWatchClick = onWatchClick,
                onOpenDownloadManager = onOpenDownloadManager,
                onBookmarkStatusChange = onBookmarkStatusChange,
                onOpenStore = onOpenStore,
                onAnimeTagClick = onAnimeTagClick,
                onCharacterClick = onCharacterClick,
                onPersonClick = onPersonClick,
                onMangaClick = onMangaClick,
                onExternalUrlClick = onExternalUrlClick,
                onRelatedAnimeClick = onRelatedAnimeClick,
                onRetry = onRetry,
                onSelectTorrentRelease = onSelectTorrentRelease,
                onPlayTorrentEpisode = onPlayTorrentEpisode,
                onUpdateImmersiveColor = onUpdateImmersiveColor,
            )
        }
    }
}

@Composable
private fun DetailsDesktopBackdrop(
    displayPoster: String?,
    isShortHeight: Boolean,
    isLowPerf: Boolean,
    scrollValue: () -> Int,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxWidth().height(if (isShortHeight) 280.dp else 420.dp)) {
        AsyncImage(
            model = displayPoster,
            contentDescription = null,
            modifier =
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        if (!isLowPerf) {
                            alpha = (0.35f - (scrollValue() / 1500f)).coerceIn(0.08f, 0.35f)
                        }
                    }.then(if (!isLowPerf) Modifier.blur(32.dp) else Modifier),
            contentScale = ContentScale.Crop,
            alpha = 0.35f,
        )
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors =
                                listOf(
                                    Color.Transparent,
                                    MaterialTheme.colorScheme.background.copy(alpha = 0.85f),
                                    MaterialTheme.colorScheme.background,
                                ),
                        ),
                    ),
        )
    }
}

@Composable
private fun DetailsDesktopTopBar(
    horizontalMargin: Dp,
    isShortHeight: Boolean,
    onBack: () -> Unit,
    onShareClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val backInteraction = remember { MutableInteractionSource() }
    val shareInteraction = remember { MutableInteractionSource() }
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(
                    horizontal = horizontalMargin,
                    vertical = if (isShortHeight) 8.dp else 12.dp,
                ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val backLabel = stringResource(Res.string.back_content_description)
        ZenithTooltip(text = backLabel) {
            IconButton(
                onClick = onBack,
                interactionSource = backInteraction,
                colors =
                    IconButtonDefaults.iconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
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
        val shareLabel = stringResource(Res.string.share_content_description)
        ZenithTooltip(text = shareLabel) {
            IconButton(
                onClick = onShareClick,
                interactionSource = shareInteraction,
                colors =
                    IconButtonDefaults.iconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                modifier =
                    Modifier
                        .zenithPointerHand()
                        .zenithFocusRing(
                            shape = CircleShape,
                            interactionSource = shareInteraction,
                            focusable = false,
                        ),
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = shareLabel,
                )
            }
        }
    }
}

@Composable
private fun SkeletalScope.DetailsDesktopBody(
    detail: Anime,
    state: DetailsStore.State,
    displayPoster: String?,
    isLoading: Boolean,
    isLowPerf: Boolean,
    isShortHeight: Boolean,
    horizontalMargin: Dp,
    leftColumnWidth: Dp,
    detailPrimary: Color,
    onDetailPrimary: Color,
    detailContainer: Color,
    isBookmarked: Boolean,
    bookmarkStatus: String?,
    isAnons: Boolean,
    uiAlpha: Float,
    transitionKey: String?,
    showShareDialog: Boolean,
    onDismissShareDialog: () -> Unit,
    isDownloadManagerOpen: Boolean,
    onPosterClick: () -> Unit,
    onPosterBoundsChange: (Rect) -> Unit,
    onWatchClick: () -> Unit,
    onOpenDownloadManager: () -> Unit,
    onBookmarkStatusChange: (String?) -> Unit,
    onOpenStore: () -> Unit,
    onAnimeTagClick: (Int) -> Unit,
    onCharacterClick: (Int) -> Unit,
    onPersonClick: (Int) -> Unit,
    onMangaClick: (Int) -> Unit,
    onExternalUrlClick: (String) -> Unit,
    onRelatedAnimeClick: ((Anime, String?) -> Unit)?,
    onRetry: () -> Unit,
    onSelectTorrentRelease: (VideoSource?) -> Unit,
    onPlayTorrentEpisode: (Anime, Int, VideoSource) -> Unit,
    onUpdateImmersiveColor: ((String, Color) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .widthIn(max = 1200.dp)
                    .padding(horizontal = horizontalMargin)
                    .graphicsLayer { alpha = uiAlpha },
            horizontalArrangement = Arrangement.spacedBy(if (isShortHeight) 24.dp else 36.dp),
            verticalAlignment = Alignment.Top,
        ) {
            DetailsDesktopLeftColumn(
                detail = detail,
                state = state,
                displayPoster = displayPoster,
                isLoading = isLoading,
                isLowPerf = isLowPerf,
                isShortHeight = isShortHeight,
                detailPrimary = detailPrimary,
                onDetailPrimary = onDetailPrimary,
                isAnons = isAnons,
                transitionKey = transitionKey,
                isDownloadManagerOpen = isDownloadManagerOpen,
                onPosterClick = onPosterClick,
                onPosterBoundsChange = onPosterBoundsChange,
                onWatchClick = onWatchClick,
                onOpenDownloadManager = onOpenDownloadManager,
                onOpenStore = onOpenStore,
                onSelectTorrentRelease = onSelectTorrentRelease,
                onPlayTorrentEpisode = onPlayTorrentEpisode,
                onUpdateImmersiveColor = onUpdateImmersiveColor,
                modifier = Modifier.width(leftColumnWidth),
            )

            DetailsDesktopRightColumn(
                detail = detail,
                state = state,
                isLoading = isLoading,
                isLowPerf = isLowPerf,
                isShortHeight = isShortHeight,
                detailPrimary = detailPrimary,
                onDetailPrimary = onDetailPrimary,
                detailContainer = detailContainer,
                isBookmarked = isBookmarked,
                bookmarkStatus = bookmarkStatus,
                isAnons = isAnons,
                showShareDialog = showShareDialog,
                onDismissShareDialog = onDismissShareDialog,
                isDownloadManagerOpen = isDownloadManagerOpen,
                onWatchClick = onWatchClick,
                onOpenDownloadManager = onOpenDownloadManager,
                onBookmarkStatusChange = onBookmarkStatusChange,
                onOpenStore = onOpenStore,
                onAnimeTagClick = onAnimeTagClick,
                onCharacterClick = onCharacterClick,
                onPersonClick = onPersonClick,
                onMangaClick = onMangaClick,
                onExternalUrlClick = onExternalUrlClick,
                onRelatedAnimeClick = onRelatedAnimeClick,
                onRetry = onRetry,
                onSelectTorrentRelease = onSelectTorrentRelease,
                onPlayTorrentEpisode = onPlayTorrentEpisode,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SkeletalScope.DetailsDesktopLeftColumn(
    detail: Anime,
    state: DetailsStore.State,
    displayPoster: String?,
    isLoading: Boolean,
    isLowPerf: Boolean,
    isShortHeight: Boolean,
    detailPrimary: Color,
    onDetailPrimary: Color,
    isAnons: Boolean,
    transitionKey: String?,
    isDownloadManagerOpen: Boolean,
    onPosterClick: () -> Unit,
    onPosterBoundsChange: (Rect) -> Unit,
    onWatchClick: () -> Unit,
    onOpenDownloadManager: () -> Unit,
    onOpenStore: () -> Unit,
    onSelectTorrentRelease: (VideoSource?) -> Unit,
    onPlayTorrentEpisode: (Anime, Int, VideoSource) -> Unit,
    onUpdateImmersiveColor: ((String, Color) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        DetailsDesktopPoster(
            detail = detail,
            displayPoster = displayPoster,
            isLoading = isLoading,
            isLowPerf = isLowPerf,
            transitionKey = transitionKey,
            onPosterClick = onPosterClick,
            onPosterBoundsChange = onPosterBoundsChange,
            onUpdateImmersiveColor = onUpdateImmersiveColor,
        )

        if (!isShortHeight) {
            Spacer(modifier = Modifier.height(20.dp))
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .zenithSkeletonOverlay(
                            scope = this@DetailsDesktopLeftColumn,
                            isLoading = isLoading && state.anime == null,
                            shape = MaterialTheme.shapes.extraLarge,
                        ),
            ) {
                DetailsDesktopPrimaryActions(
                    detail = detail,
                    state = state,
                    isAnons = isAnons,
                    isDownloadManagerOpen = isDownloadManagerOpen,
                    detailPrimary = detailPrimary,
                    onDetailPrimary = onDetailPrimary,
                    onWatchClick = onWatchClick,
                    onOpenDownloadManager = onOpenDownloadManager,
                    onOpenStore = onOpenStore,
                    onSelectTorrentRelease = onSelectTorrentRelease,
                    onPlayTorrentEpisode = onPlayTorrentEpisode,
                )
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun SkeletalScope.DetailsDesktopPoster(
    detail: Anime,
    displayPoster: String?,
    isLoading: Boolean,
    isLowPerf: Boolean,
    transitionKey: String?,
    onPosterClick: () -> Unit,
    onPosterBoundsChange: (Rect) -> Unit,
    onUpdateImmersiveColor: ((String, Color) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val sharedTransitionScope = LocalSharedTransitionScope.current
    val animatedContentScope = LocalNavAnimatedContentScope.current
    val density = LocalDensity.current
    val posterShape = MaterialTheme.shapes.extraLarge
    val spatialBoundsSpec = MaterialTheme.zenithMotion.defaultSpatial<Rect>()
    val posterInteraction = remember { MutableInteractionSource() }

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .aspectRatio(ZenithPosterDefaults.ASPECT_RATIO)
                .then(
                    if (sharedTransitionScope != null && animatedContentScope != null && !isLowPerf) {
                        with(sharedTransitionScope) {
                            Modifier.sharedBounds(
                                rememberSharedContentState(key = transitionKey ?: "anime_${detail.id}"),
                                animatedVisibilityScope = animatedContentScope,
                                boundsTransform = { _, _ -> spatialBoundsSpec },
                                resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.Crop),
                                clipInOverlayDuringTransition = OverlayClip(posterShape),
                            )
                        }
                    } else {
                        Modifier
                    },
                ).zenithFocusRing(
                    shape = posterShape,
                    interactionSource = posterInteraction,
                    focusable = false,
                ).graphicsLayer {
                    shadowElevation = with(density) { if (isLowPerf) 3.dp.toPx() else 12.dp.toPx() }
                    shape = posterShape
                    clip = true
                }.clip(posterShape)
                .onGloballyPositioned { onPosterBoundsChange(it.boundsInRoot()) }
                .zenithPointerHand()
                .clickable(
                    interactionSource = posterInteraction,
                    indication = ripple(),
                    onClick = onPosterClick,
                ),
    ) {
        ZenithAnimePoster(
            anime = detail,
            posterUrl = displayPoster,
            contentScale = ContentScale.Crop,
            shape = posterShape,
            modifier =
                Modifier
                    .fillMaxSize()
                    .zenithSkeletonOverlay(
                        scope = this@DetailsDesktopPoster,
                        isLoading = isLoading && displayPoster.isNullOrBlank(),
                        shape = posterShape,
                    ),
            onSuccess = { stateResult ->
                if (onUpdateImmersiveColor != null && displayPoster != null) {
                    val color = PaletteExtractor.extractPalette(stateResult.result.image)
                    if (color != null) {
                        onUpdateImmersiveColor.invoke(displayPoster, color)
                    }
                }
            },
        )
    }
}

@Composable
private fun SkeletalScope.DetailsDesktopRightColumn(
    detail: Anime,
    state: DetailsStore.State,
    isLoading: Boolean,
    isLowPerf: Boolean,
    isShortHeight: Boolean,
    detailPrimary: Color,
    onDetailPrimary: Color,
    detailContainer: Color,
    isBookmarked: Boolean,
    bookmarkStatus: String?,
    isAnons: Boolean,
    showShareDialog: Boolean,
    onDismissShareDialog: () -> Unit,
    isDownloadManagerOpen: Boolean,
    onWatchClick: () -> Unit,
    onOpenDownloadManager: () -> Unit,
    onBookmarkStatusChange: (String?) -> Unit,
    onOpenStore: () -> Unit,
    onAnimeTagClick: (Int) -> Unit,
    onCharacterClick: (Int) -> Unit,
    onPersonClick: (Int) -> Unit,
    onMangaClick: (Int) -> Unit,
    onExternalUrlClick: (String) -> Unit,
    onRelatedAnimeClick: ((Anime, String?) -> Unit)?,
    onRetry: () -> Unit,
    onSelectTorrentRelease: (VideoSource?) -> Unit,
    onPlayTorrentEpisode: (Anime, Int, VideoSource) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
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
                    scope = this@DetailsDesktopRightColumn,
                    isLoading = isLoading,
                    shape = MaterialTheme.shapes.small,
                ),
        )

        val secondaryTitle =
            remember(detail) {
                if (!detail.russian.isNullOrBlank() && detail.name != detail.russian) {
                    detail.name
                } else {
                    ""
                }
            }
        if (secondaryTitle.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = secondaryTitle,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier =
                    Modifier.zenithSkeletonOverlay(
                        scope = this@DetailsDesktopRightColumn,
                        isLoading = isLoading,
                        shape = MaterialTheme.shapes.small,
                    ),
            )
        }

        Spacer(modifier = Modifier.height(if (isShortHeight) 10.dp else 14.dp))

        Box(
            modifier =
                Modifier
                    .zenithSkeletonOverlay(
                        scope = this@DetailsDesktopRightColumn,
                        isLoading = isLoading,
                        shape = MaterialTheme.shapes.small,
                    ),
        ) {
            DetailsBadgesSection(
                anime = detail,
                isBookmarked = isBookmarked,
                bookmarkStatus = bookmarkStatus,
                onBookmarkStatusChange = onBookmarkStatusChange,
                detailPrimary = detailPrimary,
                onDetailPrimary = onDetailPrimary,
                detailContainer = detailContainer,
                showShareDialog = showShareDialog,
                onDismissShareDialog = onDismissShareDialog,
            )
        }

        if (isShortHeight) {
            Spacer(modifier = Modifier.height(12.dp))
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .zenithSkeletonOverlay(
                            scope = this@DetailsDesktopRightColumn,
                            isLoading = isLoading && state.anime == null,
                            shape = MaterialTheme.shapes.extraLarge,
                        ),
            ) {
                DetailsDesktopPrimaryActions(
                    detail = detail,
                    state = state,
                    isAnons = isAnons,
                    isDownloadManagerOpen = isDownloadManagerOpen,
                    detailPrimary = detailPrimary,
                    onDetailPrimary = onDetailPrimary,
                    onWatchClick = onWatchClick,
                    onOpenDownloadManager = onOpenDownloadManager,
                    onOpenStore = onOpenStore,
                    onSelectTorrentRelease = onSelectTorrentRelease,
                    onPlayTorrentEpisode = onPlayTorrentEpisode,
                )
            }
        }

        val currentError = state.error
        val infoSectionMode =
            when {
                isLoading && state.anime == null -> DetailsInfoSectionMode.LOADING
                currentError != null && state.anime == null -> DetailsInfoSectionMode.ERROR
                else -> DetailsInfoSectionMode.CONTENT
            }
        ZenithSkeletonTransition(
            targetState = infoSectionMode,
            animateSize = true,
            isLowPerf = isLowPerf,
            modifier = Modifier.fillMaxWidth(),
            label = "details_desktop_info_transition",
        ) { mode ->
            when (mode) {
                DetailsInfoSectionMode.LOADING -> DetailsSkeletonLoading()

                DetailsInfoSectionMode.ERROR -> {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        DetailsErrorCard(error = currentError.orEmpty(), onRetry = onRetry)
                    }
                }

                DetailsInfoSectionMode.CONTENT -> {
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
    }
}

@Composable
private fun DetailsDesktopPrimaryActions(
    detail: Anime,
    state: DetailsStore.State,
    isAnons: Boolean,
    isDownloadManagerOpen: Boolean,
    detailPrimary: Color,
    onDetailPrimary: Color,
    onWatchClick: () -> Unit,
    onOpenDownloadManager: () -> Unit,
    onOpenStore: () -> Unit,
    onSelectTorrentRelease: (VideoSource?) -> Unit,
    onPlayTorrentEpisode: (Anime, Int, VideoSource) -> Unit,
) {
    Column {
        if (isAnons) {
            Button(
                onClick = onWatchClick,
                modifier = Modifier.fillMaxWidth(),
                enabled = false,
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
                enabled = state.hasVideoProvider,
                expanded = isDownloadManagerOpen,
                modifier = Modifier.fillMaxWidth(),
                containerColor = detailPrimary,
                contentColor = onDetailPrimary,
            )
        }

        if (state.playbackMode == PlaybackMode.TORRENTS) {
            Spacer(modifier = Modifier.height(16.dp))
            DetailsTorrentReleasesSection(
                anime = detail,
                releases = state.torrentReleases,
                selectedRelease = state.selectedTorrentRelease,
                isLoading = state.isTorrentReleasesLoading,
                onSelectRelease = onSelectTorrentRelease,
                onPlayEpisode = onPlayTorrentEpisode,
            )
        }

        if (!state.hasVideoProvider && !isAnons) {
            Spacer(modifier = Modifier.height(12.dp))
            DetailsMissingProviderCard(onOpenStore = onOpenStore)
        }
    }
}

internal fun shouldUseShortHeightDetailsLayout(
    viewportHeight: androidx.compose.ui.unit.Dp,
    isCompactHeight: Boolean,
): Boolean = viewportHeight < 620.dp || isCompactHeight

internal fun calculateDesktopLeftColumnWidth(
    viewportHeight: androidx.compose.ui.unit.Dp,
    isShortHeight: Boolean,
): androidx.compose.ui.unit.Dp =
    if (isShortHeight) {
        (viewportHeight * 0.40f).coerceIn(148.dp, 220.dp)
    } else {
        300.dp
    }
