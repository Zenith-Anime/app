package com.ineedmypills.zenith.domain.model

public enum class EffectInteractionSeverity {
    REDUNDANT,
    WARNING,
}

public enum class EffectInteractionReason {
    CAS_REDUNDANT_WITH_ANIME4K_ULTRA_FSR,
    CAS_DOUBLE_SHARPEN_WITH_ULTRA_DEBLUR,
    CAS_CONFLICTS_WITH_MPV_SHARPEN,
    CAS_WITH_ANIME4K_SHARP_RINGING,
    DEBAND_GRAIN_AMPLIFIED_BY_CAS,
    KRIG_OVERRIDES_MPV_CSCALE,
    KRIG_WITH_ULTRA_SSH_CHROMA_DEBLUR,
    HQ_SCALING_REDUNDANT_WITH_UPSCALER,
    HEAVY_UPSCALER_WITH_RIFE_GPU_OVERLOAD,
    UPSCALER_WITH_INTERPOLATION_HIGH_LOAD,
    ARTCNN_C4F32_HEAVY_ON_MOBILE,
    HEAVY_ANIME4K_ON_MOBILE,
    SHARPEN_IGNORED_ON_GPU_NEXT,
    ANTIRINGING_REDUNDANT_WITH_SHADERS,
    AMBIENT_WITH_HEAVY_UPSCALER_MOBILE,
}

public enum class EffectInteractionResolution {
    DISABLE_AMD_CAS,
    DISABLE_KRIG_BILATERAL,
    DISABLE_HQ_SCALING,
    DISABLE_ANTIRINGING,
    DISABLE_DEBANDING,
    DISABLE_INTERPOLATION,
    DISABLE_AMBIENT_MODE,
    SWITCH_TO_LIGHTER_UPSCALER,
    SWITCH_ARTCNN_TO_C4F16,
    SWITCH_ANIME4K_TO_OPTIMAL,
    RESET_MPV_SHARPNESS,
}

public data class EffectInteractionIssue(
    val reason: EffectInteractionReason,
    val severity: EffectInteractionSeverity,
    val resolution: EffectInteractionResolution,
)

public data class VideoEffectInteractionConfig(
    val anime4kType: String,
    val anime4kMode: String,
    val krigBilateralEnabled: Boolean,
    val casSharpenEnabled: Boolean,
    val interpolationEngine: InterpolationEngine,
    val mpvHighQualityScaling: Boolean,
    val debandingEnabled: Boolean,
    val sharpnessVal: Int = 0,
    val useGpuNext: Boolean = true,
    val isMobile: Boolean = false,
    val mpvAntiRinging: Boolean = false,
    val ambientModeEnabled: Boolean = false,
)

public object VideoEffectInteractionValidator {
    public fun analyze(config: VideoEffectInteractionConfig): List<EffectInteractionIssue> {
        val ctx = buildContext(config.anime4kType, config.anime4kMode)
        return buildList {
            if (config.casSharpenEnabled) {
                collectCasIssues(ctx, config.debandingEnabled, config.sharpnessVal, config.useGpuNext)
            }
            collectScalingIssues(ctx, config.krigBilateralEnabled, config.mpvHighQualityScaling)
            collectInterpolationIssues(ctx, config.interpolationEngine)
            if (config.isMobile) {
                collectMobileIssues(ctx, config.ambientModeEnabled)
            }
            collectMpvPostProcessIssues(
                ctx,
                config.krigBilateralEnabled,
                config.sharpnessVal,
                config.useGpuNext,
                config.mpvAntiRinging,
            )
        }
    }

    private data class EffectContext(
        val engine: EnhancerEngine,
        val ultraPreset: Anime4kUltraPreset?,
        val anime4kPreset: Anime4kPreset?,
        val gpuProfile: GpuProfile,
        val artCnnModel: ArtCnnModel?,
    ) {
        val isUltraFsr: Boolean =
            ultraPreset in setOf(
                Anime4kUltraPreset.BASE,
                Anime4kUltraPreset.DBH_SHARP,
                Anime4kUltraPreset.SH,
                Anime4kUltraPreset.SSH,
            )
        val isUltraDeblurCnn: Boolean =
            ultraPreset in setOf(
                Anime4kUltraPreset.DBL,
                Anime4kUltraPreset.DBM,
                Anime4kUltraPreset.DBH,
            )
        val isHeavyAnime4k: Boolean =
            engine == EnhancerEngine.ANIME4K && (gpuProfile == GpuProfile.HIGH || gpuProfile == GpuProfile.MAXIMUM)
        val isHeavyUpscaler: Boolean = engine == EnhancerEngine.ART_CNN || isHeavyAnime4k || isUltraDeblurCnn
        val isUpscalerEngine: Boolean =
            engine == EnhancerEngine.ANIME4K || engine == EnhancerEngine.ANIME4K_ULTRA ||
                engine == EnhancerEngine.ART_CNN
    }

    private fun buildContext(
        anime4kType: String,
        anime4kMode: String,
    ): EffectContext {
        val engine = EnhancerEngine.fromRawId(anime4kType)
        return EffectContext(
            engine = engine,
            ultraPreset = if (engine ==
                EnhancerEngine.ANIME4K_ULTRA
            ) {
                    Anime4kUltraPreset.fromRawId(anime4kMode)
                } else {
                    null
                },
            anime4kPreset = if (engine == EnhancerEngine.ANIME4K) Anime4kPreset.fromRawId(anime4kType) else null,
            gpuProfile = GpuProfile.fromRawId(anime4kMode),
            artCnnModel = if (engine == EnhancerEngine.ART_CNN) ArtCnnModel.fromRawId(anime4kMode) else null,
        )
    }

    private fun MutableList<EffectInteractionIssue>.collectCasIssues(
        ctx: EffectContext,
        debandingEnabled: Boolean,
        sharpnessVal: Int,
        useGpuNext: Boolean,
    ) {
        when {
            ctx.isUltraFsr ->
                addIssue(
                    EffectInteractionReason.CAS_REDUNDANT_WITH_ANIME4K_ULTRA_FSR,
                    EffectInteractionSeverity.REDUNDANT,
                    EffectInteractionResolution.DISABLE_AMD_CAS,
                )

            ctx.isUltraDeblurCnn ->
                addIssue(
                    EffectInteractionReason.CAS_DOUBLE_SHARPEN_WITH_ULTRA_DEBLUR,
                    EffectInteractionSeverity.WARNING,
                    EffectInteractionResolution.DISABLE_AMD_CAS,
                )

            ctx.engine == EnhancerEngine.ANIME4K &&
                (ctx.anime4kPreset == Anime4kPreset.MODE_A || ctx.anime4kPreset == Anime4kPreset.MODE_A_A) ->
                addIssue(
                    EffectInteractionReason.CAS_WITH_ANIME4K_SHARP_RINGING,
                    EffectInteractionSeverity.WARNING,
                    EffectInteractionResolution.DISABLE_AMD_CAS,
                )
        }
        if (!useGpuNext && sharpnessVal != 0) {
            addIssue(
                EffectInteractionReason.CAS_CONFLICTS_WITH_MPV_SHARPEN,
                EffectInteractionSeverity.REDUNDANT,
                EffectInteractionResolution.RESET_MPV_SHARPNESS,
            )
        }
        if (debandingEnabled) {
            addIssue(
                EffectInteractionReason.DEBAND_GRAIN_AMPLIFIED_BY_CAS,
                EffectInteractionSeverity.WARNING,
                EffectInteractionResolution.DISABLE_AMD_CAS,
            )
        }
    }

    private fun MutableList<EffectInteractionIssue>.collectScalingIssues(
        ctx: EffectContext,
        krigBilateralEnabled: Boolean,
        mpvHighQualityScaling: Boolean,
    ) {
        if (krigBilateralEnabled && ctx.ultraPreset == Anime4kUltraPreset.SSH) {
            addIssue(
                EffectInteractionReason.KRIG_WITH_ULTRA_SSH_CHROMA_DEBLUR,
                EffectInteractionSeverity.WARNING,
                EffectInteractionResolution.DISABLE_KRIG_BILATERAL,
            )
        }
        if (!mpvHighQualityScaling) return
        if (krigBilateralEnabled) {
            addIssue(
                EffectInteractionReason.KRIG_OVERRIDES_MPV_CSCALE,
                EffectInteractionSeverity.REDUNDANT,
                EffectInteractionResolution.DISABLE_HQ_SCALING,
            )
        } else if (ctx.isUpscalerEngine) {
            addIssue(
                EffectInteractionReason.HQ_SCALING_REDUNDANT_WITH_UPSCALER,
                EffectInteractionSeverity.REDUNDANT,
                EffectInteractionResolution.DISABLE_HQ_SCALING,
            )
        }
    }

    private fun MutableList<EffectInteractionIssue>.collectInterpolationIssues(
        ctx: EffectContext,
        interpolationEngine: InterpolationEngine,
    ) {
        if (ctx.engine == EnhancerEngine.OFF || interpolationEngine == InterpolationEngine.OFF) return
        if (interpolationEngine == InterpolationEngine.AI_RIFE && ctx.isHeavyUpscaler) {
            addIssue(
                EffectInteractionReason.HEAVY_UPSCALER_WITH_RIFE_GPU_OVERLOAD,
                EffectInteractionSeverity.WARNING,
                EffectInteractionResolution.SWITCH_TO_LIGHTER_UPSCALER,
            )
        } else {
            addIssue(
                EffectInteractionReason.UPSCALER_WITH_INTERPOLATION_HIGH_LOAD,
                EffectInteractionSeverity.WARNING,
                EffectInteractionResolution.DISABLE_INTERPOLATION,
            )
        }
    }

    private fun MutableList<EffectInteractionIssue>.collectMobileIssues(
        ctx: EffectContext,
        ambientModeEnabled: Boolean,
    ) {
        if (ctx.engine == EnhancerEngine.ART_CNN && ctx.artCnnModel == ArtCnnModel.C4F32_HQ) {
            addIssue(
                EffectInteractionReason.ARTCNN_C4F32_HEAVY_ON_MOBILE,
                EffectInteractionSeverity.WARNING,
                EffectInteractionResolution.SWITCH_ARTCNN_TO_C4F16,
            )
        }
        if (ctx.isHeavyAnime4k) {
            addIssue(
                EffectInteractionReason.HEAVY_ANIME4K_ON_MOBILE,
                EffectInteractionSeverity.WARNING,
                EffectInteractionResolution.SWITCH_ANIME4K_TO_OPTIMAL,
            )
        }
        if (ambientModeEnabled && ctx.isHeavyUpscaler) {
            addIssue(
                EffectInteractionReason.AMBIENT_WITH_HEAVY_UPSCALER_MOBILE,
                EffectInteractionSeverity.WARNING,
                EffectInteractionResolution.DISABLE_AMBIENT_MODE,
            )
        }
    }

    private fun MutableList<EffectInteractionIssue>.collectMpvPostProcessIssues(
        ctx: EffectContext,
        krigBilateralEnabled: Boolean,
        sharpnessVal: Int,
        useGpuNext: Boolean,
        mpvAntiRinging: Boolean,
    ) {
        if (useGpuNext && sharpnessVal != 0) {
            addIssue(
                EffectInteractionReason.SHARPEN_IGNORED_ON_GPU_NEXT,
                EffectInteractionSeverity.REDUNDANT,
                EffectInteractionResolution.RESET_MPV_SHARPNESS,
            )
        }
        if (mpvAntiRinging && krigBilateralEnabled && ctx.isUpscalerEngine) {
            addIssue(
                EffectInteractionReason.ANTIRINGING_REDUNDANT_WITH_SHADERS,
                EffectInteractionSeverity.REDUNDANT,
                EffectInteractionResolution.DISABLE_ANTIRINGING,
            )
        }
    }

    private fun MutableList<EffectInteractionIssue>.addIssue(
        reason: EffectInteractionReason,
        severity: EffectInteractionSeverity,
        resolution: EffectInteractionResolution,
    ) {
        add(EffectInteractionIssue(reason = reason, severity = severity, resolution = resolution))
    }
}
