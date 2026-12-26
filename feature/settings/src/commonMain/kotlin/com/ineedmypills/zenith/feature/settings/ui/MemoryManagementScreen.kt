package com.ineedmypills.zenith.feature.settings.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.ineedmypills.zenith.domain.model.StorageAnimeItem
import com.ineedmypills.zenith.feature.settings.component.MemoryManagementComponent
import com.ineedmypills.zenith.feature.settings.store.MemoryManagementStore
import com.ineedmypills.zenith.ui.components.ZenithScaffold
import com.ineedmypills.zenith.ui.components.ZenithSkeletonBox
import com.ineedmypills.zenith.ui.components.ZenithSkeletonContainer
import com.ineedmypills.zenith.ui.components.ZenithSkeletonTransition
import com.ineedmypills.zenith.ui.layout.LocalZenithWidthSizeClass
import com.ineedmypills.zenith.ui.layout.horizontalMargin
import com.ineedmypills.zenith.ui.theme.zenithMotion
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.action_undo
import zenith.core.ui.generated.resources.delete_button
import zenith.core.ui.generated.resources.memory_downloaded_content_format
import zenith.core.ui.generated.resources.memory_item_removed_format
import zenith.core.ui.generated.resources.memory_management_title
import zenith.core.ui.generated.resources.memory_no_downloads
import zenith.core.ui.generated.resources.memory_quick_actions

@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun MemoryManagementScreen(
    component: MemoryManagementComponent,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by component.models.subscribeAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val widthSizeClass = LocalZenithWidthSizeClass.current
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    var pendingDeleteIds by rememberSaveable(
        stateSaver = listSaver(
            save = { it.toList() },
            restore = { it.toSet() },
        ),
    ) { mutableStateOf(emptySet<Int>()) }
    val latestPendingDeleteIds by rememberUpdatedState(pendingDeleteIds)
    val undoLabel = stringResource(Res.string.action_undo)

    LaunchedEffect(state.error) {
        state.error?.let { errorMessage ->
            snackbarHostState.showSnackbar(errorMessage)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            latestPendingDeleteIds.forEach { animeId ->
                component.onIntent(MemoryManagementStore.Intent.DeleteAnime(animeId))
            }
        }
    }

    val flushAndBack: () -> Unit = {
        pendingDeleteIds.forEach { animeId ->
            component.onIntent(MemoryManagementStore.Intent.DeleteAnime(animeId))
        }
        pendingDeleteIds = emptySet()
        onBack()
    }

    val visibleDownloadedAnimes =
        remember(state.downloadedAnimes, pendingDeleteIds) {
            state.downloadedAnimes.filter { it.id !in pendingDeleteIds }
        }

    ZenithScaffold(
        modifier = modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            SettingsHeader(
                title = stringResource(Res.string.memory_management_title),
                onBack = flushAndBack,
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(top = innerPadding.calculateTopPadding()),
            contentAlignment = Alignment.TopCenter,
        ) {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp),
            )
            ZenithSkeletonTransition(
                targetState = state.isLoading && state.stats == null,
                modifier = Modifier.fillMaxSize(),
                label = "memory_management_transition",
            ) { isInitialLoading ->
                if (isInitialLoading) {
                    MemoryManagementSkeleton(horizontalMargin = widthSizeClass.horizontalMargin)
                } else {
                    MemoryManagementLoadedList(
                        state = state,
                        visibleDownloadedAnimes = visibleDownloadedAnimes.toImmutableList(),
                        horizontalMargin = widthSizeClass.horizontalMargin,
                        onClearCoilCache = { component.onIntent(MemoryManagementStore.Intent.ClearCoilCache) },
                        onClearMetadataCache = { component.onIntent(MemoryManagementStore.Intent.ClearMetadataCache) },
                        onSwipeDismiss = { item, removedMessage ->
                            pendingDeleteIds = pendingDeleteIds + item.id
                            coroutineScope.launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                val result =
                                    snackbarHostState.showSnackbar(
                                        message = removedMessage,
                                        actionLabel = undoLabel,
                                        duration = SnackbarDuration.Short,
                                    )
                                if (result == SnackbarResult.ActionPerformed) {
                                    pendingDeleteIds = pendingDeleteIds - item.id
                                } else if (item.id in pendingDeleteIds) {
                                    pendingDeleteIds = pendingDeleteIds - item.id
                                    component.onIntent(MemoryManagementStore.Intent.DeleteAnime(item.id))
                                }
                            }
                        },
                        onDeleteAnime = { id -> component.onIntent(MemoryManagementStore.Intent.DeleteAnime(id)) },
                        onDeleteVoiceover = { animeId, voiceoverName, quality ->
                            component.onIntent(
                                MemoryManagementStore.Intent.DeleteVoiceover(
                                    animeId = animeId,
                                    voiceoverName = voiceoverName,
                                    quality = quality,
                                ),
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun MemoryManagementLoadedList(
    state: MemoryManagementStore.State,
    visibleDownloadedAnimes: ImmutableList<StorageAnimeItem>,
    horizontalMargin: Dp,
    onClearCoilCache: () -> Unit,
    onClearMetadataCache: () -> Unit,
    onSwipeDismiss: (StorageAnimeItem, String) -> Unit,
    onDeleteAnime: (Int) -> Unit,
    onDeleteVoiceover: (Int, String, String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 840.dp),
        contentPadding = PaddingValues(horizontal = horizontalMargin, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        state.stats?.let { stats ->
            item(key = "storage_visualizer") {
                StorageVisualizer(
                    videoBytes = stats.videoBytes,
                    cacheBytes = stats.coilCacheBytes,
                    freeBytes = stats.freeBytes,
                    totalBytes = stats.totalBytes,
                )
            }
        }
        item(key = "quick_actions") {
            Text(
                text = stringResource(Res.string.memory_quick_actions),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
            MemoryQuickActionsSection(
                coilCacheBytes = state.stats?.coilCacheBytes ?: 0L,
                onClearCoilCache = onClearCoilCache,
                onClearMetadataCache = onClearMetadataCache,
            )
        }
        item(key = "downloads_header") {
            Text(
                text = stringResource(Res.string.memory_downloaded_content_format, visibleDownloadedAnimes.size),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
        }
        if (visibleDownloadedAnimes.isEmpty()) {
            item(key = "no_downloads") { EmptyDownloadsPlaceholder() }
        } else {
            items(visibleDownloadedAnimes, key = { it.id }) { item ->
                val removedMessage =
                    stringResource(
                        Res.string.memory_item_removed_format,
                        item.russian ?: item.name,
                    )
                SwipeableDownloadedAnimeItem(
                    item = item,
                    onSwipeDismiss = { onSwipeDismiss(item, removedMessage) },
                    onDeleteAnime = onDeleteAnime,
                    onDeleteVoiceover = onDeleteVoiceover,
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
private fun MemoryManagementSkeleton(
    horizontalMargin: Dp,
    modifier: Modifier = Modifier,
) {
    ZenithSkeletonContainer(
        loading = true,
        modifier = modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 840.dp),
            contentPadding = PaddingValues(horizontal = horizontalMargin, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            userScrollEnabled = false,
        ) {
            item(key = "skeleton_storage_visualizer") { SkeletonStorageVisualizerItem() }
            item(key = "skeleton_quick_actions") { SkeletonQuickActionsItem() }
            item(key = "skeleton_downloads_header") {
                ZenithSkeletonBox(
                    modifier = Modifier.width(160.dp).height(14.dp),
                    shape = MaterialTheme.shapes.extraSmall,
                )
            }
            items(count = 2, key = { "skeleton_download_$it" }) {
                ZenithSkeletonBox(
                    modifier = Modifier.fillMaxWidth().height(88.dp),
                    shape = MaterialTheme.shapes.large,
                )
            }
        }
    }
}

@Composable
private fun io.github.kmpbits.skeletal.SkeletalScope.SkeletonStorageVisualizerItem() {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ZenithSkeletonBox(
                modifier = Modifier.width(160.dp).height(20.dp),
                shape = MaterialTheme.shapes.extraSmall,
            )
            ZenithSkeletonBox(
                modifier = Modifier.fillMaxWidth().height(16.dp),
                shape = CircleShape,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(3) {
                    ZenithSkeletonBox(
                        modifier = Modifier.width(76.dp).height(20.dp),
                        shape = CircleShape,
                    )
                }
            }
        }
    }
}

@Composable
private fun io.github.kmpbits.skeletal.SkeletalScope.SkeletonQuickActionsItem() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ZenithSkeletonBox(
            modifier = Modifier.width(120.dp).height(14.dp),
            shape = MaterialTheme.shapes.extraSmall,
        )
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                repeat(2) { SkeletonQuickActionRow() }
            }
        }
    }
}

@Composable
private fun io.github.kmpbits.skeletal.SkeletalScope.SkeletonQuickActionRow() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ZenithSkeletonBox(
            modifier = Modifier.size(36.dp),
            shape = CircleShape,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ZenithSkeletonBox(
                modifier = Modifier.fillMaxWidth(0.55f).height(16.dp),
                shape = MaterialTheme.shapes.extraSmall,
            )
            ZenithSkeletonBox(
                modifier = Modifier.fillMaxWidth(0.35f).height(12.dp),
                shape = MaterialTheme.shapes.extraSmall,
            )
        }
    }
}

@Composable
private fun EmptyDownloadsPlaceholder(modifier: Modifier = Modifier) {
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(vertical = 32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(Res.string.memory_no_downloads),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SwipeableDownloadedAnimeItem(
    item: StorageAnimeItem,
    onSwipeDismiss: () -> Unit,
    onDeleteAnime: (Int) -> Unit,
    onDeleteVoiceover: (animeId: Int, voiceoverName: String, quality: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dismissState = rememberSwipeToDismissBoxState()
    val currentOnSwipeDismiss by rememberUpdatedState(onSwipeDismiss)

    LaunchedEffect(dismissState.currentValue) {
        if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart ||
            dismissState.currentValue == SwipeToDismissBoxValue.StartToEnd
        ) {
            currentOnSwipeDismiss()
        }
    }

    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier,
        backgroundContent = {
            val isSwiping = dismissState.targetValue != SwipeToDismissBoxValue.Settled
            val bgColor by animateColorAsState(
                targetValue =
                    if (isSwiping) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                animationSpec = MaterialTheme.zenithMotion.fastEffects(),
                label = "swipe_delete_bg",
            )
            val iconAlignment =
                if (dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd) {
                    Alignment.CenterStart
                } else {
                    Alignment.CenterEnd
                }
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .clip(MaterialTheme.shapes.medium)
                        .background(bgColor)
                        .padding(horizontal = 20.dp),
                contentAlignment = iconAlignment,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = stringResource(Res.string.delete_button),
                    tint =
                        if (isSwiping) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                )
            }
        },
    ) {
        DownloadedAnimeCard(
            item = item,
            onDeleteAnime = onDeleteAnime,
            onDeleteVoiceover = onDeleteVoiceover,
        )
    }
}
