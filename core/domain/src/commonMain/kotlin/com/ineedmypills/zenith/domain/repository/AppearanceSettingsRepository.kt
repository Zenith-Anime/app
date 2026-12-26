package com.ineedmypills.zenith.domain.repository

import com.ineedmypills.zenith.domain.model.AppearancePreferences
import kotlinx.coroutines.flow.StateFlow

public interface AppearanceSettingsRepository {
    public val appearancePreferences: StateFlow<AppearancePreferences>

    public val ambientModeEnabled: StateFlow<Boolean>
    public val ambientModeIntensity: StateFlow<Float>
    public val ambientModeType: StateFlow<String>
    public val boundlessProjectionMode: StateFlow<String>
    public val boundlessSpeed: StateFlow<Float>
    public val boundlessBlurDp: StateFlow<Float>
    public val boundlessEdgeOffset: StateFlow<Float>
    public val boundlessVignette: StateFlow<Float>

    public fun updateAppearance(transform: (AppearancePreferences) -> AppearancePreferences)

    public fun setAmbientModeEnabled(enabled: Boolean)

    public fun setAmbientModeIntensity(intensity: Float)

    public fun setAmbientModeType(type: String)

    public fun setBoundlessProjectionMode(mode: String)

    public fun setBoundlessSpeed(speed: Float)

    public fun setBoundlessBlurDp(blurDp: Float)

    public fun setBoundlessEdgeOffset(offset: Float)

    public fun setBoundlessVignette(vignette: Float)
}
