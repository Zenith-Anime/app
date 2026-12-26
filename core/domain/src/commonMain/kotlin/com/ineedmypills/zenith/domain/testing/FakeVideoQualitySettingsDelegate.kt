package com.ineedmypills.zenith.domain.testing

import com.ineedmypills.zenith.domain.model.InterpolationEngine
import com.ineedmypills.zenith.domain.model.MpvTemporalConfig
import com.ineedmypills.zenith.domain.model.MvToolsConfig
import com.ineedmypills.zenith.domain.model.RifeConfig
import com.ineedmypills.zenith.domain.model.SettingsDto
import com.ineedmypills.zenith.domain.model.VapourSynthStatus
import com.ineedmypills.zenith.domain.model.VideoQualityPreferences
import com.ineedmypills.zenith.domain.repository.VideoQualitySettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class FakeVideoQualitySettingsDelegate : VideoQualitySettingsRepository {
    private val _videoQualityPreferences = MutableStateFlow(VideoQualityPreferences())
    override val videoQualityPreferences: StateFlow<VideoQualityPreferences> = _videoQualityPreferences.asStateFlow()
    private val _decoderType = MutableStateFlow("auto-safe")
    override val decoderType: StateFlow<String> = _decoderType.asStateFlow()
    private val _defaultShaders = MutableStateFlow(emptySet<String>())
    override val defaultShaders: StateFlow<Set<String>> = _defaultShaders.asStateFlow()
    private val _anime4kType = MutableStateFlow("mode_a")
    override val anime4kType: StateFlow<String> = _anime4kType.asStateFlow()
    private val _anime4kMode = MutableStateFlow("auto")
    override val anime4kMode: StateFlow<String> = _anime4kMode.asStateFlow()
    private val _anime4kStrength = MutableStateFlow(1.0f)
    override val anime4kStrength: StateFlow<Float> = _anime4kStrength.asStateFlow()
    private val _anime4kDarken = MutableStateFlow(false)
    override val anime4kDarken: StateFlow<Boolean> = _anime4kDarken.asStateFlow()
    private val _anime4kThin = MutableStateFlow(false)
    override val anime4kThin: StateFlow<Boolean> = _anime4kThin.asStateFlow()
    private val _anime4kDeblur = MutableStateFlow(false)
    override val anime4kDeblur: StateFlow<Boolean> = _anime4kDeblur.asStateFlow()
    private val _debandingEnabled = MutableStateFlow(false)
    override val debandingEnabled: StateFlow<Boolean> = _debandingEnabled.asStateFlow()
    private val _mpvHighQualityScaling = MutableStateFlow(true)
    override val mpvHighQualityScaling: StateFlow<Boolean> = _mpvHighQualityScaling.asStateFlow()
    private val _mpvAntiRinging = MutableStateFlow(false)
    override val mpvAntiRinging: StateFlow<Boolean> = _mpvAntiRinging.asStateFlow()
    private val _useGpuNext = MutableStateFlow(false)
    override val useGpuNext: StateFlow<Boolean> = _useGpuNext.asStateFlow()
    private val _useVulkan = MutableStateFlow(false)
    override val useVulkan: StateFlow<Boolean> = _useVulkan.asStateFlow()
    private val _krigBilateralEnabled = MutableStateFlow(false)
    override val krigBilateralEnabled: StateFlow<Boolean> = _krigBilateralEnabled.asStateFlow()
    private val _casSharpenEnabled = MutableStateFlow(false)
    override val casSharpenEnabled: StateFlow<Boolean> = _casSharpenEnabled.asStateFlow()
    private val _hdrExposure = MutableStateFlow(1.0f)
    override val hdrExposure: StateFlow<Float> = _hdrExposure.asStateFlow()
    private val _hdrContrast = MutableStateFlow(1.0f)
    override val hdrContrast: StateFlow<Float> = _hdrContrast.asStateFlow()
    private val _brightnessVal = MutableStateFlow(0)
    override val brightnessVal: StateFlow<Int> = _brightnessVal.asStateFlow()
    private val _saturationVal = MutableStateFlow(0)
    override val saturationVal: StateFlow<Int> = _saturationVal.asStateFlow()
    private val _contrastVal = MutableStateFlow(0)
    override val contrastVal: StateFlow<Int> = _contrastVal.asStateFlow()
    private val _gammaVal = MutableStateFlow(0)
    override val gammaVal: StateFlow<Int> = _gammaVal.asStateFlow()
    private val _hueVal = MutableStateFlow(0)
    override val hueVal: StateFlow<Int> = _hueVal.asStateFlow()
    private val _sharpnessVal = MutableStateFlow(0)
    override val sharpnessVal: StateFlow<Int> = _sharpnessVal.asStateFlow()
    private val _colorPreset = MutableStateFlow("default")
    override val colorPreset: StateFlow<String> = _colorPreset.asStateFlow()
    private val _activeInterpolationEngine = MutableStateFlow(InterpolationEngine.OFF)
    override val activeInterpolationEngine: StateFlow<InterpolationEngine> = _activeInterpolationEngine.asStateFlow()
    private val _mpvTemporalConfig = MutableStateFlow(MpvTemporalConfig())
    override val mpvTemporalConfig: StateFlow<MpvTemporalConfig> = _mpvTemporalConfig.asStateFlow()
    private val _mvToolsConfig = MutableStateFlow(MvToolsConfig())
    override val mvToolsConfig: StateFlow<MvToolsConfig> = _mvToolsConfig.asStateFlow()
    private val _rifeConfig = MutableStateFlow(RifeConfig())
    override val rifeConfig: StateFlow<RifeConfig> = _rifeConfig.asStateFlow()
    private val _vapourSynthStatus =
        MutableStateFlow(VapourSynthStatus(isVapourSynthInstalled = false, isRifePluginFound = false))
    override val vapourSynthStatus: StateFlow<VapourSynthStatus> = _vapourSynthStatus.asStateFlow()

    override fun updateVideoQuality(transform: (VideoQualityPreferences) -> VideoQualityPreferences) {
        val next = transform(_videoQualityPreferences.value)
        _videoQualityPreferences.value = next
        _decoderType.value = next.decoderType
        _defaultShaders.value = next.defaultShaders
        _anime4kType.value = next.anime4kType
        _anime4kMode.value = next.anime4kMode
        _anime4kStrength.value = next.anime4kStrength
        _anime4kDarken.value = next.anime4kDarken
        _anime4kThin.value = next.anime4kThin
        _anime4kDeblur.value = next.anime4kDeblur
        _debandingEnabled.value = next.debandingEnabled
        _mpvHighQualityScaling.value = next.mpvHighQualityScaling
        _mpvAntiRinging.value = next.mpvAntiRinging
        _useGpuNext.value = next.useGpuNext
        _useVulkan.value = next.useVulkan
        _krigBilateralEnabled.value = next.krigBilateralEnabled
        _casSharpenEnabled.value = next.casSharpenEnabled
        _hdrExposure.value = next.hdrExposure
        _hdrContrast.value = next.hdrContrast
        _brightnessVal.value = next.brightnessVal
        _saturationVal.value = next.saturationVal
        _contrastVal.value = next.contrastVal
        _gammaVal.value = next.gammaVal
        _hueVal.value = next.hueVal
        _sharpnessVal.value = next.sharpnessVal
        _colorPreset.value = next.colorPreset
        _activeInterpolationEngine.value = next.activeInterpolationEngine
        _mpvTemporalConfig.value = next.mpvTemporalConfig
        _mvToolsConfig.value = next.mvToolsConfig
        _rifeConfig.value = next.rifeConfig
    }

    fun applyFromDto(dto: SettingsDto) {
        updateVideoQuality { current ->
            current.copy(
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
        }
    }

    override fun setDecoderType(value: String) {
        updateVideoQuality { it.copy(decoderType = value) }
    }

    override fun toggleDefaultShader(
        shader: String,
        active: Boolean
    ) {
        val cur = _defaultShaders.value.toMutableSet()
        if (active) cur.add(shader) else cur.remove(shader)
        updateVideoQuality { it.copy(defaultShaders = cur) }
    }

    override fun setAnime4kType(value: String) {
        updateVideoQuality { it.copy(anime4kType = value) }
    }

    override fun setAnime4kMode(value: String) {
        updateVideoQuality { it.copy(anime4kMode = value) }
    }

    override fun setAnime4kStrength(strength: Float) {
        updateVideoQuality { it.copy(anime4kStrength = strength) }
    }

    override fun setAnime4kDarken(value: Boolean) {
        updateVideoQuality { it.copy(anime4kDarken = value) }
    }

    override fun setAnime4kThin(value: Boolean) {
        updateVideoQuality { it.copy(anime4kThin = value) }
    }

    override fun setAnime4kDeblur(value: Boolean) {
        updateVideoQuality { it.copy(anime4kDeblur = value) }
    }

    override fun setDebandingEnabled(value: Boolean) {
        updateVideoQuality { it.copy(debandingEnabled = value) }
    }

    override fun setMpvHighQualityScaling(value: Boolean) {
        updateVideoQuality { it.copy(mpvHighQualityScaling = value) }
    }

    override fun setMpvAntiRinging(value: Boolean) {
        updateVideoQuality { it.copy(mpvAntiRinging = value) }
    }

    override fun setUseGpuNext(value: Boolean) {
        updateVideoQuality { it.copy(useGpuNext = value) }
    }

    override fun setUseVulkan(value: Boolean) {
        updateVideoQuality { it.copy(useVulkan = value) }
    }

    override fun setKrigBilateralEnabled(value: Boolean) {
        updateVideoQuality { it.copy(krigBilateralEnabled = value) }
    }

    override fun setCasSharpenEnabled(value: Boolean) {
        updateVideoQuality { it.copy(casSharpenEnabled = value) }
    }

    override fun setHdrExposure(exposure: Float) {
        updateVideoQuality { it.copy(hdrExposure = exposure) }
    }

    override fun setHdrContrast(contrast: Float) {
        updateVideoQuality { it.copy(hdrContrast = contrast) }
    }

    override fun setBrightnessVal(value: Int) {
        updateVideoQuality { it.copy(brightnessVal = value) }
    }

    override fun setSaturationVal(value: Int) {
        updateVideoQuality { it.copy(saturationVal = value) }
    }

    override fun setContrastVal(value: Int) {
        updateVideoQuality { it.copy(contrastVal = value) }
    }

    override fun setGammaVal(value: Int) {
        updateVideoQuality { it.copy(gammaVal = value) }
    }

    override fun setHueVal(value: Int) {
        updateVideoQuality { it.copy(hueVal = value) }
    }

    override fun setSharpnessVal(value: Int) {
        updateVideoQuality { it.copy(sharpnessVal = value) }
    }

    override fun setColorPreset(value: String) {
        updateVideoQuality { it.copy(colorPreset = value) }
    }

    override fun setInterpolationEngine(engine: InterpolationEngine) {
        updateVideoQuality { it.copy(activeInterpolationEngine = engine) }
    }

    override fun setMpvTemporalConfig(config: MpvTemporalConfig) {
        updateVideoQuality { it.copy(mpvTemporalConfig = config) }
    }

    override fun setMvToolsConfig(config: MvToolsConfig) {
        updateVideoQuality { it.copy(mvToolsConfig = config) }
    }

    override fun setRifeConfig(config: RifeConfig) {
        updateVideoQuality { it.copy(rifeConfig = config) }
    }

    override fun checkVapourSynthEnvironment() {}
}
