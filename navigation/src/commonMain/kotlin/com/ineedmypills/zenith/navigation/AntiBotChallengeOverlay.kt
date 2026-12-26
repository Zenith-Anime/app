package com.ineedmypills.zenith.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ineedmypills.zenith.domain.model.AntiBotChallengeRequest
import com.ineedmypills.zenith.domain.model.AntiBotClearance
import com.ineedmypills.zenith.domain.repository.AntiBotChallengeCoordinator

@OptIn(ExperimentalMaterial3Api::class)
@Composable
public fun AntiBotChallengeOverlay(
    coordinator: AntiBotChallengeCoordinator,
    modifier: Modifier = Modifier,
) {
    val request by coordinator.activeChallenge.collectAsState()
    val activeRequest = request ?: return

    Dialog(
        onDismissRequest = { coordinator.cancelChallenge() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Scaffold(
            modifier = modifier.fillMaxSize(),
            topBar = {
                TopAppBar(
                    title = { Text(activeRequest.host) },
                    navigationIcon = {
                        IconButton(onClick = { coordinator.cancelChallenge() }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                )
            },
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                PlatformAntiBotChallengeBody(
                    request = activeRequest,
                    onVerify = { coordinator.completeChallenge(it) },
                    onCancel = { coordinator.cancelChallenge() },
                )
            }
        }
    }
}

@Composable
internal expect fun PlatformAntiBotChallengeBody(
    request: AntiBotChallengeRequest,
    onVerify: (AntiBotClearance) -> Unit,
    onCancel: () -> Unit,
)
