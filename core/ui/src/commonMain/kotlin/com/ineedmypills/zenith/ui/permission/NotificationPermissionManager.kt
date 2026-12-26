package com.ineedmypills.zenith.ui.permission

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf

public interface NotificationPermissionManager {
    public fun isPermissionGranted(): Boolean

    public fun isChannelBlocked(channelId: String): Boolean

    public fun openSystemNotificationSettings()

    public fun openChannelNotificationSettings(channelId: String)
}

public val LocalNotificationPermissionManager: ProvidableCompositionLocal<NotificationPermissionManager> =
    compositionLocalOf<NotificationPermissionManager> {
        object : NotificationPermissionManager {
            override fun isPermissionGranted(): Boolean = true

            override fun isChannelBlocked(channelId: String): Boolean = false

            override fun openSystemNotificationSettings() {}

            override fun openChannelNotificationSettings(channelId: String) {}
        }
    }
