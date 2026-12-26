package com.ineedmypills.zenith.feature.settings.ui.categories

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.SystemUpdateAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.domain.model.AppBuildInfo
import com.ineedmypills.zenith.feature.settings.ui.SettingsCategoryTitle
import com.ineedmypills.zenith.feature.settings.ui.SettingsGroupCard
import com.ineedmypills.zenith.feature.settings.ui.SettingsGroupDivider
import com.ineedmypills.zenith.ui.components.BoostyLogo
import com.ineedmypills.zenith.ui.components.CloudTipsLogo
import com.ineedmypills.zenith.ui.components.ExpressiveLeadingAvatar
import com.ineedmypills.zenith.ui.components.FeedbackActionCard
import com.ineedmypills.zenith.ui.components.GitHubLogo
import com.ineedmypills.zenith.ui.components.TelegramLogo
import com.ineedmypills.zenith.ui.components.ZenithAppLogo
import com.ineedmypills.zenith.ui.components.ZenithScaffold
import com.ineedmypills.zenith.ui.layout.LocalZenithWidthSizeClass
import com.ineedmypills.zenith.ui.layout.NavigationSuiteType
import com.ineedmypills.zenith.ui.layout.horizontalMargin
import com.ineedmypills.zenith.ui.layout.rememberNavigationSuiteType
import com.ineedmypills.zenith.ui.system.SystemStatusManager
import com.ineedmypills.zenith.ui.theme.LocalEmphasizedTypography
import com.ineedmypills.zenith.ui.updater.AppUpdateState
import com.ineedmypills.zenith.ui.updater.LocalAppUpdater
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.about_app_disclaimer
import zenith.core.ui.generated.resources.about_app_name
import zenith.core.ui.generated.resources.about_check_updates_desc
import zenith.core.ui.generated.resources.about_check_updates_title
import zenith.core.ui.generated.resources.about_copy_diag_desc
import zenith.core.ui.generated.resources.about_copy_diag_title
import zenith.core.ui.generated.resources.about_diag_copied_snackbar
import zenith.core.ui.generated.resources.about_diag_export_failed_snackbar
import zenith.core.ui.generated.resources.about_diag_exported_snackbar
import zenith.core.ui.generated.resources.about_diagnostics_section_title
import zenith.core.ui.generated.resources.about_export_diag_desc
import zenith.core.ui.generated.resources.about_export_diag_title
import zenith.core.ui.generated.resources.about_subtitle
import zenith.core.ui.generated.resources.about_support_community_title
import zenith.core.ui.generated.resources.about_support_title
import zenith.core.ui.generated.resources.about_updates_available_format
import zenith.core.ui.generated.resources.about_updates_checking
import zenith.core.ui.generated.resources.about_updates_downloading_format
import zenith.core.ui.generated.resources.about_updates_error_format
import zenith.core.ui.generated.resources.about_updates_ready_format
import zenith.core.ui.generated.resources.about_updates_section_title
import zenith.core.ui.generated.resources.about_updates_up_to_date
import zenith.core.ui.generated.resources.feedback_boosty_desc
import zenith.core.ui.generated.resources.feedback_boosty_title
import zenith.core.ui.generated.resources.feedback_cloudtips_desc
import zenith.core.ui.generated.resources.feedback_cloudtips_title
import zenith.core.ui.generated.resources.feedback_github_desc
import zenith.core.ui.generated.resources.feedback_github_title
import zenith.core.ui.generated.resources.feedback_telegram_desc
import zenith.core.ui.generated.resources.feedback_telegram_title
import zenith.core.ui.generated.resources.version_label

private const val BOOSTY_URL = "https://boosty.to/zenithanime"
private const val CLOUDTIPS_URL = "https://pay.cloudtips.ru/p/4816bd22"
private const val TELEGRAM_URL = "https://t.me/zenith_anime"
private const val GITHUB_URL = AppBuildInfo.GITHUB_ISSUES_URL

@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun AboutFeedbackCategory(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    systemStatusManager: SystemStatusManager? = null,
    onCopyDiagnosticReport: (() -> Unit)? = null,
    onExportDiagnosticReport: (suspend () -> String?)? = null,
) {
    val uriHandler = LocalUriHandler.current
    val widthSizeClass = LocalZenithWidthSizeClass.current
    val isNavRail = rememberNavigationSuiteType() == NavigationSuiteType.NavigationRail
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val appUpdater = LocalAppUpdater.current

    ZenithScaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            com.ineedmypills.zenith.feature.settings.ui.SettingsHeader(
                title = stringResource(Res.string.about_support_title),
                onBack = onBack,
                scrollBehavior = scrollBehavior,
            )
        },
    ) { paddingValues ->
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier =
                    Modifier
                        .widthIn(max = 840.dp)
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = widthSizeClass.horizontalMargin),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Spacer(modifier = Modifier.height(paddingValues.calculateTopPadding() + 8.dp))
                AboutAppHeroCard()

                AboutCommunitySection(
                    onOpenUrl = { uriHandler.openUri(it) },
                )

                if (appUpdater.isSupported) {
                    val updateState by appUpdater.state.collectAsState()
                    AboutUpdatesSection(
                        updateState = updateState,
                        onAction = {
                            when (updateState) {
                                is AppUpdateState.Available -> appUpdater.downloadAndInstall()
                                is AppUpdateState.ReadyToInstall -> appUpdater.installAndRestart()
                                AppUpdateState.Checking, is AppUpdateState.Downloading -> Unit
                                AppUpdateState.Idle, AppUpdateState.UpToDate, is AppUpdateState.Error -> appUpdater.checkForUpdates()
                            }
                        },
                    )
                }

                val diagCount = listOfNotNull(onCopyDiagnosticReport, onExportDiagnosticReport).size
                if (diagCount > 0) {
                    AboutDiagnosticsSection(
                        onCopy = onCopyDiagnosticReport?.let { copyReport ->
                            {
                                copyReport()
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar(
                                        getString(Res.string.about_diag_copied_snackbar),
                                    )
                                }
                            }
                        },
                        onExport = onExportDiagnosticReport?.let { exportReport ->
                            {
                                coroutineScope.launch {
                                    val exportedPath = exportReport()
                                    val message =
                                        if (exportedPath != null) {
                                            getString(Res.string.about_diag_exported_snackbar, exportedPath)
                                        } else {
                                            getString(Res.string.about_diag_export_failed_snackbar)
                                        }
                                    snackbarHostState.showSnackbar(message)
                                }
                            }
                        },
                    )
                }

                Spacer(
                    modifier = Modifier.height(
                        paddingValues.calculateBottomPadding() + com.ineedmypills.zenith.ui.layout
                            .zenithBottomContentPadding(),
                    ),
                )
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = if (isNavRail) 16.dp else 96.dp),
            )
        }
    }
}

@Composable
private fun AboutAppHeroCard(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ZenithAppLogo(size = 64.dp)

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = stringResource(Res.string.about_app_name),
                style = LocalEmphasizedTypography.current.headlineSmall,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = stringResource(Res.string.about_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                Text(
                    text = stringResource(Res.string.version_label, AppBuildInfo.DISPLAY_VERSION),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = stringResource(Res.string.about_app_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun AboutCommunitySection(
    onOpenUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        SettingsCategoryTitle(
            text = stringResource(Res.string.about_support_community_title),
        )
        SettingsGroupCard {
            FeedbackActionCard(
                logo = { BoostyLogo() },
                title = stringResource(Res.string.feedback_boosty_title),
                subtitle = stringResource(Res.string.feedback_boosty_desc),
                shape = RectangleShape,
                trailingIcon = Icons.AutoMirrored.Rounded.OpenInNew,
                onClick = { onOpenUrl(BOOSTY_URL) },
            )
            SettingsGroupDivider()

            FeedbackActionCard(
                logo = { CloudTipsLogo() },
                title = stringResource(Res.string.feedback_cloudtips_title),
                subtitle = stringResource(Res.string.feedback_cloudtips_desc),
                shape = RectangleShape,
                trailingIcon = Icons.AutoMirrored.Rounded.OpenInNew,
                onClick = { onOpenUrl(CLOUDTIPS_URL) },
            )
            SettingsGroupDivider()

            FeedbackActionCard(
                logo = { TelegramLogo() },
                title = stringResource(Res.string.feedback_telegram_title),
                subtitle = stringResource(Res.string.feedback_telegram_desc),
                shape = RectangleShape,
                trailingIcon = Icons.AutoMirrored.Rounded.OpenInNew,
                onClick = { onOpenUrl(TELEGRAM_URL) },
            )
            SettingsGroupDivider()

            FeedbackActionCard(
                logo = { GitHubLogo() },
                title = stringResource(Res.string.feedback_github_title),
                subtitle = stringResource(Res.string.feedback_github_desc),
                shape = RectangleShape,
                trailingIcon = Icons.AutoMirrored.Rounded.OpenInNew,
                onClick = { onOpenUrl(GITHUB_URL) },
            )
        }
    }
}

@Composable
private fun AboutUpdatesSection(
    updateState: AppUpdateState,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val updateSubtitle =
        when (updateState) {
            AppUpdateState.Idle -> stringResource(Res.string.about_check_updates_desc)
            AppUpdateState.Checking -> stringResource(Res.string.about_updates_checking)
            AppUpdateState.UpToDate -> stringResource(Res.string.about_updates_up_to_date)
            is AppUpdateState.Available -> stringResource(Res.string.about_updates_available_format, updateState.version)
            is AppUpdateState.Downloading -> stringResource(Res.string.about_updates_downloading_format, updateState.percent)
            is AppUpdateState.ReadyToInstall -> stringResource(Res.string.about_updates_ready_format, updateState.version)
            is AppUpdateState.Error -> stringResource(Res.string.about_updates_error_format, updateState.message)
        }
    Column(modifier = modifier) {
        SettingsCategoryTitle(
            text = stringResource(Res.string.about_updates_section_title),
        )
        SettingsGroupCard {
            FeedbackActionCard(
                logo = {
                    ExpressiveLeadingAvatar(
                        imageVector = Icons.Outlined.SystemUpdateAlt,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                },
                title = stringResource(Res.string.about_check_updates_title),
                subtitle = updateSubtitle,
                shape = RectangleShape,
                onClick = onAction,
            )
        }
    }
}

@Composable
private fun AboutDiagnosticsSection(
    onCopy: (() -> Unit)?,
    onExport: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        SettingsCategoryTitle(
            text = stringResource(Res.string.about_diagnostics_section_title),
        )
        SettingsGroupCard {
            if (onCopy != null) {
                FeedbackActionCard(
                    logo = {
                        ExpressiveLeadingAvatar(
                            imageVector = Icons.Outlined.BugReport,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    },
                    title = stringResource(Res.string.about_copy_diag_title),
                    subtitle = stringResource(Res.string.about_copy_diag_desc),
                    shape = RectangleShape,
                    onClick = onCopy,
                )
            }

            if (onCopy != null && onExport != null) {
                SettingsGroupDivider()
            }

            if (onExport != null) {
                FeedbackActionCard(
                    logo = {
                        ExpressiveLeadingAvatar(
                            imageVector = Icons.Outlined.FileDownload,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    },
                    title = stringResource(Res.string.about_export_diag_title),
                    subtitle = stringResource(Res.string.about_export_diag_desc),
                    shape = RectangleShape,
                    onClick = onExport,
                )
            }
        }
    }
}
