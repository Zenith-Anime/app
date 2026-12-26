package com.ineedmypills.zenith.data.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.ineedmypills.zenith.domain.model.NotificationChannels as DomainChannels

public object NotificationChannels {
    public const val CHANNEL_DOWNLOADS_ACTIVE: String = DomainChannels.CHANNEL_DOWNLOADS_ACTIVE
    public const val CHANNEL_DOWNLOADS_COMPLETED: String = DomainChannels.CHANNEL_DOWNLOADS_COMPLETED
    public const val CHANNEL_IMPORT: String = DomainChannels.CHANNEL_IMPORT
    public const val CHANNEL_NEW_EPISODES: String = DomainChannels.CHANNEL_NEW_EPISODES
    public const val CHANNEL_NEW_SEASONS: String = DomainChannels.CHANNEL_NEW_SEASONS

    public fun createNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val channels =
            listOf(
                buildChannel(
                    id = CHANNEL_DOWNLOADS_ACTIVE,
                    name = "Активные загрузки",
                    description = "Прогресс скачивания серий в фоне",
                    importance = NotificationManager.IMPORTANCE_LOW,
                    showBadgeAndVibrate = false,
                ),
                buildChannel(
                    id = CHANNEL_DOWNLOADS_COMPLETED,
                    name = "Завершённые загрузки",
                    description = "Оповещение о готовности серии к просмотру",
                ),
                buildChannel(
                    id = CHANNEL_IMPORT,
                    name = "Импорт закладок",
                    description = "Прогресс и итоги импорта из сторонних сервисов",
                ),
                buildChannel(
                    id = CHANNEL_NEW_EPISODES,
                    name = "Новые серии",
                    description = "Выход новых эпизодов в избранной озвучке",
                ),
                buildChannel(
                    id = CHANNEL_NEW_SEASONS,
                    name = "Новые сезоны",
                    description = "Анонсы и премьеры продолжений отслеживаемых аниме",
                ),
            )

        notificationManager.createNotificationChannels(channels)
    }

    private fun buildChannel(
        id: String,
        name: String,
        description: String,
        importance: Int = NotificationManager.IMPORTANCE_DEFAULT,
        showBadgeAndVibrate: Boolean = true,
    ): NotificationChannel =
        NotificationChannel(id, name, importance).apply {
            this.description = description
            setShowBadge(showBadgeAndVibrate)
            if (showBadgeAndVibrate) {
                enableVibration(true)
            }
        }
}
