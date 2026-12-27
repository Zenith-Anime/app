package com.ineedmypills.zenith.feature.settings.ui.provider

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.feature.settings.component.ProviderSettingsComponent
import com.ineedmypills.zenith.feature.settings.ui.SettingsHeader
import com.ineedmypills.zenith.provider.model.toSettingItems
import com.ineedmypills.zenith.ui.components.ExpressiveSectionHeader
import com.ineedmypills.zenith.ui.components.ZenithGlassCard
import com.ineedmypills.zenith.ui.components.ZenithScaffold
import com.ineedmypills.zenith.ui.layout.LocalZenithWidthSizeClass
import com.ineedmypills.zenith.ui.layout.horizontalMargin
import kotlinx.collections.immutable.toImmutableList
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.provider_settings_info_title
import zenith.core.ui.generated.resources.provider_settings_no_custom_desc
import zenith.core.ui.generated.resources.provider_settings_title_format

@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun ProviderSettingsScreen(
    component: ProviderSettingsComponent,
    onBack: () -> Unit,
    onNavigateToProviderSettings: (String) -> Unit,
    onNavigateToWebAuth: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val providerId = component.providerId
    val widthSizeClass = LocalZenithWidthSizeClass.current
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    ZenithScaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            val displayTitle = component.provider?.manifest?.name ?: providerId
            SettingsHeader(
                title = stringResource(Res.string.provider_settings_title_format, displayTitle),
                onBack = onBack,
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(top = padding.calculateTopPadding())
                    .padding(horizontal = widthSizeClass.horizontalMargin)
                    .verticalScroll(rememberScrollState()),
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            val authSpec = component.provider?.manifest?.auth
            if (authSpec != null && authSpec.methods.isNotEmpty()) {
                ProviderAccountCard(
                    component = component,
                    authSpec = authSpec,
                    onNavigateToWebAuth = { url -> onNavigateToWebAuth(url, providerId) },
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            val mirrors = component.getMirrors()
            val items = component.provider
                ?.manifest
                ?.toSettingItems()
                .orEmpty()
            val supportedModes = component.provider
                ?.manifest
                ?.supportedModes
                .orEmpty()

            if (items.isNotEmpty() || mirrors.isNotEmpty() || supportedModes.size > 1) {
                DynamicProviderSettingsView(
                    component = component,
                    items = items.toImmutableList(),
                    onNavigateToWebAuth = { url -> onNavigateToWebAuth(url, providerId) },
                )
            } else {
                NoCustomSettingsCard()
            }

            if (component.isDebug) {
                Spacer(modifier = Modifier.height(24.dp))
                ProviderSelfTestCard(component = component)
            }

            Spacer(modifier = Modifier.height(48.dp))
        }
    }
}

@Composable
private fun NoCustomSettingsCard(modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        ExpressiveSectionHeader(
            text = stringResource(Res.string.provider_settings_info_title),
        )
        ZenithGlassCard(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = stringResource(Res.string.provider_settings_no_custom_desc),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
