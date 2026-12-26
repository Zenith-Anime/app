package com.ineedmypills.zenith.feature.player.diagnostics

import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.IOException
import okio.Path.Companion.toPath

public data class ShaderHeaderInfo(
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val lineCount: Int,
    val sha256: String,
    val hooks: List<String>,
    val binds: List<String>,
    val saves: List<String>,
    val descriptions: List<String>,
    val hasHookFunction: Boolean,
    val isSyntaxBalanced: Boolean,
    val hasPrecisionSpecifier: Boolean,
    val isValid: Boolean,
    val errors: List<String>,
)

public object ShaderIntegrityValidator {
    public fun validateShader(
        name: String,
        filePath: String,
        fileSystem: FileSystem = FileSystem.SYSTEM,
    ): ShaderHeaderInfo {
        val path = filePath.toPath()
        if (!fileSystem.exists(path)) {
            return invalidShaderInfo(name, filePath, "N/A", "Файл не найден на диске: $filePath")
        }

        return try {
            val content = fileSystem.read(path) { readUtf8() }
            parseShaderContent(name, filePath, content)
        } catch (e: IOException) {
            invalidShaderInfo(name, filePath, "ERROR", "Ошибка чтения GLSL файла: ${e.message.orEmpty()}")
        } catch (e: IllegalArgumentException) {
            invalidShaderInfo(name, filePath, "ERROR", "Ошибка чтения GLSL файла: ${e.message.orEmpty()}")
        }
    }

    private class ScannedShaderDirectives(
        val hooks: List<String>,
        val binds: List<String>,
        val saves: List<String>,
        val descriptions: List<String>,
        val openBraces: Int,
        val closeBraces: Int,
        val hasHookFunction: Boolean,
        val hasPrecision: Boolean,
    )

    private fun parseShaderContent(
        name: String,
        filePath: String,
        content: String,
    ): ShaderHeaderInfo {
        val lines = content.lines()
        val encoded = content.encodeUtf8()
        val sizeBytes = encoded.size.toLong()
        val scanned = scanShaderLines(lines)
        val isSyntaxBalanced = scanned.openBraces == scanned.closeBraces
        val errors = collectValidationErrors(isSyntaxBalanced, scanned)

        return ShaderHeaderInfo(
            name = name,
            path = filePath,
            sizeBytes = sizeBytes,
            lineCount = lines.size,
            sha256 = encoded.sha256().hex(),
            hooks = scanned.hooks,
            binds = scanned.binds,
            saves = scanned.saves,
            descriptions = scanned.descriptions,
            hasHookFunction = scanned.hasHookFunction,
            isSyntaxBalanced = isSyntaxBalanced,
            hasPrecisionSpecifier = scanned.hasPrecision,
            isValid = errors.isEmpty() && sizeBytes > 0,
            errors = errors,
        )
    }

    private fun scanShaderLines(lines: List<String>): ScannedShaderDirectives {
        val hooks = mutableListOf<String>()
        val binds = mutableListOf<String>()
        val saves = mutableListOf<String>()
        val descriptions = mutableListOf<String>()
        var openBraces = 0
        var closeBraces = 0
        var hasHookFunction = false
        var hasPrecision = false

        for (line in lines) {
            val trimmed = line.trim()
            when {
                trimmed.startsWith("//!HOOK") -> hooks.add(trimmed.removePrefix("//!HOOK").trim())
                trimmed.startsWith("//!BIND") -> binds.add(trimmed.removePrefix("//!BIND").trim())
                trimmed.startsWith("//!SAVE") -> saves.add(trimmed.removePrefix("//!SAVE").trim())
                trimmed.startsWith("//!DESC") -> descriptions.add(trimmed.removePrefix("//!DESC").trim())
                trimmed.contains("hook(") -> hasHookFunction = true
                trimmed.contains("precision mediump float;") -> hasPrecision = true
            }
            for (ch in line) {
                if (ch == '{') openBraces++
                if (ch == '}') closeBraces++
            }
        }
        return ScannedShaderDirectives(hooks, binds, saves, descriptions, openBraces, closeBraces, hasHookFunction, hasPrecision)
    }

    private fun collectValidationErrors(
        isSyntaxBalanced: Boolean,
        scanned: ScannedShaderDirectives,
    ): List<String> =
        buildList {
            if (!isSyntaxBalanced) {
                add("Несбалансированные фигурные скобки: { = ${scanned.openBraces}, } = ${scanned.closeBraces}")
            }
            if (scanned.hooks.isEmpty()) {
                add("Отсутствуют директивы //!HOOK в GLSL коде")
            }
            if (!scanned.hasHookFunction) {
                add("Отсутствует сигнатура точки входа vec4 hook()")
            }
        }

    private fun invalidShaderInfo(
        name: String,
        filePath: String,
        sha256: String,
        errorMessage: String,
    ): ShaderHeaderInfo =
        ShaderHeaderInfo(
            name = name,
            path = filePath,
            sizeBytes = 0,
            lineCount = 0,
            sha256 = sha256,
            hooks = emptyList(),
            binds = emptyList(),
            saves = emptyList(),
            descriptions = emptyList(),
            hasHookFunction = false,
            isSyntaxBalanced = false,
            hasPrecisionSpecifier = false,
            isValid = false,
            errors = listOf(errorMessage),
        )
}
