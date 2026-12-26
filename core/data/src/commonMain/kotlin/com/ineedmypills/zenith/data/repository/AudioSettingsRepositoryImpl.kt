package com.ineedmypills.zenith.data.repository

import com.ineedmypills.zenith.data.preferences.PreferencesStore
import com.ineedmypills.zenith.data.preferences.mapState
import com.ineedmypills.zenith.domain.model.AudioPreferences
import com.ineedmypills.zenith.domain.repository.AudioSettingsRepository
import kotlinx.coroutines.flow.StateFlow

public class AudioSettingsRepositoryImpl(private val store: PreferencesStore,) : AudioSettingsRepository {
    override val audioPreferences: StateFlow<AudioPreferences> = store.preferences.mapState { it.audio }
    override val volumeNormalization: StateFlow<Boolean> = store.preferences.mapState { it.audio.volumeNormalization }

    override fun updateAudio(transform: (AudioPreferences) -> AudioPreferences) {
        store.updatePreferences { it.copy(audio = transform(it.audio)) }
    }

    override fun setVolumeNormalization(value: Boolean) {
        updateAudio { it.copy(volumeNormalization = value) }
    }
}
