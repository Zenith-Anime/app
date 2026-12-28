package com.ineedmypills.zenith.feature.player.player

import android.content.Context
import android.os.SystemClock
import android.view.Surface
import androidx.compose.ui.graphics.asImageBitmap
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.feature.player.player.mpv.AndroidMpvEngine
import com.ineedmypills.zenith.feature.player.player.mpv.AndroidMpvPlatform
import com.ineedmypills.zenith.feature.player.player.mpv.MpvShaderLibrary
import com.ineedmypills.zenith.feature.player.player.mpv.ShaderLibrary
import `is`.xyz.mpv.MPV
import okio.Path.Companion.toPath

public open class AndroidZenithPlayer internal constructor(
    private val context: Context,
    private val appDispatchers: AppDispatchers,
    private val playerSettings: PlayerSettingsRepository,
    platform: AndroidMpvPlatform,
    shaderLibrary: ShaderLibrary,
) : MpvZenithPlayer(
        appDispatchers = appDispatchers,
        playerSettings = playerSettings,
        platform = platform,
        shaderLibrary = shaderLibrary,
    ) {
    public constructor(
        context: Context,
        appDispatchers: AppDispatchers,
        playerSettings: PlayerSettingsRepository,
    ) : this(
        context = context,
        appDispatchers = appDispatchers,
        playerSettings = playerSettings,
        platform = AndroidMpvPlatform(context, playerSettings),
        shaderLibrary =
            MpvShaderLibrary(
                targetDir = context.filesDir.absolutePath.toPath() / "shaders",
                playerSettings = playerSettings,
                sourceProvider = { fileName ->
                    runCatching {
                        AndroidZenithPlayer::class.java.classLoader
                            ?.getResourceAsStream("shaders/$fileName")
                            ?.bufferedReader()
                            ?.use { it.readText() }
                            ?: context.assets
                                .open("shaders/$fileName")
                                .bufferedReader()
                                .use { it.readText() }
                    }.getOrNull()
                },
                isMobile = true,
            ),
    )

    private var androidEngine: AndroidMpvEngine? = null
    private var currentSurface: Surface? = null
    private var currentSurfaceWidth: Int = 0
    private var currentSurfaceHeight: Int = 0
    private var lastThermalCheckMs: Long = 0L
    private var lastAmbientCaptureMs: Long = 0L

    init {
        MpvNativeLoader.loadLibraries()
        initAndroidEngine()
    }

    private fun ensureAndroidEngine() {
        if (!isReleased && androidEngine == null) {
            initAndroidEngine()
        }
    }

    private fun initAndroidEngine() {
        val mpv = MPV(context.applicationContext)
        for ((name, value) in initialOptions()) {
            mpv.setOptionString(name, value)
        }
        val engine = AndroidMpvEngine(mpv, context.applicationContext)
        androidEngine = engine
        attachEngine(engine)
        currentSurface?.let { surface ->
            if (surface.isValid) {
                engine.attachSurface(surface)
                if (currentSurfaceWidth > 0 && currentSurfaceHeight > 0) {
                    setMpvProperty("android-surface-size", "${currentSurfaceWidth}x$currentSurfaceHeight")
                }
            }
        }
    }

    override fun recreateEngineForBackendChange() {
        if (isReleased) return
        detachEngine()
        androidEngine = null
        initAndroidEngine()
    }

    public fun attachSurface(surface: Surface) {
        currentSurface = surface
        if (!isReleased) {
            ensureAndroidEngine()
            androidEngine?.attachSurface(surface)
        }
    }

    internal fun updateSurfaceSize(
        width: Int,
        height: Int,
    ) {
        if (width <= 0 || height <= 0) return
        currentSurfaceWidth = width
        currentSurfaceHeight = height
        if (!isReleased) {
            setMpvProperty("android-surface-size", "${width}x$height")
        }
    }

    public fun detachSurface() {
        currentSurface = null
        if (!isReleased) {
            androidEngine?.detachSurface()
        }
    }

    override fun setMediaUrl(
        url: String,
        headers: Map<String, String>,
        startPositionMs: Long,
    ) {
        if (!isReleased) {
            ensureAndroidEngine()
        }
        super.setMediaUrl(url, headers, startPositionMs)
    }

    override fun stop() {
        super.stop()
        ambientSampler.stop()
        detachEngine()
        androidEngine = null
    }

    override suspend fun captureAmbientFrame(targetDimension: Int): AmbientFrame? {
        if (isReleased) return null
        val engine = androidEngine ?: return null
        val nowMs = SystemClock.elapsedRealtime()
        if (nowMs - lastThermalCheckMs >= THERMAL_CHECK_INTERVAL_MS) {
            lastThermalCheckMs = nowMs
            setThermalThrottled(ThermalMonitor.shouldThrottleAnime4K(ThermalMonitor.getHeadroom(context)))
        }
        if (nowMs - lastAmbientCaptureMs < MIN_AMBIENT_CAPTURE_INTERVAL_MS) return null
        lastAmbientCaptureMs = nowMs

        val safeDim = targetDimension.coerceIn(16, MAX_MOBILE_AMBIENT_DIM)
        val bitmap = engine.mpv.grabThumbnail(safeDim) ?: return null
        if (bitmap.width <= 0 || bitmap.height <= 0) {
            return null
        }

        val imageBitmap = bitmap.asImageBitmap()
        return object : AmbientFrame {
            override val width: Int get() = bitmap.width
            override val height: Int get() = bitmap.height

            override fun getRgb(
                x: Int,
                y: Int
            ): Int = if (!bitmap.isRecycled) bitmap.getPixel(x, y) else 0

            override fun toImageBitmap(): androidx.compose.ui.graphics.ImageBitmap = imageBitmap

            override fun release() {}
        }
    }

    override fun release() {
        super.release()
        androidEngine = null
    }

    private companion object {
        const val THERMAL_CHECK_INTERVAL_MS = 5_000L
        const val MIN_AMBIENT_CAPTURE_INTERVAL_MS = 120L
        const val MAX_MOBILE_AMBIENT_DIM = 96
    }
}
