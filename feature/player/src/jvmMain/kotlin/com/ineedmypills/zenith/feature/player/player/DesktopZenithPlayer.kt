package com.ineedmypills.zenith.feature.player.player

import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.feature.player.player.mpv.DesktopMpvPlatform
import com.ineedmypills.zenith.feature.player.player.mpv.JnaMpvEngine
import com.ineedmypills.zenith.feature.player.player.mpv.MpvDetector
import com.ineedmypills.zenith.feature.player.player.mpv.MpvEngine
import com.ineedmypills.zenith.feature.player.player.mpv.MpvInstallGuide
import com.ineedmypills.zenith.feature.player.player.mpv.MpvShaderLibrary
import com.ineedmypills.zenith.feature.player.player.mpv.SkikoMpvRenderer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okio.Path.Companion.toPath
import java.awt.Canvas
import java.io.File
import javax.imageio.ImageIO
import androidx.compose.ui.graphics.Canvas as ComposeCanvas

public class DesktopZenithPlayer private constructor(
    private val appDispatchers: AppDispatchers,
    private val playerSettings: PlayerSettingsRepository?,
    public val mpvRenderer: SkikoMpvRenderer,
) : MpvZenithPlayer(
        appDispatchers = appDispatchers,
        playerSettings = playerSettings,
        platform =
            DesktopMpvPlatform(
                playerSettings = playerSettings,
                softwareRenderTierProvider = { mpvRenderer.renderTier.value == SkikoMpvRenderer.RenderTier.SOFTWARE },
            ),
        shaderLibrary =
            MpvShaderLibrary(
                targetDir = (System.getProperty("user.home", ".") + "/.zenith/shaders").toPath(),
                playerSettings = playerSettings,
                sourceProvider = { fileName ->
                    DesktopZenithPlayer::class.java.classLoader
                        ?.getResourceAsStream("shaders/$fileName")
                        ?.bufferedReader()
                        ?.use { it.readText() }
                },
                isMobile = false,
            ),
    ) {
    public constructor(
        appDispatchers: AppDispatchers,
        playerSettings: PlayerSettingsRepository? = null,
    ) : this(
        appDispatchers = appDispatchers,
        playerSettings = playerSettings,
        mpvRenderer = SkikoMpvRenderer(),
    )

    private val _volume = MutableStateFlow(100)
    override val volume: StateFlow<Int> = _volume.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    public val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _mpvGuide = MutableStateFlow(MpvDetector.getGuide())
    public val mpvGuide: StateFlow<MpvInstallGuide> = _mpvGuide.asStateFlow()

    private val _isSoftwareRenderTier = MutableStateFlow(false)
    override val isSoftwareRenderTier: StateFlow<Boolean> = _isSoftwareRenderTier.asStateFlow()

    public val renderedFrame: StateFlow<androidx.compose.ui.graphics.ImageBitmap?> = mpvRenderer.renderedFrame
    public val isRenderApiActive: StateFlow<Boolean> = mpvRenderer.isAttached

    private val tempAmbientFile by lazy {
        File(System.getProperty("java.io.tmpdir"), "zenith_desktop_ambient.jpg")
    }

    private var lastRedrawCallback: (() -> Unit)? = null
    private var attachedCanvas: Canvas? = null

    public fun checkMpvAvailability(): MpvInstallGuide = MpvDetector.getGuide(forceRefresh = true).also { guide ->
        _mpvGuide.value = guide
    }

    override fun recreateEngineForBackendChange() {
        if (isReleased) return
        val canvas = attachedCanvas
        if (mpvRenderer.isAttached.value) {
            detachRenderer()
            detachEngine()
            attachRenderer(lastRedrawCallback)
        } else if (canvas != null && canvas.isDisplayable) {
            detachEngine()
            attachCanvas(canvas)
        }
    }

    public fun attachRenderer(onRedraw: (() -> Unit)? = null): Boolean {
        if (isReleased) return false
        lastRedrawCallback = onRedraw
        if (engine == null) {
            val options =
                initialOptions()
                    .filterNot { it.first == "wid" || it.first == "vo" || it.first == "gpu-context" } +
                    listOf("vo" to "libmpv")
            val newEngine = JnaMpvEngine.create(options)
            if (newEngine != null) {
                attachEngine(newEngine)
            }
        }
        val jnaEngine = engine as? JnaMpvEngine ?: return false
        val attached = mpvRenderer.attach(jnaEngine.mpvHandle, onRedraw)
        _isSoftwareRenderTier.value = mpvRenderer.renderTier.value == SkikoMpvRenderer.RenderTier.SOFTWARE
        return attached
    }

    public fun detachRenderer() {
        mpvRenderer.detach()
        _isSoftwareRenderTier.value = false
    }

    public fun renderFrame(
        width: Int,
        height: Int
    ): Boolean = mpvRenderer.renderFrame(width, height)

    public fun attachCanvas(canvas: Canvas) {
        if (isReleased) return
        attachedCanvas = canvas

        fun bindDisplayableCanvas() {
            if (!canvas.isDisplayable) return
            val wid =
                runCatching {
                    com.sun.jna.Native
                        .getComponentID(canvas)
                }.getOrDefault(0L)
            if (wid <= 0L) return

            val isLinux = System.getProperty("os.name", "").lowercase().contains("linux")
            val platformOptions = listOfNotNull(
                "wid" to wid.toString(),
                if (isLinux) "gpu-context" to "x11egl,x11vk,x11,auto" else null,
            )
            val options = initialOptions().filterNot { it.first == "gpu-context" && isLinux } + platformOptions
            val engine = JnaMpvEngine.create(options) ?: return
            attachEngine(engine)
        }

        if (canvas.isDisplayable) {
            bindDisplayableCanvas()
        } else {
            canvas.addHierarchyListener(object : java.awt.event.HierarchyListener {
                override fun hierarchyChanged(e: java.awt.event.HierarchyEvent) {
                    if ((
                            e.changeFlags and java.awt.event.HierarchyEvent.DISPLAYABILITY_CHANGED
                                .toLong()
                        ) != 0L &&
                        canvas.isDisplayable
                    ) {
                        canvas.removeHierarchyListener(this)
                        bindDisplayableCanvas()
                    }
                }
            })
        }
    }

    public fun detachCanvas() {
        try {
            setMpvProperty("wid", "0")
            setMpvProperty("vo", "null")
        } catch (_: Throwable) {
        }
        detachEngine()
    }

    override fun onEngineAttached(engine: MpvEngine) {
        super.onEngineAttached(engine)
        engine.setProperty("volume", _volume.value.toString())
        engine.setProperty("mute", if (_isMuted.value) "yes" else "no")
    }

    override fun setVolume(volume: Int) {
        val newVol = volume.coerceIn(0, 100)
        _volume.value = newVol
        setMpvProperty("volume", newVol.toString())
    }

    public fun toggleMute() {
        val nextMuted = !_isMuted.value
        _isMuted.value = nextMuted
        setMpvProperty("mute", if (nextMuted) "yes" else "no")
    }

    private val ambientScalePaint by lazy {
        Paint().apply {
            filterQuality = FilterQuality.Low
            blendMode = BlendMode.Src
            isAntiAlias = false
        }
    }
    private var ambientThumbA: ImageBitmap? = null
    private var ambientThumbB: ImageBitmap? = null
    private var ambientCanvasA: ComposeCanvas? = null
    private var ambientCanvasB: ComposeCanvas? = null
    private var useAmbientThumbA = true

    override suspend fun captureAmbientFrame(targetDimension: Int): AmbientFrame? {
        val inMemoryFrame = mpvRenderer.renderedFrame.value
        if (inMemoryFrame != null && inMemoryFrame.width > 0 && inMemoryFrame.height > 0) {
            return captureFromRenderedFrame(inMemoryFrame, targetDimension)
        }
        return captureFromScreenshot()
    }

    private fun captureFromRenderedFrame(
        inMemoryFrame: ImageBitmap,
        targetDimension: Int,
    ): AmbientFrame {
        val subRect = computeActiveVideoSubRect(inMemoryFrame.width, inMemoryFrame.height, videoSize.value)
        val cropLeft = subRect.left
        val cropTop = subRect.top
        val cropRight = subRect.right.coerceAtLeast(cropLeft + 1)
        val cropBottom = subRect.bottom.coerceAtLeast(cropTop + 1)
        val cropW = (cropRight - cropLeft).coerceAtLeast(1)
        val cropH = (cropBottom - cropTop).coerceAtLeast(1)
        val thumbW = targetDimension.coerceIn(16, 320)
        val thumbH = kotlin.math
            .round(thumbW.toFloat() * cropH / cropW)
            .toInt()
            .coerceAtLeast(16)

        val (targetBitmap, targetCanvas) = acquireAmbientThumb(thumbW, thumbH)
        targetCanvas.drawImageRect(
            image = inMemoryFrame,
            srcOffset = IntOffset(cropLeft, cropTop),
            srcSize = IntSize(cropW, cropH),
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(thumbW, thumbH),
            paint = ambientScalePaint,
        )
        return wrapImageBitmap(targetBitmap)
    }

    private fun acquireAmbientThumb(
        width: Int,
        height: Int,
    ): Pair<ImageBitmap, ComposeCanvas> {
        val curA = ambientThumbA
        val curB = ambientThumbB
        if (curA == null || curB == null || curA.width != width || curA.height != height) {
            val newA = ImageBitmap(width, height)
            val newB = ImageBitmap(width, height)
            val canvasA = ComposeCanvas(newA)
            val canvasB = ComposeCanvas(newB)
            ambientThumbA = newA
            ambientThumbB = newB
            ambientCanvasA = canvasA
            ambientCanvasB = canvasB
            useAmbientThumbA = false
            return newA to canvasA
        }
        val pickA = useAmbientThumbA
        useAmbientThumbA = !pickA
        return if (pickA) {
            curA to (ambientCanvasA ?: ComposeCanvas(curA).also { ambientCanvasA = it })
        } else {
            curB to (ambientCanvasB ?: ComposeCanvas(curB).also { ambientCanvasB = it })
        }
    }

    private fun wrapImageBitmap(imageBitmap: ImageBitmap): AmbientFrame =
        object : AmbientFrame {
            private val pixelBuf = IntArray(1)

            override val width: Int get() = imageBitmap.width
            override val height: Int get() = imageBitmap.height

            override fun getRgb(
                x: Int,
                y: Int,
            ): Int {
                if (x !in 0 until width || y !in 0 until height) return 0
                imageBitmap.readPixels(pixelBuf, startX = x, startY = y, width = 1, height = 1)
                return pixelBuf[0]
            }

            override fun toImageBitmap(): ImageBitmap = imageBitmap

            override fun release() {}
        }

    private fun captureFromScreenshot(): AmbientFrame? {
        val path = tempAmbientFile.absolutePath
        val taken = executeMpvCommand("screenshot-to-file", path, "video")
        if (!taken || !tempAmbientFile.exists()) return null
        val img = ImageIO.read(tempAmbientFile) ?: return null
        if (img.width <= 0 || img.height <= 0) return null
        return wrapBufferedImage(img)
    }

    private fun wrapBufferedImage(image: java.awt.image.BufferedImage): AmbientFrame {
        val imageBitmap = image.toComposeImageBitmap()
        return object : AmbientFrame {
            override val width: Int get() = image.width
            override val height: Int get() = image.height

            override fun getRgb(
                x: Int,
                y: Int,
            ): Int = image.getRGB(x, y)

            override fun toImageBitmap(): androidx.compose.ui.graphics.ImageBitmap = imageBitmap

            override fun release() {}
        }
    }

    internal override fun detachEngine() {
        detachRenderer()
        super.detachEngine()
    }

    override fun release() {
        detachRenderer()
        detachCanvas()
        super.release()
        runCatching { tempAmbientFile.delete() }.let { }
    }
}
