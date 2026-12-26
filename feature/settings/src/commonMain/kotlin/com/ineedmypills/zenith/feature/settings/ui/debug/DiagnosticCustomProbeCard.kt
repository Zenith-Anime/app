package com.ineedmypills.zenith.feature.settings.ui.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ineedmypills.zenith.ui.theme.zenithShapes
import org.jetbrains.compose.resources.stringResource
import zenith.core.ui.generated.resources.Res
import zenith.core.ui.generated.resources.diagnostic_custom_probe_anime_id
import zenith.core.ui.generated.resources.diagnostic_custom_probe_checking
import zenith.core.ui.generated.resources.diagnostic_custom_probe_episode
import zenith.core.ui.generated.resources.diagnostic_custom_probe_run
import zenith.core.ui.generated.resources.diagnostic_custom_probe_source
import zenith.core.ui.generated.resources.diagnostic_custom_probe_source_hint
import zenith.core.ui.generated.resources.diagnostic_custom_probe_title
import zenith.core.ui.generated.resources.diagnostic_custom_probe_voiceover
import zenith.core.ui.generated.resources.diagnostic_custom_probe_voiceover_hint

@Composable
public fun DiagnosticCustomProbeCard(
    animeId: String,
    onAnimeIdChange: (String) -> Unit,
    sourceName: String,
    onSourceNameChange: (String) -> Unit,
    dubbingName: String,
    onDubbingNameChange: (String) -> Unit,
    episodeNumber: String,
    onEpisodeNumberChange: (String) -> Unit,
    onProbeSpecific: () -> Unit,
    isProbing: Boolean,
    isRunning: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.zenithShapes.largeIncreased,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(Res.string.diagnostic_custom_probe_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ProbeTextField(
                    value = animeId,
                    onValueChange = onAnimeIdChange,
                    label = stringResource(Res.string.diagnostic_custom_probe_anime_id),
                    placeholder = "54856",
                    modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                ProbeTextField(
                    value = sourceName,
                    onValueChange = onSourceNameChange,
                    label = stringResource(Res.string.diagnostic_custom_probe_source),
                    placeholder = stringResource(Res.string.diagnostic_custom_probe_source_hint),
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ProbeTextField(
                    value = dubbingName,
                    onValueChange = onDubbingNameChange,
                    label = stringResource(Res.string.diagnostic_custom_probe_voiceover),
                    placeholder = stringResource(Res.string.diagnostic_custom_probe_voiceover_hint),
                    modifier = Modifier.weight(1.5f),
                )
                ProbeTextField(
                    value = episodeNumber,
                    onValueChange = onEpisodeNumberChange,
                    label = stringResource(Res.string.diagnostic_custom_probe_episode),
                    placeholder = "1",
                    modifier = Modifier.weight(0.8f),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }

            Button(
                onClick = onProbeSpecific,
                enabled = !isProbing && !isRunning && animeId.isNotBlank() && sourceName.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(
                        if (isProbing) {
                            Res.string.diagnostic_custom_probe_checking
                        } else {
                            Res.string.diagnostic_custom_probe_run
                        },
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun ProbeTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
            )
        },
        placeholder = {
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodySmall,
            )
        },
        keyboardOptions = keyboardOptions,
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        singleLine = true,
    )
}
