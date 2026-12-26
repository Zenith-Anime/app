package com.ineedmypills.zenith.feature.settings.ui.provider

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.feature.settings.component.ProviderSettingsComponent
import com.ineedmypills.zenith.provider.model.AuthType
import com.ineedmypills.zenith.provider.model.ProviderResult
import com.ineedmypills.zenith.provider.model.SettingItemSpec
import com.ineedmypills.zenith.provider.model.toSettingItems
import com.ineedmypills.zenith.ui.components.ZenithGlassCard
import com.ineedmypills.zenith.ui.components.ZenithTooltip
import com.ineedmypills.zenith.ui.components.zenithPointerHand
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.provider_mode_api
import zenith.core.ui.generated.resources.provider_mode_api_builtin
import zenith.core.ui.generated.resources.provider_mode_api_custom
import zenith.core.ui.generated.resources.provider_mode_desc
import zenith.core.ui.generated.resources.provider_mode_scraping
import zenith.core.ui.generated.resources.provider_mode_title
import zenith.core.ui.generated.resources.provider_settings_api_token_label
import zenith.core.ui.generated.resources.provider_settings_login_label
import zenith.core.ui.generated.resources.provider_settings_not_found
import zenith.core.ui.generated.resources.provider_settings_oauth_code_label
import zenith.core.ui.generated.resources.provider_settings_oauth_submit
import zenith.core.ui.generated.resources.provider_settings_open_website
import zenith.core.ui.generated.resources.provider_settings_params_title
import zenith.core.ui.generated.resources.provider_settings_password_label
import zenith.core.ui.generated.resources.provider_settings_password_toggle

@Composable
public fun DynamicProviderSettingsView(
    component: ProviderSettingsComponent,
    modifier: Modifier = Modifier,
    items: ImmutableList<SettingItemSpec> = component.provider
        ?.manifest
        ?.toSettingItems()
        .orEmpty()
        .toImmutableList(),
    onNavigateToWebAuth: ((String) -> Unit)? = null,
) {
    val providerId = component.providerId
    val effectiveItems = items
    val mirrors = component.getMirrors()
    val supportedModes = component.provider
        ?.manifest
        ?.supportedModes
        .orEmpty()

    if (effectiveItems.isEmpty() && mirrors.isEmpty() && supportedModes.size <= 1) return

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (supportedModes.size > 1) {
            ProviderModeSettingCard(
                component = component,
                supportedModes = supportedModes.toImmutableList(),
            )
        }

        if (mirrors.isNotEmpty() && effectiveItems.none { it is SettingItemSpec.MirrorList }) {
            UnifiedMirrorSettingsCard(
                component = component,
                providerId = providerId,
            )
        }

        if (effectiveItems.isNotEmpty()) {
            Text(
                text = stringResource(Res.string.provider_settings_params_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )

            effectiveItems.forEach { item ->
                DynamicSettingItem(
                    component = component,
                    spec = item,
                    onNavigateToWebAuth = onNavigateToWebAuth,
                )
            }
        }
    }
}

@Composable
private fun DynamicSettingItem(
    component: ProviderSettingsComponent,
    spec: SettingItemSpec,
    onNavigateToWebAuth: ((String) -> Unit)? = null,
) {
    when (spec) {
        is SettingItemSpec.Toggle -> DynamicToggleItem(component, spec)

        is SettingItemSpec.Text -> DynamicTextItem(component, spec)

        is SettingItemSpec.Choice -> DynamicChoiceItem(component, spec)

        is SettingItemSpec.Action -> DynamicActionItem(component, spec)

        is SettingItemSpec.MirrorList -> {
            UnifiedMirrorSettingsCard(component = component, providerId = component.providerId)
        }

        is SettingItemSpec.AuthForm -> DynamicAuthFormItem(component, spec, onNavigateToWebAuth)

        is SettingItemSpec.Info -> DynamicInfoItem(spec)
    }
}

@Composable
private fun DynamicInfoItem(
    spec: SettingItemSpec.Info,
) {
    val uriHandler = LocalUriHandler.current
    ZenithGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DynamicInfoHeader(
                title = spec.title,
                description = spec.description,
            )

            if (spec.steps.isNotEmpty()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    spec.steps.forEachIndexed { index, stepText ->
                        DynamicInfoStepRow(
                            stepNumber = index + 1,
                            stepText = stepText,
                            isLast = index == spec.steps.lastIndex,
                        )
                    }
                }
            }

            val actionUrl = spec.url?.takeIf { it.isNotBlank() }
            if (actionUrl != null) {
                FilledTonalButton(
                    onClick = { runCatching { uriHandler.openUri(actionUrl) }.let { } },
                    modifier = Modifier.zenithPointerHand(),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = spec.buttonLabel?.takeIf { it.isNotBlank() }
                            ?: stringResource(Res.string.provider_settings_open_website),
                    )
                }
            }
        }
    }
}

@Composable
private fun DynamicInfoHeader(
    title: String,
    description: String?,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            description?.takeIf { it.isNotBlank() }?.let { desc ->
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DynamicInfoStepRow(
    stepNumber: Int,
    stepText: String,
    isLast: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxHeight(),
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "$stepNumber",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .weight(1f)
                        .padding(vertical = 2.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant),
                )
            }
        }
        Text(
            text = stepText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .weight(1f)
                .padding(top = 3.dp, bottom = if (isLast) 0.dp else 12.dp),
        )
    }
}

@Composable
private fun DynamicToggleItem(
    component: ProviderSettingsComponent,
    spec: SettingItemSpec.Toggle,
) {
    val rawValue by component
        .observeSetting(spec.key, spec.defaultValue.toString())
        .collectAsState(initial = spec.defaultValue.toString())

    val checked = rawValue?.toBooleanStrictOrNull() ?: spec.defaultValue

    ZenithGlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                Text(
                    text = spec.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                spec.description?.let { desc ->
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Switch(
                checked = checked,
                onCheckedChange = { isChecked ->
                    component.setSetting(spec.key, isChecked.toString())
                },
            )
        }
    }
}

@Composable
private fun DynamicTextItem(
    component: ProviderSettingsComponent,
    spec: SettingItemSpec.Text,
) {
    val rawValue by component
        .observeSetting(spec.key, spec.defaultValue)
        .collectAsState(initial = spec.defaultValue)

    var passwordVisible by rememberSaveable { mutableStateOf(false) }

    ZenithGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            if (spec.isSecret) {
                val textFieldState = rememberTextFieldState(initialText = rawValue.orEmpty())
                LaunchedEffect(rawValue) {
                    val incoming = rawValue.orEmpty()
                    if (textFieldState.text.toString() != incoming) {
                        textFieldState.setTextAndPlaceCursorAtEnd(incoming)
                    }
                }
                LaunchedEffect(textFieldState) {
                    snapshotFlow { textFieldState.text.toString() }.collect { current ->
                        if (current != rawValue.orEmpty()) {
                            component.setSetting(spec.key, current)
                        }
                    }
                }
                OutlinedSecureTextField(
                    state = textFieldState,
                    label = { Text(spec.title) },
                    placeholder = if (spec.placeholder.isNotBlank()) {
                        { Text(spec.placeholder) }
                    } else {
                        null
                    },
                    supportingText = spec.description?.let { { Text(it) } },
                    textObfuscationMode = if (passwordVisible) {
                        TextObfuscationMode.Visible
                    } else {
                        TextObfuscationMode.RevealLastTyped
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        PasswordVisibilityToggleButton(
                            passwordVisible = passwordVisible,
                            onToggle = { passwordVisible = !passwordVisible },
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                OutlinedTextField(
                    value = rawValue.orEmpty(),
                    onValueChange = { component.setSetting(spec.key, it) },
                    label = { Text(spec.title) },
                    placeholder = if (spec.placeholder.isNotBlank()) {
                        { Text(spec.placeholder) }
                    } else {
                        null
                    },
                    supportingText = spec.description?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                )
            }
        }
    }
}

@Composable
private fun DynamicChoiceItem(
    component: ProviderSettingsComponent,
    spec: SettingItemSpec.Choice,
) {
    val rawValue by component
        .observeSetting(spec.key, spec.defaultValue)
        .collectAsState(initial = spec.defaultValue)

    val selectedValue = rawValue ?: spec.defaultValue

    ZenithGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = spec.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
            )
            spec.description?.let { desc ->
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (spec.options.size in 2..4) {
                ChoiceSegmentedSelector(
                    spec = spec,
                    selectedValue = selectedValue,
                    onSelect = { component.setSetting(spec.key, it) },
                )
            } else {
                ChoiceRadioList(
                    spec = spec,
                    selectedValue = selectedValue,
                    onSelect = { component.setSetting(spec.key, it) },
                )
            }
        }
    }
}

@Composable
private fun ChoiceSegmentedSelector(
    spec: SettingItemSpec.Choice,
    selectedValue: String,
    onSelect: (String) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        spec.options.forEachIndexed { index, option ->
            SegmentedButton(
                modifier = Modifier.zenithPointerHand(),
                selected = selectedValue == option.value,
                onClick = { onSelect(option.value) },
                shape = SegmentedButtonDefaults.itemShape(
                    index = index,
                    count = spec.options.size,
                ),
            ) {
                Text(option.label)
            }
        }
    }
}

@Composable
private fun ChoiceRadioList(
    spec: SettingItemSpec.Choice,
    selectedValue: String,
    onSelect: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        spec.options.forEach { option ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(
                        selected = selectedValue == option.value,
                        onClick = { onSelect(option.value) },
                        role = Role.RadioButton,
                    ).padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = selectedValue == option.value,
                    onClick = null,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(option.label)
            }
        }
    }
}

@Composable
private fun DynamicActionItem(
    component: ProviderSettingsComponent,
    spec: SettingItemSpec.Action,
) {
    val scope = rememberCoroutineScope()
    var resultText by remember { mutableStateOf<String?>(null) }

    ZenithGlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                Text(
                    text = spec.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                spec.description?.let { desc ->
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                resultText?.let { res ->
                    Text(
                        text = res,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            val notFoundText = stringResource(Res.string.provider_settings_not_found)
            Button(
                onClick = {
                    scope.launch {
                        when (val res = component.executeAction(spec.actionId)) {
                            is ProviderResult.Success -> resultText = res.data
                            is ProviderResult.Failure -> resultText = res.message
                            null -> resultText = notFoundText
                        }
                    }
                },
            ) {
                Text(spec.buttonLabel)
            }
        }
    }
}

@Composable
private fun DynamicAuthFormItem(
    component: ProviderSettingsComponent,
    spec: SettingItemSpec.AuthForm,
    onNavigateToWebAuth: ((String) -> Unit)? = null,
) {
    when (spec.authType) {
        AuthType.LOGIN_PASSWORD -> LoginPasswordAuthCard(component, spec)
        AuthType.API_TOKEN -> ApiTokenAuthCard(component, spec)
        AuthType.WEB_OAUTH -> WebOAuthAuthCard(component, spec, onNavigateToWebAuth)
    }
}

internal fun parseOAuthInputParams(raw: String): Map<String, String> {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return emptyMap()
    val queryString =
        when {
            "?" in trimmed -> trimmed.substringAfter('?')
            "code=" in trimmed -> trimmed
            else -> return mapOf("code" to trimmed)
        }
    return queryString
        .substringBefore('#')
        .split('&')
        .mapNotNull { pair ->
            val key = pair.substringBefore('=').trim().lowercase()
            if (key.isEmpty() || '=' !in pair) return@mapNotNull null
            key to pair.substringAfter('=').trim()
        }.toMap()
}

@Composable
private fun ApiTokenAuthCard(
    component: ProviderSettingsComponent,
    spec: SettingItemSpec.AuthForm,
) {
    val tokenValue by component.observeSetting(spec.key, "").collectAsState(initial = "")
    var tokenVisible by rememberSaveable { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current

    ZenithGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = spec.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
            )
            spec.description?.let { desc ->
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val tokenFieldState = rememberTextFieldState(initialText = tokenValue.orEmpty())
            LaunchedEffect(tokenValue) {
                val incoming = tokenValue.orEmpty()
                if (tokenFieldState.text.toString() != incoming) {
                    tokenFieldState.setTextAndPlaceCursorAtEnd(incoming)
                }
            }
            LaunchedEffect(tokenFieldState) {
                snapshotFlow { tokenFieldState.text.toString() }.collect { current ->
                    if (current != tokenValue.orEmpty()) {
                        component.setSetting(spec.key, current)
                    }
                }
            }
            OutlinedSecureTextField(
                state = tokenFieldState,
                label = { Text(stringResource(Res.string.provider_settings_api_token_label)) },
                textObfuscationMode = if (tokenVisible) {
                    TextObfuscationMode.Visible
                } else {
                    TextObfuscationMode.RevealLastTyped
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    PasswordVisibilityToggleButton(
                        passwordVisible = tokenVisible,
                        onToggle = { tokenVisible = !tokenVisible },
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
            val loginUrl = spec.loginUrl
            if (!loginUrl.isNullOrBlank()) {
                OutlinedButton(
                    onClick = { runCatching { uriHandler.openUri(loginUrl) }.let { } },
                    modifier = Modifier.zenithPointerHand(),
                ) {
                    Text(stringResource(Res.string.provider_settings_open_website))
                }
            }
        }
    }
}

@Composable
private fun WebOAuthAuthCard(
    component: ProviderSettingsComponent,
    spec: SettingItemSpec.AuthForm,
    onNavigateToWebAuth: ((String) -> Unit)?,
) {
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    var codeInput by rememberSaveable { mutableStateOf("") }
    var isSubmitting by rememberSaveable { mutableStateOf(false) }
    var statusText by rememberSaveable { mutableStateOf<String?>(null) }

    ZenithGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = spec.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
            )
            spec.description?.let { desc ->
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val loginUrl = spec.loginUrl
            if (!loginUrl.isNullOrBlank()) {
                OutlinedButton(
                    onClick = {
                        if (onNavigateToWebAuth != null) {
                            onNavigateToWebAuth(loginUrl)
                        } else {
                            runCatching { uriHandler.openUri(loginUrl) }.let { }
                        }
                    },
                    modifier = Modifier.zenithPointerHand(),
                ) {
                    Text(stringResource(Res.string.provider_settings_open_website))
                }
            }
            OutlinedTextField(
                value = codeInput,
                onValueChange = { codeInput = it },
                label = { Text(stringResource(Res.string.provider_settings_oauth_code_label)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            Button(
                enabled = codeInput.isNotBlank() && !isSubmitting,
                onClick = {
                    val params = parseOAuthInputParams(codeInput)
                    if (params.isEmpty()) return@Button
                    isSubmitting = true
                    statusText = null
                    scope.launch {
                        val result = component.completeOAuthCallback(params)
                        isSubmitting = false
                        statusText =
                            when (result) {
                                is ProviderResult.Success -> result.data
                                is ProviderResult.Failure -> result.message
                                null -> null
                            }
                    }
                },
                modifier = Modifier.zenithPointerHand(),
            ) {
                Text(stringResource(Res.string.provider_settings_oauth_submit))
            }
            statusText?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun LoginPasswordAuthCard(
    component: ProviderSettingsComponent,
    spec: SettingItemSpec.AuthForm,
) {
    val loginKey = "${spec.key}_login"
    val passwordKey = "${spec.key}_password"

    val loginValue by component.observeSetting(loginKey, "").collectAsState(initial = "")
    val passwordValue by component.observeSetting(passwordKey, "").collectAsState(initial = "")
    var passwordVisible by rememberSaveable { mutableStateOf(false) }

    ZenithGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = spec.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
            )
            spec.description?.let { desc ->
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedTextField(
                value = loginValue.orEmpty(),
                onValueChange = { component.setSetting(loginKey, it) },
                label = { Text(stringResource(Res.string.provider_settings_login_label)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            val passwordFieldState = rememberTextFieldState(initialText = passwordValue.orEmpty())
            LaunchedEffect(passwordValue) {
                val incoming = passwordValue.orEmpty()
                if (passwordFieldState.text.toString() != incoming) {
                    passwordFieldState.setTextAndPlaceCursorAtEnd(incoming)
                }
            }
            LaunchedEffect(passwordFieldState) {
                snapshotFlow { passwordFieldState.text.toString() }.collect { current ->
                    if (current != passwordValue.orEmpty()) {
                        component.setSetting(passwordKey, current)
                    }
                }
            }
            OutlinedSecureTextField(
                state = passwordFieldState,
                label = { Text(stringResource(Res.string.provider_settings_password_label)) },
                textObfuscationMode = if (passwordVisible) {
                    TextObfuscationMode.Visible
                } else {
                    TextObfuscationMode.RevealLastTyped
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    PasswordVisibilityToggleButton(
                        passwordVisible = passwordVisible,
                        onToggle = { passwordVisible = !passwordVisible },
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun ProviderModeSettingCard(
    component: ProviderSettingsComponent,
    supportedModes: ImmutableList<String>,
    modifier: Modifier = Modifier,
) {
    val defaultMode = supportedModes.firstOrNull() ?: "API"
    val currentMode by component.observeSetting("providerMode", defaultMode).collectAsState(initial = defaultMode)
    val selectedMode = currentMode?.takeIf { it in supportedModes } ?: defaultMode

    ZenithGlassCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(Res.string.provider_mode_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(Res.string.provider_mode_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            val useRadioList =
                supportedModes.size > 2 || supportedModes.any { it == "API_BUILTIN" || it == "API_CUSTOM" }
            if (useRadioList) {
                ProviderModeRadioList(
                    supportedModes = supportedModes,
                    selectedMode = selectedMode,
                    onSelectMode = { component.setSetting("providerMode", it) },
                )
            } else {
                ProviderModeSegmentedRow(
                    supportedModes = supportedModes,
                    selectedMode = selectedMode,
                    onSelectMode = { component.setSetting("providerMode", it) },
                )
            }
        }
    }
}

@Composable
private fun PasswordVisibilityToggleButton(
    passwordVisible: Boolean,
    onToggle: () -> Unit,
) {
    val toggleDesc = stringResource(Res.string.provider_settings_password_toggle)
    ZenithTooltip(text = toggleDesc) {
        IconButton(
            onClick = onToggle,
            modifier = Modifier.zenithPointerHand(),
        ) {
            Icon(
                imageVector = if (passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                contentDescription = toggleDesc,
            )
        }
    }
}

@Composable
private fun ProviderModeRadioList(
    supportedModes: ImmutableList<String>,
    selectedMode: String,
    onSelectMode: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        supportedModes.forEach { mode ->
            val label = providerModeLabel(mode)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .zenithPointerHand()
                    .selectable(
                        selected = selectedMode == mode,
                        onClick = { onSelectMode(mode) },
                        role = Role.RadioButton,
                    ).padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(
                    selected = selectedMode == mode,
                    onClick = null,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun ProviderModeSegmentedRow(
    supportedModes: ImmutableList<String>,
    selectedMode: String,
    onSelectMode: (String) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        supportedModes.forEachIndexed { index, mode ->
            val label = providerModeLabel(mode)
            SegmentedButton(
                modifier = Modifier.zenithPointerHand(),
                selected = selectedMode == mode,
                onClick = { onSelectMode(mode) },
                shape = SegmentedButtonDefaults.itemShape(
                    index = index,
                    count = supportedModes.size,
                ),
            ) {
                Text(label)
            }
        }
    }
}

@Composable
private fun providerModeLabel(mode: String): String =
    when (mode) {
        "API" -> stringResource(Res.string.provider_mode_api)
        "API_BUILTIN" -> stringResource(Res.string.provider_mode_api_builtin)
        "API_CUSTOM" -> stringResource(Res.string.provider_mode_api_custom)
        "SCRAPING" -> stringResource(Res.string.provider_mode_scraping)
        else -> mode
    }
