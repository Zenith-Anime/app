package com.ineedmypills.zenith.feature.details.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.ui.components.ZenithPosterDefaults
import com.ineedmypills.zenith.ui.components.ZenithSkeletonBox
import io.github.kmpbits.skeletal.SkeletalScope

internal enum class DetailsInfoSectionMode {
    LOADING,
    ERROR,
    CONTENT,
}

internal enum class EntityScreenDisplayMode {
    LOADING,
    ERROR,
    LOADED,
    EMPTY,
}

@Composable
internal fun SkeletalScope.DetailsSkeletonLoading(
    modifier: Modifier = Modifier,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier.fillMaxWidth().padding(top = 24.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ZenithSkeletonBox(
                modifier = Modifier.width(84.dp).height(32.dp),
                shape = CircleShape,
            )
            ZenithSkeletonBox(
                modifier = Modifier.width(96.dp).height(32.dp),
                shape = CircleShape,
            )
            ZenithSkeletonBox(
                modifier = Modifier.width(72.dp).height(32.dp),
                shape = CircleShape,
            )
        }

        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ZenithSkeletonBox(
                    modifier = Modifier.fillMaxWidth().height(14.dp),
                    shape = MaterialTheme.shapes.extraSmall,
                )
                ZenithSkeletonBox(
                    modifier = Modifier.fillMaxWidth(0.95f).height(14.dp),
                    shape = MaterialTheme.shapes.extraSmall,
                )
                ZenithSkeletonBox(
                    modifier = Modifier.fillMaxWidth(0.88f).height(14.dp),
                    shape = MaterialTheme.shapes.extraSmall,
                )
                ZenithSkeletonBox(
                    modifier = Modifier.fillMaxWidth(0.62f).height(14.dp),
                    shape = MaterialTheme.shapes.extraSmall,
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        ZenithSkeletonBox(
            modifier = Modifier.width(140.dp).height(22.dp),
            shape = MaterialTheme.shapes.small,
        )

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(3) {
                ZenithSkeletonBox(
                    modifier =
                        Modifier
                            .width(110.dp)
                            .aspectRatio(ZenithPosterDefaults.ASPECT_RATIO),
                    shape = MaterialTheme.shapes.large,
                )
            }
        }
    }
}
