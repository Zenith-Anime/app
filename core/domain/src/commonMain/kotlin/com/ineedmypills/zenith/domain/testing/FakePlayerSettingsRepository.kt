package com.ineedmypills.zenith.domain.testing

import com.ineedmypills.zenith.domain.model.SettingsDto
import com.ineedmypills.zenith.domain.repository.AppearanceSettingsRepository
import com.ineedmypills.zenith.domain.repository.AudioSettingsRepository
import com.ineedmypills.zenith.domain.repository.NetworkSettingsRepository
import com.ineedmypills.zenith.domain.repository.PlaybackSettingsRepository
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.domain.repository.SourceSettingsRepository
import com.ineedmypills.zenith.domain.repository.SubtitleSettingsRepository
import com.ineedmypills.zenith.domain.repository.VideoQualitySettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

public class FakePlayerSettingsRepository private constructor(
    private val playbackDelegate: FakePlaybackSettingsDelegate,
    private val videoQualityDelegate: FakeVideoQualitySettingsDelegate,
    audioDelegate: FakeAudioSettingsDelegate,
    private val subtitleDelegate: FakeSubtitleSettingsDelegate,
    private val networkDelegate: FakeNetworkSettingsDelegate,
    appearanceDelegate: FakeAppearanceSettingsDelegate,
    private val sourceDelegate: FakeSourceSettingsDelegate,
) : PlayerSettingsRepository,
    PlaybackSettingsRepository by playbackDelegate,
    VideoQualitySettingsRepository by videoQualityDelegate,
    AudioSettingsRepository by audioDelegate,
    SubtitleSettingsRepository by subtitleDelegate,
    NetworkSettingsRepository by networkDelegate,
    AppearanceSettingsRepository by appearanceDelegate,
    SourceSettingsRepository by sourceDelegate {
    public constructor() : this(
        playbackDelegate = FakePlaybackSettingsDelegate(),
        videoQualityDelegate = FakeVideoQualitySettingsDelegate(),
        audioDelegate = FakeAudioSettingsDelegate(),
        subtitleDelegate = FakeSubtitleSettingsDelegate(),
        networkDelegate = FakeNetworkSettingsDelegate(),
        appearanceDelegate = FakeAppearanceSettingsDelegate(),
        sourceDelegate = FakeSourceSettingsDelegate(),
    )

    public fun updateActiveStreamingSources(sources: Set<String>) {
        setActiveStreamingSources(sources)
    }

    public var triggerSyncCalls: Int = 0

    override fun triggerSync() {
        triggerSyncCalls++
    }

    public val positions: MutableMap<Pair<Int, Int>, Long> = mutableMapOf()
    public val durations: MutableMap<Pair<Int, Int>, Long> = mutableMapOf()

    override suspend fun savePosition(
        animeId: Int,
        episodeNumber: Int,
        position: Long,
    ) {
        positions[animeId to episodeNumber] = position
    }

    override suspend fun getPosition(
        animeId: Int,
        episodeNumber: Int,
    ): Long = positions[animeId to episodeNumber] ?: 0L

    override suspend fun saveDuration(
        animeId: Int,
        episodeNumber: Int,
        duration: Long,
    ) {
        durations[animeId to episodeNumber] = duration
    }

    override suspend fun getDuration(
        animeId: Int,
        episodeNumber: Int,
    ): Long = durations[animeId to episodeNumber] ?: 0L

    override fun savePositionAsync(
        animeId: Int,
        episodeNumber: Int,
        position: Long,
    ) {
        positions[animeId to episodeNumber] = position
    }

    override fun savePositionAsync(
        animeId: Int,
        episodeNumber: Int,
        position: Long,
        duration: Long,
    ) {
        positions[animeId to episodeNumber] = position
        durations[animeId to episodeNumber] = duration
    }

    public val customLastWatchedEpisodes: MutableMap<Int, Int> = mutableMapOf()

    override suspend fun getLastWatchedEpisode(animeId: Int): Int? =
        customLastWatchedEpisodes[animeId] ?: positions.keys
            .filter { it.first == animeId }
            .maxByOrNull { it.second }
            ?.second

    override fun getAllWatchedPositions(animeId: Int): Flow<Map<Int, Long>> = flowOf(
        positions.filterKeys { key -> key.first == animeId }.mapKeys { it.key.second },
    )

    override fun getAllEpisodeDurations(animeId: Int): Flow<Map<Int, Long>> = flowOf(
        durations.filterKeys { key -> key.first == animeId }.mapKeys { it.key.second },
    )

    public var customSettingsDto: SettingsDto? = null
    public var updatedDto: SettingsDto? = null

    override suspend fun getSettingsAsDto(): SettingsDto =
        customSettingsDto ?: SettingsDto(
            playbackMode = playbackMode.value.name,
            skipType = skipType.value,
            skipProvider = skipProvider.value,
            skipStep = skipStep.value,
            seekStep = seekStep.value,
            skipOpeningEnabled = skipOpeningEnabled.value,
            skipEndingEnabled = skipEndingEnabled.value,
            posterProvider = posterProvider.value,
            sourceProvider = sourceProvider.value,
            activeStreamingSources = activeStreamingSources.value,
            filterGarbagePlayers = filterGarbagePlayers.value,
            userAgent = userAgent.value,
            isLegalAccepted = isLegalAccepted.value,
            maxRating = maxRating.value,
            showHentai = showHentai.value,
            isAdultConfirmed = isAdultConfirmed.value,
            playerHorizontalOnly = playerHorizontalOnly.value,
            gestureBrightnessEnabled = gestureBrightnessEnabled.value,
            gestureVolumeEnabled = gestureVolumeEnabled.value,
            gestureSeekEnabled = gestureSeekEnabled.value,
            showSkipSegmentsOnTimeline = showSkipSegmentsOnTimeline.value,
            playbackSpeed = playbackSpeed.value,
            proxyEnabled = proxyEnabled.value,
            proxyHost = proxyHost.value,
            proxyPort = proxyPort.value,
            proxyUsername = proxyUsername.value,
            proxyPassword = proxyPassword.value,
            proxyType = proxyType.value,
            activeTorrentSources = activeTorrentSources.value,
            maxCacheSize = maxCacheSize.value,
            updatedAt = 0L,
        )

    override suspend fun updateFromDto(dto: SettingsDto) {
        updatedDto = dto
        playbackDelegate.applyFromDto(dto)
        videoQualityDelegate.applyFromDto(dto)
        subtitleDelegate.applyFromDto(dto)
        networkDelegate.applyFromDto(dto)
        sourceDelegate.applyFromDto(dto)
    }

    public var isFeedbackDisabledValue: Boolean = false
    public var isFeedbackPostponedValue: Boolean = false
    public var shouldShowDopamineFeedbackValue: Boolean = false
    public var recordBookmarkAddedResult: Int = 0
    public var recordBookmarkAddedCalls: Int = 0
    public var postponeFeedbackDays: Int? = null

    override fun isFeedbackDisabled(): Boolean = isFeedbackDisabledValue

    override fun setFeedbackDisabled(disabled: Boolean) {
        isFeedbackDisabledValue = disabled
    }

    override fun isFeedbackPostponed(): Boolean = isFeedbackPostponedValue

    override fun shouldShowDopamineFeedback(): Boolean = shouldShowDopamineFeedbackValue

    override fun recordBookmarkAdded(): Int {
        recordBookmarkAddedCalls++
        return recordBookmarkAddedResult
    }

    override fun postponeFeedback(days: Int) {
        postponeFeedbackDays = days
    }
}
