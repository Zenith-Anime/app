package com.ineedmypills.zenith.data.repository

import androidx.datastore.core.DataStore
import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.data.GoogleDriveManager
import com.ineedmypills.zenith.data.local.dao.ZenithWatchHistoryDao
import com.ineedmypills.zenith.data.local.entity.WatchHistoryEntity
import com.ineedmypills.zenith.data.preferences.DataStorePreferencesStore
import com.ineedmypills.zenith.di.AppScope
import com.ineedmypills.zenith.domain.model.AppPreferences
import com.ineedmypills.zenith.domain.model.SettingsDto
import com.ineedmypills.zenith.domain.model.ThemeSettingsDelegate
import com.ineedmypills.zenith.domain.model.VapourSynthEnvironmentProber
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.AppearanceSettingsRepository
import com.ineedmypills.zenith.domain.repository.AudioSettingsRepository
import com.ineedmypills.zenith.domain.repository.FeedbackSettingsRepository
import com.ineedmypills.zenith.domain.repository.NetworkSettingsRepository
import com.ineedmypills.zenith.domain.repository.PlaybackSettingsRepository
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.domain.repository.SourceSettingsRepository
import com.ineedmypills.zenith.domain.repository.SubtitleSettingsRepository
import com.ineedmypills.zenith.domain.repository.VideoQualitySettingsRepository
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import me.tatarka.inject.annotations.Inject
import okio.IOException
import kotlin.time.Clock

@AppScope
@Inject
public open class PlayerSettingsRepositoryImpl(
    public val dataStore: DataStore<AppPreferences>,
    public val watchHistoryDao: ZenithWatchHistoryDao,
    public val themeSettingsDelegateLazy: () -> ThemeSettingsDelegate,
    private val googleDriveManagerLazy: () -> GoogleDriveManager,
    public val applicationScope: CoroutineScope,
    public val appDispatchers: AppDispatchers,
    public val vapourSynthProber: VapourSynthEnvironmentProber? = null,
    public val preferencesStore: DataStorePreferencesStore =
    DataStorePreferencesStore(dataStore, applicationScope, appDispatchers),
    private val playbackDelegate: PlaybackSettingsRepository = PlaybackSettingsRepositoryImpl(preferencesStore),
    private val videoQualityDelegate: VideoQualitySettingsRepository = VideoQualitySettingsRepositoryImpl(
        preferencesStore,
        vapourSynthProber,
        applicationScope,
        appDispatchers,
    ),
    private val audioDelegate: AudioSettingsRepository = AudioSettingsRepositoryImpl(preferencesStore),
    private val subtitleDelegate: SubtitleSettingsRepository = SubtitleSettingsRepositoryImpl(preferencesStore),
    private val networkDelegate: NetworkSettingsRepository = NetworkSettingsRepositoryImpl(preferencesStore),
    private val appearanceDelegate: AppearanceSettingsRepository = AppearanceSettingsRepositoryImpl(preferencesStore),
    private val sourceDelegate: SourceSettingsRepository = SourceSettingsRepositoryImpl(preferencesStore),
    private val feedbackDelegate: FeedbackSettingsRepository = FeedbackSettingsRepositoryImpl(preferencesStore),
) : PlayerSettingsRepository,
    PlaybackSettingsRepository by playbackDelegate,
    VideoQualitySettingsRepository by videoQualityDelegate,
    AudioSettingsRepository by audioDelegate,
    SubtitleSettingsRepository by subtitleDelegate,
    NetworkSettingsRepository by networkDelegate,
    AppearanceSettingsRepository by appearanceDelegate,
    SourceSettingsRepository by sourceDelegate,
    FeedbackSettingsRepository by feedbackDelegate {
    private val logger = Logger.withTag("PlayerSettingsRepositoryImpl")
    public val preferences: StateFlow<AppPreferences> get() = preferencesStore.preferences
    private var isRestoring: Boolean = false
    private var syncJob: Job? = null

    init {
        preferencesStore.onMutated = { triggerSync() }
        applicationScope.launch(appDispatchers.io) {
            runCatching {
                googleDriveManagerLazy().setPlayerSettingsRepository { this@PlayerSettingsRepositoryImpl }
            }.let { }
        }
        checkVapourSynthEnvironment()
    }

    override suspend fun savePosition(
        animeId: Int,
        episodeNumber: Int,
        position: Long,
    ) {
        if (position <= 0) return
        val now = Clock.System.now().toEpochMilliseconds()
        val entity = watchHistoryDao.getWatchHistory(animeId.toString(), episodeNumber)
        if (entity != null) {
            watchHistoryDao.insertWatchHistory(entity.copy(position = position, timestamp = now))
        } else {
            watchHistoryDao.insertWatchHistory(
                WatchHistoryEntity(
                    animeId = animeId,
                    episodeNumber = episodeNumber,
                    position = position,
                    duration = 0,
                    timestamp = now,
                ),
            )
        }
    }

    override suspend fun getPosition(
        animeId: Int,
        episodeNumber: Int,
    ): Long = watchHistoryDao.getWatchHistory(animeId.toString(), episodeNumber)?.position ?: 0L

    override suspend fun saveDuration(
        animeId: Int,
        episodeNumber: Int,
        duration: Long,
    ) {
        if (duration <= 0) return
        val now = Clock.System.now().toEpochMilliseconds()
        val entity = watchHistoryDao.getWatchHistory(animeId.toString(), episodeNumber)
        if (entity != null) {
            watchHistoryDao.insertWatchHistory(entity.copy(duration = duration, timestamp = now))
        } else {
            watchHistoryDao.insertWatchHistory(
                WatchHistoryEntity(
                    animeId = animeId,
                    episodeNumber = episodeNumber,
                    position = 0,
                    duration = duration,
                    timestamp = now,
                ),
            )
        }
    }

    override suspend fun getDuration(
        animeId: Int,
        episodeNumber: Int,
    ): Long = watchHistoryDao.getWatchHistory(animeId.toString(), episodeNumber)?.duration ?: 0L

    override fun savePositionAsync(
        animeId: Int,
        episodeNumber: Int,
        position: Long,
    ) {
        applicationScope.launch(appDispatchers.io) { savePosition(animeId, episodeNumber, position) }
    }

    override fun savePositionAsync(
        animeId: Int,
        episodeNumber: Int,
        position: Long,
        duration: Long,
    ) {
        if (position <= 0) return
        applicationScope.launch(appDispatchers.io) {
            val now = Clock.System.now().toEpochMilliseconds()
            val entity = watchHistoryDao.getWatchHistory(animeId.toString(), episodeNumber)
            if (entity != null) {
                watchHistoryDao.insertWatchHistory(entity.copy(position = position, duration = duration, timestamp = now))
            } else {
                watchHistoryDao.insertWatchHistory(
                    WatchHistoryEntity(
                        animeId = animeId,
                        episodeNumber = episodeNumber,
                        position = position,
                        duration = duration,
                        timestamp = now,
                    ),
                )
            }
        }
    }

    override suspend fun getLastWatchedEpisode(animeId: Int): Int? = watchHistoryDao.getLastWatchedEpisode(animeId.toString())

    override fun getAllWatchedPositions(animeId: Int): Flow<Map<Int, Long>> =
        watchHistoryDao.getAllWatchHistoryForAnime(animeId.toString()).map { list ->
            list.associate { it.episodeNumber to it.position }
        }

    override fun getAllEpisodeDurations(animeId: Int): Flow<Map<Int, Long>> =
        watchHistoryDao.getAllWatchHistoryForAnime(animeId.toString()).map { list ->
            list.associate { it.episodeNumber to it.duration }
        }

    override fun triggerSync() {
        if (isRestoring) return
        syncJob?.cancel()
        syncJob = applicationScope.launch(appDispatchers.io) {
            delay(1500L)
            val driveManager = googleDriveManagerLazy()
            runSyncStep("auto-sync bookmarks") { driveManager.syncBookmarks() }
            runSyncStep("auto-sync upload settings") { driveManager.uploadSettings(getSettingsAsDto()) }
        }
    }

    private suspend fun runSyncStep(
        stepName: String,
        action: suspend () -> Unit,
    ) {
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            logger.w(e) { "PlayerSettingsRepositoryImpl: $stepName failed" }
        } catch (e: SerializationException) {
            logger.w(e) { "PlayerSettingsRepositoryImpl: $stepName failed" }
        } catch (e: ResponseException) {
            logger.w(e) { "PlayerSettingsRepositoryImpl: $stepName failed" }
        } catch (e: IllegalArgumentException) {
            logger.w(e) { "PlayerSettingsRepositoryImpl: $stepName failed" }
        } catch (e: IllegalStateException) {
            logger.w(e) { "PlayerSettingsRepositoryImpl: $stepName failed" }
        }
    }

    override suspend fun getSettingsAsDto(): SettingsDto {
        val prefs = preferencesStore.preferences.value
        val theme = themeSettingsDelegateLazy()
        val allHistory = watchHistoryDao.getAllWatchHistory().firstOrNull().orEmpty()
        return buildSettingsDto(prefs, theme, allHistory)
    }

    override suspend fun updateFromDto(dto: SettingsDto) {
        isRestoring = true
        try {
            applyDtoToTheme(themeSettingsDelegateLazy(), dto)
            preferencesStore.updatePreferences { current -> applyDtoToPreferences(current, dto) }
            if (dto.watchHistory.isNotEmpty()) {
                dto.watchHistory.forEach { item ->
                    watchHistoryDao.insertWatchHistory(
                        WatchHistoryEntity(
                            animeId = item.animeId,
                            episodeNumber = item.episodeNumber,
                            position = item.position,
                            duration = item.duration,
                            timestamp = item.timestamp,
                        ),
                    )
                }
            }
        } finally {
            isRestoring = false
        }
    }
}
