package com.ineedmypills.zenith.ui.compatibility

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import com.ineedmypills.zenith.domain.model.DeviceCapabilities
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentSetOf

/**
 * Provides the active [DeviceCapabilities] snapshot to shared UI composables.
 */
public val LocalDeviceCapabilities: ProvidableCompositionLocal<DeviceCapabilities> =
    compositionLocalOf { DeviceCapabilities() }

/**
 * Probes and remembers the platform [DeviceCapabilities] snapshot for the current composition.
 */
@Composable
public expect fun rememberPlatformDeviceCapabilities(
    isPowerSaveMode: Boolean = false,
    isOffline: Boolean = false,
    isOfflineModeUserEnabled: Boolean = false,
    isMeteredNetwork: Boolean = false,
    hasMpvEngine: Boolean = true,
    hasVapourSynth: Boolean = false,
    vapourSynthMissingDetail: String? = null,
    notificationsGranted: Boolean = true,
    blockedNotificationChannels: ImmutableSet<String> = persistentSetOf(),
    thermalHeadroomScore: Float = 0f,
    isInPipMode: Boolean = false,
): DeviceCapabilities
