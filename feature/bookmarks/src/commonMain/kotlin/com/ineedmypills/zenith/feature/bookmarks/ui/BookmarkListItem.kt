package com.ineedmypills.zenith.feature.bookmarks.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Star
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.ineedmypills.zenith.domain.model.Anime
import com.ineedmypills.zenith.ui.components.ZenithPosterDefaults
import com.ineedmypills.zenith.ui.components.formatAnimeScore
import com.ineedmypills.zenith.ui.components.zenithFocusRing
import com.ineedmypills.zenith.ui.components.zenithPointerHand
import com.ineedmypills.zenith.ui.motion.LocalNavAnimatedContentScope
import com.ineedmypills.zenith.ui.motion.LocalSharedTransitionScope
import com.ineedmypills.zenith.ui.motion.LocalTransitioningAnimeId
import com.ineedmypills.zenith.ui.theme.LocalEmphasizedTypography
import com.ineedmypills.zenith.ui.theme.LocalIsLowPerf
import com.ineedmypills.zenith.ui.theme.nestedCornerRadius
import com.ineedmypills.zenith.ui.theme.zenithMotion
import com.ineedmypills.zenith.ui.theme.zenithShapes
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.bookmarks_favorite_add
import zenith.core.ui.generated.resources.bookmarks_favorite_remove
import zenith.core.ui.generated.resources.bookmarks_metadata_empty
import zenith.core.ui.generated.resources.kind_movie
import zenith.core.ui.generated.resources.kind_music
import zenith.core.ui.generated.resources.kind_ona
import zenith.core.ui.generated.resources.kind_ova
import zenith.core.ui.generated.resources.kind_special
import zenith.core.ui.generated.resources.kind_tv
import zenith.core.ui.generated.resources.status_completed
import zenith.core.ui.generated.resources.status_dropped
import zenith.core.ui.generated.resources.status_on_hold
import zenith.core.ui.generated.resources.status_planned
import zenith.core.ui.generated.resources.status_watching

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun BookmarkListItem(
    anime: Anime,
    status: String,
    posterUrl: String?,
    transitionKey: String,
    isFavorite: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    viewModeSharedTransitionScope: SharedTransitionScope? = null,
    viewModeAnimatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val cardInteraction = remember { MutableInteractionSource() }
    val favoriteInteraction = remember { MutableInteractionSource() }
    val sharedTransitionScope = LocalSharedTransitionScope.current
    val animatedContentScope = LocalNavAnimatedContentScope.current
    val transitioningAnimeId = LocalTransitioningAnimeId.current
    val isCurrentCardTransitioning = transitioningAnimeId == anime.id
    val isLowPerf = LocalIsLowPerf.current
    val motion = MaterialTheme.zenithMotion

    val cardOuterRadius = 20.dp
    val cardPadding = 12.dp
    val cardShape = MaterialTheme.zenithShapes.largeIncreased
    val restingPosterRadius = nestedCornerRadius(outerRadius = cardOuterRadius, padding = cardPadding)

    val posterCornerRadius by if (isCurrentCardTransitioning && animatedContentScope != null && !isLowPerf) {
        animatedContentScope.transition.animateDp(
            transitionSpec = { motion.defaultSpatial() },
            label = "bookmark_list_poster_corner_radius",
        ) { enterExitState ->
            when (enterExitState) {
                EnterExitState.Visible -> restingPosterRadius
                EnterExitState.PreEnter, EnterExitState.PostExit -> 28.dp
            }
        }
    } else {
        remember(restingPosterRadius) { mutableStateOf(restingPosterRadius) }
    }
    val posterShape = RoundedCornerShape(posterCornerRadius)

    val favoriteCornerRadius by animateDpAsState(
        targetValue = if (isFavorite) 10.dp else 18.dp,
        animationSpec = motion.fastSpatial(),
        label = "bookmark_list_favorite_radius",
    )
    val favoriteContainerColor by animateColorAsState(
        targetValue = if (isFavorite) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        animationSpec = motion.fastEffects(),
        label = "bookmark_list_favorite_container",
    )
    val favoriteContentColor by animateColorAsState(
        targetValue = if (isFavorite) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = motion.fastEffects(),
        label = "bookmark_list_favorite_content",
    )
    val favoriteShape = RoundedCornerShape(favoriteCornerRadius)

    val statusLabel = bookmarkStatusLabel(status)
    val kindLabel =
        when (anime.kind?.lowercase()) {
            "tv" -> stringResource(Res.string.kind_tv)
            "movie" -> stringResource(Res.string.kind_movie)
            "ova" -> stringResource(Res.string.kind_ova)
            "ona" -> stringResource(Res.string.kind_ona)
            "special" -> stringResource(Res.string.kind_special)
            "music" -> stringResource(Res.string.kind_music)
            else -> anime.kind?.takeIf { it.isNotBlank() }
        }
    val displayTitle = anime.russian?.takeIf { it.isNotBlank() } ?: anime.name
    val originalSubtitle =
        anime.name
            .takeIf { it.isNotBlank() && !it.equals(displayTitle, ignoreCase = true) }
    val resolvedPoster = posterUrl?.takeIf { it.isNotBlank() } ?: anime.displayPoster
    val plainDescription =
        remember(anime.description) {
            anime.description
                ?.replace(Regex("<[^>]*>"), " ")
                ?.replace(Regex("\\[[^\\]]*\\]"), "")
                ?.replace(Regex("\\s+"), " ")
                ?.trim()
                .orEmpty()
        }
    val genreSummary =
        remember(anime.genres) {
            anime.genres
                .orEmpty()
                .mapNotNull { genre ->
                    genre.russian?.takeIf { it.isNotBlank() }
                    ?: genre.name.takeIf { it.isNotBlank() }
                }
                .take(3)
                .joinToString(" · ")
        }
    val episodesLabel = bookmarkEpisodesLabel(anime)
    val showEpisodesPill = anime.episodes > 0 || (anime.episodesAired ?: 0) > 0
    val score = remember(anime.score) { formatAnimeScore(anime.score) }
    val hasPills = score != null || showEpisodesPill || kindLabel != null
    val hasBodyContent = plainDescription.isNotBlank() || genreSummary.isNotBlank()

    Surface(
        onClick = onClick,
        interactionSource = cardInteraction,
        shape = cardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier =
            modifier
                .fillMaxWidth()
                .then(
                    if (viewModeSharedTransitionScope != null && viewModeAnimatedVisibilityScope != null &&
                        !isLowPerf
                    ) {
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
                ).zenithPointerHand()
                .zenithFocusRing(
                    shape = cardShape,
                    interactionSource = cardInteraction,
                    focusable = false,
                ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(cardPadding),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            BookmarkListPoster(
                animeId = anime.id,
                resolvedPoster = resolvedPoster,
                displayTitle = displayTitle,
                transitionKey = transitionKey,
                statusLabel = statusLabel,
                posterShape = posterShape,
                isLowPerf = isLowPerf,
                sharedTransitionScope = sharedTransitionScope,
                animatedContentScope = animatedContentScope,
                viewModeSharedTransitionScope = viewModeSharedTransitionScope,
                viewModeAnimatedVisibilityScope = viewModeAnimatedVisibilityScope,
            )

            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BookmarkListInfoColumn(
                    animeId = anime.id,
                    displayTitle = displayTitle,
                    originalSubtitle = originalSubtitle,
                    hasPills = hasPills,
                    score = score,
                    showEpisodesPill = showEpisodesPill,
                    episodesLabel = episodesLabel,
                    kindLabel = kindLabel,
                    plainDescription = plainDescription,
                    genreSummary = genreSummary,
                    hasBodyContent = hasBodyContent,
                    isLowPerf = isLowPerf,
                    viewModeSharedTransitionScope = viewModeSharedTransitionScope,
                    viewModeAnimatedVisibilityScope = viewModeAnimatedVisibilityScope,
                    modifier = Modifier.weight(1f),
                )

                BookmarkListFavoriteButton(
                    animeId = anime.id,
                    isFavorite = isFavorite,
                    favoriteInteraction = favoriteInteraction,
                    favoriteShape = favoriteShape,
                    containerColor = favoriteContainerColor,
                    contentColor = favoriteContentColor,
                    isLowPerf = isLowPerf,
                    onToggleFavorite = onToggleFavorite,
                    viewModeSharedTransitionScope = viewModeSharedTransitionScope,
                    viewModeAnimatedVisibilityScope = viewModeAnimatedVisibilityScope,
                )
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun BookmarkListPoster(
    animeId: Int,
    resolvedPoster: String?,
    displayTitle: String,
    transitionKey: String,
    statusLabel: String?,
    posterShape: RoundedCornerShape,
    isLowPerf: Boolean,
    sharedTransitionScope: SharedTransitionScope?,
    animatedContentScope: AnimatedVisibilityScope?,
    viewModeSharedTransitionScope: SharedTransitionScope?,
    viewModeAnimatedVisibilityScope: AnimatedVisibilityScope?,
    modifier: Modifier = Modifier,
) {
    val motion = MaterialTheme.zenithMotion
    Box(
        modifier =
            modifier
                .width(96.dp)
                .aspectRatio(ZenithPosterDefaults.ASPECT_RATIO)
                .then(
                    if (viewModeSharedTransitionScope != null && viewModeAnimatedVisibilityScope != null &&
                        !isLowPerf
                    ) {
                        with(viewModeSharedTransitionScope) {
                            Modifier.sharedBounds(
                                rememberSharedContentState(key = "bookmarks_view_poster_$animeId"),
                                animatedVisibilityScope = viewModeAnimatedVisibilityScope,
                                boundsTransform = { _, _ -> motion.defaultSpatial() },
                                resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.Crop),
                                zIndexInOverlay = 1f,
                                clipInOverlayDuringTransition = OverlayClip(posterShape),
                            )
                        }
                    } else {
                        Modifier
                    },
                ).clip(posterShape),
    ) {
        AsyncImage(
            model = resolvedPoster,
            contentDescription = displayTitle,
            contentScale = ContentScale.Crop,
            modifier =
                Modifier
                    .matchParentSize()
                    .then(
                        if (sharedTransitionScope != null && animatedContentScope != null && !isLowPerf) {
                            with(sharedTransitionScope) {
                                Modifier.sharedBounds(
                                    rememberSharedContentState(key = transitionKey),
                                    animatedVisibilityScope = animatedContentScope,
                                    boundsTransform = { _, _ -> motion.defaultSpatial() },
                                    resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.Crop),
                                    clipInOverlayDuringTransition = OverlayClip(posterShape),
                                )
                            }
                        } else {
                            Modifier
                        },
                    ),
        )
        if (statusLabel != null) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.92f),
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 6.dp, vertical = 6.dp)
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
                Text(
                    text = statusLabel,
                    style = LocalEmphasizedTypography.current.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalLayoutApi::class)
@Composable
private fun BookmarkListInfoColumn(
    animeId: Int,
    displayTitle: String,
    originalSubtitle: String?,
    hasPills: Boolean,
    score: String?,
    showEpisodesPill: Boolean,
    episodesLabel: String,
    kindLabel: String?,
    plainDescription: String,
    genreSummary: String,
    hasBodyContent: Boolean,
    isLowPerf: Boolean,
    modifier: Modifier = Modifier,
    viewModeSharedTransitionScope: SharedTransitionScope? = null,
    viewModeAnimatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val motion = MaterialTheme.zenithMotion
    val emphasizedTypography = LocalEmphasizedTypography.current

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = displayTitle,
                style = emphasizedTypography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    Modifier.then(
                        if (viewModeSharedTransitionScope != null && viewModeAnimatedVisibilityScope != null &&
                            !isLowPerf
                        ) {
                            with(viewModeSharedTransitionScope) {
                                Modifier.sharedBounds(
                                    rememberSharedContentState(key = "bookmarks_view_title_$animeId"),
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
            if (originalSubtitle != null) {
                Text(
                    text = originalSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (hasPills) {
            BookmarkListPillsRow(
                animeId = animeId,
                score = score,
                showEpisodesPill = showEpisodesPill,
                episodesLabel = episodesLabel,
                kindLabel = kindLabel,
                isLowPerf = isLowPerf,
                viewModeSharedTransitionScope = viewModeSharedTransitionScope,
                viewModeAnimatedVisibilityScope = viewModeAnimatedVisibilityScope,
            )
        }

        BookmarkListBodyText(
            plainDescription = plainDescription,
            genreSummary = genreSummary,
            hasPills = hasPills,
            hasBodyContent = hasBodyContent,
        )
    }
}

@OptIn(ExperimentalSharedTransitionApi::class, ExperimentalLayoutApi::class)
@Composable
private fun BookmarkListPillsRow(
    animeId: Int,
    score: String?,
    showEpisodesPill: Boolean,
    episodesLabel: String,
    kindLabel: String?,
    isLowPerf: Boolean,
    viewModeSharedTransitionScope: SharedTransitionScope? = null,
    viewModeAnimatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val motion = MaterialTheme.zenithMotion

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (score != null) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = score,
                        style = LocalEmphasizedTypography.current.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                    )
                }
            }
        }
        if (showEpisodesPill) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier =
                    Modifier.then(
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
                Text(
                    text = episodesLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
        if (kindLabel != null) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Text(
                    text = kindLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
    }
}

@Composable
private fun BookmarkListBodyText(
    plainDescription: String,
    genreSummary: String,
    hasPills: Boolean,
    hasBodyContent: Boolean,
) {
    when {
        plainDescription.isNotBlank() -> {
            Text(
                text = plainDescription,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }

        genreSummary.isNotBlank() -> {
            Text(
                text = genreSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        !hasPills && !hasBodyContent -> {
            Text(
                text = stringResource(Res.string.bookmarks_metadata_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun BookmarkListFavoriteButton(
    animeId: Int,
    isFavorite: Boolean,
    favoriteInteraction: MutableInteractionSource,
    favoriteShape: RoundedCornerShape,
    containerColor: Color,
    contentColor: Color,
    isLowPerf: Boolean,
    onToggleFavorite: () -> Unit,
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
            Modifier
                .size(36.dp)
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
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
internal fun bookmarkStatusLabel(status: String): String? =
    when (status) {
        "watching" -> stringResource(Res.string.status_watching)
        "planned" -> stringResource(Res.string.status_planned)
        "completed" -> stringResource(Res.string.status_completed)
        "dropped" -> stringResource(Res.string.status_dropped)
        "on_hold" -> stringResource(Res.string.status_on_hold)
        else -> null
    }
