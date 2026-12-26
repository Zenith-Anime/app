package com.ineedmypills.zenith.feature.player.player

import com.ineedmypills.zenith.domain.model.Anime4kUltraPreset

public data class Anime4kPassSizes(val primary: String, val secondary: String,)

public object VideoEnhancerPipelineBuilder {
    /**
     * Canonical bloc97/Anime4K v4.x two-stage pass sizes:
     * - Light / Power saving: S + S
     * - Optimal (Fast): M + S
     * - High: L + M
     * - Maximum (HQ): VL + M
     */
    public fun mapPassSizes(gpuProfile: String): Anime4kPassSizes =
        when (gpuProfile.trim()) {
            "Энергосбережение", "Легко", "S", "Small", "Light" -> Anime4kPassSizes(primary = "S", secondary = "S")
            "Оптимально", "Fast", "M", "Medium" -> Anime4kPassSizes(primary = "M", secondary = "S")
            "Высокое", "L", "Large" -> Anime4kPassSizes(primary = "L", secondary = "M")
            "Максимум", "HQ", "VL", "Ultra" -> Anime4kPassSizes(primary = "VL", secondary = "M")
            else -> Anime4kPassSizes(primary = "M", secondary = "S")
        }

    public fun mapQualitySuffix(gpuProfile: String): String = mapPassSizes(gpuProfile).primary

    private val modeATypes =
        setOf("Anime4K", "Чёткость", "Четкие контуры (Anime4K)", "Mode A", "Режим A (Восстановление)")
    private val modeBTypes = setOf("Баланс", "Мягкие контуры (Anime4K Soft)", "Mode B", "Режим B (Мягкое)")
    private val modeCTypes = setOf("Очистка", "Устранение шума (Denoise)", "Mode C", "Режим C (Шумоподавление)")
    private val modeAATypes = setOf("Чёткость+", "Усиленная чёткость (A+A)", "Mode A+A", "Режим A+A")
    private val modeBBTypes = setOf("Баланс+", "Усиленный баланс (B+B)", "Mode B+B", "Режим B+B")
    private val modeCATypes = setOf("Восстановление", "Реставрация классики (C+A)", "Mode C+A", "Режим C+A")

    public fun buildPipeline(
        presetType: String,
        presetMode: String = "Оптимально",
        isMobilePlatform: Boolean = false,
        is4kVideo: Boolean = false,
        krigBilateral: Boolean = false,
        darken: Boolean = false,
        thin: Boolean = false,
        deblur: Boolean = false,
        casSharpen: Boolean = false,
        isDirectMediaCodec: Boolean = false,
        anamorphicStretch: Boolean = false,
    ): List<String> {
        if (isDirectMediaCodec) return emptyList()
        if (presetType.equals("Выкл", ignoreCase = true) || presetType.equals("off", ignoreCase = true)) {
            return buildPostOnly(krigBilateral, casSharpen, anamorphicStretch)
        }

        val shaders = mutableListOf<String>()
        if (krigBilateral) shaders.add("KrigBilateral")

        val passes = mapPassSizes(presetMode)
        shaders.appendMainEngine(presetType, presetMode, isMobilePlatform, is4kVideo, passes)

        if (casSharpen && !shaders.contains("AMD_CAS")) shaders.add("AMD_CAS")
        if (anamorphicStretch && !shaders.contains("Anamorphic_Edge_Stretch")) shaders.add("Anamorphic_Edge_Stretch")
        return shaders
    }

    private fun MutableList<String>.appendMainEngine(
        presetType: String,
        presetMode: String,
        isMobilePlatform: Boolean,
        is4kVideo: Boolean,
        passes: Anime4kPassSizes,
    ) {
        when {
            presetType.startsWith("Anime4K-Ultra", ignoreCase = true) -> {
                add(resolveAnime4kUltraShader(presetType, presetMode))
            }

            isArtCnnPreset(presetType) -> appendArtCnn(presetType, presetMode, isMobilePlatform, is4kVideo, passes.primary)

            presetType in modeATypes -> appendAnime4kRestore("Anime4K_Restore_CNN_", passes, is4kVideo, doubleRestore = false)

            presetType in modeBTypes -> appendAnime4kRestore("Anime4K_Restore_CNN_Soft_", passes, is4kVideo, doubleRestore = false)

            presetType in modeCTypes -> appendAnime4kDenoise(passes, is4kVideo, restoreAfter = false)

            presetType in modeAATypes -> appendAnime4kRestore("Anime4K_Restore_CNN_", passes, is4kVideo, doubleRestore = true)

            presetType in modeBBTypes -> appendAnime4kRestore("Anime4K_Restore_CNN_Soft_", passes, is4kVideo, doubleRestore = true)

            presetType in modeCATypes -> appendAnime4kDenoise(passes, is4kVideo, restoreAfter = true)

            presetType.equals("RAVU", ignoreCase = true) || presetType == "Энергосбережение (RAVU)" -> {
                add("RAVU_Lite_r3")
                if (!is4kVideo) add("Anime4K_AutoDownscalePre_x2")
            }
        }
    }

    private fun isArtCnnPreset(presetType: String): Boolean =
        presetType.startsWith("ArtCNN", ignoreCase = true) ||
            presetType.startsWith("C4F", ignoreCase = true) ||
            presetType == "Современное аниме (ArtCNN)" ||
            presetType == "Современное аниме"

    private fun resolveAnime4kUltraShader(
        presetType: String,
        presetMode: String,
    ): String {
        val preset =
            if (presetType.equals("Anime4K-Ultra", ignoreCase = true)) {
                Anime4kUltraPreset.fromRawId(presetMode)
            } else {
                Anime4kUltraPreset.entries.find { entry ->
                    entry.rawId.equals(presetType, ignoreCase = true) ||
                        entry.shaderKey.equals(presetType, ignoreCase = true)
                } ?: Anime4kUltraPreset.fromRawId(presetMode)
            }
        return preset.shaderKey
    }

    private fun MutableList<String>.appendArtCnn(
        presetType: String,
        presetMode: String,
        isMobilePlatform: Boolean,
        is4kVideo: Boolean,
        primaryPass: String,
    ) {
        add("Anime4K_Clamp_Highlights")
        val useC4f32 =
            when {
                presetMode.contains("C4F32") || presetType.contains("C4F32") -> true
                presetMode.contains("C4F16") || presetType.contains("C4F16") -> false
                isMobilePlatform -> false
                else -> primaryPass == "L" || primaryPass == "VL"
            }
        add(if (useC4f32) "Ani4Kv2_ArtCNN_C4F32_i2_CMP" else "Ani4Kv2_ArtCNN_C4F16_i2_CMP")
        if (!is4kVideo) add("Anime4K_AutoDownscalePre_x2")
    }

    private fun MutableList<String>.appendAnime4kRestore(
        restorePrefix: String,
        passes: Anime4kPassSizes,
        is4kVideo: Boolean,
        doubleRestore: Boolean,
    ) {
        add("Anime4K_Clamp_Highlights")
        add("$restorePrefix${passes.primary}")
        if (!is4kVideo) {
            add("Anime4K_Upscale_CNN_x2_${passes.primary}")
            add("Anime4K_AutoDownscalePre_x2")
            add("Anime4K_AutoDownscalePre_x4")
            if (doubleRestore) add("$restorePrefix${passes.secondary}")
            add("Anime4K_Upscale_CNN_x2_${passes.secondary}")
        }
    }

    private fun MutableList<String>.appendAnime4kDenoise(
        passes: Anime4kPassSizes,
        is4kVideo: Boolean,
        restoreAfter: Boolean,
    ) {
        add("Anime4K_Clamp_Highlights")
        if (!is4kVideo) {
            add("Anime4K_Upscale_Denoise_CNN_x2_${passes.primary}")
            add("Anime4K_AutoDownscalePre_x2")
            add("Anime4K_AutoDownscalePre_x4")
            if (restoreAfter) add("Anime4K_Restore_CNN_${passes.secondary}")
            add("Anime4K_Upscale_CNN_x2_${passes.secondary}")
        } else if (restoreAfter) {
            add("Anime4K_Restore_CNN_${passes.primary}")
        } else {
            add("Anime4K_Denoise_Bilateral_Mode")
        }
    }

    private fun buildPostOnly(
        krigBilateral: Boolean,
        casSharpen: Boolean,
        anamorphicStretch: Boolean = false,
    ): List<String> {
        val shaders = mutableListOf<String>()
        if (krigBilateral) shaders.add("KrigBilateral")
        if (casSharpen) shaders.add("AMD_CAS")
        if (anamorphicStretch) shaders.add("Anamorphic_Edge_Stretch")
        return shaders
    }
}
