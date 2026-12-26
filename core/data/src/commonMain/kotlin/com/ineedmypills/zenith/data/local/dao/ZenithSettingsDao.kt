package com.ineedmypills.zenith.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.ineedmypills.zenith.data.local.MediaExternalIdEntity
import com.ineedmypills.zenith.data.local.ProviderSettingEntity
import com.ineedmypills.zenith.data.local.SettingsEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

@Dao
public interface ZenithSettingsDao {
    @Query("SELECT settingValue FROM settingsEntity WHERE `key` = :key LIMIT 1")
    public suspend fun getSettingValue(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun insertSetting(setting: SettingsEntity)

    @Query("DELETE FROM settingsEntity WHERE `key` = :key")
    public suspend fun deleteSetting(key: String)

    @Query("SELECT * FROM settingsEntity")
    public suspend fun getAllSettings(): List<SettingsEntity>

    @Query("SELECT * FROM settingsEntity")
    public fun observeAllSettingsFlow(): Flow<List<SettingsEntity>>

    @Query("SELECT settingValue FROM settingsEntity WHERE `key` = :key LIMIT 1")
    public fun observeSetting(key: String): Flow<String?>

    // Provider settings
    @Query("SELECT value FROM provider_setting WHERE providerId = :providerId AND `key` = :key LIMIT 1")
    public suspend fun getProviderSetting(
        providerId: String,
        key: String
    ): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun insertProviderSetting(setting: ProviderSettingEntity)

    public suspend fun insertProviderSetting(
        providerId: String,
        key: String,
        value: String
    ) {
        insertProviderSetting(ProviderSettingEntity(providerId, key, value))
    }

    @Query("SELECT * FROM provider_setting WHERE providerId = :providerId")
    public suspend fun getAllProviderSettings(providerId: String): List<ProviderSettingEntity>

    @Query("SELECT * FROM provider_setting")
    public fun observeAllProviderSettings(): Flow<List<ProviderSettingEntity>>

    @Query("SELECT * FROM provider_setting")
    public suspend fun getAllProviderSettingsEntities(): List<ProviderSettingEntity>

    public suspend fun getAllProviderSettings(): Map<String, Map<String, String>> =
        getAllProviderSettingsEntities()
            .groupBy { it.providerId }
            .mapValues { (_, settings) -> settings.associate { it.key to it.value } }

    @Query("SELECT value FROM provider_setting WHERE providerId = :providerId AND `key` = :key LIMIT 1")
    public fun observeProviderSetting(
        providerId: String,
        key: String
    ): Flow<String?>

    @Query("DELETE FROM provider_setting WHERE providerId = :providerId AND `key` = :key")
    public suspend fun deleteProviderSetting(
        providerId: String,
        key: String
    )

    @Query("DELETE FROM provider_setting WHERE providerId = :providerId")
    public suspend fun deleteAllProviderSettings(providerId: String)

    // Media external id
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun insertExternalId(externalId: MediaExternalIdEntity)

    public suspend fun insertExternalId(
        mediaId: String,
        providerId: String,
        externalId: String
    ) {
        insertExternalId(MediaExternalIdEntity(mediaId, providerId, externalId))
    }

    @Query("SELECT externalId FROM media_external_id WHERE mediaId = :mediaId AND providerId = :providerId LIMIT 1")
    public suspend fun getExternalId(
        mediaId: String,
        providerId: String
    ): String?

    @Query("SELECT * FROM media_external_id WHERE mediaId = :mediaId")
    public suspend fun getExternalIdsForMedia(mediaId: String): List<MediaExternalIdEntity>

    @Query("SELECT mediaId FROM media_external_id WHERE providerId = :providerId AND externalId = :externalId LIMIT 1")
    public suspend fun getMediaIdByExternalId(
        providerId: String,
        externalId: String
    ): String?

    @Query("DELETE FROM media_external_id WHERE mediaId = :mediaId")
    public suspend fun deleteExternalIdsForMedia(mediaId: String)

    // Synchronous helper wrappers for constructor callers.
    public fun getString(
        key: String,
        default: String = ""
    ): String = runBlocking { getSettingValue(key) } ?: default

    public fun getBoolean(
        key: String,
        default: Boolean = false
    ): Boolean {
        val valStr = runBlocking { getSettingValue(key) } ?: return default
        return valStr.toBooleanStrictOrNull() ?: default
    }

    public fun getInt(
        key: String,
        default: Int = 0
    ): Int {
        val valStr = runBlocking { getSettingValue(key) } ?: return default
        return valStr.toIntOrNull() ?: default
    }

    public fun getLong(
        key: String,
        default: Long = 0L
    ): Long {
        val valStr = runBlocking { getSettingValue(key) } ?: return default
        return valStr.toLongOrNull() ?: default
    }

    public fun getFloat(
        key: String,
        default: Float = 0f
    ): Float {
        val valStr = runBlocking { getSettingValue(key) } ?: return default
        return valStr.toFloatOrNull() ?: default
    }

    public fun putString(
        key: String,
        value: String
    ) {
        runBlocking { insertSetting(SettingsEntity(key, value)) }
    }

    public fun putBoolean(
        key: String,
        value: Boolean
    ) {
        runBlocking { insertSetting(SettingsEntity(key, value.toString())) }
    }

    public fun putInt(
        key: String,
        value: Int
    ) {
        runBlocking { insertSetting(SettingsEntity(key, value.toString())) }
    }

    public fun putLong(
        key: String,
        value: Long
    ) {
        runBlocking { insertSetting(SettingsEntity(key, value.toString())) }
    }

    public fun putFloat(
        key: String,
        value: Float
    ) {
        runBlocking { insertSetting(SettingsEntity(key, value.toString())) }
    }

    public fun remove(key: String) {
        runBlocking { deleteSetting(key) }
    }

    public fun getAllSettingsList(): List<SettingsEntity> = runBlocking { getAllSettings() }

    public fun observeAllSettings(): Flow<Map<String, String>> = observeAllSettingsFlow().map { list ->
        list.associate { entry -> entry.key to entry.settingValue }
    }

    public fun isFeedbackDisabled(): Boolean = getBoolean(KEY_FEEDBACK_DISABLED, false)

    public fun setFeedbackDisabled(disabled: Boolean = true) {
        putBoolean(KEY_FEEDBACK_DISABLED, disabled)
    }

    public fun isFeedbackPostponed(): Boolean {
        val postponedUntil = getLong(KEY_FEEDBACK_POSTPONED_UNTIL, 0L)
        val now = kotlin.time.Clock.System
            .now()
            .toEpochMilliseconds()
        return now < postponedUntil
    }

    public fun postponeFeedback(days: Int = DEFAULT_POSTPONE_DAYS) {
        val now = kotlin.time.Clock.System
            .now()
            .toEpochMilliseconds()
        val postponedUntil = now + (days * 86_400_000L)
        putLong(KEY_FEEDBACK_POSTPONED_UNTIL, postponedUntil)
    }

    public fun getEpisodesWatchedCount(): Int = getInt(KEY_EPISODES_WATCHED_COUNT, 0)

    public fun recordEpisodeCompleted(): Int {
        val newCount = getEpisodesWatchedCount() + 1
        putInt(KEY_EPISODES_WATCHED_COUNT, newCount)
        return newCount
    }

    public fun getBookmarksAddedCount(): Int = getInt(KEY_BOOKMARKS_ADDED_COUNT, 0)

    public fun recordBookmarkAdded(): Int {
        val newCount = getBookmarksAddedCount() + 1
        putInt(KEY_BOOKMARKS_ADDED_COUNT, newCount)
        return newCount
    }

    public fun shouldShowDopamineFeedback(): Boolean {
        if (isFeedbackDisabled()) return false
        if (isFeedbackPostponed()) return false
        val episodes = getEpisodesWatchedCount()
        val bookmarks = getBookmarksAddedCount()
        return episodes >= MIN_ENGAGEMENT_THRESHOLD || bookmarks >= MIN_ENGAGEMENT_THRESHOLD
    }

    public fun recordFeedbackPromptDismissed() {
        postponeFeedback(DEFAULT_POSTPONE_DAYS)
    }

    public companion object {
        public const val KEY_FEEDBACK_DISABLED: String = "feedback_prompt_disabled"
        public const val KEY_FEEDBACK_POSTPONED_UNTIL: String = "feedback_prompt_postponed_until"
        public const val KEY_EPISODES_WATCHED_COUNT: String = "feedback_episodes_watched_count"
        public const val KEY_BOOKMARKS_ADDED_COUNT: String = "feedback_bookmarks_added_count"
        public const val MIN_ENGAGEMENT_THRESHOLD: Int = 3
        public const val DEFAULT_POSTPONE_DAYS: Int = 14
    }
}
