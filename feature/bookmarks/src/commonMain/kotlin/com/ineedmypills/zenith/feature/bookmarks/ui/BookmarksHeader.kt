package com.ineedmypills.zenith.feature.bookmarks.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.domain.model.BookmarkItem
import com.ineedmypills.zenith.ui.components.zenithFocusRing
import com.ineedmypills.zenith.ui.components.zenithPointerHand
import com.ineedmypills.zenith.ui.layout.LocalWindowSizeClass
import com.ineedmypills.zenith.ui.layout.LocalZenithWidthSizeClass
import com.ineedmypills.zenith.ui.layout.horizontalMargin
import com.ineedmypills.zenith.ui.layout.isCompactHeight
import com.ineedmypills.zenith.ui.theme.LocalBlurSettings
import com.ineedmypills.zenith.ui.theme.LocalEmphasizedTypography
import com.ineedmypills.zenith.ui.theme.LocalHazeState
import com.ineedmypills.zenith.ui.theme.zenithMotion
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.blur.material3.Material3
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentSetOf
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.bookmarks_title
import zenith.core.ui.generated.resources.bookmarks_view_grid
import zenith.core.ui.generated.resources.bookmarks_view_list

internal fun computeBookmarkTabCounts(
    bookmarks: List<BookmarkItem>,
    favoriteIds: Set<Int> = emptySet(),
): Map<String, Int> {
    if (bookmarks.isEmpty()) return mapOf("all" to 0)
    val counts = LinkedHashMap<String, Int>(8)
    counts["all"] = bookmarks.size
    var favoritesCount = 0
    for (item in bookmarks) {
        counts[item.status] = (counts[item.status] ?: 0) + 1
        if (item.anime.id in favoriteIds) {
            favoritesCount++
        }
    }
    if (favoritesCount > 0) {
        counts["favorites"] = favoritesCount
    }
    return counts
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun BookmarksHeader(
    categories: ImmutableList<Pair<String, String>>,
    selectedTabIndex: Int,
    bookmarks: ImmutableList<BookmarkItem>,
    onTabSelect: (Int) -> Unit,
    isLowPerf: Boolean,
    modifier: Modifier = Modifier,
    favoriteIds: ImmutableSet<Int> = persistentSetOf(),
    isListView: Boolean = false,
    onToggleViewMode: (Boolean) -> Unit = {},
    isBlurEnabled: Boolean = LocalBlurSettings.current.panels,
    hazeState: HazeState? = LocalHazeState.current,
) {
    val barSurfaceColor = MaterialTheme.colorScheme.surface
    val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val isHazeApplied = isBlurEnabled && !isLowPerf && hazeState != null
    val widthSizeClass = LocalZenithWidthSizeClass.current
    val motion = MaterialTheme.zenithMotion
    val horizontalMargin by animateDpAsState(
        targetValue = widthSizeClass.horizontalMargin,
        animationSpec = motion.defaultSpatial(),
        label = "bookmarks_header_h_margin",
    )
    val statusCounts = remember(bookmarks, favoriteIds) { computeBookmarkTabCounts(bookmarks, favoriteIds) }

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .then(
                    if (isHazeApplied) {
                        Modifier.hazeBlur(
                            input = HazeInput.Backdrop(hazeState),
                            style = HazeBlurStyle.Material3(containerColor = barSurfaceColor),
                        )
                    } else {
                        Modifier.background(barSurfaceColor)
                    },
                ),
        contentAlignment = Alignment.TopCenter,
    ) {
        val isCompactHeight = LocalWindowSizeClass.current.isCompactHeight
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(top = statusBarHeight),
        ) {
            if (!isCompactHeight) {
                BookmarksHeaderTitleRow(
                    isListView = isListView,
                    horizontalMargin = horizontalMargin,
                    onToggleViewMode = onToggleViewMode,
                )
            }

            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                edgePadding = horizontalMargin,
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.primary,
                divider = { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                categories.forEachIndexed { index, (code, name) ->
                    val isSelected = selectedTabIndex == index
                    val count = statusCounts[code] ?: 0
                    val tabInteraction = remember(code) { MutableInteractionSource() }

                    Tab(
                        selected = isSelected,
                        onClick = { onTabSelect(index) },
                        interactionSource = tabInteraction,
                        modifier =
                            Modifier
                                .zenithPointerHand()
                                .zenithFocusRing(
                                    shape = MaterialTheme.shapes.small,
                                    interactionSource = tabInteraction,
                                    focusable = false,
                                ),
                        text = {
                            BookmarkTabContent(
                                name = name,
                                count = count,
                                isSelected = isSelected,
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun BookmarksHeaderTitleRow(
    isListView: Boolean,
    horizontalMargin: androidx.compose.ui.unit.Dp,
    onToggleViewMode: (Boolean) -> Unit,
) {
    val motion = MaterialTheme.zenithMotion
    val toggleInteraction = remember { MutableInteractionSource() }
    val toggleCornerRadius by animateDpAsState(
        targetValue = if (isListView) 12.dp else 20.dp,
        animationSpec = motion.fastSpatial(),
        label = "bookmarks_view_toggle_radius",
    )
    val toggleContainerColor by animateColorAsState(
        targetValue =
            if (isListView) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
        animationSpec = motion.fastEffects(),
        label = "bookmarks_view_toggle_container",
    )
    val toggleContentColor by animateColorAsState(
        targetValue =
            if (isListView) {
                MaterialTheme.colorScheme.onSecondaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        animationSpec = motion.fastEffects(),
        label = "bookmarks_view_toggle_content",
    )
    val toggleShape = RoundedCornerShape(toggleCornerRadius)

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalMargin)
                .padding(top = 12.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(Res.string.bookmarks_title),
            style = LocalEmphasizedTypography.current.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Surface(
            onClick = { onToggleViewMode(!isListView) },
            interactionSource = toggleInteraction,
            shape = toggleShape,
            color = toggleContainerColor,
            contentColor = toggleContentColor,
            modifier =
                Modifier
                    .size(40.dp)
                    .zenithPointerHand()
                    .zenithFocusRing(
                        shape = toggleShape,
                        interactionSource = toggleInteraction,
                        focusable = false,
                    ),
        ) {
            Box(contentAlignment = Alignment.Center) {
                AnimatedContent(
                    targetState = isListView,
                    transitionSpec = {
                        (
                            fadeIn(motion.fastEffects()) +
                            scaleIn(initialScale = 0.72f, animationSpec = motion.fastSpatial())
                        )
                            .togetherWith(
                                fadeOut(motion.fastEffects()) +
                                    scaleOut(targetScale = 0.72f, animationSpec = motion.fastSpatial()),
                            )
                    },
                    label = "bookmarks_view_toggle_icon",
                ) { listMode ->
                    Icon(
                        imageVector = if (listMode) Icons.Rounded.GridView else Icons.AutoMirrored.Rounded.FormatListBulleted,
                        contentDescription =
                            if (listMode) {
                                stringResource(Res.string.bookmarks_view_grid)
                            } else {
                                stringResource(Res.string.bookmarks_view_list)
                            },
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun BookmarkTabContent(
    name: String,
    count: Int,
    isSelected: Boolean,
) {
    val motion = MaterialTheme.zenithMotion
    val badgeContainerColor by animateColorAsState(
        targetValue =
            if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
        animationSpec = motion.fastEffects(),
        label = "BookmarkTabBadgeContainerColor",
    )
    val badgeContentColor by animateColorAsState(
        targetValue =
            if (isSelected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        animationSpec = motion.fastEffects(),
        label = "BookmarkTabBadgeContentColor",
    )
    val tabTextStyle =
        if (isSelected) {
            LocalEmphasizedTypography.current.titleSmall
        } else {
            MaterialTheme.typography.titleSmall
        }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.height(22.dp),
    ) {
        Text(
            text = name,
            style = tabTextStyle,
            maxLines = 1,
        )
        if (count > 0) {
            BookmarkTabCountBadge(
                count = count,
                containerColor = badgeContainerColor,
                contentColor = badgeContentColor,
            )
        }
    }
}

@Composable
private fun BookmarkTabCountBadge(
    count: Int,
    containerColor: Color,
    contentColor: Color,
) {
    val motion = MaterialTheme.zenithMotion
    Surface(
        color = containerColor,
        shape = CircleShape,
        modifier =
            Modifier
                .defaultMinSize(minWidth = 20.dp, minHeight = 20.dp)
                .height(20.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 6.dp),
        ) {
            AnimatedContent(
                targetState = count,
                transitionSpec = {
                    (
                        slideInVertically(motion.defaultSpatial()) { it / 2 } +
                            fadeIn(motion.fastEffects())
                    ).togetherWith(
                        slideOutVertically(motion.defaultSpatial()) { -it / 2 } +
                            fadeOut(motion.fastEffects()),
                    ).using(SizeTransform(clip = false))
                },
                label = "BookmarkCountTransition",
            ) { targetCount ->
                val badgeStyle = LocalEmphasizedTypography.current.labelSmall
                Text(
                    text = targetCount.toString(),
                    style = badgeStyle.copy(lineHeight = badgeStyle.fontSize),
                    color = contentColor,
                    maxLines = 1,
                )
            }
        }
    }
}
