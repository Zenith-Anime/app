package com.ineedmypills.zenith.feature.settings.ui.categories

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.feature.settings.component.SettingsComponent
import com.ineedmypills.zenith.feature.settings.store.SettingsStore
import com.ineedmypills.zenith.feature.settings.ui.SettingsCategoryTitle
import com.ineedmypills.zenith.feature.settings.ui.SettingsGroupCard
import com.ineedmypills.zenith.feature.settings.ui.SettingsGroupDivider
import com.ineedmypills.zenith.feature.settings.ui.SettingsHeader
import com.ineedmypills.zenith.ui.components.ExpressiveLeadingAvatar
import com.ineedmypills.zenith.ui.components.ZenithScaffold
import com.ineedmypills.zenith.ui.components.zenithPointerHand
import com.ineedmypills.zenith.ui.layout.LocalZenithWidthSizeClass
import com.ineedmypills.zenith.ui.layout.NavigationSuiteType
import com.ineedmypills.zenith.ui.layout.horizontalMargin
import com.ineedmypills.zenith.ui.layout.rememberNavigationSuiteType
import com.ineedmypills.zenith.ui.theme.zenithMotion
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.account_cloud_sync_title
import zenith.core.ui.generated.resources.account_connect_google
import zenith.core.ui.generated.resources.account_google_account_default
import zenith.core.ui.generated.resources.account_google_backup_title
import zenith.core.ui.generated.resources.account_google_connected_format
import zenith.core.ui.generated.resources.account_google_sync_desc
import zenith.core.ui.generated.resources.account_import_bookmarks_desc
import zenith.core.ui.generated.resources.account_logout_google
import zenith.core.ui.generated.resources.account_memory_management_desc
import zenith.core.ui.generated.resources.account_memory_management_title
import zenith.core.ui.generated.resources.account_offline_mode_desc
import zenith.core.ui.generated.resources.account_offline_mode_title
import zenith.core.ui.generated.resources.account_provider_backup_warning
import zenith.core.ui.generated.resources.account_restore_settings
import zenith.core.ui.generated.resources.account_storage_import_title
import zenith.core.ui.generated.resources.bookmark_import_title
import zenith.core.ui.generated.resources.settings_section_account_title
import zenith.core.ui.generated.resources.sync_now

@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun AccountCategory(
    component: SettingsComponent,
    onNavigateToBookmarkImport: () -> Unit,
    onNavigateToMemoryManagement: () -> Unit,
    onBack: () -> Unit,
    state: SettingsStore.State,
    modifier: Modifier = Modifier,
    onIntent: (SettingsStore.Intent) -> Unit = component::onIntent,
) {
    val googleDriveManager = component.googleDriveManager
    val playerSettingsManager = component.playerSettingsManager
    val isOffline by playerSettingsManager.isOfflineMode.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val widthSizeClass = LocalZenithWidthSizeClass.current
    val isNavRail = rememberNavigationSuiteType() == NavigationSuiteType.NavigationRail
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val bottomSpacerHeight by animateDpAsState(
        targetValue = com.ineedmypills.zenith.ui.layout
            .zenithBottomContentPadding(),
        animationSpec = MaterialTheme.zenithMotion.defaultSpatial(),
        label = "account_bottom_spacer",
    )

    LaunchedEffect(component) {
        component.labels.collect { label ->
            when (label) {
                is SettingsStore.Label.ShowMessage -> snackbarHostState.showSnackbar(label.message)
            }
        }
    }

    ZenithScaffold(
        modifier = modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            SettingsHeader(
                title = stringResource(Res.string.settings_section_account_title),
                onBack = onBack,
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .widthIn(max = 840.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = widthSizeClass.horizontalMargin),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Spacer(modifier = Modifier.height(padding.calculateTopPadding() + 8.dp))

                AccountCloudSyncSection(
                    state = state,
                    onSyncNow = { onIntent(SettingsStore.Intent.SyncNow) },
                    onRestoreSettings = { onIntent(SettingsStore.Intent.RestoreSettingsFromDrive) },
                    onLogoutGoogle = { onIntent(SettingsStore.Intent.LogoutGoogle) },
                    onConnectGoogle = {
                        googleDriveManager.getAuthorizationRequestUrl()
                    },
                    onDisableOfflineMode = { playerSettingsManager.setOfflineMode(false) },
                )

                AccountStorageImportSection(
                    isOffline = isOffline,
                    onOfflineModeChange = { playerSettingsManager.setOfflineMode(it) },
                    onNavigateToMemoryManagement = onNavigateToMemoryManagement,
                    onNavigateToBookmarkImport = onNavigateToBookmarkImport,
                )

                Spacer(modifier = Modifier.height(bottomSpacerHeight + padding.calculateBottomPadding()))
            }
            SnackbarHost(
                hostState = snackbarHostState,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = if (isNavRail) 16.dp else 88.dp),
            )
        }
    }
}

@Composable
private fun AccountCloudSyncSection(
    state: SettingsStore.State,
    onSyncNow: () -> Unit,
    onRestoreSettings: () -> Unit,
    onLogoutGoogle: () -> Unit,
    onConnectGoogle: () -> String?,
    onDisableOfflineMode: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val deviceCapabilities = com.ineedmypills.zenith.ui.compatibility.LocalDeviceCapabilities.current
    val driveAvailability = remember(deviceCapabilities) {
        com.ineedmypills.zenith.domain.model.OptionCompatibilityValidator.evaluate(
            optionId = com.ineedmypills.zenith.domain.model.AppOptionId.GOOGLE_DRIVE_SYNC,
            capabilities = deviceCapabilities,
            providers = com.ineedmypills.zenith.domain.model.ProviderAvailability.NONE,
            input = com.ineedmypills.zenith.domain.model
                .OptionCompatibilityInput(),
        )
    }
    val driveEnabled = driveAvailability is com.ineedmypills.zenith.domain.model.OptionAvailability.Available

    Column(modifier = modifier) {
        SettingsCategoryTitle(
            text = stringResource(Res.string.account_cloud_sync_title),
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = MaterialTheme.zenithMotion.defaultSpatial()),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                AccountCloudSyncHeader(
                    isGoogleLoggedIn = state.isGoogleLoggedIn,
                    googleName = state.googleName,
                )

                if (driveAvailability is com.ineedmypills.zenith.domain.model.OptionAvailability.Blocked) {
                    com.ineedmypills.zenith.ui.compatibility.OptionBlockNotice(
                        availability = driveAvailability,
                        onResolve = { res ->
                            if (res is com.ineedmypills.zenith.domain.model.OptionResolution.DisableOfflineMode) {
                                onDisableOfflineMode()
                            }
                        },
                        modifier = Modifier.padding(top = 8.dp),
                        testTag = "notice_google_drive_offline",
                    )
                }

                AccountCloudSyncActions(
                    isGoogleLoggedIn = state.isGoogleLoggedIn,
                    driveEnabled = driveEnabled,
                    onSyncNow = onSyncNow,
                    onRestoreSettings = onRestoreSettings,
                    onLogoutGoogle = onLogoutGoogle,
                    onConnectGoogle = onConnectGoogle,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun AccountCloudSyncHeader(
    isGoogleLoggedIn: Boolean,
    googleName: String?,
) {
    ListItem(
        leadingContent = {
            ExpressiveLeadingAvatar(
                imageVector = Icons.Outlined.CloudDownload,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text =
                        if (isGoogleLoggedIn) {
                            stringResource(
                                Res.string.account_google_connected_format,
                                googleName
                                    ?: stringResource(Res.string.account_google_account_default),
                            )
                        } else {
                            stringResource(Res.string.account_google_sync_desc)
                        },
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = stringResource(Res.string.account_provider_backup_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        content = {
            Text(stringResource(Res.string.account_google_backup_title))
        },
    )
}

@Composable
private fun AccountCloudSyncActions(
    isGoogleLoggedIn: Boolean,
    driveEnabled: Boolean,
    onSyncNow: () -> Unit,
    onRestoreSettings: () -> Unit,
    onLogoutGoogle: () -> Unit,
    onConnectGoogle: () -> String?,
    modifier: Modifier = Modifier,
) {
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (isGoogleLoggedIn) {
            Button(
                onClick = onSyncNow,
                enabled = driveEnabled,
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).zenithPointerHand(enabled = driveEnabled),
                shape = CircleShape,
            ) {
                Text(stringResource(Res.string.sync_now))
            }
            FilledTonalButton(
                onClick = onRestoreSettings,
                enabled = driveEnabled,
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).zenithPointerHand(enabled = driveEnabled),
                shape = CircleShape,
            ) {
                Text(stringResource(Res.string.account_restore_settings))
            }
            OutlinedButton(
                onClick = onLogoutGoogle,
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).zenithPointerHand(),
                shape = CircleShape,
                colors =
                    ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
            ) {
                Text(stringResource(Res.string.account_logout_google))
            }
        } else {
            Button(
                onClick = {
                    val authUrl = onConnectGoogle()
                    if (!authUrl.isNullOrBlank()) {
                        uriHandler.openUri(authUrl)
                    }
                },
                enabled = driveEnabled,
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).zenithPointerHand(enabled = driveEnabled),
                shape = CircleShape,
            ) {
                Text(stringResource(Res.string.account_connect_google))
            }
        }
    }
}

@Composable
private fun AccountStorageImportSection(
    isOffline: Boolean,
    onOfflineModeChange: (Boolean) -> Unit,
    onNavigateToMemoryManagement: () -> Unit,
    onNavigateToBookmarkImport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        SettingsCategoryTitle(
            text = stringResource(Res.string.account_storage_import_title),
        )
        SettingsGroupCard {
            ListItem(
                modifier =
                    Modifier
                        .zenithPointerHand()
                        .toggleable(
                            value = isOffline,
                            role = Role.Switch,
                            onValueChange = onOfflineModeChange,
                        ),
                leadingContent = {
                    ExpressiveLeadingAvatar(
                        imageVector = Icons.Outlined.CloudOff,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                },
                trailingContent = {
                    Switch(
                        checked = isOffline,
                        onCheckedChange = null,
                    )
                },
                supportingContent = {
                    Text(
                        text = stringResource(Res.string.account_offline_mode_desc),
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                content = {
                    Text(stringResource(Res.string.account_offline_mode_title))
                },
            )
            SettingsGroupDivider()

            ListItem(
                modifier =
                    Modifier
                        .zenithPointerHand()
                        .clickable { onNavigateToMemoryManagement() },
                leadingContent = {
                    ExpressiveLeadingAvatar(
                        imageVector = Icons.Outlined.Storage,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                },
                trailingContent = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                },
                supportingContent = {
                    Text(
                        text = stringResource(Res.string.account_memory_management_desc),
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                content = {
                    Text(stringResource(Res.string.account_memory_management_title))
                },
            )
            SettingsGroupDivider()

            ListItem(
                modifier =
                    Modifier
                        .zenithPointerHand()
                        .clickable { onNavigateToBookmarkImport() },
                leadingContent = {
                    ExpressiveLeadingAvatar(
                        imageVector = Icons.Outlined.SwapHoriz,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                },
                trailingContent = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                },
                supportingContent = {
                    Text(
                        text = stringResource(Res.string.account_import_bookmarks_desc),
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                content = {
                    Text(stringResource(Res.string.bookmark_import_title))
                },
            )
        }
    }
}
