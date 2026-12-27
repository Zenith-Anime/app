package com.ineedmypills.zenith.feature.settings.ui.categories.providers

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import arrow.core.Either
import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.domain.model.ProviderCatalogEntry
import com.ineedmypills.zenith.domain.model.ProviderSandboxState
import com.ineedmypills.zenith.domain.repository.ProviderLoader
import com.ineedmypills.zenith.provider.ZenithProvider
import com.ineedmypills.zenith.provider.model.ProviderId
import com.ineedmypills.zenith.ui.theme.zenithShapes
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.store_batch_install_error
import zenith.core.ui.generated.resources.store_batch_install_success
import zenith.core.ui.generated.resources.store_install_all
import zenith.core.ui.generated.resources.store_install_item_error
import zenith.core.ui.generated.resources.store_install_item_success
import zenith.core.ui.generated.resources.store_sandbox_unavailable
import zenith.core.ui.generated.resources.store_selected_count
import zenith.core.ui.generated.resources.store_uninstall_error
import zenith.core.ui.generated.resources.store_uninstall_success
import zenith.core.ui.generated.resources.store_unsupported_platform_artifact

private val logger = Logger.withTag("ProviderStore")

@Composable
internal fun ProviderCatalogInstallSection(
    entries: ImmutableList<ProviderCatalogEntry>,
    installedProviders: ImmutableList<ZenithProvider>,
    entryRepoNames: ImmutableMap<ProviderId, String>,
    providerLoader: ProviderLoader,
    onFeedbackMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val coroutineScope = rememberCoroutineScope()
    var selectedIds by rememberSaveable(
        stateSaver = listSaver(
            save = { set -> set.map { it.value } },
            restore = { list -> list.map(::ProviderId).toSet() },
        ),
    ) { mutableStateOf<Set<ProviderId>>(emptySet()) }
    var detailEntry by remember { mutableStateOf<ProviderCatalogEntry?>(null) }
    val installingIds by providerLoader.installingIds.collectAsState()
    val batchSuccessText = stringResource(Res.string.store_batch_install_success)
    val batchErrorText = stringResource(Res.string.store_batch_install_error)
    val unsupportedPlatformText = stringResource(Res.string.store_unsupported_platform_artifact)
    val sandboxUnavailableText = stringResource(Res.string.store_sandbox_unavailable)
    val sandboxAvailable = providerLoader.sandboxState == ProviderSandboxState.AVAILABLE

    fun performInstall(
        entry: ProviderCatalogEntry,
        successMessage: String,
        errorMessagePrefix: String,
    ) {
        val artifact = entry.artifactFor(providerLoader.platform)
        if (artifact == null) {
            onFeedbackMessage(unsupportedPlatformText)
            return
        }
        if (installingIds.contains(entry.id)) {
            return
        }
        logger.i { "Starting provider installation from ${artifact.url}" }
        providerLoader.launchInstall(
            downloadUrl = artifact.url,
            sha256 = artifact.sha256,
            providerId = entry.id,
        ) { result ->
            when (result) {
                is Either.Right -> logger.i {
                    "Successfully installed provider package ${result.value.manifest.name} (${result.value.manifest.id.value})"
                }

                is Either.Left -> logger.e(result.value.cause) {
                    "Failed to install provider package from ${artifact.url}: ${result.value.message}"
                }
            }
            onFeedbackMessage(
                when (result) {
                    is Either.Right -> successMessage
                    is Either.Left -> "$errorMessagePrefix${result.value.message}"
                },
            )
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ProviderSelectionBar(
            visible = selectedIds.isNotEmpty(),
            selectedCount = selectedIds.size,
            isInstalling = selectedIds.any { installingIds.contains(it) },
            sandboxAvailable = sandboxAvailable,
            onInstallClick = {
                val selectedEntries = entries.filter { selectedIds.contains(it.id) }
                val unsupportedCount = selectedEntries.count {
                    it.artifactFor(providerLoader.platform) == null
                }
                repeat(unsupportedCount) {
                    onFeedbackMessage(unsupportedPlatformText)
                }
                val eligible = selectedEntries.filterNot { installingIds.contains(it.id) }
                selectedIds = emptySet()
                eligible.forEach { entry ->
                    entry.artifactFor(providerLoader.platform)?.let { artifact ->
                        logger.i { "Starting batch provider installation from ${artifact.url}" }
                        providerLoader.launchInstall(
                            downloadUrl = artifact.url,
                            sha256 = artifact.sha256,
                            providerId = entry.id,
                        ) { result ->
                            when (result) {
                                is Either.Right -> logger.i {
                                    "Successfully installed provider package ${result.value.manifest.name} (${result.value.manifest.id.value})"
                                }

                                is Either.Left -> logger.e(result.value.cause) {
                                    "Failed to install provider package from ${artifact.url}: ${result.value.message}"
                                }
                            }
                            onFeedbackMessage(
                                when (result) {
                                    is Either.Right -> batchSuccessText
                                    is Either.Left -> "$batchErrorText: ${result.value.message}"
                                },
                            )
                        }
                    }
                }
            },
        )

        ProviderCatalogGrid(
            entries = entries,
            installedProviders = installedProviders,
            installingIds = installingIds.toImmutableSet(),
            selectedIds = selectedIds.toImmutableSet(),
            entryRepoNames = entryRepoNames,
            providerLoader = providerLoader,
            sandboxAvailable = sandboxAvailable,
            sandboxUnavailableText = sandboxUnavailableText,
            onCardClick = { detailEntry = it },
            onToggleSelect = { id, checked ->
                selectedIds = if (checked) selectedIds + id else selectedIds - id
            },
            onInstall = { entry, successText, errorText ->
                performInstall(entry, successText, errorText)
            },
        )
    }

    detailEntry?.let { selectedDetail ->
        val isInstalled = installedProviders.any { it.manifest.id == selectedDetail.id }
        val isItemInstalling = installingIds.contains(selectedDetail.id)
        val artifact = selectedDetail.artifactFor(providerLoader.platform)
        val localIcon = installedProviders.firstOrNull { it.manifest.id == selectedDetail.id }?.manifest?.icon
        val successText = stringResource(Res.string.store_install_item_success, selectedDetail.name)
        val errorText = stringResource(Res.string.store_install_item_error, "")
        val uninstallSuccessText = stringResource(Res.string.store_uninstall_success)
        val uninstallErrorText = stringResource(Res.string.store_uninstall_error, "")

        ProviderStoreDetailModal(
            entry = selectedDetail,
            isInstalled = isInstalled,
            isInstalling = isItemInstalling,
            isPlatformSupported = artifact != null,
            isSandboxAvailable = sandboxAvailable,
            sandboxUnavailableMessage = sandboxUnavailableText,
            repoName = entryRepoNames[selectedDetail.id],
            localIcon = localIcon,
            onDismissRequest = { detailEntry = null },
            onInstall = {
                performInstall(selectedDetail, successText, errorText)
            },
            onUninstall = {
                coroutineScope.launch {
                    when (val result = providerLoader.uninstall(selectedDetail.id)) {
                        is Either.Right -> {
                            onFeedbackMessage(uninstallSuccessText)
                            detailEntry = null
                        }

                        is Either.Left -> onFeedbackMessage("$uninstallErrorText${result.value.message}")
                    }
                }
            },
        )
    }
}

@Composable
private fun ProviderCatalogGrid(
    entries: ImmutableList<ProviderCatalogEntry>,
    installedProviders: ImmutableList<ZenithProvider>,
    installingIds: ImmutableSet<ProviderId>,
    selectedIds: ImmutableSet<ProviderId>,
    entryRepoNames: ImmutableMap<ProviderId, String>,
    providerLoader: ProviderLoader,
    sandboxAvailable: Boolean,
    sandboxUnavailableText: String,
    onCardClick: (ProviderCatalogEntry) -> Unit,
    onToggleSelect: (ProviderId, Boolean) -> Unit,
    onInstall: (ProviderCatalogEntry, String, String) -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 600.dp) 2 else 1
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            entries.chunked(columns).forEach { rowEntries ->
                ProviderCatalogRow(
                    rowEntries = rowEntries.toImmutableList(),
                    columns = columns,
                    installedProviders = installedProviders,
                    installingIds = installingIds,
                    selectedIds = selectedIds,
                    entryRepoNames = entryRepoNames,
                    providerLoader = providerLoader,
                    sandboxAvailable = sandboxAvailable,
                    sandboxUnavailableText = sandboxUnavailableText,
                    onCardClick = onCardClick,
                    onToggleSelect = onToggleSelect,
                    onInstall = onInstall,
                )
            }
        }
    }
}

@Composable
private fun ProviderCatalogRow(
    rowEntries: ImmutableList<ProviderCatalogEntry>,
    columns: Int,
    installedProviders: ImmutableList<ZenithProvider>,
    installingIds: ImmutableSet<ProviderId>,
    selectedIds: ImmutableSet<ProviderId>,
    entryRepoNames: ImmutableMap<ProviderId, String>,
    providerLoader: ProviderLoader,
    sandboxAvailable: Boolean,
    sandboxUnavailableText: String,
    onCardClick: (ProviderCatalogEntry) -> Unit,
    onToggleSelect: (ProviderId, Boolean) -> Unit,
    onInstall: (ProviderCatalogEntry, String, String) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        rowEntries.forEach { entry ->
            val isInstalled = installedProviders.any { it.manifest.id == entry.id }
            val isSelected = selectedIds.contains(entry.id)
            val isItemInstalling = installingIds.contains(entry.id)
            val artifact = entry.artifactFor(providerLoader.platform)
            val localIcon = installedProviders.firstOrNull { it.manifest.id == entry.id }?.manifest?.icon
            val successText = stringResource(Res.string.store_install_item_success, entry.name)
            val errorText = stringResource(Res.string.store_install_item_error, "")

            StorePluginCard(
                entry = entry,
                isInstalled = isInstalled,
                isSelected = isSelected,
                isInstalling = isItemInstalling,
                isPlatformSupported = artifact != null,
                isSandboxAvailable = sandboxAvailable,
                sandboxUnavailableMessage = sandboxUnavailableText,
                repoName = entryRepoNames[entry.id],
                localIcon = localIcon,
                onClick = { onCardClick(entry) },
                onToggleSelect = { checked -> onToggleSelect(entry.id, checked) },
                onInstall = { onInstall(entry, successText, errorText) },
                modifier = Modifier.weight(1f),
            )
        }
        if (rowEntries.size < columns) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun ProviderSelectionBar(
    visible: Boolean,
    selectedCount: Int,
    isInstalling: Boolean,
    sandboxAvailable: Boolean,
    onInstallClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
    ) {
        Surface(
            shape = MaterialTheme.zenithShapes.largeIncreased,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            ProviderSelectionBarContent(
                selectedCount = selectedCount,
                isInstalling = isInstalling,
                sandboxAvailable = sandboxAvailable,
                onInstallClick = onInstallClick,
            )
        }
    }
}

@Composable
private fun ProviderSelectionBarContent(
    selectedCount: Int,
    isInstalling: Boolean,
    sandboxAvailable: Boolean,
    onInstallClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(Res.string.store_selected_count, selectedCount),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Button(
            onClick = onInstallClick,
            enabled = !isInstalling && sandboxAvailable,
        ) {
            if (isInstalling) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            } else {
                Text(stringResource(Res.string.store_install_all))
            }
        }
    }
}
