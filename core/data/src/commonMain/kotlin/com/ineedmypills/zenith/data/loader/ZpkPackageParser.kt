package com.ineedmypills.zenith.data.loader

import arrow.core.Either
import arrow.core.raise.Raise
import arrow.core.raise.either
import arrow.core.raise.ensure
import arrow.core.raise.ensureNotNull
import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.domain.model.DomainError
import com.ineedmypills.zenith.provider.model.PACKAGE_FORMAT
import com.ineedmypills.zenith.provider.model.PluginManifest
import com.ineedmypills.zenith.provider.model.ZpkPackageEnvelope
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okio.Buffer
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.Path.Companion.toPath
import okio.openZip
import okio.use

private const val MAX_PACKAGE_BYTES = ZpkPackageEnvelope.MAX_TOTAL_UNCOMPRESSED_BYTES
private const val MAX_MANIFEST_BYTES = ZpkPackageEnvelope.MAX_MANIFEST_BYTES
private const val MAX_EXECUTABLE_BYTES = ZpkPackageEnvelope.MAX_ENTRYPOINT_BYTES
private const val MAX_SETTINGS_BYTES = ZpkPackageEnvelope.MAX_SETTINGS_BYTES
private const val MAX_ICON_BYTES = ZpkPackageEnvelope.MAX_ICON_BYTES
private const val MAX_RESOURCE_BYTES = ZpkPackageEnvelope.MAX_RESOURCE_BYTES
private const val MAX_PACKAGE_ENTRIES = ZpkPackageEnvelope.MAX_ENTRY_COUNT

public data class ZpkPackage(
    val manifest: PluginManifest,
    val rawSettingsJson: String?,
    val iconBytes: ByteArray?,
    val binaryName: String,
    val binaryBytes: ByteArray,
    val manifestBytes: ByteArray,
    val executableArtifacts: Map<String, ByteArray>,
    val packageEntries: Map<String, ByteArray>,
)

public class ZpkPackageParser(
    private val fileSystem: FileSystem = FileSystem.SYSTEM,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    },
) {
    private val logger = Logger.withTag("ZpkPackageParser")

    private class OpenedArchive(
        val zipFs: FileSystem,
        val rootEntries: List<Path>,
        val manifestBytes: ByteArray,
        val manifest: PluginManifest,
    )

    private class ManifestEntryNames(
        val settingsName: String,
        val jvmName: String,
        val androidName: String,
        val jsEntrypoint: String,
        val iconName: String,
    )

    internal fun inspectManifest(zpkPath: Path): Either<DomainError, PluginManifest> =
        either {
            openAndReadManifest(zpkPath).manifest
        }

    public fun parse(
        zpkPath: Path,
        preferAndroidDex: Boolean = false,
    ): Either<DomainError, ZpkPackage> =
        either {
            val archive = openAndReadManifest(zpkPath)
            val entryNames = resolveAndValidateEntryNames(archive.manifest)
            val packageEntries = mutableMapOf<String, ByteArray>()
            var totalBytes = readRootEntries(archive, zpkPath, entryNames, packageEntries)
            totalBytes = readAssetEntries(archive.zipFs, packageEntries, totalBytes)
            validatePortableEnvelope(archive.manifest, archive.manifestBytes, packageEntries)
            assemblePackage(archive, entryNames, packageEntries, preferAndroidDex)
        }

    private fun Raise<DomainError>.openAndReadManifest(zpkPath: Path): OpenedArchive {
        with(PackageEnvelopeValidator) {
            ensurePackageFileExists(fileSystem, zpkPath)
            ensurePackageSizeBounds(fileSystem, zpkPath, MAX_PACKAGE_BYTES)
        }
        val zipFs = openZipSafely(zpkPath)
        val rootEntries = zipFs.list("/".toPath())
        with(PackageEnvelopeValidator) { ensureArchiveStructure(zipFs, rootEntries, MAX_PACKAGE_ENTRIES) }
        val manifestPath = "/manifest.json".toPath()
        ensure(zipFs.exists(manifestPath)) { DomainError.Storage("Invalid package: missing manifest.json in $zpkPath") }
        val manifestBytes =
            ensureNotNull(readEntrySafely(zipFs, manifestPath, MAX_MANIFEST_BYTES, "Corrupted zip package $zpkPath")) {
                DomainError.Storage("Package manifest is missing")
            }
        val manifest = decodeManifestSafely(manifestBytes)
        with(PackageEnvelopeValidator) { ensureManifestIdValid(manifest) }
        return OpenedArchive(zipFs, rootEntries, manifestBytes, manifest)
    }

    private fun Raise<DomainError>.openZipSafely(zpkPath: Path): FileSystem =
        try {
            fileSystem.openZip(zpkPath)
        } catch (e: IOException) {
            logger.e(e) { "Failed to read zip archive from $zpkPath" }
            raise(DomainError.Storage("Corrupted zip package $zpkPath: ${e.message.orEmpty()}", e))
        } catch (e: IllegalArgumentException) {
            logger.e(e) { "Failed to read zip archive from $zpkPath" }
            raise(DomainError.Storage("Corrupted zip package $zpkPath: ${e.message.orEmpty()}", e))
        }

    private fun Raise<DomainError>.decodeManifestSafely(manifestBytes: ByteArray): PluginManifest =
        try {
            json.decodeFromString(PluginManifest.serializer(), manifestBytes.decodeToString())
        } catch (e: SerializationException) {
            logger.e(e) { "Failed to parse manifest.json" }
            raise(DomainError.Parsing("Failed to parse manifest.json: ${e.message.orEmpty()}", e))
        } catch (e: IllegalArgumentException) {
            logger.e(e) { "Failed to parse manifest.json" }
            raise(DomainError.Parsing("Failed to parse manifest.json: ${e.message.orEmpty()}", e))
        }

    private fun Raise<DomainError>.resolveAndValidateEntryNames(manifest: PluginManifest): ManifestEntryNames {
        val names =
            ManifestEntryNames(
                settingsName = manifest.settings ?: "settings.json",
                jvmName = "provider.jar",
                androidName = "provider.dex",
                jsEntrypoint = manifest.entrypoint.ifBlank { manifest.entry.js.ifBlank { "index.js" } },
                iconName = manifest.icon ?: "icon.png",
            )
        with(PackageEnvelopeValidator) {
            ensureSafeEntryName(names.settingsName, "settings")
            ensureSafeEntryName(names.jsEntrypoint, "provider executable")
            ensureSafeEntryName(names.jvmName, "provider executable")
            ensureSafeEntryName(names.androidName, "provider executable")
            ensureSafeEntryName(names.iconName, "icon")
        }
        return names
    }

    private fun Raise<DomainError>.readRootEntries(
        archive: OpenedArchive,
        zpkPath: Path,
        entryNames: ManifestEntryNames,
        packageEntries: MutableMap<String, ByteArray>,
    ): Long {
        var totalBytes = 0L
        val files = archive.rootEntries.filter { entry ->
            entry.name != "manifest.json" &&
                archive.zipFs.metadataOrNull(entry)?.isDirectory != true
        }
        for (path in files) {
            with(PackageEnvelopeValidator) { ensureSafeEntryName(path.name, "package") }
            val maxBytes = maxBytesForEntry(path.name, entryNames)
            val bytes =
                ensureNotNull(readEntrySafely(archive.zipFs, path, maxBytes, "Corrupted zip package $zpkPath")) {
                    DomainError.Storage("Package entry ${path.name} is missing")
                }
            totalBytes += bytes.size.toLong()
            ensure(totalBytes <= MAX_PACKAGE_BYTES) {
                DomainError.Storage("Package contents exceed the uncompressed size limit")
            }
            packageEntries[path.name] = bytes
        }
        return totalBytes
    }

    private fun maxBytesForEntry(
        name: String,
        entryNames: ManifestEntryNames,
    ): Long {
        val lower = name.lowercase()
        return when {
            lower.endsWith(".jar") || lower.endsWith(".dex") || lower.endsWith(".apk") || lower.endsWith(".js") -> MAX_EXECUTABLE_BYTES
            name == entryNames.settingsName -> MAX_SETTINGS_BYTES
            name == entryNames.iconName -> MAX_ICON_BYTES
            else -> MAX_RESOURCE_BYTES
        }
    }

    private fun Raise<DomainError>.readAssetEntries(
        zipFs: FileSystem,
        packageEntries: MutableMap<String, ByteArray>,
        initialBytes: Long,
    ): Long {
        val assetsRoot = "/assets".toPath()
        if (!zipFs.exists(assetsRoot) || zipFs.metadataOrNull(assetsRoot)?.isDirectory != true) return initialBytes
        val assetFiles = zipFs.list(assetsRoot).filter { zipFs.metadataOrNull(it)?.isDirectory != true }
        ensure(packageEntries.size + assetFiles.size + 1 <= MAX_PACKAGE_ENTRIES) {
            DomainError.Storage("Package contains too many entries")
        }
        var totalBytes = initialBytes
        for (assetPath in assetFiles) {
            val relName = "assets/${assetPath.name}"
            with(PackageEnvelopeValidator) { ensureSafeEntryName(assetPath.name, "asset") }
            val lower = assetPath.name.lowercase()
            ensure(lower.endsWith(".svg") || lower.endsWith(".png")) {
                DomainError.Parsing("Unsupported asset format: $relName")
            }
            val bytes =
                ensureNotNull(readEntrySafely(zipFs, assetPath, MAX_RESOURCE_BYTES, "Corrupted zip asset $relName")) {
                    DomainError.Storage("Package asset $relName is missing")
                }
            totalBytes += bytes.size.toLong()
            ensure(totalBytes <= MAX_PACKAGE_BYTES) {
                DomainError.Storage("Package contents exceed the uncompressed size limit")
            }
            packageEntries[relName] = bytes
        }
        return totalBytes
    }

    private fun Raise<DomainError>.validatePortableEnvelope(
        manifest: PluginManifest,
        manifestBytes: ByteArray,
        packageEntries: Map<String, ByteArray>,
    ) {
        if (manifest.packageFormat != PACKAGE_FORMAT) return
        val allEntrySizes =
            buildMap {
                put("manifest.json", manifestBytes.size.toLong())
                packageEntries.forEach { (name, bytes) -> put(name, bytes.size.toLong()) }
            }
        val envelopeResult = ZpkPackageEnvelope.validateEnvelope(manifest, allEntrySizes)
        if (envelopeResult is ZpkPackageEnvelope.ValidationResult.Invalid) {
            raise(
                DomainError.Security(
                    "Invalid portable package envelope for ${manifest.id.value}: ${envelopeResult.errors.joinToString("; ")}",
                ),
            )
        }
    }

    private fun Raise<DomainError>.assemblePackage(
        archive: OpenedArchive,
        entryNames: ManifestEntryNames,
        packageEntries: Map<String, ByteArray>,
        preferAndroidDex: Boolean,
    ): ZpkPackage {
        val executableArtifacts =
            packageEntries.filterKeys { name ->
                name.lowercase().let { lower ->
                    lower.endsWith(".jar") || lower.endsWith(".dex") || lower.endsWith(".apk") ||
                        lower.endsWith(".js")
                }
            }
        val rawSettingsJson = packageEntries[entryNames.settingsName]?.decodeToString()
        val packageManifest = applySettingsSchemaSafely(archive.manifest, rawSettingsJson)
        val targetBinaryName = selectTargetBinaryName(executableArtifacts, entryNames, preferAndroidDex)
        val binaryBytes =
            ensureNotNull(executableArtifacts[targetBinaryName]) {
                DomainError.Storage("Package missing required binary ($targetBinaryName) for ${archive.manifest.id.value}")
            }
        return ZpkPackage(
            manifest = packageManifest,
            rawSettingsJson = rawSettingsJson,
            iconBytes = packageEntries[entryNames.iconName],
            binaryName = targetBinaryName,
            binaryBytes = binaryBytes,
            manifestBytes = archive.manifestBytes,
            executableArtifacts = executableArtifacts,
            packageEntries = packageEntries,
        )
    }

    private fun Raise<DomainError>.applySettingsSchemaSafely(
        manifest: PluginManifest,
        rawSettingsJson: String?,
    ): PluginManifest =
        try {
            ProviderPackageSettingsSchema.apply(manifest, rawSettingsJson)
        } catch (error: SerializationException) {
            logger.e(error) { "Failed to parse provider settings schema" }
            raise(DomainError.Parsing("Failed to parse provider settings schema: ${error.message.orEmpty()}", error))
        } catch (error: IllegalArgumentException) {
            logger.e(error) { "Failed to parse provider settings schema" }
            raise(DomainError.Parsing("Failed to parse provider settings schema: ${error.message.orEmpty()}", error))
        } catch (error: IllegalStateException) {
            logger.e(error) { "Failed to parse provider settings schema" }
            raise(DomainError.Parsing("Failed to parse provider settings schema: ${error.message.orEmpty()}", error))
        }

    private fun selectTargetBinaryName(
        executableArtifacts: Map<String, ByteArray>,
        entryNames: ManifestEntryNames,
        preferAndroidDex: Boolean,
    ): String =
        when {
            executableArtifacts.containsKey(entryNames.jsEntrypoint) -> entryNames.jsEntrypoint
            executableArtifacts.containsKey("index.js") -> "index.js"
            preferAndroidDex && executableArtifacts.containsKey(entryNames.androidName) -> entryNames.androidName
            executableArtifacts.containsKey(entryNames.jvmName) -> entryNames.jvmName
            executableArtifacts.containsKey(entryNames.androidName) -> entryNames.androidName
            else -> entryNames.jsEntrypoint
        }

    private fun Raise<DomainError>.readEntrySafely(
        zipFs: FileSystem,
        path: Path,
        maxBytes: Long,
        errorPrefix: String,
    ): ByteArray? =
        try {
            readEntry(zipFs, path, maxBytes)
        } catch (e: IOException) {
            raise(DomainError.Storage("$errorPrefix: ${e.message.orEmpty()}", e))
        } catch (e: IllegalArgumentException) {
            raise(DomainError.Storage("$errorPrefix: ${e.message.orEmpty()}", e))
        }

    private fun readEntry(
        zipFs: FileSystem,
        path: Path,
        maxBytes: Long,
    ): ByteArray? {
        if (!zipFs.exists(path)) return null
        return zipFs.source(path).use { source ->
            val buffer = Buffer()
            while (true) {
                val bytesRead = source.read(buffer, maxBytes - buffer.size + 1)
                if (bytesRead == -1L) break
                require(buffer.size <= maxBytes) { "Package entry ${path.name} exceeds the $maxBytes-byte limit" }
            }
            buffer.readByteArray()
        }
    }

    private fun isSafeEntryName(name: String): Boolean = PackageEnvelopeValidator.isSafeEntryName(name)
}
