package com.ineedmypills.zenith.feature.settings.ui.categories

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.domain.model.CanonicalAnimeFixtures
import com.ineedmypills.zenith.domain.model.DiagnosticCategory
import com.ineedmypills.zenith.domain.model.DiagnosticGroup
import com.ineedmypills.zenith.domain.model.DiagnosticItemResult
import com.ineedmypills.zenith.domain.model.DiagnosticSuiteProgress
import com.ineedmypills.zenith.domain.model.DiagnosticSuiteReport
import com.ineedmypills.zenith.domain.model.PlaybackStatus
import com.ineedmypills.zenith.feature.settings.component.SettingsComponent
import com.ineedmypills.zenith.feature.settings.ui.debug.DiagnosticCustomProbeCard
import com.ineedmypills.zenith.feature.settings.ui.debug.DiagnosticDashboardHero
import com.ineedmypills.zenith.feature.settings.ui.debug.DiagnosticGroupSelector
import com.ineedmypills.zenith.feature.settings.ui.debug.DiagnosticLiveLogBox
import com.ineedmypills.zenith.feature.settings.ui.debug.DiagnosticPlayerTestCard
import com.ineedmypills.zenith.feature.settings.ui.debug.DiagnosticPosterPreviewCard
import com.ineedmypills.zenith.feature.settings.ui.debug.DiagnosticResultTable
import com.ineedmypills.zenith.feature.settings.ui.debug.DiagnosticShaderTestCard
import com.ineedmypills.zenith.feature.settings.ui.debug.DiagnosticSystemInfoCard
import com.ineedmypills.zenith.ui.components.ZenithScaffold
import com.ineedmypills.zenith.ui.components.ZenithTooltip
import com.ineedmypills.zenith.ui.components.zenithPointerHand
import com.ineedmypills.zenith.ui.layout.LocalZenithWidthSizeClass
import com.ineedmypills.zenith.ui.layout.ZenithWidthSizeClass
import com.ineedmypills.zenith.ui.layout.horizontalMargin
import com.ineedmypills.zenith.ui.theme.zenithMotion
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.diagnostic_completed_format
import zenith.core.ui.generated.resources.diagnostic_copied
import zenith.core.ui.generated.resources.diagnostic_copy_report
import zenith.core.ui.generated.resources.diagnostic_export_report
import zenith.core.ui.generated.resources.diagnostic_header_title
import zenith.core.ui.generated.resources.diagnostic_player_report_copied
import zenith.core.ui.generated.resources.diagnostic_probe_snackbar
import zenith.core.ui.generated.resources.diagnostic_report_copied
import zenith.core.ui.generated.resources.diagnostic_report_export_failed
import zenith.core.ui.generated.resources.diagnostic_report_exported
import zenith.core.ui.generated.resources.diagnostic_snackbar_completed
import zenith.core.ui.generated.resources.diagnostic_tab_custom_probe
import zenith.core.ui.generated.resources.diagnostic_tab_master
import zenith.core.ui.generated.resources.diagnostic_tab_player_glsl
import zenith.core.ui.generated.resources.diagnostic_tab_posters
import zenith.core.ui.generated.resources.diagnostic_tab_results

@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun DebugDiagnosticsCategory(
    component: SettingsComponent,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onNavigateToPlayerTest: () -> Unit = {},
) {
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var selectedGroup by rememberSaveable { mutableStateOf(DiagnosticGroup.ALL) }
    var isRunning by remember { mutableStateOf(false) }
    var currentStepText by remember { mutableStateOf("") }
    var currentProgress by remember { mutableFloatStateOf(0f) }
    var results by remember { mutableStateOf<List<DiagnosticItemResult>>(emptyList()) }
    var lastReport by remember { mutableStateOf<DiagnosticSuiteReport?>(null) }

    var customMediaId by rememberSaveable { mutableStateOf("") }
    var customSourceName by rememberSaveable { mutableStateOf("") }
    var customDubbingName by rememberSaveable { mutableStateOf("") }
    var customEpisodeNumber by rememberSaveable { mutableStateOf("") }
    var isCustomProbing by remember { mutableStateOf(false) }

    fun runDiagnosticsForGroup(group: DiagnosticGroup) {
        if (isRunning) return
        isRunning = true
        currentProgress = 0f
        results = emptyList()
        lastReport = null

        coroutineScope.launch {
            val mediaId = customMediaId.toIntOrNull() ?: 54856
            component.diagnosticSuiteRunner.runDiagnostics(group, mediaId).collectLatest { progress ->
                when (progress) {
                    is DiagnosticSuiteProgress.Idle -> Unit

                    is DiagnosticSuiteProgress.Running -> {
                        currentStepText = progress.currentItem
                        currentProgress = if (progress.total > 0) progress.completed.toFloat() / progress.total else 0f
                        results = progress.currentResults
                    }

                    is DiagnosticSuiteProgress.Completed -> {
                        isRunning = false
                        currentStepText = getString(Res.string.diagnostic_completed_format, group.displayName)
                        currentProgress = 1f
                        results = progress.report.items
                        lastReport = progress.report
                        snackbarHostState.showSnackbar(
                            getString(
                                Res.string.diagnostic_snackbar_completed,
                                group.displayName,
                                progress.report.onlineCount,
                                progress.report.errorCount,
                            ),
                        )
                    }
                }
            }
        }
    }

    fun probeSpecific() {
        if (isCustomProbing) return
        isCustomProbing = true

        coroutineScope.launch {
            val epNum = customEpisodeNumber.toIntOrNull() ?: 1
            val mediaId = customMediaId.toIntOrNull() ?: 54856
            val probeResult = component.diagnosticSuiteRunner.probeSpecificEpisode(
                animeId = mediaId,
                sourceName = customSourceName,
                translationName = customDubbingName.ifBlank { null },
                episodeNumber = epNum,
            )
            val updated = results.toMutableList()
            updated.removeAll { it.id == probeResult.id }
            updated.add(0, probeResult)
            results = updated
            isCustomProbing = false
            snackbarHostState.showSnackbar(
                getString(Res.string.diagnostic_probe_snackbar, probeResult.name, epNum, probeResult.playbackStatus.label),
            )
        }
    }

    fun buildReport(): DiagnosticSuiteReport =
        lastReport ?: DiagnosticSuiteReport(
            timestamp = kotlin.time.Clock.System
                .now()
                .toEpochMilliseconds(),
            platform = com.ineedmypills.zenith.ui.DefaultPlatformInfoProvider
                .getRunningPlatformName(),
            canonicalTitle = CanonicalAnimeFixtures.HORIMIYA.russian ?: CanonicalAnimeFixtures.HORIMIYA.name,
            canonicalId = customMediaId.toIntOrNull() ?: CanonicalAnimeFixtures.HORIMIYA.id,
            totalCount = results.size,
            onlineCount = results.count { it.playbackStatus == PlaybackStatus.PLAYING },
            errorCount = results.count { it.playbackStatus != PlaybackStatus.PLAYING },
            items = results,
        )

    fun exportMarkdownReport() {
        val report = buildReport()
        val markdown = report.toMarkdownTable()
        val fileName = "zenith-diagnostic-${report.timestamp}.md"

        coroutineScope.launch {
            val savedPath = component.reportExportRepository.exportReport(
                fileName = fileName,
                content = markdown,
                mimeType = "text/markdown",
            )
            if (savedPath != null) {
                snackbarHostState.showSnackbar(getString(Res.string.diagnostic_report_exported, savedPath))
            } else {
                snackbarHostState.showSnackbar(getString(Res.string.diagnostic_report_export_failed))
            }
        }
    }

    fun copyMarkdownReport() {
        val report = buildReport()
        val markdown = report.toMarkdownTable()
        component.copyToClipboard(markdown)
        coroutineScope.launch {
            snackbarHostState.showSnackbar(getString(Res.string.diagnostic_report_copied))
        }
    }

    fun copyPlayerMarkdownReport() {
        val playerResults = results.filter {
            it.category == DiagnosticCategory.PLAYER_ENGINE || it.category == DiagnosticCategory.SHADERS
        }
        val report = DiagnosticSuiteReport(
            timestamp = kotlin.time.Clock.System
                .now()
                .toEpochMilliseconds(),
            platform = com.ineedmypills.zenith.ui.DefaultPlatformInfoProvider
                .getRunningPlatformName(),
            canonicalTitle = "Player Engine & Native Core Diagnostics",
            canonicalId = 0,
            totalCount = playerResults.size,
            onlineCount = playerResults.count { it.playbackStatus == PlaybackStatus.PLAYING },
            errorCount = playerResults.count { it.playbackStatus != PlaybackStatus.PLAYING },
            items = playerResults,
        )
        val markdown = report.toMarkdownTable()
        component.copyToClipboard(markdown)
        coroutineScope.launch {
            snackbarHostState.showSnackbar(getString(Res.string.diagnostic_player_report_copied))
        }
    }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val widthSizeClass = LocalZenithWidthSizeClass.current
    val isNavRail = widthSizeClass != ZenithWidthSizeClass.Compact
    val horizontalMargin = widthSizeClass.horizontalMargin

    val tabTitles = listOf(
        stringResource(Res.string.diagnostic_tab_master) to Icons.Outlined.Dashboard,
        stringResource(Res.string.diagnostic_tab_player_glsl) to Icons.Outlined.PlayCircle,
        stringResource(Res.string.diagnostic_tab_posters) to Icons.Outlined.Image,
        stringResource(Res.string.diagnostic_tab_custom_probe) to Icons.Outlined.Search,
        stringResource(Res.string.diagnostic_tab_results, results.size) to Icons.Outlined.TableChart,
    )

    ZenithScaffold(
        modifier = modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            com.ineedmypills.zenith.feature.settings.ui.SettingsHeader(
                title = stringResource(Res.string.diagnostic_header_title),
                onBack = onBack,
                scrollBehavior = scrollBehavior,
                actions = {
                    if (results.isNotEmpty()) {
                        DiagnosticReportActions(
                            onCopy = ::copyMarkdownReport,
                            onExport = ::exportMarkdownReport,
                        )
                    }
                },
            )
        },
    ) { paddingValues ->
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 840.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = horizontalMargin),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Spacer(modifier = Modifier.height(paddingValues.calculateTopPadding() + 8.dp))

                DiagnosticDashboardHero(results = results.toImmutableList())

                DiagnosticTabRow(
                    tabTitles = tabTitles.toImmutableList(),
                    selectedTab = selectedTab,
                    onTabSelect = { selectedTab = it },
                )

                val debugMotion = MaterialTheme.zenithMotion
                AnimatedVisibility(
                    visible = isRunning || (results.isNotEmpty() && selectedTab == 0),
                    enter = androidx.compose.animation.fadeIn(debugMotion.fastEffects()) +
                        androidx.compose.animation.expandVertically(debugMotion.defaultSpatial()),
                    exit = androidx.compose.animation.fadeOut(debugMotion.fastEffects()) +
                        androidx.compose.animation.shrinkVertically(debugMotion.defaultSpatial()),
                ) {
                    DiagnosticLiveLogBox(
                        isRunning = isRunning,
                        currentStepText = currentStepText,
                        currentProgress = currentProgress,
                        recentResults = results.toImmutableList(),
                    )
                }

                Crossfade(
                    targetState = selectedTab,
                    animationSpec = debugMotion.defaultEffects(),
                    label = "debug_tab_crossfade",
                ) { tab ->
                    DebugDiagnosticsTabContent(
                        tab = tab,
                        component = component,
                        results = results.toImmutableList(),
                        selectedGroup = selectedGroup,
                        isRunning = isRunning,
                        customMediaId = customMediaId,
                        customSourceName = customSourceName,
                        customDubbingName = customDubbingName,
                        customEpisodeNumber = customEpisodeNumber,
                        isCustomProbing = isCustomProbing,
                        onSelectGroup = { selectedGroup = it },
                        onRunGroup = { runDiagnosticsForGroup(it) },
                        onNavigateToPlayerTest = onNavigateToPlayerTest,
                        onCopyPlayerReport = ::copyPlayerMarkdownReport,
                        onAnimeIdChange = { customMediaId = it },
                        onSourceNameChange = { customSourceName = it },
                        onDubbingNameChange = { customDubbingName = it },
                        onEpisodeNumberChange = { customEpisodeNumber = it },
                        onProbeSpecific = ::probeSpecific,
                        onCopyText = { text ->
                            component.copyToClipboard(text)
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar(getString(Res.string.diagnostic_copied))
                            }
                        },
                    )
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
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = horizontalMargin)
                        .padding(bottom = if (isNavRail) 16.dp else 88.dp),
            )
        }
    }
}

@Composable
private fun DiagnosticReportActions(
    onCopy: () -> Unit,
    onExport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier) {
        val copyReportDesc = stringResource(Res.string.diagnostic_copy_report)
        ZenithTooltip(text = copyReportDesc) {
            IconButton(
                onClick = onCopy,
                modifier = Modifier.zenithPointerHand(),
            ) {
                Icon(
                    Icons.Outlined.ContentCopy,
                    contentDescription = copyReportDesc,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
        val exportReportDesc = stringResource(Res.string.diagnostic_export_report)
        ZenithTooltip(text = exportReportDesc) {
            IconButton(
                onClick = onExport,
                modifier = Modifier.zenithPointerHand(),
            ) {
                Icon(
                    Icons.Outlined.FileDownload,
                    contentDescription = exportReportDesc,
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun DiagnosticTabRow(
    tabTitles:
    kotlinx.collections.immutable.ImmutableList<Pair<String, androidx.compose.ui.graphics.vector.ImageVector>>,
    selectedTab: Int,
    onTabSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    PrimaryScrollableTabRow(
        selectedTabIndex = selectedTab,
        edgePadding = 0.dp,
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.primary,
        modifier = modifier.fillMaxWidth(),
    ) {
        tabTitles.forEachIndexed { index, (title, icon) ->
            val isSelected = selectedTab == index
            Tab(
                selected = isSelected,
                onClick = { onTabSelect(index) },
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = title,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                },
            )
        }
    }
}

@Composable
private fun DebugDiagnosticsTabContent(
    tab: Int,
    component: SettingsComponent,
    results: kotlinx.collections.immutable.ImmutableList<DiagnosticItemResult>,
    selectedGroup: DiagnosticGroup,
    isRunning: Boolean,
    customMediaId: String,
    customSourceName: String,
    customDubbingName: String,
    customEpisodeNumber: String,
    isCustomProbing: Boolean,
    onSelectGroup: (DiagnosticGroup) -> Unit,
    onRunGroup: (DiagnosticGroup) -> Unit,
    onNavigateToPlayerTest: () -> Unit,
    onCopyPlayerReport: () -> Unit,
    onAnimeIdChange: (String) -> Unit,
    onSourceNameChange: (String) -> Unit,
    onDubbingNameChange: (String) -> Unit,
    onEpisodeNumberChange: (String) -> Unit,
    onProbeSpecific: () -> Unit,
    onCopyText: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        when (tab) {
            0 -> {
                DiagnosticSystemInfoCard()
                DiagnosticGroupSelector(
                    selectedGroup = selectedGroup,
                    onSelectGroup = onSelectGroup,
                    onRunGroup = onRunGroup,
                    onNavigateToPlayerTest = onNavigateToPlayerTest,
                    isRunning = isRunning,
                )
            }

            1 -> {
                DiagnosticPlayerTestCard(
                    isRunning = isRunning,
                    onRunPlayerTest = {
                        onSelectGroup(DiagnosticGroup.PLAYER_AND_GPU)
                        onRunGroup(DiagnosticGroup.PLAYER_AND_GPU)
                    },
                    hasPlayerResults = results.any {
                        it.category == DiagnosticCategory.PLAYER_ENGINE || it.category == DiagnosticCategory.SHADERS
                    },
                    onCopyPlayerReport = onCopyPlayerReport,
                )
                DiagnosticShaderTestCard(
                    isRunning = isRunning,
                    onRunShaderTest = {
                        onSelectGroup(DiagnosticGroup.SHADERS)
                        onRunGroup(DiagnosticGroup.SHADERS)
                    },
                )
            }

            2 -> {
                DiagnosticPosterPreviewCard(
                    component = component,
                    animeId = customMediaId.toIntOrNull() ?: CanonicalAnimeFixtures.HORIMIYA.id,
                )
            }

            3 -> {
                DiagnosticCustomProbeCard(
                    animeId = customMediaId,
                    onAnimeIdChange = onAnimeIdChange,
                    sourceName = customSourceName,
                    onSourceNameChange = onSourceNameChange,
                    dubbingName = customDubbingName,
                    onDubbingNameChange = onDubbingNameChange,
                    episodeNumber = customEpisodeNumber,
                    onEpisodeNumberChange = onEpisodeNumberChange,
                    onProbeSpecific = onProbeSpecific,
                    isProbing = isCustomProbing,
                    isRunning = isRunning,
                )
            }

            4 -> {
                DiagnosticResultTable(
                    items = results,
                    modifier = Modifier.fillMaxWidth(),
                    onCopyText = onCopyText,
                )
            }
        }
    }
}
