package com.ineedmypills.zenith.domain.testing

import com.ineedmypills.zenith.domain.model.AmbientLightMode
import com.ineedmypills.zenith.domain.model.AppearancePreferences
import com.ineedmypills.zenith.domain.model.AudioPreferences
import com.ineedmypills.zenith.domain.model.BoundlessProjectionMode
import com.ineedmypills.zenith.domain.model.NetworkPreferences
import com.ineedmypills.zenith.domain.model.SettingsDto
import com.ineedmypills.zenith.domain.model.SubtitlePreferences
import com.ineedmypills.zenith.domain.repository.AppearanceSettingsRepository
import com.ineedmypills.zenith.domain.repository.AudioSettingsRepository
import com.ineedmypills.zenith.domain.repository.NetworkSettingsRepository
import com.ineedmypills.zenith.domain.repository.SubtitleSettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class FakeAudioSettingsDelegate : AudioSettingsRepository {
    private val _audioPreferences = MutableStateFlow(AudioPreferences())
    override val audioPreferences: StateFlow<AudioPreferences> = _audioPreferences.asStateFlow()
    private val _volumeNormalization = MutableStateFlow(false)
    override val volumeNormalization: StateFlow<Boolean> = _volumeNormalization.asStateFlow()

    override fun updateAudio(transform: (AudioPreferences) -> AudioPreferences) {
        val next = transform(_audioPreferences.value)
        _audioPreferences.value = next
        _volumeNormalization.value = next.volumeNormalization
    }

    override fun setVolumeNormalization(value: Boolean) {
        updateAudio { it.copy(volumeNormalization = value) }
    }
}

internal class FakeSubtitleSettingsDelegate : SubtitleSettingsRepository {
    private val _subtitlePreferences = MutableStateFlow(SubtitlePreferences())
    override val subtitlePreferences: StateFlow<SubtitlePreferences> = _subtitlePreferences.asStateFlow()
    private val _subtitleFontScale = MutableStateFlow(1.0f)
    override val subtitleFontScale: StateFlow<Float> = _subtitleFontScale.asStateFlow()
    private val _subtitleDelay = MutableStateFlow(0.0)
    override val subtitleDelay: StateFlow<Double> = _subtitleDelay.asStateFlow()
    private val _preferredSubtitleLanguage = MutableStateFlow("rus")
    override val preferredSubtitleLanguage: StateFlow<String> = _preferredSubtitleLanguage.asStateFlow()
    private val _activeSubtitleProviders = MutableStateFlow(emptySet<String>())
    override val activeSubtitleProviders: StateFlow<Set<String>> = _activeSubtitleProviders.asStateFlow()
    private val _subtitleFallbackOrder = MutableStateFlow(emptyList<String>())
    override val subtitleFallbackOrder: StateFlow<List<String>> = _subtitleFallbackOrder.asStateFlow()

    override fun updateSubtitles(transform: (SubtitlePreferences) -> SubtitlePreferences) {
        val next = transform(_subtitlePreferences.value)
        _subtitlePreferences.value = next
        _subtitleFontScale.value = next.subtitleFontScale
        _subtitleDelay.value = next.subtitleDelay
        _preferredSubtitleLanguage.value = next.preferredSubtitleLanguage
        _activeSubtitleProviders.value = next.activeSubtitleProviders
        _subtitleFallbackOrder.value = next.subtitleFallbackOrder
    }

    fun applyFromDto(dto: SettingsDto) {
        updateSubtitles { current ->
            current.copy(
                activeSubtitleProviders = dto.activeSubtitleProviders,
                subtitleFallbackOrder = dto.subtitleFallbackOrder,
            )
        }
    }

    override fun setSubtitleFontScale(scale: Float) {
        updateSubtitles { it.copy(subtitleFontScale = scale) }
    }

    override fun setSubtitleDelay(delay: Double) {
        updateSubtitles { it.copy(subtitleDelay = delay) }
    }

    override fun setPreferredSubtitleLanguage(lang: String) {
        updateSubtitles { it.copy(preferredSubtitleLanguage = lang) }
    }

    override fun setActiveSubtitleProviders(providers: Set<String>) {
        updateSubtitles { it.copy(activeSubtitleProviders = providers) }
    }

    override fun toggleSubtitleProvider(
        provider: String,
        active: Boolean
    ) {
        val cur = _activeSubtitleProviders.value.toMutableSet()
        if (active) cur.add(provider) else cur.remove(provider)
        updateSubtitles { it.copy(activeSubtitleProviders = cur) }
    }

    override fun setSubtitleFallbackOrder(order: List<String>) {
        updateSubtitles { it.copy(subtitleFallbackOrder = order) }
    }
}

internal class FakeNetworkSettingsDelegate : NetworkSettingsRepository {
    private val _networkPreferences = MutableStateFlow(NetworkPreferences())
    override val networkPreferences: StateFlow<NetworkPreferences> = _networkPreferences.asStateFlow()
    private val _userAgent = MutableStateFlow("Mozilla/5.0")
    override val userAgent: StateFlow<String> = _userAgent.asStateFlow()
    private val _proxyEnabled = MutableStateFlow(false)
    override val proxyEnabled: StateFlow<Boolean> = _proxyEnabled.asStateFlow()
    private val _proxyHost = MutableStateFlow("")
    override val proxyHost: StateFlow<String> = _proxyHost.asStateFlow()
    private val _proxyPort = MutableStateFlow(8080)
    override val proxyPort: StateFlow<Int> = _proxyPort.asStateFlow()
    private val _proxyUsername = MutableStateFlow("")
    override val proxyUsername: StateFlow<String> = _proxyUsername.asStateFlow()
    private val _proxyPassword = MutableStateFlow("")
    override val proxyPassword: StateFlow<String> = _proxyPassword.asStateFlow()
    private val _proxyType = MutableStateFlow("HTTP")
    override val proxyType: StateFlow<String> = _proxyType.asStateFlow()

    override fun updateNetwork(transform: (NetworkPreferences) -> NetworkPreferences) {
        val next = transform(_networkPreferences.value)
        _networkPreferences.value = next
        _userAgent.value = next.userAgent
        _proxyEnabled.value = next.proxyEnabled
        _proxyHost.value = next.proxyHost
        _proxyPort.value = next.proxyPort
        _proxyUsername.value = next.proxyUsername
        _proxyPassword.value = next.proxyPassword
        _proxyType.value = next.proxyType
    }

    fun applyFromDto(dto: SettingsDto) {
        updateNetwork { current ->
            current.copy(
                userAgent = dto.userAgent,
                proxyEnabled = dto.proxyEnabled,
                proxyHost = dto.proxyHost,
                proxyPort = dto.proxyPort,
                proxyUsername = dto.proxyUsername,
                proxyPassword = dto.proxyPassword,
                proxyType = dto.proxyType,
            )
        }
    }

    override fun setUserAgent(ua: String) {
        updateNetwork { it.copy(userAgent = ua) }
    }

    override fun setProxyEnabled(enabled: Boolean) {
        updateNetwork { it.copy(proxyEnabled = enabled) }
    }

    override fun setProxyHost(host: String) {
        updateNetwork { it.copy(proxyHost = host) }
    }

    override fun setProxyPort(port: Int) {
        updateNetwork { it.copy(proxyPort = port) }
    }

    override fun setProxyCredentials(
        username: String,
        password: String
    ) {
        updateNetwork { it.copy(proxyUsername = username, proxyPassword = password) }
    }

    override fun setProxyType(type: String) {
        updateNetwork { it.copy(proxyType = type) }
    }
}

internal class FakeAppearanceSettingsDelegate : AppearanceSettingsRepository {
    private val _appearancePreferences = MutableStateFlow(AppearancePreferences())
    override val appearancePreferences: StateFlow<AppearancePreferences> = _appearancePreferences.asStateFlow()
    private val _ambientModeEnabled = MutableStateFlow(true)
    override val ambientModeEnabled: StateFlow<Boolean> = _ambientModeEnabled.asStateFlow()
    private val _ambientModeIntensity = MutableStateFlow(1.0f)
    override val ambientModeIntensity: StateFlow<Float> = _ambientModeIntensity.asStateFlow()
    private val _ambientModeType = MutableStateFlow(AmbientLightMode.STANDARD.rawId)
    override val ambientModeType: StateFlow<String> = _ambientModeType.asStateFlow()
    private val _boundlessProjectionMode = MutableStateFlow(BoundlessProjectionMode.PERSPECTIVE_3D.rawId)
    override val boundlessProjectionMode: StateFlow<String> = _boundlessProjectionMode.asStateFlow()
    private val _boundlessSpeed = MutableStateFlow(4.0f)
    override val boundlessSpeed: StateFlow<Float> = _boundlessSpeed.asStateFlow()
    private val _boundlessBlurDp = MutableStateFlow(1.5f)
    override val boundlessBlurDp: StateFlow<Float> = _boundlessBlurDp.asStateFlow()
    private val _boundlessEdgeOffset = MutableStateFlow(0.015f)
    override val boundlessEdgeOffset: StateFlow<Float> = _boundlessEdgeOffset.asStateFlow()
    private val _boundlessVignette = MutableStateFlow(0.35f)
    override val boundlessVignette: StateFlow<Float> = _boundlessVignette.asStateFlow()

    override fun updateAppearance(transform: (AppearancePreferences) -> AppearancePreferences) {
        val next = transform(_appearancePreferences.value)
        _appearancePreferences.value = next
        _ambientModeEnabled.value = next.ambientModeEnabled
        _ambientModeIntensity.value = next.ambientModeIntensity
        _ambientModeType.value = next.ambientModeType
        _boundlessProjectionMode.value = next.boundlessProjectionMode
        _boundlessSpeed.value = next.boundlessSpeed
        _boundlessBlurDp.value = next.boundlessBlurDp
        _boundlessEdgeOffset.value = next.boundlessEdgeOffset
        _boundlessVignette.value = next.boundlessVignette
    }

    override fun setAmbientModeEnabled(enabled: Boolean) {
        updateAppearance { it.copy(ambientModeEnabled = enabled) }
    }

    override fun setAmbientModeIntensity(intensity: Float) {
        updateAppearance { it.copy(ambientModeIntensity = intensity) }
    }

    override fun setAmbientModeType(type: String) {
        updateAppearance { it.copy(ambientModeType = type) }
    }

    override fun setBoundlessProjectionMode(mode: String) {
        updateAppearance { it.copy(boundlessProjectionMode = mode) }
    }

    override fun setBoundlessSpeed(speed: Float) {
        updateAppearance { it.copy(boundlessSpeed = speed.coerceIn(1.0f, 10.0f)) }
    }

    override fun setBoundlessBlurDp(blurDp: Float) {
        updateAppearance { it.copy(boundlessBlurDp = blurDp.coerceIn(0.0f, 16.0f)) }
    }

    override fun setBoundlessEdgeOffset(offset: Float) {
        updateAppearance { it.copy(boundlessEdgeOffset = offset.coerceIn(0.0f, 0.08f)) }
    }

    override fun setBoundlessVignette(vignette: Float) {
        updateAppearance { it.copy(boundlessVignette = vignette.coerceIn(0.0f, 1.0f)) }
    }
}
