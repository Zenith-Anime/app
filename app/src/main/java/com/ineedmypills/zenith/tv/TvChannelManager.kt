package com.ineedmypills.zenith.tv

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.sqlite.SQLiteException
import android.media.tv.TvContract
import android.os.Build
import androidx.core.net.toUri
import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.MainActivity
import com.ineedmypills.zenith.data.local.dao.ZenithAnimeCacheDao
import com.ineedmypills.zenith.data.local.dao.ZenithWatchHistoryDao
import com.ineedmypills.zenith.domain.model.AppPlatform
import com.ineedmypills.zenith.domain.model.PlatformInfoProvider
import com.ineedmypills.zenith.domain.repository.BookmarkRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope

public data class TvPreviewProgram(
    val mediaId: Int,
    val title: String,
    val description: String? = null,
    val posterUrl: String? = null,
    val episodeCount: Int? = null,
)

public class TvChannelManager(
    private val context: Context,
    private val platformInfoProvider: PlatformInfoProvider,
    bookmarkRepository: BookmarkRepository? = null,
    watchHistoryDao: ZenithWatchHistoryDao? = null,
    animeCacheDao: ZenithAnimeCacheDao? = null,
    private val sdkInt: Int = Build.VERSION.SDK_INT,
) {
    private val logger = Logger.withTag("TvChannelManager")

    @Volatile
    private var channelWriteDenied: Boolean = false

    @Volatile
    private var watchNextDenied: Boolean = false

    private val programSync = TvChannelProgramSync(
        bookmarkRepository = bookmarkRepository,
        watchHistoryDao = watchHistoryDao,
        animeCacheDao = animeCacheDao,
        onInitializeChannel = { initializeChannel() },
        onSyncPreviewPrograms = ::syncPreviewPrograms,
        onUpdateWatchNext = { mediaId, title, description, posterUrl, episodeNumber, progressMs, durationMs ->
            updateWatchNext(
                mediaId = mediaId,
                title = title,
                description = description,
                posterUrl = posterUrl,
                episodeNumber = episodeNumber,
                progressMs = progressMs,
                durationMs = durationMs,
            )
        },
        onRemoveWatchNext = ::removeWatchNext,
    )

    public val isSupported: Boolean
        get() = sdkInt >= Build.VERSION_CODES.O &&
            platformInfoProvider.platform == AppPlatform.AndroidTV

    public fun initializeChannel(channelName: String = "Zenith Recommendations") {
        runTvProviderOperation(
            isDenied = channelWriteDenied,
            onPermissionDenied = { channelWriteDenied = true },
            permissionDeniedLog = "TV preview channel permission denied (WRITE_EPG_DATA); disabling channel writes",
            failureLog = "Failed to initialize TV preview channel",
        ) {
            val existingChannelId = getExistingChannelId()
            if (existingChannelId == null) {
                createDefaultChannel(channelName)
            }
        }
    }

    public fun syncPreviewPrograms(programs: List<TvPreviewProgram>) {
        if (programs.isEmpty()) return
        runTvProviderOperation(
            isDenied = channelWriteDenied,
            onPermissionDenied = { channelWriteDenied = true },
            permissionDeniedLog = "TV preview program write permission denied (WRITE_EPG_DATA); disabling channel sync",
            failureLog = "Failed to sync TV preview programs",
        ) {
            val channelId = getExistingChannelId() ?: return
            deleteChannelPreviewPrograms(channelId)

            programs.forEach { program ->
                val viewIntent = Intent(context, MainActivity::class.java).apply {
                    action = Intent.ACTION_VIEW
                    data = "zenith://anime/${program.mediaId}".toUri()
                }
                val values = ContentValues().apply {
                    put(TvContract.PreviewPrograms.COLUMN_CHANNEL_ID, channelId)
                    put(TvContract.PreviewPrograms.COLUMN_CONTENT_ID, program.mediaId.toString())
                    put(TvContract.PreviewPrograms.COLUMN_TITLE, program.title)
                    program.description?.let { put(TvContract.PreviewPrograms.COLUMN_SHORT_DESCRIPTION, it) }
                    program.posterUrl?.let { put(TvContract.PreviewPrograms.COLUMN_POSTER_ART_URI, it) }
                    put(TvContract.PreviewPrograms.COLUMN_INTENT_URI, viewIntent.toUri(Intent.URI_INTENT_SCHEME))
                    put(TvContract.PreviewPrograms.COLUMN_TYPE, TvContract.PreviewPrograms.TYPE_TV_SERIES)
                }
                context.contentResolver.insert(TvContract.PreviewPrograms.CONTENT_URI, values)
            }
            logger.d { "Synced ${programs.size} preview programs to TV channel $channelId" }
        }
    }

    public fun updateWatchNext(
        mediaId: Int,
        title: String,
        description: String? = null,
        posterUrl: String? = null,
        episodeNumber: Int = 1,
        progressMs: Long = 0L,
        durationMs: Long = 0L,
    ) {
        runTvProviderOperation(
            isDenied = watchNextDenied,
            onPermissionDenied = { watchNextDenied = true },
            permissionDeniedLog = "TV Watch Next permission denied (WRITE_EPG_DATA); disabling Watch Next writes",
            failureLog = "Failed to update Watch Next for anime $mediaId",
        ) {
            val contentId = mediaId.toString()
            val existingId = findWatchNextProgramId(contentId)
            val values = buildWatchNextValues(
                WatchNextEntry(
                    mediaId = mediaId,
                    title = title,
                    description = description,
                    posterUrl = posterUrl,
                    episodeNumber = episodeNumber,
                    progressMs = progressMs,
                    durationMs = durationMs,
                ),
            )

            if (existingId != null) {
                val uri = TvContract.buildWatchNextProgramUri(existingId)
                context.contentResolver.update(uri, values, null, null)
                logger.d { "Updated Watch Next program for anime $mediaId" }
            } else {
                context.contentResolver.insert(TvContract.WatchNextPrograms.CONTENT_URI, values)
                logger.d { "Inserted Watch Next program for anime $mediaId" }
            }
        }
    }

    public fun removeWatchNext(mediaId: Int) {
        runTvProviderOperation(
            isDenied = watchNextDenied,
            onPermissionDenied = { watchNextDenied = true },
            permissionDeniedLog = "TV Watch Next permission denied (WRITE_EPG_DATA); disabling Watch Next removals",
            failureLog = "Failed to remove Watch Next for anime $mediaId",
        ) {
            val contentId = mediaId.toString()
            val existingId = findWatchNextProgramId(contentId)
            if (existingId != null) {
                val uri = TvContract.buildWatchNextProgramUri(existingId)
                context.contentResolver.delete(uri, null, null)
                logger.d { "Removed Watch Next program for anime $mediaId" }
            }
        }
    }

    public suspend fun syncFromDatabase() {
        if (!isSupported) return
        programSync.syncFromDatabase()
    }

    public fun startObserving(scope: CoroutineScope) {
        if (!isSupported) return
        programSync.startObserving(scope)
    }

    private inline fun runTvProviderOperation(
        isDenied: Boolean,
        onPermissionDenied: () -> Unit,
        permissionDeniedLog: String,
        failureLog: String,
        block: () -> Unit,
    ) {
        if (!isSupported || isDenied) return
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            onPermissionDenied()
            logger.d { "$permissionDeniedLog: ${e.message.orEmpty()}" }
        } catch (e: UnsupportedOperationException) {
            logger.w(e) { failureLog }
        } catch (e: IllegalArgumentException) {
            logger.w(e) { failureLog }
        } catch (e: IllegalStateException) {
            logger.w(e) { failureLog }
        } catch (e: SQLiteException) {
            logger.w(e) { failureLog }
        }
    }

    private data class WatchNextEntry(
        val mediaId: Int,
        val title: String,
        val description: String?,
        val posterUrl: String?,
        val episodeNumber: Int,
        val progressMs: Long,
        val durationMs: Long,
    )

    private fun buildWatchNextValues(entry: WatchNextEntry): ContentValues {
        val watchIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = "zenith://anime/${entry.mediaId}?episode=${entry.episodeNumber}".toUri()
        }
        val intentUri = watchIntent.toUri(Intent.URI_INTENT_SCHEME)

        return ContentValues().apply {
            put(TvContract.WatchNextPrograms.COLUMN_CONTENT_ID, entry.mediaId.toString())
            put(TvContract.WatchNextPrograms.COLUMN_TITLE, entry.title)
            entry.description?.let { put(TvContract.WatchNextPrograms.COLUMN_SHORT_DESCRIPTION, it) }
            entry.posterUrl?.let { put(TvContract.WatchNextPrograms.COLUMN_POSTER_ART_URI, it) }
            put(TvContract.WatchNextPrograms.COLUMN_INTENT_URI, intentUri)
            put(TvContract.WatchNextPrograms.COLUMN_TYPE, TvContract.PreviewPrograms.TYPE_TV_SERIES)
            put(
                TvContract.WatchNextPrograms.COLUMN_WATCH_NEXT_TYPE,
                TvContract.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE,
            )
            put(TvContract.WatchNextPrograms.COLUMN_EPISODE_DISPLAY_NUMBER, entry.episodeNumber.toString())
            put(
                TvContract.WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS,
                kotlin.time.Clock.System
                    .now()
                    .toEpochMilliseconds(),
            )
            if (entry.durationMs > 0) {
                put(TvContract.WatchNextPrograms.COLUMN_DURATION_MILLIS, entry.durationMs.toInt())
                put(TvContract.WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS, entry.progressMs.toInt())
            }
        }
    }

    private fun deleteChannelPreviewPrograms(channelId: Long) {
        // TvProvider rejects WHERE selection clauses on PreviewPrograms.CONTENT_URI; filter in-memory and delete by row URI.
        val programIds = mutableListOf<Long>()
        val cursor: Cursor? = context.contentResolver.query(
            TvContract.PreviewPrograms.CONTENT_URI,
            arrayOf(TvContract.PreviewPrograms._ID, TvContract.PreviewPrograms.COLUMN_CHANNEL_ID),
            null,
            null,
            null,
        )
        cursor?.use { rows ->
            val idIndex = rows.getColumnIndex(TvContract.PreviewPrograms._ID)
            val channelIndex = rows.getColumnIndex(TvContract.PreviewPrograms.COLUMN_CHANNEL_ID)
            if (idIndex != -1 && channelIndex != -1) {
                while (rows.moveToNext()) {
                    if (rows.getLong(channelIndex) == channelId) {
                        programIds.add(rows.getLong(idIndex))
                    }
                }
            }
        }
        programIds.forEach { programId ->
            context.contentResolver.delete(TvContract.buildPreviewProgramUri(programId), null, null)
        }
    }

    private fun createDefaultChannel(channelName: String): Long? {
        val appIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        }
        val values = ContentValues().apply {
            put(TvContract.Channels.COLUMN_TYPE, TvContract.Channels.TYPE_PREVIEW)
            put(TvContract.Channels.COLUMN_DISPLAY_NAME, channelName)
            put(TvContract.Channels.COLUMN_APP_LINK_INTENT_URI, appIntent.toUri(Intent.URI_INTENT_SCHEME))
            put(TvContract.Channels.COLUMN_INTERNAL_PROVIDER_ID, DEFAULT_CHANNEL_TAG)
        }
        val channelUri = context.contentResolver.insert(TvContract.Channels.CONTENT_URI, values) ?: return null
        val channelId = ContentUris.parseId(channelUri)
        TvContract.requestChannelBrowsable(context, channelId)
        logger.d { "Created default TV preview channel: $channelName (id=$channelId)" }
        return channelId
    }

    private fun getExistingChannelId(): Long? {
        val cursor: Cursor? = context.contentResolver.query(
            TvContract.Channels.CONTENT_URI,
            arrayOf(TvContract.Channels._ID, TvContract.Channels.COLUMN_INTERNAL_PROVIDER_ID),
            null,
            null,
            null,
        )
        return cursor?.use { rows ->
            while (rows.moveToNext()) {
                val tagIndex = rows.getColumnIndex(TvContract.Channels.COLUMN_INTERNAL_PROVIDER_ID)
                if (tagIndex != -1 && rows.getString(tagIndex) == DEFAULT_CHANNEL_TAG) {
                    val idIndex = rows.getColumnIndex(TvContract.Channels._ID)
                    if (idIndex != -1) return rows.getLong(idIndex)
                }
            }
            null
        }
    }

    private fun findWatchNextProgramId(contentId: String): Long? {
        // TvProvider forbids WHERE selection on watch_next_program; filter by COLUMN_CONTENT_ID in-memory.
        val cursor: Cursor? = context.contentResolver.query(
            TvContract.WatchNextPrograms.CONTENT_URI,
            arrayOf(
                TvContract.WatchNextPrograms._ID,
                TvContract.WatchNextPrograms.COLUMN_CONTENT_ID,
            ),
            null,
            null,
            null,
        )
        return cursor?.use { rows ->
            val idIndex = rows.getColumnIndex(TvContract.WatchNextPrograms._ID)
            val contentIdIndex = rows.getColumnIndex(TvContract.WatchNextPrograms.COLUMN_CONTENT_ID)
            if (idIndex == -1 || contentIdIndex == -1) return null
            while (rows.moveToNext()) {
                if (rows.getString(contentIdIndex) == contentId) {
                    return rows.getLong(idIndex)
                }
            }
            null
        }
    }

    private companion object {
        private const val DEFAULT_CHANNEL_TAG = "zenith_recommendations_v1"
    }
}
