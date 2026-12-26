package com.ineedmypills.zenith.data.loader

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.data.PlatformContext
import com.ineedmypills.zenith.data.isAndroid
import com.ineedmypills.zenith.data.quickjs.QuickJsProviderClient
import com.ineedmypills.zenith.data.quickjs.QuickJsRuntimePool
import com.ineedmypills.zenith.domain.model.DomainError
import com.ineedmypills.zenith.domain.model.ProviderSandboxState
import com.ineedmypills.zenith.domain.repository.AntiBotChallengeCoordinator
import com.ineedmypills.zenith.domain.repository.MirrorRepository
import com.ineedmypills.zenith.domain.repository.ProviderSettingsRepository
import com.ineedmypills.zenith.provider.StreamExtractorRegistry
import com.ineedmypills.zenith.provider.ZenithProvider
import com.ineedmypills.zenith.provider.model.PluginManifest
import com.ineedmypills.zenith.provider.model.ProviderId
import com.ineedmypills.zenith.provider.model.ProviderSdkInfo
import io.ktor.client.HttpClient
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import okio.FileSystem
import okio.IOException
import okio.Path

internal class ProviderPackageInstaller(
    private val platformContext: PlatformContext,
    private val quickJsRuntimePool: QuickJsRuntimePool,
    private val settingsRepository: ProviderSettingsRepository,
    private val mirrorRepository: MirrorRepository? = null,
    private val streamExtractorRegistry: StreamExtractorRegistry? = null,
    private val httpClient: HttpClient,
    private val fileSystem: FileSystem,
    private val packageParser: ZpkPackageParser,
    private val packageFiles: ProviderPackageFiles,
    private val sandboxState: ProviderSandboxState = ProviderSandboxState.AVAILABLE,
    private val customProviderFactory: ((manifest: PluginManifest, jsCode: String) -> ZenithProvider)? = null,
    private val antiBotCoordinator: AntiBotChallengeCoordinator? = null,
) {
    private val logger = Logger.withTag("ProviderPackageInstaller")

    private fun createProvider(
        manifest: PluginManifest,
        binaryBytes: ByteArray,
    ): ZenithProvider {
        val jsCode = binaryBytes.decodeToString()
        val custom = customProviderFactory
        if (custom != null) return custom.invoke(manifest, jsCode)
        val broker =
            DefaultProviderWorkerBroker(
                manifest = manifest,
                engine = httpClient.engine,
                settingsRepository = settingsRepository,
                mirrorRepository = mirrorRepository,
                streamExtractorRegistry = streamExtractorRegistry,
                antiBotCoordinator = antiBotCoordinator,
            )
        return QuickJsProviderClient.create(
            manifest = manifest,
            jsCode = jsCode,
            pool = quickJsRuntimePool,
            broker = broker,
        )
    }

    fun loadInstalled(
        zpkPath: Path,
        extensionsDir: Path,
    ): List<ZenithProvider> {
        if (sandboxState != ProviderSandboxState.AVAILABLE) {
            logger.w { "Provider loading is disabled because isolated execution is unavailable: $zpkPath" }
            return emptyList()
        }
        val parsed = parseInstalledPackage(zpkPath) ?: return emptyList()
        val binaryFile = extensionsDir / "${parsed.manifest.id.value}_extracted_${parsed.binaryName}"
        if (!packageFiles.writeBinaryIfDifferent(binaryFile, parsed.binaryBytes)) {
            logger.e { "Failed to write extracted binary for $zpkPath" }
            return emptyList()
        }
        val localIcon = packageFiles.saveIcon(extensionsDir, parsed.manifest.id, parsed.iconBytes)
        packageFiles.saveAssets(extensionsDir, parsed.manifest.id, parsed.packageEntries)
        val manifest = localIcon?.let { parsed.manifest.copy(icon = it) } ?: parsed.manifest
        val provider = instantiateProviderOrNull(manifest, parsed.binaryBytes) ?: return emptyList()
        logger.i { "Loaded installed provider ${manifest.id.value}" }
        return listOf(provider)
    }

    private fun parseInstalledPackage(zpkPath: Path): ZpkPackage? {
        val parsed =
            when (val result = packageParser.parse(zpkPath, preferAndroidDex = platformContext.isAndroid)) {
                is Either.Left -> {
                    logger.e(result.value.cause) {
                        "Failed to parse installed provider package $zpkPath: ${result.value.message}"
                    }
                    return null
                }

                is Either.Right -> result.value
            }
        if (parsed.manifest.sdkVersion != ProviderSdkInfo.VERSION) {
            logger.w {
                "Skipping provider ${parsed.manifest.id.value}: SDK ${parsed.manifest.sdkVersion} is not supported (${ProviderSdkInfo.VERSION})"
            }
            return null
        }
        if (!parsed.binaryName.endsWith(".js", ignoreCase = true)) {
            logger.w {
                "Skipping provider ${parsed.manifest.id.value}: unsupported non-JS entrypoint '${parsed.binaryName}'"
            }
            return null
        }
        return parsed
    }

    private fun instantiateProviderOrNull(
        manifest: PluginManifest,
        binaryBytes: ByteArray,
    ): ZenithProvider? =
        try {
            createProvider(manifest, binaryBytes)
        } catch (e: IllegalStateException) {
            logger.e(e) { "Failed to instantiate provider ${manifest.id.value}: ${e.message.orEmpty()}" }
            null
        } catch (e: SerializationException) {
            logger.e(e) { "Failed to instantiate provider ${manifest.id.value}: ${e.message.orEmpty()}" }
            null
        } catch (e: IllegalArgumentException) {
            logger.e(e) { "Failed to instantiate provider ${manifest.id.value}: ${e.message.orEmpty()}" }
            null
        } catch (e: IOException) {
            logger.e(e) { "Failed to instantiate provider ${manifest.id.value}: ${e.message.orEmpty()}" }
            null
        }

    fun removePreviousPackages(
        extensionsDir: Path,
        providerId: ProviderId,
        keepPackage: Path?,
    ) {
        val files =
            runCatching { fileSystem.list(extensionsDir) }.getOrElse { error ->
                logger.e(error) { "Unable to inspect installed packages while replacing ${providerId.value}" }
                return
            }
        for (file in files) {
            if (file == keepPackage || !file.name.endsWith(".zpk", ignoreCase = true)) continue
            when (val parsed = packageParser.inspectManifest(file)) {
                is Either.Left -> logger.w {
                    "Retaining unreadable provider package while replacing ${providerId.value}: $file"
                }

                is Either.Right -> {
                    if (parsed.value.id != providerId) continue
                    val binaryPrefix = file.name.dropLast(".zpk".length) + "_extracted_"
                    files.filter { it.name.startsWith(binaryPrefix) }.forEach { binaryFile ->
                        runCatching { fileSystem.delete(binaryFile) }
                            .onFailure { error ->
                                logger.w(error) { "Unable to remove old provider binary $binaryFile" }
                            }
                            .let { }
                    }
                    runCatching { fileSystem.delete(file) }
                        .onFailure { error -> logger.w(error) { "Unable to remove replaced provider package $file" } }
                        .let { }
                }
            }
        }
    }

    fun install(
        extensionsDir: Path,
        bytes: ByteArray,
        sha256: String,
        expectedProviderId: ProviderId?,
    ): Either<DomainError, ZenithProvider> {
        if (sandboxState != ProviderSandboxState.AVAILABLE) {
            val error =
                DomainError.Security("Provider installation is disabled until native sandbox execution is available")
            logger.w { error.message }
            return error.left()
        }
        val tempZpk = extensionsDir / "temp_${sha256.take(8)}.zpk"
        writeTempPackage(tempZpk, bytes)?.let { return it.left() }

        val zpkResult = parseAndValidateInstallPackage(tempZpk, expectedProviderId)
        if (zpkResult is Either.Left) return zpkResult
        return finalizeInstall(extensionsDir, tempZpk, sha256, (zpkResult as Either.Right).value)
    }

    private fun writeTempPackage(
        tempZpk: Path,
        bytes: ByteArray,
    ): DomainError? =
        try {
            fileSystem.write(tempZpk) { write(bytes) }
            null
        } catch (e: IOException) {
            logger.e(e) { "Failed to write temporary .zpk file: ${e.message.orEmpty()}" }
            DomainError.Storage("Failed to write temporary .zpk file: ${e.message.orEmpty()}", e)
        } catch (e: IllegalStateException) {
            logger.e(e) { "Failed to write temporary .zpk file: ${e.message.orEmpty()}" }
            DomainError.Storage("Failed to write temporary .zpk file: ${e.message.orEmpty()}", e)
        }

    private fun parseAndValidateInstallPackage(
        tempZpk: Path,
        expectedProviderId: ProviderId?,
    ): Either<DomainError, ZpkPackage> {
        val zpk =
            when (val pkgResult = packageParser.parse(tempZpk, preferAndroidDex = platformContext.isAndroid)) {
                is Either.Left -> {
                    deleteQuietly(tempZpk)
                    logger.e(pkgResult.value.cause) {
                        "Failed to parse provider package $tempZpk: ${pkgResult.value.message}"
                    }
                    return pkgResult.value.left()
                }

                is Either.Right -> pkgResult.value
            }
        val validationError = validateInstallConstraints(zpk, expectedProviderId)
        if (validationError != null) {
            deleteQuietly(tempZpk)
            return validationError.left()
        }
        return zpk.right()
    }

    private fun validateInstallConstraints(
        zpk: ZpkPackage,
        expectedProviderId: ProviderId?,
    ): DomainError? =
        when {
            zpk.manifest.sdkVersion != ProviderSdkInfo.VERSION -> {
                logger.w {
                    "Provider ${zpk.manifest.id.value} requires SDK ${zpk.manifest.sdkVersion}, but supported is ${ProviderSdkInfo.VERSION}"
                }
                DomainError.ProviderSdkIncompatible(
                    providerId = zpk.manifest.id.value,
                    providerSdkVersion = zpk.manifest.sdkVersion,
                    supportedSdkVersion = ProviderSdkInfo.VERSION,
                )
            }

            !zpk.binaryName.endsWith(".js", ignoreCase = true) -> {
                val msg = "Unsupported non-JS provider entrypoint '${zpk.binaryName}' for ${zpk.manifest.id.value}"
                logger.w { msg }
                DomainError.Security(msg)
            }

            expectedProviderId != null && zpk.manifest.id != expectedProviderId -> {
                val msg = "Provider package ID ${zpk.manifest.id.value} does not match expected ID ${expectedProviderId.value}"
                logger.e { msg }
                DomainError.Security(msg)
            }

            else -> null
        }

    private fun finalizeInstall(
        extensionsDir: Path,
        tempZpk: Path,
        sha256: String,
        zpk: ZpkPackage,
    ): Either<DomainError, ZenithProvider> {
        val finalZpk = extensionsDir / "${zpk.manifest.id.value}_${sha256.take(8)}.zpk"
        val binaryPath = extensionsDir / "${zpk.manifest.id.value}_${sha256.take(8)}_extracted_${zpk.binaryName}"
        if (!packageFiles.writeBinaryIfDifferent(binaryPath, zpk.binaryBytes)) {
            deleteQuietly(tempZpk)
            logger.e { "Failed to write extracted binary for provider ${zpk.manifest.id.value}" }
            return DomainError.Storage("Failed to write extracted binary").left()
        }
        val localIcon = packageFiles.saveIcon(extensionsDir, zpk.manifest.id, zpk.iconBytes)
        packageFiles.saveAssets(extensionsDir, zpk.manifest.id, zpk.packageEntries)
        val manifest = localIcon?.let { zpk.manifest.copy(icon = it) } ?: zpk.manifest

        val providerResult = instantiateForInstall(manifest, zpk.binaryBytes, binaryPath, tempZpk)
        if (providerResult is Either.Left) return providerResult
        val provider = (providerResult as Either.Right).value

        moveTempPackage(tempZpk, finalZpk, binaryPath, manifest.id.value)?.let { return it.left() }
        logger.i {
            "Successfully installed and verified provider ${provider.manifest.name} (${provider.manifest.id.value})"
        }
        return provider.right()
    }

    private fun instantiateForInstall(
        manifest: PluginManifest,
        binaryBytes: ByteArray,
        binaryPath: Path,
        tempZpk: Path,
    ): Either<DomainError, ZenithProvider> =
        try {
            createProvider(manifest, binaryBytes).right()
        } catch (e: CancellationException) {
            deleteQuietly(binaryPath, tempZpk)
            throw e
        } catch (e: IllegalStateException) {
            failInstall(binaryPath, tempZpk, manifest.id.value, e)
        } catch (e: SerializationException) {
            failInstall(binaryPath, tempZpk, manifest.id.value, e)
        } catch (e: IllegalArgumentException) {
            failInstall(binaryPath, tempZpk, manifest.id.value, e)
        } catch (e: IOException) {
            failInstall(binaryPath, tempZpk, manifest.id.value, e)
        }

    private fun failInstall(
        binaryPath: Path,
        tempZpk: Path,
        providerId: String,
        error: Throwable,
    ): Either<DomainError, ZenithProvider> {
        deleteQuietly(binaryPath, tempZpk)
        logger.e(error) { "Failed to load provider package $providerId: ${error.message.orEmpty()}" }
        return DomainError.Storage("Failed to load provider package", error).left()
    }

    private fun moveTempPackage(
        tempZpk: Path,
        finalZpk: Path,
        binaryPath: Path,
        providerId: String,
    ): DomainError? =
        try {
            fileSystem.atomicMove(tempZpk, finalZpk)
            null
        } catch (e: IOException) {
            deleteQuietly(binaryPath, tempZpk)
            logger.e(e) { "Failed to save provider package $providerId: ${e.message.orEmpty()}" }
            DomainError.Storage("Failed to save provider package", e)
        } catch (e: IllegalStateException) {
            deleteQuietly(binaryPath, tempZpk)
            logger.e(e) { "Failed to save provider package $providerId: ${e.message.orEmpty()}" }
            DomainError.Storage("Failed to save provider package", e)
        }

    private fun deleteQuietly(vararg paths: Path) {
        paths.forEach { path -> runCatching { fileSystem.delete(path) }.let { } }
    }
}
