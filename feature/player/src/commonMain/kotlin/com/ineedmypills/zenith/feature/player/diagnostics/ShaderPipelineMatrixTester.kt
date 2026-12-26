package com.ineedmypills.zenith.feature.player.diagnostics

import com.ineedmypills.zenith.domain.model.Anime4kPreset
import com.ineedmypills.zenith.domain.model.Anime4kUltraPreset
import com.ineedmypills.zenith.domain.model.ArtCnnModel
import com.ineedmypills.zenith.domain.model.EnhancerEngine
import com.ineedmypills.zenith.domain.model.GpuProfile
import com.ineedmypills.zenith.feature.player.player.VideoEnhancerPipelineBuilder

public data class MatrixTestResult(
    val totalCombinationsTested: Int,
    val successfulCombinations: Int,
    val failedCombinations: Int,
    val totalTimeNanos: Long,
    val logs: List<String>,
    val errors: List<String>,
)

public object ShaderPipelineMatrixTester {
    private class MatrixAccumulator(
        private val availableShaderKeys: Set<String>,
        val logs: MutableList<String> = mutableListOf(),
        val errors: MutableList<String> = mutableListOf(),
    ) {
        var testedCount: Int = 0
            private set
        var successCount: Int = 0
            private set

        fun record(
            successLabel: String,
            errorPrefix: String,
            chain: List<String>,
        ) {
            testedCount++
            val missing = chain.filter { it !in availableShaderKeys }
            if (missing.isNotEmpty()) {
                val err = "$errorPrefix -> Отсутствуют шейдеры: $missing"
                errors.add(err)
                logs.add(err)
            } else {
                successCount++
                logs.add("✅ $successLabel -> ${chain.size} шейдеров: [${chain.joinToString(", ")}]")
            }
        }
    }

    public fun testPipelineMatrix(
        availableShaderKeys: Set<String>,
        isMobilePlatform: Boolean,
    ): MatrixTestResult {
        val startNano = kotlin.time.TimeSource.Monotonic
            .markNow()
        val acc = MatrixAccumulator(availableShaderKeys)

        acc.logs.add("=== 🚀 Запуск синтеза матрицы шейдерных пайплайнов (Платформа: ${if (isMobilePlatform) "Android/Mobile" else "Desktop/JVM"}) ===")

        testAnime4kPresets(acc, isMobilePlatform)
        testAnime4kUltraPresets(acc, isMobilePlatform)
        testArtCnnModels(acc, isMobilePlatform)
        testStandaloneEngines(acc, isMobilePlatform)
        test4kPostProcessing(acc, isMobilePlatform)

        val elapsedNanos = startNano.elapsedNow().inWholeNanoseconds
        val elapsedMs = elapsedNanos / 1_000_000.0
        acc.logs.add("=== 🏁 Итог тестирования матрицы: ${acc.successCount}/${acc.testedCount} комбинаций успешно (${(elapsedMs * 100).toInt() / 100.0}ms) ===")

        return MatrixTestResult(
            totalCombinationsTested = acc.testedCount,
            successfulCombinations = acc.successCount,
            failedCombinations = acc.testedCount - acc.successCount,
            totalTimeNanos = elapsedNanos,
            logs = acc.logs,
            errors = acc.errors,
        )
    }

    private fun testAnime4kPresets(
        acc: MatrixAccumulator,
        isMobilePlatform: Boolean,
    ) {
        for (preset in Anime4kPreset.entries) {
            for (gpu in GpuProfile.entries) {
                val chain = VideoEnhancerPipelineBuilder.buildPipeline(
                    presetType = preset.rawId,
                    presetMode = gpu.rawId,
                    isMobilePlatform = isMobilePlatform,
                )
                acc.record(
                    successLabel = "[Anime4K] ${preset.rawId} | ${gpu.rawId}",
                    errorPrefix = "❌ [Anime4K] Пресет: ${preset.name} (${preset.rawId}), Профиль: ${gpu.name} (${gpu.rawId})",
                    chain = chain,
                )
            }
        }
    }

    private fun testAnime4kUltraPresets(
        acc: MatrixAccumulator,
        isMobilePlatform: Boolean,
    ) {
        for (ultra in Anime4kUltraPreset.entries) {
            val chain = VideoEnhancerPipelineBuilder.buildPipeline(
                presetType = EnhancerEngine.ANIME4K_ULTRA.rawId,
                presetMode = ultra.rawId,
                isMobilePlatform = isMobilePlatform,
                krigBilateral = true,
            )
            acc.record(
                successLabel = "[Anime4K-Ultra] ${ultra.rawId}",
                errorPrefix = "❌ [Anime4K-Ultra] Пресет: ${ultra.name} (${ultra.rawId})",
                chain = chain,
            )
        }
    }

    private fun testArtCnnModels(
        acc: MatrixAccumulator,
        isMobilePlatform: Boolean,
    ) {
        for (model in ArtCnnModel.entries) {
            for (gpu in GpuProfile.entries) {
                val chain = VideoEnhancerPipelineBuilder.buildPipeline(
                    presetType = EnhancerEngine.ART_CNN.rawId,
                    presetMode = "${model.rawId} ${gpu.rawId}",
                    isMobilePlatform = isMobilePlatform,
                    krigBilateral = true,
                )
                acc.record(
                    successLabel = "[ArtCNN] ${model.rawId} | ${gpu.rawId}",
                    errorPrefix = "❌ [ArtCNN] Модель: ${model.name} (${model.rawId}), Профиль: ${gpu.name} (${gpu.rawId})",
                    chain = chain,
                )
            }
        }
    }

    private fun testStandaloneEngines(
        acc: MatrixAccumulator,
        isMobilePlatform: Boolean,
    ) {
        for (engine in listOf(EnhancerEngine.RAVU.rawId)) {
            val chain = VideoEnhancerPipelineBuilder.buildPipeline(
                presetType = engine,
                presetMode = GpuProfile.OPTIMAL.rawId,
                isMobilePlatform = isMobilePlatform,
                krigBilateral = true,
                casSharpen = true,
            )
            acc.record(
                successLabel = "[Engine: $engine]",
                errorPrefix = "❌ [Engine: $engine]",
                chain = chain,
            )
        }
    }

    private fun test4kPostProcessing(
        acc: MatrixAccumulator,
        isMobilePlatform: Boolean,
    ) {
        val chain = VideoEnhancerPipelineBuilder.buildPipeline(
            presetType = Anime4kPreset.MODE_A.rawId,
            presetMode = GpuProfile.HIGH.rawId,
            isMobilePlatform = isMobilePlatform,
            is4kVideo = true,
            krigBilateral = true,
            casSharpen = true,
        )
        acc.record(
            successLabel = "[Full Post-Processing 4K] (Krig, CAS)",
            errorPrefix = "❌ [Full Post-Processing 4K]",
            chain = chain,
        )
    }
}
