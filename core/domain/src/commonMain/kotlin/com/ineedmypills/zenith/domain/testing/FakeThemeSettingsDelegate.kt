package com.ineedmypills.zenith.domain.testing

import com.ineedmypills.zenith.domain.model.DarkModeConfig
import com.ineedmypills.zenith.domain.model.ThemeMode
import com.ineedmypills.zenith.domain.model.ThemeSettingsDelegate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

public class FakeThemeSettingsDelegate : ThemeSettingsDelegate {
    private val _isReady: MutableStateFlow<Boolean> = MutableStateFlow(true)
    override val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val _themeMode: MutableStateFlow<ThemeMode> = MutableStateFlow(ThemeMode.ZENITH)
    override val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _isAmoledMode: MutableStateFlow<Boolean> = MutableStateFlow(false)
    override val isAmoledMode: StateFlow<Boolean> = _isAmoledMode.asStateFlow()

    private val _darkModeConfig: MutableStateFlow<DarkModeConfig> = MutableStateFlow(DarkModeConfig.SYSTEM)
    override val darkModeConfig: StateFlow<DarkModeConfig> = _darkModeConfig.asStateFlow()

    private val _isOnboarded: MutableStateFlow<Boolean> = MutableStateFlow(true)
    override val isOnboarded: StateFlow<Boolean> = _isOnboarded.asStateFlow()

    private val _isImmersiveModeEnabled: MutableStateFlow<Boolean> = MutableStateFlow(true)
    override val isImmersiveModeEnabled: StateFlow<Boolean> = _isImmersiveModeEnabled.asStateFlow()

    private val _appIcon: MutableStateFlow<String> = MutableStateFlow("default")
    override val appIcon: StateFlow<String> = _appIcon.asStateFlow()

    private val _isBlurEnabled: MutableStateFlow<Boolean> = MutableStateFlow(true)
    override val isBlurEnabled: StateFlow<Boolean> = _isBlurEnabled.asStateFlow()

    private val _isBlurPanelsEnabled: MutableStateFlow<Boolean> = MutableStateFlow(true)
    override val isBlurPanelsEnabled: StateFlow<Boolean> = _isBlurPanelsEnabled.asStateFlow()

    private val _isBlurCardsEnabled: MutableStateFlow<Boolean> = MutableStateFlow(true)
    override val isBlurCardsEnabled: StateFlow<Boolean> = _isBlurCardsEnabled.asStateFlow()

    private val _isBlurDetailsEnabled: MutableStateFlow<Boolean> = MutableStateFlow(true)
    override val isBlurDetailsEnabled: StateFlow<Boolean> = _isBlurDetailsEnabled.asStateFlow()

    private val _isDynamicIconColorEnabled: MutableStateFlow<Boolean> = MutableStateFlow(true)
    override val isDynamicIconColorEnabled: StateFlow<Boolean> = _isDynamicIconColorEnabled.asStateFlow()

    override fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
    }

    override fun setAmoledMode(enabled: Boolean) {
        _isAmoledMode.value = enabled
    }

    override fun setDarkModeConfig(config: DarkModeConfig) {
        _darkModeConfig.value = config
    }

    override fun setImmersiveModeEnabled(enabled: Boolean) {
        _isImmersiveModeEnabled.value = enabled
    }

    override fun setAppIcon(iconName: String) {
        _appIcon.value = iconName
    }

    override fun setBlurEnabled(enabled: Boolean) {
        _isBlurEnabled.value = enabled
    }

    override fun setBlurPanelsEnabled(enabled: Boolean) {
        _isBlurPanelsEnabled.value = enabled
    }

    override fun setBlurCardsEnabled(enabled: Boolean) {
        _isBlurCardsEnabled.value = enabled
    }

    override fun setBlurDetailsEnabled(enabled: Boolean) {
        _isBlurDetailsEnabled.value = enabled
    }

    override fun setDynamicIconColorEnabled(enabled: Boolean) {
        _isDynamicIconColorEnabled.value = enabled
    }

    override fun setOnboarded(enabled: Boolean) {
        _isOnboarded.value = enabled
    }
}
