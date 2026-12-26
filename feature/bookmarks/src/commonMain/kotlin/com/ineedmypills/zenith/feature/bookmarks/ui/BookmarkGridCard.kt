package com.ineedmypills.zenith.feature.bookmarks.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.domain.model.Anime
import com.ineedmypills.zenith.ui.components.ZenithAnimePoster
import com.ineedmypills.zenith.ui.components.ZenithGlassCard
import com.ineedmypills.zenith.ui.components.ZenithPosterDefaults
import com.ineedmypills.zenith.ui.components.formatAnimeScore
import com.ineedmypills.zenith.ui.components.zenithFocusRing
import com.ineedmypills.zenith.ui.components.zenithPointerHand
import com.ineedmypills.zenith.ui.motion.LocalNavAnimatedContentScope
import com.ineedmypills.zenith.ui.motion.LocalSharedTransitionScope
import com.ineedmypills.zenith.ui.motion.LocalTransitioningAnimeId
import com.ineedmypills.zenith.ui.theme.LocalBlurSettings
import com.ineedmypills.zenith.ui.theme.LocalEmphasizedTypography
import com.ineedmypills.zenith.ui.theme.ZenithGold
import com.ineedmypills.zenith.ui.theme.zenithMotion
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.bookmarks_favorite_add
import zenith.core.ui.generated.resources.bookmarks_favorite_remove
import zenith.core.ui.generated.resources.episodes_label_format
import zenith.core.ui.generated.resources.kind_movie
import zenith.core.ui.generated.resources.kind_music
import zenith.core.ui.generated.resources.kind_ona
import zenith.core.ui.generated.resources.kind_ova
import zenith.core.ui.generated.resources.kind_special
import zenith.core.ui.generated.resources.kind_tv
import zenith.core.ui.generated.resources.status_anons
import zenith.core.ui.generated.resources.status_ongoing
import zenith.core.ui.generated.resources.status_released

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun BookmarkGridCard(
    anime: Anime,
    status: String,
    posterUrl: String?,
    transitionKey: String,
    isFavorite: Boolean,
    isLoading: Boolean,
    isLowPerf: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    viewModeSharedTransitionScope: SharedTransitionScope? = null,
    viewModeAnimatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val navSharedScope = LocalSharedTransitionScope.current
    val navAnimatedScope = LocalNavAnimatedContentScope.current
    val transitioningAnimeId = LocalTransitioningAnimeId.current
    val isCurrentCardTransitioning = transitioningAnimeId == anime.id
    val isBlurEnabled = LocalBlurSettings.current.cards
    val motion = MaterialTheme.zenithMotion

    val showDetails =
        navAnimatedScope == null ||
            (
                navAnimatedScope.transition.currentState == navAnimatedScope.transition.targetState &&
                    !navAnimatedScope.transition.isRunning
            ) ||
            !isCurrentCardTransitioning
    val detailsAlpha by animateFloatAsState(
        targetValue = if (showDetails) 1f else 0f,
        animationSpec = motion.defaultEffects(),
        label = "bookmark_grid_details_alpha",
    )

    val cardCornerRadius by if (isCurrentCardTransitioning && navAnimatedScope != null && !isLowPerf) {
        navAnimatedScope.transition.animateDp(
            transitionSpec = { motion.defaultSpatial() },
            label = "bookmark_grid_card_corner_radius",
        ) { state ->
            when (state) {
                EnterExitState.Visible -> 16.dp
                EnterExitState.PreEnter, EnterExitState.PostExit -> 28.dp
            }
        }
    } else {
        remember { mutableStateOf(16.dp) }
    }
    val cardShape = RoundedCornerShape(cardCornerRadius)

    val favoriteInteraction = remember(anime.id) { MutableInteractionSource() }
    val favoriteCornerRadius by animateDpAsState(
        targetValue = if (isFavorite) 10.dp else 16.dp,
        animationSpec = motion.fastSpatial(),
        label = "bookmark_grid_favorite_radius",
    )
    val favoriteContainerColor by animateColorAsState(
        targetValue =
            if (isFavorite) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.90f)
            },
        animationSpec = motion.fastEffects(),
        label = "bookmark_grid_favorite_container",
    )
    val favoriteContentColor by animateColorAsState(
        targetValue =
            if (isFavorite) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        animationSpec = motion.fastEffects(),
        label = "bookmark_grid_favorite_content",
    )
    val favoriteShape = RoundedCornerShape(favoriteCornerRadius)

    val statusLabel = bookmarkStatusLabel(status)
    val scoreText = remember(anime.score) { formatAnimeScore(anime.score) }
    val displayTitle = anime.russian?.takeIf { it.isNotBlank() } ?: anime.name
    val episodesLabel = bookmarkEpisodesLabel(anime)
    val badgeSurface = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.90f)

    Box(
        modifier =
            modifier.then(
                if (viewModeSharedTransitionScope != null && viewModeAnimatedVisibilityScope != null && !isLowPerf) {
                    with(viewModeSharedTransitionScope) {
                        Modifier.sharedBounds(
                            rememberSharedContentState(key = "bookmarks_view_card_${anime.id}"),
                            animatedVisibilityScope = viewModeAnimatedVisibilityScope,
                            boundsTransform = { _, _ -> motion.defaultSpatial() },
                            enter = fadeIn(motion.defaultEffects()),
                            exit = fadeOut(motion.fastEffects()),
                            zIndexInOverlay = 0f,
                            clipInOverlayDuringTransition = OverlayClip(cardShape),
                        )
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        ZenithGlassCard(
            modifier = Modifier.fillMaxWidth(),
            onClick = onClick,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = cardShape,
        ) {
            BookmarkGridCardContent(
                anime = anime,
                posterUrl = posterUrl,
                transitionKey = transitionKey,
                displayTitle = displayTitle,
                episodesLabel = episodesLabel,
                scoreText = scoreText,
                badgeSurface = badgeSurface,
                cardShape = cardShape,
                detailsAlpha = detailsAlpha,
                isBlurEnabled = isBlurEnabled,
                isLoading = isLoading,
                isLowPerf = isLowPerf,
                navSharedScope = navSharedScope,
                navAnimatedScope = navAnimatedScope,
                viewModeSharedTransitionScope = viewModeSharedTransitionScope,
                viewModeAnimatedVisibilityScope = viewModeAnimatedVisibilityScope,
            )
        }

        if (statusLabel != null) {
            BookmarkGridStatusBadge(
                animeId = anime.id,
                statusLabel = statusLabel,
                detailsAlpha = detailsAlpha,
                isLowPerf = isLowPerf,
                viewModeSharedTransitionScope = viewModeSharedTransitionScope,
                viewModeAnimatedVisibilityScope = viewModeAnimatedVisibilityScope,
                modifier = Modifier.align(Alignment.TopStart),
            )
        }

        BookmarkGridFavoriteButton(
            animeId = anime.id,
            isFavorite = isFavorite,
            favoriteInteraction = favoriteInteraction,
            favoriteShape = favoriteShape,
            containerColor = favoriteContainerColor,
            contentColor = favoriteContentColor,
            detailsAlpha = detailsAlpha,
            hasScore = scoreText != null,
            isLowPerf = isLowPerf,
            onToggleFavorite = onToggleFavorite,
            viewModeSharedTransitionScope = viewModeSharedTransitionScope,
            viewModeAnimatedVisibilityScope = viewModeAnimatedVisibilityScope,
            modifier = Modifier.align(Alignment.TopEnd),
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun BookmarkGridCardContent(
    anime: Anime,
    posterUrl: String?,
    transitionKey: String,
    displayTitle: String,
    episodesLabel: String,
    scoreText: String?,
    badgeSurface: Color,
    cardShape: RoundedCornerShape,
    detailsAlpha: Float,
    isBlurEnabled: Boolean,
    isLoading: Boolean,
    isLowPerf: Boolean,
    navSharedScope: SharedTransitionScope?,
    navAnimatedScope: AnimatedVisibilityScope?,
    viewModeSharedTransitionScope: SharedTransitionScope?,
    viewModeAnimatedVisibilityScope: AnimatedVisibilityScope?,
    modifier: Modifier = Modifier,
) {
    val motion = MaterialTheme.zenithMotion
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .aspectRatio(ZenithPosterDefaults.ASPECT_RATIO)
                .clip(cardShape),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .then(
                        if (viewModeSharedTransitionScope != null && viewModeAnimatedVisibilityScope != null &&
                            !isLowPerf
                        ) {
                            with(viewModeSharedTransitionScope) {
                                Modifier.sharedBounds(
                                    rememberSharedContentState(key = "bookmarks_view_poster_${anime.id}"),
                                    animatedVisibilityScope = viewModeAnimatedVisibilityScope,
                                    boundsTransform = { _, _ -> motion.defaultSpatial() },
                                    resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.Crop),
                                    zIndexInOverlay = 1f,
                                    clipInOverlayDuringTransition = OverlayClip(cardShape),
                                )
                            }
                        } else {
                            Modifier
                        },
                    ),
        ) {
            ZenithAnimePoster(
                anime = anime,
                posterUrl = posterUrl,
                isLoading = isLoading,
                shape = cardShape,
                enableBottomBlur = isBlurEnabled && !isLowPerf,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .then(
                            if (navSharedScope != null && navAnimatedScope != null && !isLowPerf) {
                                with(navSharedScope) {
                                    Modifier.sharedBounds(
                                        rememberSharedContentState(key = transitionKey),
                                        animatedVisibilityScope = navAnimatedScope,
                                        boundsTransform = { _, _ -> motion.defaultSpatial() },
                                        resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.Crop),
                                        clipInOverlayDuringTransition = OverlayClip(cardShape),
                                    )
                                }
                            } else {
                                Modifier
                            },
                        ),
            )
        }

        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .alpha(detailsAlpha),
        ) {
            if (scoreText != null) {
                BookmarkGridScoreBadge(
                    scoreText = scoreText,
                    containerColor = badgeSurface,
                    modifier = Modifier.align(Alignment.TopEnd),
                )
            }

            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .align(Alignment.BottomStart)
                        .background(
                            Brush.verticalGradient(
                                colors =
                                    listOf(
                                        Color.Transparent,
                                        MaterialTheme.colorScheme.scrim.copy(alpha = 0.35f),
                                        MaterialTheme.colorScheme.scrim.copy(alpha = 0.85f),
                                    ),
                            ),
                        ),
            )

            BookmarkGridEpisodesBadge(
                animeId = anime.id,
                episodesLabel = episodesLabel,
                containerColor = badgeSurface,
                isLowPerf = isLowPerf,
                viewModeSharedTransitionScope = viewModeSharedTransitionScope,
                viewModeAnimatedVisibilityScope = viewModeAnimatedVisibilityScope,
                modifier = Modifier.align(Alignment.TopStart),
            )

            BookmarkGridMetaFooter(
                anime = anime,
                displayTitle = displayTitle,
                isLowPerf = isLowPerf,
                viewModeSharedTransitionScope = viewModeSharedTransitionScope,
                viewModeAnimatedVisibilityScope = viewModeAnimatedVisibilityScope,
                modifier = Modifier.align(Alignment.BottomStart),
            )
        }
    }
}

@Composable
private fun BookmarkGridScoreBadge(
    scoreText: String,
    containerColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .padding(12.dp)
                .height(28.dp)
                .clip(CircleShape)
                .background(containerColor),
    ) {
        Row(
            modifier =
                Modifier
                    .padding(horizontal = 10.dp)
                    .align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.Star,
                contentDescription = null,
                tint = ZenithGold,
                modifier = Modifier.size(12.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = scoreText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun BookmarkGridEpisodesBadge(
    animeId: Int,
    episodesLabel: String,
    containerColor: Color,
    isLowPerf: Boolean,
    modifier: Modifier = Modifier,
    viewModeSharedTransitionScope: SharedTransitionScope? = null,
    viewModeAnimatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val motion = MaterialTheme.zenithMotion
    Surface(
        shape = CircleShape,
        color = containerColor,
        modifier =
            modifier
                .padding(12.dp)
                .height(28.dp)
                .then(
                    if (viewModeSharedTransitionScope != null && viewModeAnimatedVisibilityScope != null &&
                        !isLowPerf
                    ) {
                        with(viewModeSharedTransitionScope) {
                            Modifier.sharedBounds(
                                rememberSharedContentState(key = "bookmarks_view_episodes_$animeId"),
                                animatedVisibilityScope = viewModeAnimatedVisibilityScope,
                                boundsTransform = { _, _ -> motion.defaultSpatial() },
                                zIndexInOverlay = 2f,
                                clipInOverlayDuringTransition = OverlayClip(CircleShape),
                            )
                        }
                    } else {
                        Modifier
                    },
                ),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp),
        ) {
            Text(
                text = episodesLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun BookmarkGridMetaFooter(
    anime: Anime,
    displayTitle: String,
    isLowPerf: Boolean,
    modifier: Modifier = Modifier,
    viewModeSharedTransitionScope: SharedTransitionScope? = null,
    viewModeAnimatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val motion = MaterialTheme.zenithMotion
    val emphasizedTypography = LocalEmphasizedTypography.current
    Column(
        modifier = modifier.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val kindStr = anime.kind?.let { bookmarkKindLabel(it) }
        val releaseStatusStr = anime.status?.let { bookmarkReleaseStatusLabel(it) }
        val metaLine = listOfNotNull(kindStr, releaseStatusStr).joinToString(" • ")
        if (metaLine.isNotEmpty()) {
            Text(
                text = metaLine,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.92f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Text(
            text = displayTitle,
            style = emphasizedTypography.titleSmall,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier =
                Modifier.then(
                    if (viewModeSharedTransitionScope != null && viewModeAnimatedVisibilityScope != null &&
                        !isLowPerf
                    ) {
                        with(viewModeSharedTransitionScope) {
                            Modifier.sharedBounds(
                                rememberSharedContentState(key = "bookmarks_view_title_${anime.id}"),
                                animatedVisibilityScope = viewModeAnimatedVisibilityScope,
                                boundsTransform = { _, _ -> motion.defaultSpatial() },
                                zIndexInOverlay = 2f,
                            )
                        }
                    } else {
                        Modifier
                    },
                ),
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun BookmarkGridStatusBadge(
    animeId: Int,
    statusLabel: String,
    detailsAlpha: Float,
    isLowPerf: Boolean,
    modifier: Modifier = Modifier,
    viewModeSharedTransitionScope: SharedTransitionScope? = null,
    viewModeAnimatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val motion = MaterialTheme.zenithMotion
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f),
        modifier =
            modifier
                .padding(top = 48.dp, start = 12.dp)
                .alpha(detailsAlpha)
                .then(
                    if (viewModeSharedTransitionScope != null && viewModeAnimatedVisibilityScope != null &&
                        !isLowPerf
                    ) {
                        with(viewModeSharedTransitionScope) {
                            Modifier.sharedBounds(
                                rememberSharedContentState(key = "bookmarks_view_status_$animeId"),
                                animatedVisibilityScope = viewModeAnimatedVisibilityScope,
                                boundsTransform = { _, _ -> motion.defaultSpatial() },
                                zIndexInOverlay = 2f,
                                clipInOverlayDuringTransition = OverlayClip(CircleShape),
                            )
                        }
                    } else {
                        Modifier
                    },
                ),
    ) {
    val emphasizedTypography = LocalEmphasizedTypography.current
    Text(
        text = statusLabel,
        style = emphasizedTypography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun BookmarkGridFavoriteButton(
    animeId: Int,
    isFavorite: Boolean,
    favoriteInteraction: MutableInteractionSource,
    favoriteShape: RoundedCornerShape,
    containerColor: Color,
    contentColor: Color,
    detailsAlpha: Float,
    hasScore: Boolean,
    isLowPerf: Boolean,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    viewModeSharedTransitionScope: SharedTransitionScope? = null,
    viewModeAnimatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val motion = MaterialTheme.zenithMotion
    Surface(
        onClick = onToggleFavorite,
        interactionSource = favoriteInteraction,
        shape = favoriteShape,
        color = containerColor,
        contentColor = contentColor,
        modifier =
            modifier
                .padding(
                    top = if (hasScore) 48.dp else 12.dp,
                    end = 12.dp,
                ).size(32.dp)
                .alpha(detailsAlpha)
                .then(
                    if (viewModeSharedTransitionScope != null && viewModeAnimatedVisibilityScope != null &&
                        !isLowPerf
                    ) {
                        with(viewModeSharedTransitionScope) {
                            Modifier.sharedBounds(
                                rememberSharedContentState(key = "bookmarks_view_favorite_$animeId"),
                                animatedVisibilityScope = viewModeAnimatedVisibilityScope,
                                boundsTransform = { _, _ -> motion.defaultSpatial() },
                                zIndexInOverlay = 2f,
                                clipInOverlayDuringTransition = OverlayClip(favoriteShape),
                            )
                        }
                    } else {
                        Modifier
                    },
                ).zenithPointerHand()
                .zenithFocusRing(
                    shape = favoriteShape,
                    interactionSource = favoriteInteraction,
                    focusable = false,
                ),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (isFavorite) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                contentDescription =
                    if (isFavorite) {
                        stringResource(Res.string.bookmarks_favorite_remove)
                    } else {
                        stringResource(Res.string.bookmarks_favorite_add)
                    },
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
internal fun bookmarkEpisodesLabel(anime: Anime): String {
    val total = if (anime.episodes != 0) anime.episodes.toString() else "?"
    val aired = anime.episodesAired ?: 0
    return stringResource(Res.string.episodes_label_format, aired, total)
}

@Composable
internal fun bookmarkKindLabel(kind: String): String =
    when (kind.lowercase()) {
        "tv" -> stringResource(Res.string.kind_tv)
        "movie" -> stringResource(Res.string.kind_movie)
        "ova" -> stringResource(Res.string.kind_ova)
        "ona" -> stringResource(Res.string.kind_ona)
        "special" -> stringResource(Res.string.kind_special)
        "music" -> stringResource(Res.string.kind_music)
        else -> kind
    }

@Composable
private fun bookmarkReleaseStatusLabel(status: String): String =
    when (status.lowercase()) {
        "ongoing" -> stringResource(Res.string.status_ongoing)
        "anons" -> stringResource(Res.string.status_anons)
        "released" -> stringResource(Res.string.status_released)
        else -> status
    }
