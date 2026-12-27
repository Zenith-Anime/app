package com.ineedmypills.zenith.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.domain.model.AntiBotChallengeRequest
import com.ineedmypills.zenith.domain.model.AntiBotClearance

@Composable
internal actual fun PlatformAntiBotChallengeBody(
    request: AntiBotChallengeRequest,
    onVerify: (AntiBotClearance) -> Unit,
    onCancel: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    var cookies by remember { mutableStateOf("") }
    var userAgent by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 520.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Verification required for ${request.host}",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = request.url,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = {
                    if (isSafeWebUrl(request.url)) {
                        runCatching { uriHandler.openUri(request.url) }.let { }
                    }
                },
            ) {
                Text("Open in Browser")
            }
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedTextField(
                value = cookies,
                onValueChange = { cookies = it },
                label = { Text("Cookie (cf_clearance, __ddg1_, Anubis или session)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            OutlinedTextField(
                value = userAgent,
                onValueChange = { userAgent = it },
                label = { Text("User-Agent (optional)") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            AntiBotManualActionsRow(
                canApply = normalizeCookieInput(cookies).isNotEmpty(),
                onCancel = onCancel,
                onApply = {
                    onVerify(
                        AntiBotClearance(
                            host = request.host,
                            cookies = normalizeCookieInput(cookies),
                            userAgent = userAgent.trim(),
                        ),
                    )
                },
            )
        }
    }
}

private fun normalizeCookieInput(raw: String): String =
    raw
        .trim()
        .replaceFirst(COOKIE_HEADER_PREFIX_REGEX, "")
        .replace("\r", "")
        .replace("\n", "")
        .trim()

private val COOKIE_HEADER_PREFIX_REGEX = Regex("""^cookie:\s*""", RegexOption.IGNORE_CASE)

@Composable
private fun AntiBotManualActionsRow(
    canApply: Boolean,
    onCancel: () -> Unit,
    onApply: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
    ) {
        OutlinedButton(onClick = onCancel) {
            Text("Cancel")
        }
        Button(
            onClick = onApply,
            enabled = canApply,
        ) {
            Text("Apply")
        }
    }
}
