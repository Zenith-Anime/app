package com.ineedmypills.zenith.domain.testing

import com.ineedmypills.zenith.domain.model.PlaybackMode
import com.ineedmypills.zenith.domain.model.PlaybackPreferences
import com.ineedmypills.zenith.domain.model.SettingsDto
import com.ineedmypills.zenith.domain.repository.PlaybackSettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class FakePlaybackSettingsDelegate : PlaybackSettingsRepository {
    private val _playbackPreferences = MutableStateFlow(PlaybackPreferences())
    override val playbackPreferences: StateFlow<PlaybackPreferences> = _playbackPreferences.asStateFlow()
    private val _playbackMode = MutableStateFlow(PlaybackMode.STREAMING)
    override val playbackMode: StateFlow<PlaybackMode> = _playbackMode.asStateFlow()
    private val _playbackSpeed = MutableStateFlow(1.0f)
    override val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()
    private val _seekStep = MutableStateFlow(10)
    override val seekStep: StateFlow<Int> = _seekStep.asStateFlow()
    private val _skipStep = MutableStateFlow(85)
    override val skipStep: StateFlow<Int> = _skipStep.asStateFlow()
    private val _skipType = MutableStateFlow("auto")
    override val skipType: StateFlow<String> = _skipType.asStateFlow()
    private val _skipOpeningEnabled = MutableStateFlow(true)
    override val skipOpeningEnabled: StateFlow<Boolean> = _skipOpeningEnabled.asStateFlow()
    private val _skipEndingEnabled = MutableStateFlow(true)
    override val skipEndingEnabled: StateFlow<Boolean> = _skipEndingEnabled.asStateFlow()
    private val _showSkipSegmentsOnTimeline = MutableStateFlow(true)
    override val showSkipSegmentsOnTimeline: StateFlow<Boolean> = _showSkipSegmentsOnTimeline.asStateFlow()
    private val _preloadNextEpisode = MutableStateFlow(true)
    override val preloadNextEpisode: StateFlow<Boolean> = _preloadNextEpisode.asStateFlow()
    private val _isOfflineMode = MutableStateFlow(false)
    override val isOfflineMode: StateFlow<Boolean> = _isOfflineMode.asStateFlow()
    private val _playerHorizontalOnly = MutableStateFlow(false)
    override val playerHorizontalOnly: StateFlow<Boolean> = _playerHorizontalOnly.asStateFlow()
    private val _autoPipEnabled = MutableStateFlow(false)
    override val autoPipEnabled: StateFlow<Boolean> = _autoPipEnabled.asStateFlow()
    private val _gestureBrightnessEnabled = MutableStateFlow(true)
    override val gestureBrightnessEnabled: StateFlow<Boolean> = _gestureBrightnessEnabled.asStateFlow()
    private val _gestureVolumeEnabled = MutableStateFlow(true)
    override val gestureVolumeEnabled: StateFlow<Boolean> = _gestureVolumeEnabled.asStateFlow()
    private val _gestureSeekEnabled = MutableStateFlow(true)
    override val gestureSeekEnabled: StateFlow<Boolean> = _gestureSeekEnabled.asStateFlow()
    private val _gestureSeekDragEnabled = MutableStateFlow(true)
    override val gestureSeekDragEnabled: StateFlow<Boolean> = _gestureSeekDragEnabled.asStateFlow()
    private val _gestureSeekDoubleTapEnabled = MutableStateFlow(true)
    override val gestureSeekDoubleTapEnabled: StateFlow<Boolean> = _gestureSeekDoubleTapEnabled.asStateFlow()
    private val _gestureHoldRequired = MutableStateFlow(false)
    override val gestureHoldRequired: StateFlow<Boolean> = _gestureHoldRequired.asStateFlow()
    private val _anamorphicCrop = MutableStateFlow(0.04f)
    override val anamorphicCrop: StateFlow<Float> = _anamorphicCrop.asStateFlow()
    private val _anamorphicSafeZone = MutableStateFlow(0.70f)
    override val anamorphicSafeZone: StateFlow<Float> = _anamorphicSafeZone.asStateFlow()
    private val _anamorphicExponent = MutableStateFlow(2.0f)
    override val anamorphicExponent: StateFlow<Float> = _anamorphicExponent.asStateFlow()
    private val _isFirstLaunch = MutableStateFlow(false)
    override val isFirstLaunch: StateFlow<Boolean> = _isFirstLaunch.asStateFlow()
    private val _isLegalAccepted = MutableStateFlow(true)
    override val isLegalAccepted: StateFlow<Boolean> = _isLegalAccepted.asStateFlow()
    private val _maxRating = MutableStateFlow("r_plus")
    override val maxRating: StateFlow<String> = _maxRating.asStateFlow()
    private val _showHentai = MutableStateFlow(false)
    override val showHentai: StateFlow<Boolean> = _showHentai.asStateFlow()
    private val _hideHentai = MutableStateFlow(true)
    override val hideHentai: StateFlow<Boolean> = _hideHentai.asStateFlow()
    private val _isAdultConfirmed = MutableStateFlow(false)
    override val isAdultConfirmed: StateFlow<Boolean> = _isAdultConfirmed.asStateFlow()
    private val _defaultBookmarkTab = MutableStateFlow("all")
    override val defaultBookmarkTab: StateFlow<String> = _defaultBookmarkTab.asStateFlow()
    private val _bookmarksListView = MutableStateFlow(false)
    override val bookmarksListView: StateFlow<Boolean> = _bookmarksListView.asStateFlow()
    private val _maxCacheSize = MutableStateFlow(10)
    override val maxCacheSize: StateFlow<Int> = _maxCacheSize.asStateFlow()
    private val _filterGarbagePlayers = MutableStateFlow(true)
    override val filterGarbagePlayers: StateFlow<Boolean> = _filterGarbagePlayers.asStateFlow()

    override fun updatePlayback(transform: (PlaybackPreferences) -> PlaybackPreferences) {
        val next = transform(_playbackPreferences.value)
        _playbackPreferences.value = next
        _playbackMode.value = next.playbackMode
        _playbackSpeed.value = next.playbackSpeed
        _seekStep.value = next.seekStep
        _skipStep.value = next.skipStep
        _skipType.value = next.skipType
        _skipOpeningEnabled.value = next.skipOpeningEnabled
        _skipEndingEnabled.value = next.skipEndingEnabled
        _showSkipSegmentsOnTimeline.value = next.showSkipSegmentsOnTimeline
        _preloadNextEpisode.value = next.preloadNextEpisode
        _isOfflineMode.value = next.isOfflineMode
        _playerHorizontalOnly.value = next.playerHorizontalOnly
        _autoPipEnabled.value = next.autoPipEnabled
        _gestureBrightnessEnabled.value = next.gestureBrightnessEnabled
        _gestureVolumeEnabled.value = next.gestureVolumeEnabled
        _gestureSeekEnabled.value = next.gestureSeekEnabled
        _gestureSeekDragEnabled.value = next.gestureSeekDragEnabled
        _gestureSeekDoubleTapEnabled.value = next.gestureSeekDoubleTapEnabled
        _gestureHoldRequired.value = next.gestureHoldRequired
        _anamorphicCrop.value = next.anamorphicCrop
        _anamorphicSafeZone.value = next.anamorphicSafeZone
        _anamorphicExponent.value = next.anamorphicExponent
        _isFirstLaunch.value = next.isFirstLaunch
        _isLegalAccepted.value = next.isLegalAccepted
        _maxRating.value = next.maxRating
        _showHentai.value = next.showHentai
        _hideHentai.value = !next.showHentai
        _isAdultConfirmed.value = next.isAdultConfirmed
        _defaultBookmarkTab.value = next.defaultBookmarkTab
        _bookmarksListView.value = next.bookmarksListView
        _maxCacheSize.value = next.maxCacheSize
        _filterGarbagePlayers.value = next.filterGarbagePlayers
    }

    fun applyFromDto(dto: SettingsDto) {
        updatePlayback { current ->
            current.copy(
                maxRating = dto.maxRating,
                showHentai = dto.showHentai,
                skipType = dto.skipType,
                skipStep = dto.skipStep,
                seekStep = dto.seekStep,
                skipOpeningEnabled = dto.skipOpeningEnabled,
                skipEndingEnabled = dto.skipEndingEnabled,
                filterGarbagePlayers = dto.filterGarbagePlayers,
                isLegalAccepted = dto.isLegalAccepted,
                playerHorizontalOnly = dto.playerHorizontalOnly,
                autoPipEnabled = dto.autoPipEnabled,
                gestureBrightnessEnabled = dto.gestureBrightnessEnabled,
                gestureVolumeEnabled = dto.gestureVolumeEnabled,
                gestureSeekEnabled = dto.gestureSeekEnabled,
                gestureSeekDragEnabled = dto.gestureSeekDragEnabled,
                gestureSeekDoubleTapEnabled = dto.gestureSeekDoubleTapEnabled,
                gestureHoldRequired = dto.gestureHoldRequired,
                showSkipSegmentsOnTimeline = dto.showSkipSegmentsOnTimeline,
                playbackSpeed = dto.playbackSpeed,
                maxCacheSize = dto.maxCacheSize,
                preloadNextEpisode = dto.preloadNextEpisode,
                defaultBookmarkTab = dto.defaultBookmarkTab,
                bookmarksListView = dto.bookmarksListView,
            )
        }
    }

    override fun setPlaybackMode(mode: PlaybackMode) {
        updatePlayback { it.copy(playbackMode = mode) }
    }

    override fun setPlaybackSpeed(speed: Float) {
        updatePlayback { it.copy(playbackSpeed = speed) }
    }

    override fun setSeekStep(seconds: Int) {
        updatePlayback { it.copy(seekStep = seconds) }
    }

    override fun setSkipStep(seconds: Int) {
        updatePlayback { it.copy(skipStep = seconds) }
    }

    override fun setSkipType(type: String) {
        updatePlayback { it.copy(skipType = type) }
    }

    override fun setSkipOpeningEnabled(enabled: Boolean) {
        updatePlayback { it.copy(skipOpeningEnabled = enabled) }
    }

    override fun setSkipEndingEnabled(enabled: Boolean) {
        updatePlayback { it.copy(skipEndingEnabled = enabled) }
    }

    override fun setShowSkipSegmentsOnTimeline(enabled: Boolean) {
        updatePlayback { it.copy(showSkipSegmentsOnTimeline = enabled) }
    }

    override fun setPreloadNextEpisode(enabled: Boolean) {
        updatePlayback { it.copy(preloadNextEpisode = enabled) }
    }

    override fun setOfflineMode(active: Boolean) {
        updatePlayback { it.copy(isOfflineMode = active) }
    }

    override fun setPlayerHorizontalOnly(enabled: Boolean) {
        updatePlayback { it.copy(playerHorizontalOnly = enabled) }
    }

    override fun setAutoPipEnabled(enabled: Boolean) {
        updatePlayback { it.copy(autoPipEnabled = enabled) }
    }

    override fun setGestureBrightnessEnabled(enabled: Boolean) {
        updatePlayback { it.copy(gestureBrightnessEnabled = enabled) }
    }

    override fun setGestureVolumeEnabled(enabled: Boolean) {
        updatePlayback { it.copy(gestureVolumeEnabled = enabled) }
    }

    override fun setGestureSeekEnabled(enabled: Boolean) {
        updatePlayback { it.copy(gestureSeekEnabled = enabled) }
    }

    override fun setGestureSeekDragEnabled(enabled: Boolean) {
        updatePlayback { it.copy(gestureSeekDragEnabled = enabled) }
    }

    override fun setGestureSeekDoubleTapEnabled(enabled: Boolean) {
        updatePlayback { it.copy(gestureSeekDoubleTapEnabled = enabled) }
    }

    override fun setGestureHoldRequired(enabled: Boolean) {
        updatePlayback { it.copy(gestureHoldRequired = enabled) }
    }

    override fun setAnamorphicCrop(crop: Float) {
        updatePlayback { it.copy(anamorphicCrop = crop) }
    }

    override fun setAnamorphicSafeZone(safeZone: Float) {
        updatePlayback { it.copy(anamorphicSafeZone = safeZone) }
    }

    override fun setAnamorphicExponent(exponent: Float) {
        updatePlayback { it.copy(anamorphicExponent = exponent) }
    }

    override fun setFirstLaunch(isFirst: Boolean) {
        updatePlayback { it.copy(isFirstLaunch = isFirst) }
    }

    override fun isFirstLaunchFlow(): Flow<Boolean> = _isFirstLaunch

    override fun setLegalAccepted(accepted: Boolean) {
        updatePlayback { it.copy(isLegalAccepted = accepted) }
    }

    override fun setMaxRating(rating: String) {
        updatePlayback { it.copy(maxRating = rating) }
    }

    override fun setShowHentai(show: Boolean) {
        updatePlayback { it.copy(showHentai = show) }
    }

    override fun setHideHentai(hide: Boolean) {
        setShowHentai(!hide)
    }

    override fun setAdultConfirmed(confirmed: Boolean) {
        updatePlayback { it.copy(isAdultConfirmed = confirmed) }
    }

    override fun setDefaultBookmarkTab(tab: String) {
        updatePlayback { it.copy(defaultBookmarkTab = tab) }
    }

    override fun setBookmarksListView(isListView: Boolean) {
        updatePlayback { it.copy(bookmarksListView = isListView) }
    }

    override fun setMaxCacheSize(gb: Int) {
        updatePlayback { it.copy(maxCacheSize = gb) }
    }

    override fun setFilterGarbagePlayers(enabled: Boolean) {
        updatePlayback { it.copy(filterGarbagePlayers = enabled) }
    }
}
