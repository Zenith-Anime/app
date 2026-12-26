package com.ineedmypills.zenith.feature.search.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.ui.components.ZenithPosterDefaults
import com.ineedmypills.zenith.ui.components.ZenithSkeletonBox
import com.ineedmypills.zenith.ui.components.ZenithSkeletonContainer
import com.ineedmypills.zenith.ui.theme.LocalIsLowPerf
import com.ineedmypills.zenith.ui.theme.zenithShapes
import io.github.kmpbits.skeletal.SkeletalScope

@Composable
internal fun SearchSkeletonLoading(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    minColumnSize: Dp = 340.dp,
    isLowPerf: Boolean = LocalIsLowPerf.current,
) {
    ZenithSkeletonContainer(
        loading = true,
        isLowPerf = isLowPerf,
        modifier = modifier.fillMaxSize(),
    ) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = minColumnSize),
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            userScrollEnabled = false,
            modifier = Modifier.fillMaxSize(),
        ) {
            items(count = 12, key = { it }) {
                SearchSkeletonCard()
            }
        }
    }
}

@Composable
private fun SkeletalScope.SearchSkeletonCard(
    modifier: Modifier = Modifier,
) {
    OutlinedCard(
        shape = MaterialTheme.zenithShapes.largeIncreased,
        colors =
            CardDefaults.outlinedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ZenithSkeletonBox(
                modifier =
                    Modifier.size(
                        width = ZenithPosterDefaults.SearchThumbnailWidth,
                        height = ZenithPosterDefaults.SearchThumbnailHeight,
                    ),
                shape = MaterialTheme.shapes.small,
            )
            SearchSkeletonCardTextColumn(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun SkeletalScope.SearchSkeletonCardTextColumn(
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ZenithSkeletonBox(
            modifier = Modifier.fillMaxWidth(0.82f).height(20.dp),
            shape = MaterialTheme.shapes.extraSmall,
        )
        ZenithSkeletonBox(
            modifier = Modifier.fillMaxWidth(0.55f).height(14.dp),
            shape = MaterialTheme.shapes.extraSmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ZenithSkeletonBox(
                modifier = Modifier.width(64.dp).height(22.dp),
                shape = CircleShape,
            )
            ZenithSkeletonBox(
                modifier = Modifier.width(48.dp).height(22.dp),
                shape = CircleShape,
            )
        }
    }
}
