package com.ineedmypills.zenith.feature.home.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.ui.components.ZenithPosterDefaults
import com.ineedmypills.zenith.ui.components.ZenithSkeletonBox
import com.ineedmypills.zenith.ui.components.ZenithSkeletonContainer
import com.ineedmypills.zenith.ui.layout.LocalWindowSizeClass
import com.ineedmypills.zenith.ui.layout.LocalZenithWidthSizeClass
import com.ineedmypills.zenith.ui.layout.horizontalMargin
import com.ineedmypills.zenith.ui.layout.isAtLeastExpandedWidth
import com.ineedmypills.zenith.ui.layout.isAtLeastMediumWidth
import com.ineedmypills.zenith.ui.layout.isCompactHeight
import com.ineedmypills.zenith.ui.layout.isMediumWidth
import com.ineedmypills.zenith.ui.layout.zenithBottomContentPadding
import io.github.kmpbits.skeletal.SkeletalScope

@Composable
public fun HomeScreenSkeleton(
    isLowPerf: Boolean,
    modifier: Modifier = Modifier,
) {
    val windowSizeClass = LocalWindowSizeClass.current
    val widthSizeClass = LocalZenithWidthSizeClass.current
    val horizontalMargin = widthSizeClass.horizontalMargin
    val heroHeight =
        heroBannerHeight(isCompactHeight = windowSizeClass.isCompactHeight, widthSizeClass = widthSizeClass)
    val cardWidth =
        when {
            widthSizeClass.isAtLeastExpandedWidth -> 180.dp
            widthSizeClass.isMediumWidth -> 160.dp
            else -> ZenithPosterDefaults.SmallCardWidth
        }
    val bottomPadding = zenithBottomContentPadding().coerceAtLeast(0.dp)
    val rowSpacing = if (widthSizeClass.isAtLeastMediumWidth) 16.dp else 12.dp
    val itemGap = if (widthSizeClass.isAtLeastExpandedWidth) 8.dp else 6.dp

    ZenithSkeletonContainer(
        loading = true,
        isLowPerf = isLowPerf,
        modifier = modifier.fillMaxSize(),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val columnCount = homeGridColumnCount(maxWidth = maxWidth, widthSizeClass = widthSizeClass)

            LazyVerticalGrid(
                columns = GridCells.Fixed(columnCount),
                contentPadding = PaddingValues(bottom = bottomPadding),
                userScrollEnabled = false,
                modifier = Modifier.fillMaxSize(),
            ) {
                item(
                    key = "skeleton_hero",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    HomeSkeletonHeroBanner(
                        heroHeight = heroHeight,
                        horizontalMargin = horizontalMargin,
                    )
                }

                item(
                    key = "skeleton_trending_header",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    HomeSkeletonSectionHeader(
                        titleWidth = 160.dp,
                        iconCount = 2,
                        modifier =
                            Modifier
                                .padding(horizontal = horizontalMargin)
                                .padding(top = 24.dp, bottom = 16.dp),
                    )
                }

                item(
                    key = "skeleton_trending_row",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    HomeSkeletonTrendingRow(
                        horizontalMargin = horizontalMargin,
                        rowSpacing = rowSpacing,
                        cardWidth = cardWidth,
                    )
                }

                item(
                    key = "skeleton_seasonal_header",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    HomeSkeletonSectionHeader(
                        titleWidth = 220.dp,
                        iconCount = 1,
                        modifier =
                            Modifier
                                .padding(horizontal = horizontalMargin)
                                .padding(top = 36.dp, bottom = 16.dp),
                    )
                }

                items(
                    count = columnCount * 2,
                    key = { "skeleton_grid_$it" },
                ) { index ->
                    val col = index % columnCount
                    val startPad = if (col == 0) horizontalMargin else itemGap
                    val endPad = if (col == columnCount - 1) horizontalMargin else itemGap
                    HomeSkeletonGridItem(startPad = startPad, endPad = endPad)
                }
            }
        }
    }
}

@Composable
private fun SkeletalScope.HomeSkeletonHeroBanner(
    heroHeight: Dp,
    horizontalMargin: Dp,
    modifier: Modifier = Modifier,
) {
    val heroShape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(heroHeight)
                .clip(heroShape)
                .background(MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier =
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = horizontalMargin, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ZenithSkeletonBox(
                modifier = Modifier.width(240.dp).height(32.dp),
                shape = MaterialTheme.shapes.small,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ZenithSkeletonBox(
                    modifier = Modifier.width(56.dp).height(24.dp),
                    shape = CircleShape,
                )
                ZenithSkeletonBox(
                    modifier = Modifier.width(72.dp).height(24.dp),
                    shape = CircleShape,
                )
                ZenithSkeletonBox(
                    modifier = Modifier.width(64.dp).height(24.dp),
                    shape = CircleShape,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ZenithSkeletonBox(
                    modifier = Modifier.width(128.dp).height(44.dp),
                    shape = CircleShape,
                )
                ZenithSkeletonBox(
                    modifier = Modifier.width(112.dp).height(44.dp),
                    shape = CircleShape,
                )
            }
        }
    }
}

@Composable
private fun SkeletalScope.HomeSkeletonSectionHeader(
    titleWidth: Dp,
    iconCount: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        ZenithSkeletonBox(
            modifier = Modifier.width(titleWidth).height(28.dp),
            shape = MaterialTheme.shapes.small,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(iconCount) {
                ZenithSkeletonBox(
                    modifier = Modifier.size(32.dp),
                    shape = CircleShape,
                )
            }
        }
    }
}

@Composable
private fun SkeletalScope.HomeSkeletonTrendingCard(
    cardWidth: Dp,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.width(cardWidth)) {
        ZenithSkeletonBox(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(ZenithPosterDefaults.ASPECT_RATIO),
            shape = MaterialTheme.shapes.large,
        )
        Spacer(modifier = Modifier.height(8.dp))
        ZenithSkeletonBox(
            modifier = Modifier.fillMaxWidth(0.85f).height(16.dp),
            shape = MaterialTheme.shapes.extraSmall,
        )
        Spacer(modifier = Modifier.height(4.dp))
        ZenithSkeletonBox(
            modifier = Modifier.fillMaxWidth(0.5f).height(12.dp),
            shape = MaterialTheme.shapes.extraSmall,
        )
    }
}

@Composable
private fun SkeletalScope.HomeSkeletonTrendingRow(
    horizontalMargin: androidx.compose.ui.unit.Dp,
    rowSpacing: androidx.compose.ui.unit.Dp,
    cardWidth: androidx.compose.ui.unit.Dp,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = horizontalMargin),
        horizontalArrangement = Arrangement.spacedBy(rowSpacing),
        userScrollEnabled = false,
    ) {
        items(count = 6, key = { it }) {
            HomeSkeletonTrendingCard(cardWidth = cardWidth)
        }
    }
}

@Composable
private fun SkeletalScope.HomeSkeletonGridItem(
    startPad: Dp,
    endPad: Dp,
) {
    Box(
        modifier = Modifier.padding(start = startPad, end = endPad, top = 6.dp, bottom = 6.dp),
    ) {
        ZenithSkeletonBox(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(ZenithPosterDefaults.ASPECT_RATIO),
            shape = MaterialTheme.shapes.large,
        )
    }
}
