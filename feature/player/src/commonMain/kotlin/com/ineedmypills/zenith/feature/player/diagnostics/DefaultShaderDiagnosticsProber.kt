package com.ineedmypills.zenith.feature.player.diagnostics

import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.domain.model.DiagnosticCategory
import com.ineedmypills.zenith.domain.model.DiagnosticItemResult
import com.ineedmypills.zenith.domain.model.PlaybackStatus
import com.ineedmypills.zenith.domain.repository.ShaderDiagnosticsProber
import okio.FileSystem
import okio.IOException
import okio.Path.Companion.toPath

public class DefaultShaderDiagnosticsProber(
    private val shaderMapProvider: () -> Map<String, String>,
    private val appliedShaderProvider: (String, Float) -> String?,
    private val isMobilePlatform: Boolean,
    private val fileSystem: FileSystem = FileSystem.SYSTEM,
) : ShaderDiagnosticsProber {
    private val logger = Logger.withTag("ShaderDiagnosticsProber")

    override suspend fun probeShaders(): List<DiagnosticItemResult> {
        val shadersMap = loadShadersMap()
        return listOf(
            probeShaderIntegrity(shadersMap),
            probeDynamicPatching(),
            probePipelineMatrix(shadersMap.keys),
        )
    }

    private fun loadShadersMap(): Map<String, String> =
        try {
            shaderMapProvider()
        } catch (e: IOException) {
            logger.w(e) { "Failed to load shader map" }
            emptyMap()
        } catch (e: IllegalStateException) {
            logger.w(e) { "Failed to load shader map" }
            emptyMap()
        } catch (e: IllegalArgumentException) {
            logger.w(e) { "Failed to load shader map" }
            emptyMap()
        }

    private fun probeShaderIntegrity(shadersMap: Map<String, String>): DiagnosticItemResult {
        val startIntegrity = kotlin.time.TimeSource.Monotonic
            .markNow()
        val integrityLogs = mutableListOf<String>()
        val validatedShaders = mutableListOf<ShaderHeaderInfo>()

        integrityLogs.add("=== 🔬 Сканирование и AST-верификация GLSL шейдеров (${shadersMap.size} файлов) ===")
        for ((name, path) in shadersMap.toSortedMap()) {
            val info = ShaderIntegrityValidator.validateShader(name, path, fileSystem)
            validatedShaders.add(info)
            if (info.isValid) {
                val hooksSummary = info.hooks.joinToString(", ")
                integrityLogs.add("✅ [${info.name}] (${info.lineCount} строк, ${info.sizeBytes} B, SHA256: ${info.sha256.take(8)}...) -> Hooks: [$hooksSummary], Binds: ${info.binds.size}, Saves: ${info.saves.size}")
            } else {
                integrityLogs.add("❌ [${info.name}] Ошибки: ${info.errors.joinToString("; ")}")
            }
        }

        val validCount = validatedShaders.count { it.isValid }
        val integrityElapsedMs = startIntegrity.elapsedNow().inWholeMilliseconds
        val integrityStatus = if (validCount == shadersMap.size &&
            shadersMap.isNotEmpty()
        ) {
                PlaybackStatus.PLAYING
            } else {
                PlaybackStatus.FAILED_NOT_FOUND
            }

        return DiagnosticItemResult(
            id = "shader_integrity_assets",
            name = "GLSL Shaders Integrity & AST Validation",
            category = DiagnosticCategory.SHADERS,
            playbackStatus = integrityStatus,
            latencyMs = integrityElapsedMs,
            endpointOrUrl = "shaders/*.glsl (${shadersMap.size} файлов)",
            details = "$validCount/${shadersMap.size} шейдеров валидно (AST хуки, сбалансированные скобки, SHA-256 хеши)",
            format = "GLSL Hook Directive AST",
            logs = integrityLogs,
        )
    }

    private fun probeDynamicPatching(): DiagnosticItemResult {
        val startPatching = kotlin.time.TimeSource.Monotonic
            .markNow()
        val patchLogs = mutableListOf<String>()
        val patchTargets = listOf(
            Triple("AMD_CAS", 1.0f, "#define SHARPENING 0.333"),
            Triple("Anime4K_Deblur_DoG", 1.0f, "#define STRENGTH 0.4"),
            Triple("Anime4K_Darken_HQ", 1.0f, "#define STRENGTH 1.0"),
            Triple("Anime4K_Thin_HQ", 1.0f, "#define STRENGTH 0.4"),
        )

        patchLogs.add("=== ⚡ Тестирование динамического runtime-патчинга параметров шейдеров ===")
        val patchSuccessCount = patchTargets.count { (shaderName, strength, expectedSnippet) ->
            verifyPatchedShader(shaderName, strength, expectedSnippet, patchLogs)
        }

        val patchingElapsedMs = startPatching.elapsedNow().inWholeMilliseconds
        val patchingStatus = if (patchSuccessCount ==
            patchTargets.size
        ) {
                PlaybackStatus.PLAYING
            } else {
                PlaybackStatus.FAILED_CIPHER
            }

        return DiagnosticItemResult(
            id = "shader_dynamic_patching",
            name = "Runtime Shader Dynamic Patching",
            category = DiagnosticCategory.SHADERS,
            playbackStatus = patchingStatus,
            latencyMs = patchingElapsedMs,
            endpointOrUrl = "shaders/*_applied.glsl",
            details = "$patchSuccessCount/${patchTargets.size} фильтров запатчены (#define подстановка, атомарная запись)",
            format = "Dynamic #define Injection",
            logs = patchLogs,
        )
    }

    private fun verifyPatchedShader(
        shaderName: String,
        strength: Float,
        expectedSnippet: String,
        patchLogs: MutableList<String>,
    ): Boolean {
        val appliedPath = appliedShaderProvider(shaderName, strength)
        if (appliedPath == null || !fileSystem.exists(appliedPath.toPath())) {
            patchLogs.add("❌ [$shaderName] Не удалось сгенерировать applied-шейдер (путь: ${appliedPath.orEmpty()})")
            return false
        }
        val content = try {
            fileSystem.read(appliedPath.toPath()) { readUtf8() }
        } catch (e: IOException) {
            logger.w(e) { "Failed to read patched shader: $appliedPath" }
            ""
        }
        return if (content.contains(expectedSnippet)) {
            patchLogs.add("✅ [$shaderName] Патчинг успешен: $appliedPath содержит '$expectedSnippet'")
            true
        } else {
            patchLogs.add("⚠️ [$shaderName] Файл сгенерирован, но фрагмент '$expectedSnippet' не найден в GLSL")
            false
        }
    }

    private fun probePipelineMatrix(availableShaderKeys: Set<String>): DiagnosticItemResult {
        val matrixResult = ShaderPipelineMatrixTester.testPipelineMatrix(
            availableShaderKeys = availableShaderKeys,
            isMobilePlatform = isMobilePlatform,
        )
        val matrixStatus = if (matrixResult.failedCombinations == 0 &&
            matrixResult.totalCombinationsTested > 0
        ) {
                PlaybackStatus.PLAYING
            } else {
                PlaybackStatus.FAILED_NOT_FOUND
            }
        val matrixElapsedMs = (matrixResult.totalTimeNanos / 1_000_000.0).toLong()

        return DiagnosticItemResult(
            id = "shader_pipeline_matrix",
            name = "Video Enhancer Pipeline Synthesis Matrix",
            category = DiagnosticCategory.SHADERS,
            playbackStatus = matrixStatus,
            latencyMs = matrixElapsedMs,
            endpointOrUrl = "VideoEnhancerPipelineBuilder.buildPipeline()",
            details = "${matrixResult.successfulCombinations}/${matrixResult.totalCombinationsTested} комбинаций пайплайнов валидно (Anime4K, ArtCNN, GAN, RAVU, CAS)",
            format = "Multi-Engine Matrix",
            logs = matrixResult.logs,
            errorExplanation = if (matrixResult.errors.isNotEmpty()) matrixResult.errors.joinToString("\n") else null,
        )
    }
}
