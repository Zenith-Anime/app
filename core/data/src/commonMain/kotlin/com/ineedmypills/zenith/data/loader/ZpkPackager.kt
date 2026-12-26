package com.ineedmypills.zenith.data.loader

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.domain.model.DomainError
import com.ineedmypills.zenith.provider.model.PluginManifest
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.IOException
import okio.Path

public class ZpkPackager(
    private val fileSystem: FileSystem = FileSystem.SYSTEM,
    private val json: Json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    },
) {
    private val logger = Logger.withTag("ZpkPackager")

    public fun pack(
        manifest: PluginManifest,
        jarBytes: ByteArray? = null,
        dexBytes: ByteArray? = null,
        jsBytes: ByteArray? = null,
        settingsJson: String? = null,
        iconBytes: ByteArray? = null,
    ): Either<DomainError, ByteArray> {
        if (jarBytes == null && dexBytes == null && jsBytes == null) {
            return DomainError.Security("Cannot package a provider without an executable artifact").left()
        }
        return try {
            val entries = collectPackageEntries(manifest, jarBytes, dexBytes, jsBytes, settingsJson, iconBytes)
            val writer = ZipArchiveWriter()
            writer.putEntry("manifest.json", json.encodeToString(PluginManifest.serializer(), manifest).encodeToByteArray())
            entries.forEach { (name, bytes) -> writer.putEntry(name, bytes) }
            val packageBytes = writer.toByteArray()
            logger.d { "Successfully packed .zpk for plugin ${manifest.id.value} (${packageBytes.size} bytes)" }
            packageBytes.right()
        } catch (e: SerializationException) {
            packError(e)
        } catch (e: IllegalArgumentException) {
            packError(e)
        } catch (e: IOException) {
            packError(e)
        }
    }

    private fun collectPackageEntries(
        manifest: PluginManifest,
        jarBytes: ByteArray?,
        dexBytes: ByteArray?,
        jsBytes: ByteArray?,
        settingsJson: String?,
        iconBytes: ByteArray?,
    ): List<Pair<String, ByteArray>> {
        val entryNames = mutableSetOf("manifest.json")
        val entries = mutableListOf<Pair<String, ByteArray>>()
        val candidates =
            listOf(
                "provider.jar" to jarBytes,
                "provider.dex" to dexBytes,
                manifest.entrypoint.ifBlank { manifest.entry.js.ifBlank { "index.js" } } to jsBytes,
                (manifest.settings?.ifBlank { null } ?: "settings.json") to settingsJson?.encodeToByteArray(),
                (manifest.icon?.ifBlank { null } ?: "icon.png") to iconBytes,
            )
        candidates.forEach { (name, bytes) ->
            if (bytes != null) {
                validateEntryName(name, entryNames)
                entries.add(name to bytes)
            }
        }
        return entries
    }

    private fun validateEntryName(
        name: String,
        entryNames: MutableSet<String>,
    ) {
        val isSafe =
            name.isNotBlank() && name != "." && name != ".." && '/' !in name && '\\' !in name && '\u0000' !in name
        require(isSafe) { "Package entries must be safe root-level file names: $name" }
        require(entryNames.add(name)) { "Duplicate package entry: $name" }
    }

    private fun packError(error: Throwable): Either<DomainError, ByteArray> {
        logger.e(error) { "Failed to assemble .zpk package: ${error.message.orEmpty()}" }
        return DomainError.Storage("Failed to assemble .zpk: ${error.message.orEmpty()}", error).left()
    }

    public fun packToFile(
        outputPath: Path,
        manifest: PluginManifest,
        jarPath: Path? = null,
        dexPath: Path? = null,
        jsPath: Path? = null,
        settingsPath: Path? = null,
        iconPath: Path? = null,
    ): Either<DomainError, Path> =
        try {
            val packedResult =
                pack(
                    manifest = manifest,
                    jarBytes = readOptionalBytes(jarPath),
                    dexBytes = readOptionalBytes(dexPath),
                    jsBytes = readOptionalBytes(jsPath),
                    settingsJson = readOptionalUtf8(settingsPath),
                    iconBytes = readOptionalBytes(iconPath),
                )
            when (packedResult) {
                is Either.Left -> packedResult.value.left()

                is Either.Right -> {
                    writeOutputFile(outputPath, packedResult.value)
                    outputPath.right()
                }
            }
        } catch (e: IOException) {
            writeError(outputPath, e)
        } catch (e: IllegalArgumentException) {
            writeError(outputPath, e)
        } catch (e: IllegalStateException) {
            writeError(outputPath, e)
        }

    private fun readOptionalBytes(path: Path?): ByteArray? = path?.takeIf { fileSystem.exists(it) }?.let {
        fileSystem.read(it) { readByteArray() }
    }

    private fun readOptionalUtf8(path: Path?): String? = path?.takeIf { fileSystem.exists(it) }?.let {
        fileSystem.read(it) { readUtf8() }
    }

    private fun writeOutputFile(
        outputPath: Path,
        bytes: ByteArray,
    ) {
        val parent = outputPath.parent
        if (parent != null && !fileSystem.exists(parent)) {
            fileSystem.createDirectories(parent)
        }
        fileSystem.write(outputPath) { write(bytes) }
    }

    private fun writeError(
        outputPath: Path,
        error: Throwable,
    ): Either<DomainError, Path> {
        logger.e(error) { "Failed to write .zpk file to $outputPath: ${error.message.orEmpty()}" }
        return DomainError.Storage("Failed to write .zpk file: ${error.message.orEmpty()}", error).left()
    }
}
