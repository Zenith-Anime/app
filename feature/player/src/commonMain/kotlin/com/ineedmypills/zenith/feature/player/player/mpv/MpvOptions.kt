package com.ineedmypills.zenith.feature.player.player.mpv

import com.ineedmypills.zenith.domain.model.InterpolationAvailabilityValidator
import com.ineedmypills.zenith.domain.model.InterpolationEngine
import com.ineedmypills.zenith.domain.model.MpvTemporalConfig
import com.ineedmypills.zenith.domain.model.MpvTemporalTscale
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.feature.player.model.VideoOptionsPersistence

internal data class MpvHeaders(val userAgent: String, val referrer: String?, val extra: List<String>,)

internal data class MpvColorParams(
    val brightness: Int,
    val saturation: Int,
    val contrast: Int,
    val gamma: Int,
    val hue: Int,
    val sharpness: Int = 0,
    val isGpuNext: Boolean = false,
)

internal data class MpvPlaybackReplayState(
    val speed: Float,
    val subtitleScale: Float,
    val subtitleDelay: Double,
    val panscan: String,
    val debanding: Boolean,
    val debandPreset: String,
    val toneMappingAlgorithm: String,
    val colorProperties: List<Pair<String, String>>?,
    val slang: String = "",
    val highQualityScaling: Boolean? = null,
    val antiRinging: Boolean? = null,
    val volumeNormalization: Boolean? = null,
    val hdrProperties: List<Pair<String, String>>? = null,
)

internal object MpvOptions {
    const val VOLUME_NORMALIZATION_FILTER: String =
        "acompressor=threshold=-24dB:ratio=3.5:attack=5:release=50:makeup=3,alimiter=level_in=1:level_out=0.95:limit=0.95"

    const val DEFAULT_USER_AGENT: String =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    val OBSERVED_PROPERTIES: List<Pair<String, MpvFormat>> =
        listOf(
            "time-pos" to MpvFormat.DOUBLE,
            "duration" to MpvFormat.DOUBLE,
            "pause" to MpvFormat.FLAG,
            "paused-for-cache" to MpvFormat.FLAG,
            "eof-reached" to MpvFormat.FLAG,
            "speed" to MpvFormat.DOUBLE,
            "track-list" to MpvFormat.NONE,
            "width" to MpvFormat.INT64,
            "height" to MpvFormat.INT64,
            "dwidth" to MpvFormat.INT64,
            "dheight" to MpvFormat.INT64,
            "video-codec" to MpvFormat.STRING,
            "audio-codec-name" to MpvFormat.STRING,
            "hwdec-current" to MpvFormat.STRING,
            "estimated-vf-fps" to MpvFormat.DOUBLE,
            "frame-drop-count" to MpvFormat.INT64,
            "video-bitrate" to MpvFormat.DOUBLE,
            "vo" to MpvFormat.STRING,
        )

    private val COMMON: List<Pair<String, String>> =
        listOf(
            "keep-open" to "yes",
            "ytdl" to "no",
            "osc" to "no",
            "osd-bar" to "no",
            "input-default-bindings" to "no",
            "sub-font" to "sans-serif",
            "sub-auto" to "fuzzy",
            "keepaspect" to "yes",
            "video-aspect-override" to "-1",
            "panscan" to "0.0",
        )

    private val DESKTOP_HWDEC: Set<String> =
        setOf(
            "auto", "auto-safe", "auto-copy", "no",
            "d3d11va", "d3d11va-copy", "dxva2", "dxva2-copy",
            "nvdec", "nvdec-copy", "cuda", "cuda-copy",
            "vaapi", "vaapi-copy", "videotoolbox", "videotoolbox-copy",
            "vulkan", "vulkan-copy",
        )

    /** Maps the persisted decoder preference to a valid mpv `hwdec` value for the platform. */
    fun hwdec(
        decoderType: String,
        isMobile: Boolean,
    ): String =
        when {
            decoderType == "SW" || decoderType == "Программный" -> "no"
            decoderType == "HW+" || decoderType == "Аппаратный+" -> "auto-copy"
            isMobile -> decoderType
            decoderType in DESKTOP_HWDEC -> decoderType
            else -> "auto-safe"
        }

    fun scaling(highQuality: Boolean): List<Pair<String, String>> =
        listOf(
            "scale" to if (highQuality) "ewa_lanczossharp" else "spline36",
            "cscale" to if (highQuality) "ewa_lanczos" else "spline36",
        )

    fun interpolation(
        engine: InterpolationEngine,
        config: MpvTemporalConfig = MpvTemporalConfig(),
        vpyScriptPath: String? = null,
    ): List<Pair<String, String>> =
        when (engine) {
            InterpolationEngine.OFF -> buildOffInterpolationOptions()

            InterpolationEngine.MPV_TEMPORAL -> buildTemporalInterpolationOptions(config)

            InterpolationEngine.MOTION_OPTICAL_FLOW,
            InterpolationEngine.AI_RIFE -> buildVapourSynthInterpolationOptions(vpyScriptPath)
        }

    fun antiRinging(enabled: Boolean): List<Pair<String, String>> {
        val strength = if (enabled) "0.7" else "0.0"
        return listOf("scale-antiring", "cscale-antiring", "dscale-antiring").map { it to strength }
    }

    fun color(
        brightness: Int,
        saturation: Int,
        contrast: Int,
        gamma: Int,
        hue: Int,
        sharpness: Int = 0,
        isGpuNext: Boolean = false,
    ): List<Pair<String, String>> =
        buildList {
            add("brightness" to brightness.toString())
            add("saturation" to saturation.toString())
            add("contrast" to contrast.toString())
            add("gamma" to gamma.toString())
            add("hue" to hue.toString())
            if (!isGpuNext) {
                add("sharpen" to sharpness.toString())
            }
        }

    fun hdrParams(
        hdrExposure: Float,
        hdrContrast: Float,
    ): List<Pair<String, String>> {
        val contrastRecovery = ((hdrContrast - 1.0f) * 2.0f).coerceIn(0.0f, 1.0f)
        val peakNits = (203.0f / hdrExposure.coerceIn(0.5f, 2.5f)).toInt().coerceIn(100, 1000)
        return listOf(
            "target-peak" to peakNits.toString(),
            "hdr-contrast-recovery" to ((contrastRecovery * 100).toInt() / 100.0).toString(),
        )
    }

    fun deband(
        enabled: Boolean,
        preset: String = "medium",
    ): List<Pair<String, String>> = buildDebandOptions(enabled, preset)

    fun toneMapping(algorithm: String): List<Pair<String, String>> {
        val mapped =
            when (algorithm.lowercase()) {
                "spline" -> "spline"
                "bt.2446a", "bt2446a" -> "bt.2446a"
                "mobius" -> "mobius"
                "reinhard" -> "reinhard"
                "clip" -> "clip"
                else -> "auto"
            }
        return listOf(
            "tone-mapping" to mapped,
            "hdr-compute-peak" to "yes",
        )
    }

    /** Options applied before `mpv_initialize`: common + platform + persisted user settings (later entries win). */
    fun initial(
        settings: PlayerSettingsRepository?,
        platform: MpvPlatform,
    ): List<Pair<String, String>> {
        val options = COMMON + platform.baseOptions()
        if (settings == null) return options
        return buildList {
            addAll(options)
            add("hwdec" to hwdec(settings.decoderType.value, platform.isMobile))
            if (settings.mpvHighQualityScaling.value) addAll(scaling(true))
            addAll(initialInterpolationOptions(settings, platform))
            if (settings.mpvAntiRinging.value) addAll(antiRinging(true))
            val shaders = settings.defaultShaders.value
            if (settings.debandingEnabled.value) addAll(deband(true, VideoOptionsPersistence.readDebandPreset(shaders)))
            addAll(toneMapping(VideoOptionsPersistence.readToneMappingAlgorithm(shaders)))
            if (settings.volumeNormalization.value) add("af" to VOLUME_NORMALIZATION_FILTER)
            val prefSub = settings.preferredSubtitleLanguage.value
            if (prefSub.isNotBlank() && prefSub != "all") add("slang" to prefSub)
        }
    }

    private fun initialInterpolationOptions(
        settings: PlayerSettingsRepository,
        platform: MpvPlatform,
    ): List<Pair<String, String>> {
        val activeInterp = settings.activeInterpolationEngine.value
        if (activeInterp == InterpolationEngine.OFF) return emptyList()
        val availability =
            InterpolationAvailabilityValidator.checkEngine(
                engine = activeInterp,
                decoderType = settings.decoderType.value,
                isMobile = platform.isMobile,
                vsStatus = settings.vapourSynthStatus.value,
                isVulkanHardwareSupported = platform.isVulkanHardwareSupported,
                isSoftwareRenderTier = platform.isSoftwareRenderTier,
            )
        return if (availability.isAvailable) interpolation(activeInterp, settings.mpvTemporalConfig.value) else emptyList()
    }

    fun headers(headers: Map<String, String>): MpvHeaders {
        fun find(vararg names: String): String? = headers.entries.firstOrNull { (key, _) ->
            names.any { key.equals(it, ignoreCase = true) }
        }?.value

        val extra =
            headers.entries
                .filterNot { (key, _) ->
                    key.equals("user-agent", ignoreCase = true) ||
                    key.equals("referer", ignoreCase = true) ||
                    key.equals("referrer", ignoreCase = true)
                }
                .map { (key, value) -> "$key: $value" }
        return MpvHeaders(
            userAgent = find("user-agent")?.takeIf { it.isNotBlank() } ?: DEFAULT_USER_AGENT,
            referrer = find("referer", "referrer")?.takeIf { it.isNotBlank() },
            extra = extra,
        )
    }

    fun loadMedia(
        target: MpvEngine,
        request: MpvMediaRequest,
    ) {
        val parsedHeaders = headers(request.headers)
        target.setProperty("user-agent", parsedHeaders.userAgent)
        target.setProperty("referrer", parsedHeaders.referrer.orEmpty())
        target.command("change-list", "http-header-fields", "clr", "")
        parsedHeaders.extra.forEach { target.command("change-list", "http-header-fields", "append", it) }
        target.setProperty("start", (request.startMs / 1000.0).toString())
        target.setProperty("pause", if (request.paused) "yes" else "no")
        target.command("loadfile", request.url)
    }

    fun replayState(
        target: MpvEngine,
        state: MpvPlaybackReplayState,
    ) {
        target.setProperty("speed", state.speed.toString())
        target.setProperty("sub-scale", state.subtitleScale.toString())
        target.setProperty("sub-delay", state.subtitleDelay.toString())
        target.setProperty("panscan", state.panscan)
        target.setProperty("keepaspect", "yes")
        if (state.slang.isNotBlank()) target.setProperty("slang", state.slang)
        state.highQualityScaling?.let { scaling(it).forEach { (k, v) -> target.setProperty(k, v) } }
        state.antiRinging?.let { antiRinging(it).forEach { (k, v) -> target.setProperty(k, v) } }
        state.volumeNormalization?.let { target.setProperty("af", if (it) VOLUME_NORMALIZATION_FILTER else "") }
        deband(state.debanding, state.debandPreset).forEach { (k, v) -> target.setProperty(k, v) }
        toneMapping(state.toneMappingAlgorithm).forEach { (k, v) -> target.setProperty(k, v) }
        state.hdrProperties?.forEach { (k, v) -> target.setProperty(k, v) }
        state.colorProperties?.forEach { (name, value) -> target.setProperty(name, value) }
    }

    fun applyDecoder(
        target: MpvEngine,
        decoderType: String,
        isMobile: Boolean,
    ) {
        val position = target.getProperty("time-pos").getOrNull()?.toDoubleOrNull() ?: 0.0
        val paused = target.getProperty("pause").getOrNull() == "yes"
        target.setProperty("hwdec", hwdec(decoderType, isMobile))
        if (position > 0.0) target.command("seek", position.toString(), "absolute")
        target.setProperty("pause", if (paused) "yes" else "no")
    }
}

internal data class MpvMediaRequest(
    val url: String,
    val headers: Map<String, String>,
    val startMs: Long,
    val paused: Boolean,
)

private fun buildOffInterpolationOptions(): List<Pair<String, String>> =
    listOf(
        "video-sync" to "audio",
        "interpolation" to "no",
        "tscale" to "mitchell",
        "tscale-clamp" to "0.0",
        "tscale-blur" to "1.0",
        "tscale-radius" to "2.0",
        "vf" to "",
    )

private fun buildTemporalInterpolationOptions(config: MpvTemporalConfig): List<Pair<String, String>> {
    val filter =
        when (config.tscale) {
            MpvTemporalTscale.SPHINX -> "sphinx"
            MpvTemporalTscale.MITCHELL -> "mitchell"
            MpvTemporalTscale.CATMULL_ROM -> "catmull_rom"
            MpvTemporalTscale.LINEAR -> "linear"
            MpvTemporalTscale.OVERSAMPLE -> "oversample"
        }
    val (blur, radius) =
        when (filter) {
            "sphinx" -> "0.6991556596428412" to "1.0"
            "mitchell", "catmull_rom" -> "1.0" to "2.0"
            "linear" -> "1.0" to "1.0"
            else -> "1.0" to "0.0"
        }
    return listOf(
        "video-sync" to "display-resample",
        "interpolation" to "yes",
        "interpolation-threshold" to "0.01",
        "interpolation-preserve" to "yes",
        "tscale" to filter,
        "tscale-clamp" to if (config.tscaleClamp) "1.0" else "0.0",
        "tscale-antiring" to config.tscaleAntiring.toString(),
        "tscale-blur" to blur,
        "tscale-radius" to radius,
        "vf" to "",
    )
}

private fun buildVapourSynthInterpolationOptions(vpyScriptPath: String?): List<Pair<String, String>> {
    val vfValue =
        if (!vpyScriptPath.isNullOrBlank()) {
            val escapedPath = vpyScriptPath.replace("\\", "/")
            "vapoursynth=file=\"$escapedPath\":buffered-frames=4:concurrent-frames=2"
        } else {
            ""
        }
    return listOf(
        "video-sync" to "audio",
        "interpolation" to "no",
        "vf" to vfValue,
    )
}

private fun buildDebandOptions(
    enabled: Boolean,
    preset: String,
): List<Pair<String, String>> {
    if (!enabled) return listOf("deband" to "no")
    return when (preset.lowercase()) {
        "light", "мягкий" ->
            listOf(
                "deband" to "yes",
                "deband-iterations" to "1",
                "deband-threshold" to "32",
                "deband-range" to "16",
                "deband-grain" to "16",
            )

        "strong", "агрессивный" ->
            listOf(
                "deband" to "yes",
                "deband-iterations" to "3",
                "deband-threshold" to "64",
                "deband-range" to "20",
                "deband-grain" to "48",
            )

        else ->
            listOf(
                "deband" to "yes",
                "deband-iterations" to "2",
                "deband-threshold" to "48",
                "deband-range" to "16",
                "deband-grain" to "32",
            )
    }
}
