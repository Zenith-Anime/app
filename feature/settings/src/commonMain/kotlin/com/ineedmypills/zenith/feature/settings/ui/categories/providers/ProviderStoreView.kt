package com.ineedmypills.zenith.feature.settings.ui.categories.providers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddLink
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.domain.model.ProviderCatalogIndex
import com.ineedmypills.zenith.domain.model.ProviderSandboxState
import com.ineedmypills.zenith.feature.settings.component.SettingsComponent
import com.ineedmypills.zenith.provider.model.ProviderId
import com.ineedmypills.zenith.ui.components.ZenithGlassCard
import com.ineedmypills.zenith.ui.components.ZenithSkeletonBox
import com.ineedmypills.zenith.ui.components.ZenithSkeletonContainer
import com.ineedmypills.zenith.ui.components.ZenithSkeletonTransition
import com.ineedmypills.zenith.ui.layout.LocalZenithWidthSizeClass
import com.ineedmypills.zenith.ui.layout.NavigationSuiteType
import com.ineedmypills.zenith.ui.layout.horizontalMargin
import com.ineedmypills.zenith.ui.layout.rememberNavigationSuiteType
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.providers_install_direct_link
import zenith.core.ui.generated.resources.store_add_repo_button
import zenith.core.ui.generated.resources.store_catalog_empty
import zenith.core.ui.generated.resources.store_catalog_section
import zenith.core.ui.generated.resources.store_repo_card_link_copied
import zenith.core.ui.generated.resources.store_repo_empty_desc
import zenith.core.ui.generated.resources.store_repositories_section
import zenith.core.ui.generated.resources.store_sandbox_unavailable
import zenith.core.ui.generated.resources.store_search_empty

@Composable
public fun ProviderStoreView(
    component: SettingsComponent,
    modifier: Modifier = Modifier,
) {
    val coroutineScope = rememberCoroutineScope()
    val repositories by component.extensionRepoRepository.repositories.collectAsState()
    val installedProviders by component.providerRegistry.providers.collectAsState()
    val sandboxAvailable = component.providerLoader.sandboxState == ProviderSandboxState.AVAILABLE
    val sandboxUnavailableText = stringResource(Res.string.store_sandbox_unavailable)

    var repoStatuses by remember { mutableStateOf<Map<String, RepoStatus>>(emptyMap()) }
    var repoCatalogs by remember { mutableStateOf<Map<String, ProviderCatalogIndex>>(emptyMap()) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedFilter by rememberSaveable { mutableStateOf(StoreFilter.ALL) }

    var showAddRepoDialog by rememberSaveable { mutableStateOf(false) }
    var showDirectInstallDialog by rememberSaveable { mutableStateOf(false) }
    var directInstallError by remember { mutableStateOf<String?>(null) }
    var isDirectInstalling by remember { mutableStateOf(false) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(feedbackMessage) {
        val message = feedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        feedbackMessage = null
    }

    val linkCopiedText = stringResource(Res.string.store_repo_card_link_copied)

    fun loadRepo(url: String) {
        coroutineScope.launch {
            repoStatuses = repoStatuses + (url to RepoStatus.Loading)
            when (val result = component.providerCatalogRepository.fetchCatalog(url)) {
                is arrow.core.Either.Right -> {
                    val index = result.value
                    repoCatalogs = repoCatalogs + (url to index)
                    repoStatuses = repoStatuses + (
                        url to RepoStatus.Ready(
                            pluginCount = index.providers.size,
                            description = index.description,
                            iconUrl = index.icon,
                        )
                    )
                }

                is arrow.core.Either.Left -> {
                    repoCatalogs = repoCatalogs - url
                    val errorMsg = result.value.message
                    repoStatuses = repoStatuses + (url to RepoStatus.Error(message = errorMsg))
                }
            }
        }
    }

    suspend fun installDirect(url: String) {
        when (
            val result = component.providerLoader.installFromUrl(
                downloadUrl = url,
                sha256 = "",
            )
        ) {
            is arrow.core.Either.Right -> {
                isDirectInstalling = false
                showDirectInstallDialog = false
            }

            is arrow.core.Either.Left -> {
                isDirectInstalling = false
                directInstallError = result.value.message
            }
        }
    }

    LaunchedEffect(repositories) {
        val currentUrls = repositories.toSet()
        repoStatuses = repoStatuses.filterKeys { it in currentUrls }
        repoCatalogs = repoCatalogs.filterKeys { it in currentUrls }

        for (repoUrl in repositories) {
            if (repoStatuses[repoUrl] == null) {
                loadRepo(repoUrl)
            }
        }
    }

    val catalogEntries = remember(repoCatalogs) {
        repoCatalogs.values.flatMap { it.providers }.distinctBy { it.id }
    }
    val entryRepoNames = remember(repoCatalogs) {
        val map = mutableMapOf<ProviderId, String>()
        repoCatalogs.forEach { (repoUrl, catalog) ->
            val name = deriveRepoDisplayName(repoUrl, catalog.name)
            catalog.providers.forEach { p ->
                map.putIfAbsent(p.id, name)
            }
        }
        map
    }
    val filteredEntries = remember(catalogEntries, searchQuery, selectedFilter) {
        catalogEntries.filter { entry ->
            val matchesFilter = selectedFilter.matches(entry.capabilities)
            val matchesQuery = searchQuery.isBlank() ||
                entry.name.contains(searchQuery, ignoreCase = true) ||
                (entry.description?.contains(searchQuery, ignoreCase = true) == true) ||
                entry.id.value.contains(searchQuery, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }
    val isLoadingAnyCatalog = repoStatuses.values.any { it is RepoStatus.Loading }
    val widthSizeClass = LocalZenithWidthSizeClass.current
    val isNavRail = rememberNavigationSuiteType() == NavigationSuiteType.NavigationRail

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize()
                .padding(horizontal = widthSizeClass.horizontalMargin)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!sandboxAvailable) {
                ProviderSecurityWarningCard(
                    sandboxAvailable = false,
                )
            }

            // Quick Actions Row
            ProviderStoreQuickActions(
                onAddRepoClick = { showAddRepoDialog = true },
                onDirectInstallClick = {
                    directInstallError = null
                    showDirectInstallDialog = true
                },
            )

            // Repositories Section Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Dns,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(Res.string.store_repositories_section),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }

            // Repositories Cards List
            if (repositories.isEmpty()) {
                StoreEmptyStateCard(
                    message = stringResource(Res.string.store_repo_empty_desc),
                    isBodyLarge = false,
                    contentPadding = 20.dp,
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    repositories.forEach { repoUrl ->
                        val status = repoStatuses[repoUrl] ?: RepoStatus.Loading
                        val catalog = repoCatalogs[repoUrl]
                        val displayName = deriveRepoDisplayName(repoUrl, catalog?.name)
                        ConnectedRepositoryCard(
                            repoUrl = repoUrl,
                            status = status,
                            repoName = displayName,
                            onRefresh = { loadRepo(repoUrl) },
                            onDelete = {
                                coroutineScope.launch {
                                    component.extensionRepoRepository.removeRepository(repoUrl)
                                }
                            },
                            onCopyUrl = {
                                component.copyToClipboard(repoUrl, "Repository URL")
                                feedbackMessage = linkCopiedText
                            },
                        )
                    }
                }
            }

            // Catalog Header & List
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Storefront,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(Res.string.store_catalog_section),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                if (isLoadingAnyCatalog) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                }
            }

            if (catalogEntries.isNotEmpty()) {
                ProviderStoreFilterBar(
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    selectedFilter = selectedFilter,
                    onFilterSelect = { selectedFilter = it },
                )
            }

            val catalogMode =
                when {
                    catalogEntries.isEmpty() && isLoadingAnyCatalog -> 0
                    catalogEntries.isEmpty() -> 1
                    filteredEntries.isEmpty() -> 2
                    else -> 3
                }
            ZenithSkeletonTransition(
                targetState = catalogMode,
                animateSize = true,
                modifier = Modifier.fillMaxWidth(),
                label = "provider_store_catalog_transition",
            ) { mode ->
                when (mode) {
                    0 -> ProviderStoreCatalogSkeleton()

                    1 -> {
                        StoreEmptyStateCard(
                            message = stringResource(Res.string.store_catalog_empty),
                        )
                    }

                    2 -> {
                        StoreEmptyStateCard(
                            message = stringResource(Res.string.store_search_empty),
                        )
                    }

                    else -> {
                        ProviderCatalogInstallSection(
                            entries = filteredEntries.toImmutableList(),
                            installedProviders = installedProviders,
                            entryRepoNames = entryRepoNames.toImmutableMap(),
                            providerLoader = component.providerLoader,
                            onFeedbackMessage = { feedbackMessage = it },
                        )
                    }
                }
            }

            Spacer(
                modifier = Modifier.height(
                    com.ineedmypills.zenith.ui.layout
                        .zenithBottomContentPadding()
                )
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = if (isNavRail) 16.dp else 88.dp),
        )
    }

    if (showAddRepoDialog) {
        AddRepoDialog(
            onDismissRequest = { showAddRepoDialog = false },
            onAdd = { url ->
                showAddRepoDialog = false
                coroutineScope.launch {
                    component.extensionRepoRepository.addRepository(url)
                }
            },
        )
    }

    if (showDirectInstallDialog) {
        DirectZpkInstallDialog(
            onDismissRequest = { showDirectInstallDialog = false },
            isInstalling = isDirectInstalling,
            sandboxAvailable = sandboxAvailable,
            sandboxUnavailableMessage = sandboxUnavailableText,
            errorMessage = directInstallError,
            onInstall = { url ->
                coroutineScope.launch {
                    isDirectInstalling = true
                    directInstallError = null
                    installDirect(url)
                }
            },
        )
    }
}

@Composable
private fun StoreEmptyStateCard(
    message: String,
    isBodyLarge: Boolean = true,
    contentPadding: Dp = 24.dp,
) {
    ZenithGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = message,
                style = if (isBodyLarge) {
                    MaterialTheme.typography.bodyLarge
                } else {
                    MaterialTheme.typography.bodyMedium
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ProviderStoreQuickActions(
    onAddRepoClick: () -> Unit,
    onDirectInstallClick: () -> Unit,
) {
    val contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        if (maxWidth < 360.dp) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onAddRepoClick,
                    contentPadding = contentPadding,
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(Res.string.store_add_repo_button),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = onDirectInstallClick,
                    contentPadding = contentPadding,
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
                ) {
                    Icon(Icons.Outlined.AddLink, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(Res.string.providers_install_direct_link),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onAddRepoClick,
                    contentPadding = contentPadding,
                    modifier = Modifier.weight(1f).fillMaxHeight().minimumInteractiveComponentSize(),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(Res.string.store_add_repo_button),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = onDirectInstallClick,
                    contentPadding = contentPadding,
                    modifier = Modifier.weight(1f).fillMaxHeight().minimumInteractiveComponentSize(),
                ) {
                    Icon(Icons.Outlined.AddLink, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(Res.string.providers_install_direct_link),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProviderStoreCatalogSkeleton(
    modifier: Modifier = Modifier,
) {
    ZenithSkeletonContainer(
        loading = true,
        modifier = modifier.fillMaxWidth(),
    ) {
        ProviderStoreCatalogSkeletonGrid()
    }
}

@Composable
private fun io.github.kmpbits.skeletal.SkeletalScope.ProviderStoreCatalogSkeletonGrid() {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        if (maxWidth >= 600.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(2) { StorePluginSkeletonRow() }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(4) { StorePluginCardSkeleton() }
            }
        }
    }
}

@Composable
private fun io.github.kmpbits.skeletal.SkeletalScope.StorePluginSkeletonRow() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StorePluginCardSkeleton(modifier = Modifier.weight(1f))
        StorePluginCardSkeleton(modifier = Modifier.weight(1f))
    }
}

@Composable
private fun io.github.kmpbits.skeletal.SkeletalScope.StorePluginCardSkeletonHeader() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        ZenithSkeletonBox(
            modifier = Modifier.size(40.dp),
            shape = MaterialTheme.shapes.medium,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ZenithSkeletonBox(
                modifier = Modifier.fillMaxWidth(0.6f).height(18.dp),
                shape = MaterialTheme.shapes.extraSmall,
            )
            ZenithSkeletonBox(
                modifier = Modifier.fillMaxWidth(0.4f).height(14.dp),
                shape = MaterialTheme.shapes.extraSmall,
            )
        }
    }
}

@Composable
private fun io.github.kmpbits.skeletal.SkeletalScope.StorePluginCardSkeleton(
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            StorePluginCardSkeletonHeader()
            ZenithSkeletonBox(
                modifier = Modifier.fillMaxWidth(0.9f).height(14.dp),
                shape = MaterialTheme.shapes.extraSmall,
            )
            StorePluginCardSkeletonFooter()
        }
    }
}

@Composable
private fun io.github.kmpbits.skeletal.SkeletalScope.StorePluginCardSkeletonFooter() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ZenithSkeletonBox(
                modifier = Modifier.width(60.dp).height(22.dp),
                shape = CircleShape,
            )
            ZenithSkeletonBox(
                modifier = Modifier.width(52.dp).height(22.dp),
                shape = CircleShape,
            )
        }
        ZenithSkeletonBox(
            modifier = Modifier.width(88.dp).height(36.dp),
            shape = CircleShape,
        )
    }
}
