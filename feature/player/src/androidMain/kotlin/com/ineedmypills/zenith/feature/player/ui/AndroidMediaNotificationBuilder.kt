package com.ineedmypills.zenith.feature.player.ui

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.media.session.MediaSession
import com.ineedmypills.zenith.feature.player.session.MediaSessionMetadata
import com.ineedmypills.zenith.feature.player.session.MediaSessionPlaybackState

internal data class MediaNotificationActions(
    val playPause: String,
    val previous: String,
    val next: String,
    val stop: String,
)

internal data class MediaNotificationContent(
    val token: MediaSession.Token,
    val metadata: MediaSessionMetadata,
    val state: MediaSessionPlaybackState,
    val artwork: Bitmap?,
    val subtitleText: String,
    val actions: MediaNotificationActions,
)

internal object AndroidMediaNotificationBuilder {
    fun build(
        context: Context,
        content: MediaNotificationContent,
    ): Notification {
        val style = Notification.MediaStyle().setMediaSession(content.token)
        val builder =
            Notification
                .Builder(context, ZenithMediaPlaybackService.CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(content.metadata.title)
                .setContentText(content.subtitleText)
                .setOngoing(content.state.isPlaying)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(createContentIntent(context))
                .setDeleteIntent(broadcastPendingIntent(context, content.actions.stop, 13))

        val compactIndices = addActions(context, builder, content.state, content.actions)
        when (compactIndices.size) {
            1 -> style.setShowActionsInCompactView(compactIndices[0])
            2 -> style.setShowActionsInCompactView(compactIndices[0], compactIndices[1])
            3 -> style.setShowActionsInCompactView(compactIndices[0], compactIndices[1], compactIndices[2])
        }
        builder.setStyle(style)
        content.artwork?.let(builder::setLargeIcon)
        return builder.build()
    }

    private fun createContentIntent(context: Context): PendingIntent? =
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { launchIntent ->
            PendingIntent.getActivity(
                context,
                0,
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

    private fun addActions(
        context: Context,
        builder: Notification.Builder,
        state: MediaSessionPlaybackState,
        actions: MediaNotificationActions,
    ): List<Int> {
        var index = 0
        val compact = mutableListOf<Int>()
        if (state.canGoPrevious) {
            builder.addAction(makeAction(context, android.R.drawable.ic_media_previous, "Previous", actions.previous, 11))
            compact += index++
        }
        val playPauseIcon =
            if (state.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val playPauseTitle = if (state.isPlaying) "Pause" else "Play"
        builder.addAction(makeAction(context, playPauseIcon, playPauseTitle, actions.playPause, 10))
        compact += index++
        if (state.canGoNext) {
            builder.addAction(makeAction(context, android.R.drawable.ic_media_next, "Next", actions.next, 12))
            compact += index
        }
        return compact
    }

    private fun makeAction(
        context: Context,
        iconRes: Int,
        title: String,
        action: String,
        requestCode: Int,
    ): Notification.Action =
        Notification.Action
            .Builder(
                Icon.createWithResource(context, iconRes),
                title,
                broadcastPendingIntent(context, action, requestCode),
            ).build()

    private fun broadcastPendingIntent(
        context: Context,
        action: String,
        requestCode: Int,
    ): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            requestCode,
            Intent(action).setPackage(context.packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}
