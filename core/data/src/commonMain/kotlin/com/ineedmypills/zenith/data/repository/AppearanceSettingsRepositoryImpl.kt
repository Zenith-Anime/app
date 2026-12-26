package com.ineedmypills.zenith.data.repository

import com.ineedmypills.zenith.data.preferences.PreferencesStore
import com.ineedmypills.zenith.data.preferences.mapState
import com.ineedmypills.zenith.domain.model.AppearancePreferences
import com.ineedmypills.zenith.domain.repository.AppearanceSettingsRepository
import kotlinx.coroutines.flow.StateFlow

public class AppearanceSettingsRepositoryImpl(private val store: PreferencesStore,) : AppearanceSettingsRepository {
    override val appearancePreferences: StateFlow<AppearancePreferences> = store.preferences.mapState { it.appearance }
    override val ambientModeEnabled: StateFlow<Boolean> = store.preferences.mapState {
        it.appearance.ambientModeEnabled
    }
    override val ambientModeIntensity: StateFlow<Float> = store.preferences.mapState {
        it.appearance.ambientModeIntensity
    }
    override val ambientModeType: StateFlow<String> = store.preferences.mapState { it.appearance.ambientModeType }
    override val boundlessProjectionMode: StateFlow<String> = store.preferences.mapState {
        it.appearance.boundlessProjectionMode
    }
    override val boundlessSpeed: StateFlow<Float> = store.preferences.mapState { it.appearance.boundlessSpeed }
    override val boundlessBlurDp: StateFlow<Float> = store.preferences.mapState { it.appearance.boundlessBlurDp }
    override val boundlessEdgeOffset: StateFlow<Float> = store.preferences.mapState {
        it.appearance.boundlessEdgeOffset
    }
    override val boundlessVignette: StateFlow<Float> = store.preferences.mapState { it.appearance.boundlessVignette }

    override fun updateAppearance(transform: (AppearancePreferences) -> AppearancePreferences) {
        store.updatePreferences { it.copy(appearance = transform(it.appearance)) }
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
