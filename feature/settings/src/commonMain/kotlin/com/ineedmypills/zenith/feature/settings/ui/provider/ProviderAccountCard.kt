package com.ineedmypills.zenith.feature.settings.ui.provider

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.ineedmypills.zenith.domain.model.AppPlatform
import com.ineedmypills.zenith.feature.settings.component.ProviderSettingsComponent
import com.ineedmypills.zenith.provider.model.AuthMethod
import com.ineedmypills.zenith.provider.model.ProviderAccountProfile
import com.ineedmypills.zenith.provider.model.ProviderAuthPayload
import com.ineedmypills.zenith.provider.model.ProviderAuthSpec
import com.ineedmypills.zenith.provider.model.ProviderResult
import com.ineedmypills.zenith.ui.compatibility.LocalDeviceCapabilities
import com.ineedmypills.zenith.ui.components.zenithPointerHand
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch

@Composable
internal fun ProviderAccountCard(
    component: ProviderSettingsComponent,
    authSpec: ProviderAuthSpec,
    onNavigateToWebAuth: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDesktop = LocalDeviceCapabilities.current.platform == AppPlatform.Desktop
    val availableMethods = remember(authSpec.methods, isDesktop) {
        authSpec.methods.filter { method ->
            !(isDesktop && method == AuthMethod.WEBVIEW_COOKIES)
        }
    }
    if (availableMethods.isEmpty()) return

    val scope = rememberCoroutineScope()
    var profile by remember { mutableStateOf<ProviderAccountProfile?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showMethodPicker by remember { mutableStateOf(false) }
    var activeMethod by remember { mutableStateOf<AuthMethod?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }

    fun refreshProfile() {
        isLoading = true
        errorMessage = null
        scope.launch {
            when (val res = component.getAccountProfile()) {
                is ProviderResult.Success -> {
                    profile = res.data
                    errorMessage = null
                }

                is ProviderResult.Failure -> {
                    errorMessage = res.message
                }

                null -> {
                    profile = ProviderAccountProfile(isAuthenticated = false)
                }
            }
            isLoading = false
        }
    }

    LaunchedEffect(component.providerId) {
        refreshProfile()
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        AccountCardBody(
            providerName = component.provider?.manifest?.name ?: component.providerId,
            profile = profile,
            isLoading = isLoading,
            isSubmitting = isSubmitting,
            errorMessage = errorMessage,
            onSignInClick = { showMethodPicker = true },
            onRetryClick = { refreshProfile() },
            onSignOutClick = {
                isSubmitting = true
                errorMessage = null
                scope.launch {
                    val res = component.logout()
                    if (res is ProviderResult.Failure) {
                        errorMessage = res.message
                    } else {
                        profile = ProviderAccountProfile(isAuthenticated = false)
                    }
                    isSubmitting = false
                }
            },
        )
    }

    if (showMethodPicker) {
        AuthMethodPickerDialog(
            methods = availableMethods.toImmutableList(),
            onDismiss = { showMethodPicker = false },
            onSelect = { selected ->
                showMethodPicker = false
                if (selected == AuthMethod.WEBVIEW_COOKIES) {
                    val url = authSpec.webViewUrl ?: authSpec.oauthUrl ?: component.provider?.manifest?.homepage
                    if (!url.isNullOrBlank()) {
                        onNavigateToWebAuth(url)
                    }
                } else {
                    activeMethod = selected
                }
            },
        )
    }

    val currentMethod = activeMethod
    if (currentMethod != null) {
        AuthMethodInputDialog(
            method = currentMethod,
            authSpec = authSpec,
            isSubmitting = isSubmitting,
            errorMessage = errorMessage,
            onDismiss = {
                if (!isSubmitting) {
                    activeMethod = null
                    errorMessage = null
                }
            },
            onOpenWebAuth = onNavigateToWebAuth,
            onSubmit = { payload ->
                isSubmitting = true
                errorMessage = null
                scope.launch {
                    val res = component.authenticate(currentMethod, payload)
                    when (res) {
                        is ProviderResult.Success -> {
                            profile = res.data
                            activeMethod = null
                        }

                        is ProviderResult.Failure -> {
                            errorMessage = res.message
                        }

                        null -> {
                            errorMessage = "Провайдер недоступен"
                        }
                    }
                    isSubmitting = false
                }
            },
        )
    }
}

@Composable
private fun AccountCardBody(
    providerName: String,
    profile: ProviderAccountProfile?,
    isLoading: Boolean,
    isSubmitting: Boolean,
    errorMessage: String?,
    onSignInClick: () -> Unit,
    onRetryClick: () -> Unit,
    onSignOutClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        AccountAvatar(
            avatarUrl = profile?.avatarUrl,
            label = profile?.displayName ?: profile?.username ?: providerName,
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            when {
                isLoading -> {
                    Text(
                        text = "Проверка аккаунта",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = providerName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                profile?.isAuthenticated == true -> {
                    Text(
                        text = profile.displayName?.takeIf { it.isNotBlank() }
                            ?: profile.username?.takeIf { it.isNotBlank() }
                            ?: providerName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    val subtitleParts = buildList {
                        profile.statusText?.takeIf { it.isNotBlank() }?.let(::add)
                            ?: add("Вход выполнен")
                        profile.method?.let { add(authMethodLabel(it)) }
                    }
                    Text(
                        text = subtitleParts.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                else -> {
                    Text(
                        text = "Аккаунт $providerName",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = errorMessage ?: "Вы не вошли в аккаунт",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (errorMessage != null) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }

        when {
            isLoading || isSubmitting -> {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp,
                )
            }

            profile?.isAuthenticated == true -> {
                OutlinedButton(
                    onClick = onSignOutClick,
                    modifier = Modifier.zenithPointerHand(),
                ) {
                    Text("Выйти")
                }
            }

            errorMessage != null -> {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = onRetryClick,
                        modifier = Modifier.zenithPointerHand(),
                    ) {
                        Text("Повторить")
                    }
                    Button(
                        onClick = onSignInClick,
                        modifier = Modifier.zenithPointerHand(),
                    ) {
                        Text("Войти")
                    }
                }
            }

            else -> {
                Button(
                    onClick = onSignInClick,
                    modifier = Modifier.zenithPointerHand(),
                ) {
                    Text("Войти")
                }
            }
        }
    }
}

@Composable
private fun AccountAvatar(
    avatarUrl: String?,
    label: String,
) {
    val initial = label.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    Box(
        modifier =
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = label,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(48.dp).clip(CircleShape),
            )
        } else {
            Text(
                text = initial,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

@Composable
private fun AuthMethodPickerDialog(
    methods: ImmutableList<AuthMethod>,
    onDismiss: () -> Unit,
    onSelect: (AuthMethod) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Выберите способ входа") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                methods.forEach { method ->
                    Surface(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelect(method) }
                                .zenithPointerHand(),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = authMethodLabel(method),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = authMethodDescription(method),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.zenithPointerHand()) {
                Text("Отмена")
            }
        },
    )
}

@Composable
private fun AuthMethodInputDialog(
    method: AuthMethod,
    authSpec: ProviderAuthSpec,
    isSubmitting: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onOpenWebAuth: (String) -> Unit,
    onSubmit: (ProviderAuthPayload) -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    var login by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    val passwordState = rememberTextFieldState()
    val tokenState = rememberTextFieldState()

    val canSubmit =
        when (method) {
            AuthMethod.LOGIN_PASSWORD -> login.isNotBlank() && passwordState.text.isNotBlank()
            AuthMethod.COOKIES, AuthMethod.WEB_OAUTH -> secret.isNotBlank()
            AuthMethod.API_TOKEN -> tokenState.text.isNotBlank()
            AuthMethod.WEBVIEW_COOKIES -> false
        }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(authMethodLabel(method)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AuthDialogFields(
                    method = method,
                    authSpec = authSpec,
                    login = login,
                    passwordState = passwordState,
                    tokenState = tokenState,
                    secret = secret,
                    onLoginChange = { login = it },
                    onSecretChange = { secret = it },
                    onOpenExternalUrl = { url ->
                        runCatching { uriHandler.openUri(url) }.let { }
                    },
                    onOpenWebAuth = onOpenWebAuth,
                )
                errorMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = canSubmit && !isSubmitting,
                onClick = {
                    val password = passwordState.text.toString()
                    val value = if (method == AuthMethod.API_TOKEN) tokenState.text.toString() else secret
                    onSubmit(buildAuthPayload(method, login, password, value))
                },
                modifier = Modifier.zenithPointerHand(),
            ) {
                Text(if (isSubmitting) "Вход..." else "Продолжить")
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isSubmitting,
                onClick = onDismiss,
                modifier = Modifier.zenithPointerHand(),
            ) {
                Text("Отмена")
            }
        },
    )
}

@Composable
private fun AuthDialogFields(
    method: AuthMethod,
    authSpec: ProviderAuthSpec,
    login: String,
    passwordState: TextFieldState,
    tokenState: TextFieldState,
    secret: String,
    onLoginChange: (String) -> Unit,
    onSecretChange: (String) -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    onOpenWebAuth: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (method) {
            AuthMethod.LOGIN_PASSWORD -> {
                OutlinedTextField(
                    value = login,
                    onValueChange = onLoginChange,
                    label = { Text("Логин") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedSecureTextField(
                    state = passwordState,
                    label = { Text("Пароль") },
                    textObfuscationMode = TextObfuscationMode.RevealLastTyped,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            AuthMethod.COOKIES -> {
                authSpec.cookieHint?.let { hint ->
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = secret,
                    onValueChange = onSecretChange,
                    label = { Text("Cookie") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            AuthMethod.API_TOKEN -> {
                val tokenUrl = authSpec.tokenUrl
                if (!tokenUrl.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = { onOpenExternalUrl(tokenUrl) },
                        modifier = Modifier.zenithPointerHand(),
                    ) {
                        Text("Получить токен на сайте")
                    }
                }
                OutlinedSecureTextField(
                    state = tokenState,
                    label = { Text("Токен доступа") },
                    textObfuscationMode = TextObfuscationMode.RevealLastTyped,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            AuthMethod.WEB_OAUTH -> {
                val oauthUrl = authSpec.oauthUrl
                if (!oauthUrl.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = {
                            if (authSpec.webViewUrl != null) {
                                onOpenWebAuth(oauthUrl)
                            } else {
                                onOpenExternalUrl(oauthUrl)
                            }
                        },
                        modifier = Modifier.zenithPointerHand(),
                    ) {
                        Text("Открыть страницу авторизации")
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                OutlinedTextField(
                    value = secret,
                    onValueChange = onSecretChange,
                    label = { Text("Код или URL после входа") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            AuthMethod.WEBVIEW_COOKIES -> Unit
        }
    }
}

private fun buildAuthPayload(
    method: AuthMethod,
    login: String,
    password: String,
    secret: String,
): ProviderAuthPayload =
    when (method) {
        AuthMethod.LOGIN_PASSWORD -> ProviderAuthPayload(login = login.trim(), password = password)

        AuthMethod.COOKIES -> ProviderAuthPayload(cookies = secret.trim())

        AuthMethod.API_TOKEN -> ProviderAuthPayload(token = secret.trim())

        AuthMethod.WEB_OAUTH -> {
            val params = parseOAuthInputParams(secret)
            ProviderAuthPayload(
                code = params["code"] ?: secret.trim(),
                token = params["access_token"],
                params = params,
            )
        }

        AuthMethod.WEBVIEW_COOKIES -> ProviderAuthPayload()
    }

private fun authMethodLabel(method: AuthMethod): String =
    when (method) {
        AuthMethod.WEB_OAUTH -> "OAuth2"
        AuthMethod.WEBVIEW_COOKIES -> "WebView"
        AuthMethod.LOGIN_PASSWORD -> "Логин и пароль"
        AuthMethod.COOKIES -> "Cookies"
        AuthMethod.API_TOKEN -> "Токен доступа"
    }

private fun authMethodDescription(method: AuthMethod): String =
    when (method) {
        AuthMethod.WEB_OAUTH -> "Открыть страницу входа и вставить код или ссылку возврата"
        AuthMethod.WEBVIEW_COOKIES -> "Войти во встроенном браузере и сохранить сессию"
        AuthMethod.LOGIN_PASSWORD -> "Обычный вход по логину и паролю"
        AuthMethod.COOKIES -> "Вставить строку Cookie из браузера"
        AuthMethod.API_TOKEN -> "Ввести персональный API или Access Token"
    }
