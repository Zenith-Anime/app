package com.ineedmypills.zenith.data.repository

import com.ineedmypills.zenith.data.local.entity.WatchHistoryEntity
import com.ineedmypills.zenith.domain.model.AppPreferences
import com.ineedmypills.zenith.domain.model.DarkModeConfig
import com.ineedmypills.zenith.domain.model.NetworkPreferences
import com.ineedmypills.zenith.domain.model.PlaybackMode
import com.ineedmypills.zenith.domain.model.PlaybackPreferences
import com.ineedmypills.zenith.domain.model.SettingsDto
import com.ineedmypills.zenith.domain.model.SourcePreferences
import com.ineedmypills.zenith.domain.model.SubtitlePreferences
import com.ineedmypills.zenith.domain.model.ThemeMode
import com.ineedmypills.zenith.domain.model.ThemeSettingsDelegate
import com.ineedmypills.zenith.domain.model.VideoQualityPreferences
import com.ineedmypills.zenith.domain.model.WatchHistoryDto
import kotlin.time.Clock

internal fun buildSettingsDto(
    prefs: AppPreferences,
    theme: ThemeSettingsDelegate,
    allHistory: List<WatchHistoryEntity>,
): SettingsDto {
    val pb = prefs.playback
    val vq = prefs.videoQuality
    val net = prefs.network
    val src = prefs.sources
    val sub = prefs.subtitles
    return SettingsDto(
        themeMode = theme.themeMode.value.name, amoledMode = theme.isAmoledMode.value, darkModeConfig = theme.darkModeConfig.value.name,
        immersiveMode = theme.isImmersiveModeEnabled.value, appIcon = theme.appIcon.value, isDynamicIconColorEnabled = theme.isDynamicIconColorEnabled.value,
        playbackMode = pb.playbackMode.name, skipType = pb.skipType, skipStep = pb.skipStep, seekStep = pb.seekStep,
        skipOpeningEnabled = pb.skipOpeningEnabled, skipEndingEnabled = pb.skipEndingEnabled, filterGarbagePlayers = pb.filterGarbagePlayers,
        isLegalAccepted = pb.isLegalAccepted, maxRating = pb.maxRating, showHentai = pb.showHentai, isAdultConfirmed = pb.isAdultConfirmed,
        playerHorizontalOnly = pb.playerHorizontalOnly, autoPipEnabled = pb.autoPipEnabled, gestureBrightnessEnabled = pb.gestureBrightnessEnabled,
        gestureVolumeEnabled = pb.gestureVolumeEnabled, gestureSeekEnabled = pb.gestureSeekEnabled, gestureSeekDragEnabled = pb.gestureSeekDragEnabled,
        gestureSeekDoubleTapEnabled = pb.gestureSeekDoubleTapEnabled, gestureHoldRequired = pb.gestureHoldRequired,
        showSkipSegmentsOnTimeline = pb.showSkipSegmentsOnTimeline, playbackSpeed = pb.playbackSpeed, maxCacheSize = pb.maxCacheSize,
        preloadNextEpisode = pb.preloadNextEpisode, defaultBookmarkTab = pb.defaultBookmarkTab, bookmarksListView = pb.bookmarksListView,
        skipProvider = src.skipProvider, posterProvider = src.posterProvider, sourceProvider = src.sourceProvider,
        activeStreamingSources = src.activeStreamingSources, activePosters = src.activePosters, activeSkipProviders = src.activeSkipProviders,
        posterFallbackOrder = src.posterFallbackOrder, skipFallbackOrder = src.skipFallbackOrder, sourceFallbackOrder = src.sourceFallbackOrder,
        activeTorrentSources = src.activeTorrentSources, metadataProvider = src.metadataProvider, balancerProvider = src.balancerProvider,
        activeSubtitleProviders = sub.activeSubtitleProviders, subtitleFallbackOrder = sub.subtitleFallbackOrder, userAgent = net.userAgent,
        proxyEnabled = net.proxyEnabled, proxyHost = net.proxyHost, proxyPort = net.proxyPort, proxyUsername = net.proxyUsername,
        proxyPassword = net.proxyPassword, proxyType = net.proxyType, defaultShaders = vq.defaultShaders, anime4kStrength = vq.anime4kStrength,
        hdrExposure = vq.hdrExposure, hdrContrast = vq.hdrContrast, anime4kType = vq.anime4kType, anime4kMode = vq.anime4kMode,
        anime4kDarken = vq.anime4kDarken, anime4kThin = vq.anime4kThin, anime4kDeblur = vq.anime4kDeblur,
        krigBilateralEnabled = vq.krigBilateralEnabled, casSharpenEnabled = vq.casSharpenEnabled, debandingEnabled = vq.debandingEnabled,
        decoderType = vq.decoderType, brightnessVal = vq.brightnessVal, saturationVal = vq.saturationVal, contrastVal = vq.contrastVal,
        gammaVal = vq.gammaVal, hueVal = vq.hueVal, sharpnessVal = vq.sharpnessVal, colorPreset = vq.colorPreset,
        watchHistory = allHistory.map { it.toWatchHistoryDto() }, updatedAt = Clock.System.now().toEpochMilliseconds(),
    )
}

private fun WatchHistoryEntity.toWatchHistoryDto(): WatchHistoryDto =
    WatchHistoryDto(
        animeId = animeId,
        episodeNumber = episodeNumber,
        position = position,
        duration = duration,
        timestamp = timestamp,
    )

internal fun applyDtoToTheme(
    theme: ThemeSettingsDelegate,
    dto: SettingsDto,
) {
    runCatching { ThemeMode.valueOf(dto.themeMode) }.getOrNull()?.let { theme.setThemeMode(it) }
    theme.setAmoledMode(dto.amoledMode)
    runCatching { DarkModeConfig.valueOf(dto.darkModeConfig) }.getOrNull()?.let { theme.setDarkModeConfig(it) }
    theme.setImmersiveModeEnabled(dto.immersiveMode)
    if (dto.appIcon.isNotBlank()) theme.setAppIcon(dto.appIcon)
    theme.setDynamicIconColorEnabled(dto.isDynamicIconColorEnabled)
}

internal fun applyDtoToPreferences(
    current: AppPreferences,
    dto: SettingsDto,
): AppPreferences =
    current.copy(
        playback = copyPlaybackFromDto(current.playback, dto),
        videoQuality = copyVideoQualityFromDto(current.videoQuality, dto),
        subtitles = copySubtitlesFromDto(current.subtitles, dto),
        network = copyNetworkFromDto(current.network, dto),
        sources = copySourcesFromDto(current.sources, dto),
    )

private fun copyPlaybackFromDto(
    playback: PlaybackPreferences,
    dto: SettingsDto,
): PlaybackPreferences {
    val parsedPlaybackMode = runCatching { PlaybackMode.valueOf(dto.playbackMode) }.getOrDefault(PlaybackMode.STREAMING)
    return playback.copy(
        playbackMode = parsedPlaybackMode,
        skipType = dto.skipType,
        skipStep = dto.skipStep,
        seekStep = dto.seekStep,
        skipOpeningEnabled = dto.skipOpeningEnabled,
        skipEndingEnabled = dto.skipEndingEnabled,
        filterGarbagePlayers = dto.filterGarbagePlayers,
        isLegalAccepted = dto.isLegalAccepted,
        maxRating = dto.maxRating,
        showHentai = dto.showHentai,
        isAdultConfirmed = dto.isAdultConfirmed,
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

private fun copyVideoQualityFromDto(
    videoQuality: VideoQualityPreferences,
    dto: SettingsDto,
): VideoQualityPreferences =
    videoQuality.copy(
        decoderType = dto.decoderType,
        defaultShaders = dto.defaultShaders,
        anime4kType = dto.anime4kType,
        anime4kMode = dto.anime4kMode,
        anime4kStrength = dto.anime4kStrength,
        anime4kDarken = dto.anime4kDarken,
        anime4kThin = dto.anime4kThin,
        anime4kDeblur = dto.anime4kDeblur,
        debandingEnabled = dto.debandingEnabled,
        krigBilateralEnabled = dto.krigBilateralEnabled,
        casSharpenEnabled = dto.casSharpenEnabled,
        hdrExposure = dto.hdrExposure,
        hdrContrast = dto.hdrContrast,
        brightnessVal = dto.brightnessVal,
        saturationVal = dto.saturationVal,
        contrastVal = dto.contrastVal,
        gammaVal = dto.gammaVal,
        hueVal = dto.hueVal,
        sharpnessVal = dto.sharpnessVal,
        colorPreset = dto.colorPreset,
    )

private fun copySubtitlesFromDto(
    subtitles: SubtitlePreferences,
    dto: SettingsDto,
): SubtitlePreferences =
    subtitles.copy(
        activeSubtitleProviders = dto.activeSubtitleProviders,
        subtitleFallbackOrder = dto.subtitleFallbackOrder,
    )

private fun copyNetworkFromDto(
    network: NetworkPreferences,
    dto: SettingsDto,
): NetworkPreferences =
    network.copy(
        userAgent = dto.userAgent,
        proxyEnabled = dto.proxyEnabled,
        proxyHost = dto.proxyHost,
        proxyPort = dto.proxyPort,
        proxyUsername = dto.proxyUsername,
        proxyPassword = dto.proxyPassword,
        proxyType = dto.proxyType,
    )

private fun copySourcesFromDto(
    sources: SourcePreferences,
    dto: SettingsDto,
): SourcePreferences =
    sources.copy(
        skipProvider = dto.skipProvider,
        posterProvider = dto.posterProvider,
        sourceProvider = dto.sourceProvider,
        activeStreamingSources = dto.activeStreamingSources,
        activePosters = dto.activePosters,
        activeSkipProviders = dto.activeSkipProviders,
        posterFallbackOrder = dto.posterFallbackOrder,
        skipFallbackOrder = dto.skipFallbackOrder,
        sourceFallbackOrder = dto.sourceFallbackOrder,
        activeTorrentSources = dto.activeTorrentSources,
        metadataProvider = dto.metadataProvider,
        balancerProvider = dto.balancerProvider,
    )
