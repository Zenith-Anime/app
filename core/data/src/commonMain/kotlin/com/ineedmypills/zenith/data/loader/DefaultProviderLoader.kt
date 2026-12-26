package com.ineedmypills.zenith.data.loader

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.data.PlatformContext
import com.ineedmypills.zenith.data.filesDir
import com.ineedmypills.zenith.data.isAndroid
import com.ineedmypills.zenith.data.quickjs.QuickJsRuntimePool
import com.ineedmypills.zenith.domain.model.DomainError
import com.ineedmypills.zenith.domain.model.InstalledProviderPackage
import com.ineedmypills.zenith.domain.model.ProviderPackageArchive
import com.ineedmypills.zenith.domain.model.ProviderPlatform
import com.ineedmypills.zenith.domain.model.ProviderSandboxState
import com.ineedmypills.zenith.domain.repository.AntiBotChallengeCoordinator
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.MirrorRepository
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.domain.repository.ProviderLoader
import com.ineedmypills.zenith.domain.repository.ProviderRegistry
import com.ineedmypills.zenith.domain.repository.ProviderSettingsRepository
import com.ineedmypills.zenith.provider.StreamExtractorRegistry
import com.ineedmypills.zenith.provider.ZenithProvider
import com.ineedmypills.zenith.provider.model.PluginManifest
import com.ineedmypills.zenith.provider.model.ProviderId
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.cancel
import io.ktor.utils.io.readTo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.Buffer
import kotlinx.io.readByteArray
import me.tatarka.inject.annotations.Inject
import okio.ByteString.Companion.toByteString
import okio.FileSystem
import okio.IOException
import okio.Path

private const val MAX_DOWNLOADED_PACKAGE_BYTES = 256L * 1024 * 1024
private const val DOWNLOAD_BUFFER_BYTES = 64L * 1024
private const val PACKAGE_DOWNLOAD_REQUEST_TIMEOUT_MS = 60_000L
private const val PACKAGE_DOWNLOAD_CONNECT_TIMEOUT_MS = 15_000L
private const val PACKAGE_DOWNLOAD_SOCKET_TIMEOUT_MS = 30_000L

@Inject
public class DefaultProviderLoader(
    private val platformContext: PlatformContext,
    private val quickJsRuntimePool: QuickJsRuntimePool,
    private val providerRegistry: ProviderRegistry,
    private val httpClient: HttpClient,
    private val appDispatchers: AppDispatchers,
    private val settingsRepository: ProviderSettingsRepository,
    private val mirrorRepository: MirrorRepository? = null,
    private val streamExtractorRegistry: StreamExtractorRegistry? = null,
    private val fileSystem: FileSystem = FileSystem.SYSTEM,
    private val zpkPackageParser: ZpkPackageParser = ZpkPackageParser(fileSystem),
    private val playerSettingsRepository: PlayerSettingsRepository? = null,
    override val sandboxState: ProviderSandboxState = ProviderSandboxState.AVAILABLE,
    private val customProviderFactory: ((PluginManifest, String) -> ZenithProvider)? = null,
    private val antiBotCoordinator: AntiBotChallengeCoordinator? = null,
) : ProviderLoader {
    override val platform: ProviderPlatform
        get() = if (platformContext.isAndroid) ProviderPlatform.ANDROID else ProviderPlatform.DESKTOP

    private val loaderScope = CoroutineScope(SupervisorJob() + appDispatchers.io)
    private val _installingIds = MutableStateFlow<Set<ProviderId>>(emptySet())
    override val installingIds: StateFlow<Set<ProviderId>> = _installingIds.asStateFlow()

    override fun launchInstall(
        downloadUrl: String,
        sha256: String,
        providerId: ProviderId,
        onResult: ((Either<DomainError, ZenithProvider>) -> Unit)?,
    ) {
        _installingIds.update { it + providerId }
        loaderScope.launch {
            val result = try {
                installFromUrl(downloadUrl, sha256)
            } finally {
                _installingIds.update { it - providerId }
            }
            onResult?.invoke(result)
        }
    }

    private val logger = Logger.withTag("ProviderLoader")
    private val mutex = Mutex()
    private val installedFiles = mutableMapOf<ProviderId, Path>()
    private val packageFiles = ProviderPackageFiles(fileSystem)
    private val packageInstaller = ProviderPackageInstaller(
        platformContext = platformContext,
        quickJsRuntimePool = quickJsRuntimePool,
        settingsRepository = settingsRepository,
        mirrorRepository = mirrorRepository,
        streamExtractorRegistry = streamExtractorRegistry,
        httpClient = httpClient,
        fileSystem = fileSystem,
        packageParser = zpkPackageParser,
        packageFiles = packageFiles,
        sandboxState = sandboxState,
        customProviderFactory = customProviderFactory,
        antiBotCoordinator = antiBotCoordinator,
    )
    private val packageArchiveStore = ProviderPackageArchiveStore(
        platformContext = platformContext,
        appDispatchers = appDispatchers,
        fileSystem = fileSystem,
        packageParser = zpkPackageParser,
    )
    private val packageInventoryStore = ProviderPackageInventoryStore(
        appDispatchers = appDispatchers,
        fileSystem = fileSystem,
        packageParser = zpkPackageParser,
    )
    private val packageDownloader = ProviderPackageDownloader(httpClient, logger)

    private val extensionsDir: Path
        get() = platformContext.filesDir / "extensions"

    override suspend fun loadInstalled(): List<ZenithProvider> =
        withContext(appDispatchers.io) {
            if (sandboxState != ProviderSandboxState.AVAILABLE) {
                logger.w { "Provider loading disabled because isolated execution is unavailable" }
                return@withContext emptyList()
            }
            mutex.withLock {
                val dir = extensionsDir
                if (!fileSystem.exists(dir)) {
                    fileSystem.createDirectories(dir)
                    return@withContext emptyList()
                }
                val zpkFiles = scanZpkPackages(dir)
                val allLoaded = loadProvidersFromPackages(zpkFiles)
                providerRegistry.registerAll(allLoaded.values.toList())
                cleanupPreviousPackages(allLoaded)
                allLoaded.values.toList()
            }
        }

    private fun scanZpkPackages(dir: Path): List<Path> {
        val files = runCatching { fileSystem.list(dir) }.getOrDefault(emptyList())
        val zpkFiles =
            files
                .filter { it.name.endsWith(".zpk", ignoreCase = true) }
                .sortedBy { fileSystem.metadataOrNull(it)?.lastModifiedAtMillis ?: 0L }
        logger.i { "Scanning $dir for installed providers: found ${zpkFiles.size} .zpk packages" }
        val legacyFiles =
            files.filter { path ->
                val name = path.name.lowercase()
                (name.endsWith(".jar") || name.endsWith(".apk") || name.endsWith(".dex")) &&
                    !name.contains("_extracted_")
            }
        if (legacyFiles.isNotEmpty()) {
            logger.w { "Ignoring unsigned legacy provider binaries: ${legacyFiles.joinToString()}" }
        }
        return zpkFiles
    }

    private fun loadProvidersFromPackages(zpkFiles: List<Path>): Map<ProviderId, ZenithProvider> {
        val allLoaded = linkedMapOf<ProviderId, ZenithProvider>()
        for (file in zpkFiles) {
            logger.d { "Loading providers from file: $file" }
            val providers = packageInstaller.loadInstalled(file, extensionsDir)
            for (provider in providers) {
                installedFiles[provider.manifest.id] = file
                (providerRegistry as? com.ineedmypills.zenith.data.repository.DefaultProviderRegistry)
                    ?.registerAssetsDir(provider.manifest.id, extensionsDir / "${provider.manifest.id.value}_assets")
                allLoaded[provider.manifest.id] = provider
                playerSettingsRepository?.let { ProviderAutoActivator.activate(provider, it) }
                logger.i { "Loaded dynamic provider: ${provider.manifest.id} (${provider.manifest.name})" }
            }
        }
        return allLoaded
    }

    private fun cleanupPreviousPackages(allLoaded: Map<ProviderId, ZenithProvider>) {
        for ((id, _) in allLoaded) {
            installedFiles[id]?.let { installedFile ->
                packageInstaller.removePreviousPackages(extensionsDir, id, installedFile)
            }
        }
    }

    override suspend fun exportInstalledPackages(): Either<DomainError, List<ProviderPackageArchive>> =
        mutex.withLock {
            packageArchiveStore.export(extensionsDir)
        }

    override suspend fun inspectInstalledPackages(): Either<DomainError, List<InstalledProviderPackage>> = mutex.withLock {
        packageInventoryStore.inspect(extensionsDir)
    }

    override suspend fun installPackageArchive(
        expectedProviderId: ProviderId,
        bytes: ByteArray,
        sha256: String,
    ): Either<DomainError, ZenithProvider> {
        if (sha256.isBlank()) {
            return DomainError.Security("Provider package checksum is required for cloud restore").left()
        }
        return installPackageBytes(bytes, sha256, expectedProviderId)
    }

    override suspend fun installFromUrl(
        downloadUrl: String,
        sha256: String,
    ): Either<DomainError, ZenithProvider> =
        withContext(appDispatchers.io) {
            if (sandboxState != ProviderSandboxState.AVAILABLE) {
                logger.w { "Cannot install provider from $downloadUrl: sandbox unavailable ($sandboxState)" }
                return@withContext sandboxUnavailableError().left()
            }
            val packageUrl = downloadUrl.substringBefore('?').substringBefore('#')
            if (!packageUrl.endsWith(".zpk", ignoreCase = true)) {
                logger.w { "Provider download rejected for $downloadUrl: only .zpk packages are supported" }
                return@withContext DomainError.Security("Only .zpk provider packages can be installed").left()
            }
            val dir = extensionsDir
            if (!fileSystem.exists(dir)) fileSystem.createDirectories(dir)

            val downloadResult = packageDownloader.download(downloadUrl)
            if (downloadResult is Either.Left) return@withContext downloadResult
            installPackageBytes((downloadResult as Either.Right).value, sha256, expectedProviderId = null)
        }

    private suspend fun installPackageBytes(
        bytes: ByteArray,
        expectedSha256: String,
        expectedProviderId: ProviderId?,
    ): Either<DomainError, ZenithProvider> =
        withContext(appDispatchers.io) {
            val shaResult = validatePackageBytes(bytes, expectedSha256)
            if (shaResult is Either.Left) return@withContext shaResult
            val finalSha256 = (shaResult as Either.Right).value

            val dir = extensionsDir
            val dirError = ensureExtensionsDir(dir)
            if (dirError != null) return@withContext dirError.left()

            val installResult = mutex.withLock { installAndRegisterLocked(dir, bytes, finalSha256, expectedProviderId) }
            if (installResult is Either.Left) return@withContext installResult
            val provider = (installResult as Either.Right).value
            playerSettingsRepository?.let { ProviderAutoActivator.activate(provider, it) }
            logger.i { "Successfully installed and registered .zpk provider: ${provider.manifest.id}" }
            provider.right()
        }

    private fun validatePackageBytes(
        bytes: ByteArray,
        expectedSha256: String,
    ): Either<DomainError, String> {
        if (sandboxState != ProviderSandboxState.AVAILABLE) return sandboxUnavailableError().left()
        if (bytes.size > MAX_DOWNLOADED_PACKAGE_BYTES) {
            return DomainError.Storage("Provider package exceeds the download size limit").left()
        }
        val computedSha256 = bytes.toByteString().sha256().hex()
        if (expectedSha256.isNotBlank() && !computedSha256.equals(expectedSha256, ignoreCase = true)) {
            val errorMsg = "SHA-256 checksum mismatch: expected $expectedSha256, got $computedSha256"
            logger.e { errorMsg }
            return DomainError.Storage(errorMsg).left()
        }
        return expectedSha256.ifBlank { computedSha256 }.right()
    }

    private fun ensureExtensionsDir(dir: Path): DomainError? {
        if (fileSystem.exists(dir)) return null
        return try {
            fileSystem.createDirectories(dir)
            null
        } catch (e: IOException) {
            DomainError.Storage("Failed to create provider extensions directory", e)
        } catch (e: IllegalStateException) {
            DomainError.Storage("Failed to create provider extensions directory", e)
        }
    }

    private suspend fun installAndRegisterLocked(
        dir: Path,
        bytes: ByteArray,
        finalSha256: String,
        expectedProviderId: ProviderId?,
    ): Either<DomainError, ZenithProvider> {
        val result = packageInstaller.install(dir, bytes, finalSha256, expectedProviderId)
        if (result is Either.Left) {
            logger.e(result.value.cause) { "Failed to install provider package: ${result.value.message}" }
            return result
        }
        val provider = (result as Either.Right).value
        val installedFile = dir / "${provider.manifest.id.value}_${finalSha256.take(8)}.zpk"
        val regError = registerProviderOrRollback(dir, provider, installedFile, finalSha256)
        if (regError != null) return regError.left()
        installedFiles[provider.manifest.id] = installedFile
        packageInstaller.removePreviousPackages(extensionsDir, provider.manifest.id, installedFile)
        return provider.right()
    }

    private suspend fun registerProviderOrRollback(
        dir: Path,
        provider: ZenithProvider,
        installedFile: Path,
        finalSha256: String,
    ): DomainError? =
        try {
            providerRegistry.registerAll(listOf(provider))
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            rollbackFailedInstall(dir, provider, installedFile, finalSha256, e)
        } catch (e: IllegalStateException) {
            rollbackFailedInstall(dir, provider, installedFile, finalSha256, e)
        } catch (e: IllegalArgumentException) {
            rollbackFailedInstall(dir, provider, installedFile, finalSha256, e)
        }

    private fun rollbackFailedInstall(
        dir: Path,
        provider: ZenithProvider,
        installedFile: Path,
        finalSha256: String,
        error: Throwable,
    ): DomainError {
        logger.e(error) { "Failed to register installed provider ${provider.manifest.id.value}" }
        runCatching { fileSystem.delete(installedFile) }.let { }
        val binaryPrefix = "${provider.manifest.id.value}_${finalSha256.take(8)}_extracted_"
        fileSystem.list(dir).filter { it.name.startsWith(binaryPrefix) }.forEach {
            runCatching { fileSystem.delete(it) }.let { }
        }
        return DomainError.Storage("Failed to register installed provider", error)
    }

    private fun sandboxUnavailableError(): DomainError.Security = DomainError.Security("Provider installation is disabled until native sandbox execution is available")

    override suspend fun uninstall(id: ProviderId): Either<DomainError, Unit> =
        withContext(appDispatchers.io) {
            mutex.withLock {
                providerRegistry.unregister(id)
                installedFiles.remove(id)
                packageInstaller.removePreviousPackages(extensionsDir, id, keepPackage = null)
                listOf("${id.value}_icon.png", "${id.value}_icon.svg").forEach { iconName ->
                    val iconFile = extensionsDir / iconName
                    runCatching { fileSystem.delete(iconFile) }
                        .onFailure { error -> logger.w(error) { "Unable to remove provider icon $iconFile" } }
                }
                Unit.right()
            }
        }
}

private class ProviderPackageDownloader(private val httpClient: HttpClient, private val logger: Logger,) {
    suspend fun download(downloadUrl: String): Either<DomainError, ByteArray> {
        logger.d { "Downloading provider from: $downloadUrl" }
        return try {
            val response =
                httpClient.get(downloadUrl) {
                    timeout {
                        requestTimeoutMillis = PACKAGE_DOWNLOAD_REQUEST_TIMEOUT_MS
                        connectTimeoutMillis = PACKAGE_DOWNLOAD_CONNECT_TIMEOUT_MS
                        socketTimeoutMillis = PACKAGE_DOWNLOAD_SOCKET_TIMEOUT_MS
                    }
                }
            if (response.status.value !in 200..299) {
                logger.w { "Provider download failed with HTTP ${response.status.value} from $downloadUrl" }
                return DomainError.Network("Provider download failed with HTTP ${response.status.value}", httpCode = response.status.value).left()
            }
            val contentLength = response.headers[HttpHeaders.ContentLength]?.toLongOrNull()
            if (contentLength != null && contentLength > MAX_DOWNLOADED_PACKAGE_BYTES) {
                logger.w {
                    "Provider package from $downloadUrl exceeds size limit: $contentLength > $MAX_DOWNLOADED_PACKAGE_BYTES"
                }
                response.bodyAsChannel().cancel()
                return DomainError.Storage("Provider package exceeds the download size limit").left()
            }
            readBoundedChannel(response.bodyAsChannel())
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpRequestTimeoutException) {
            downloadError(downloadUrl, e)
        } catch (e: IOException) {
            downloadError(downloadUrl, e)
        } catch (e: ResponseException) {
            downloadError(downloadUrl, e)
        } catch (e: IllegalArgumentException) {
            downloadError(downloadUrl, e)
        } catch (e: IllegalStateException) {
            downloadError(downloadUrl, e)
        }
    }

    @Suppress("SuspendFunSwallowedCancellation") // human-approved-suppress: cancels channel then immediately rethrows e
    private suspend fun readBoundedChannel(channel: ByteReadChannel): Either<DomainError, ByteArray> {
        val output = Buffer()
        var receivedBytes = 0L
        try {
            while (!channel.isClosedForRead) {
                val toRead = minOf(DOWNLOAD_BUFFER_BYTES, MAX_DOWNLOADED_PACKAGE_BYTES - receivedBytes + 1)
                val readCount = channel.readTo(output, toRead)
                if (readCount <= 0L) break
                receivedBytes += readCount
                if (receivedBytes > MAX_DOWNLOADED_PACKAGE_BYTES) {
                    channel.cancel()
                    return DomainError.Storage("Provider package exceeds the download size limit").left()
                }
            }
        } catch (e: CancellationException) {
            channel.cancel(e)
            throw e
        } catch (e: IOException) {
            channel.cancel(e)
            throw e
        } catch (e: IllegalStateException) {
            channel.cancel(e)
            throw e
        }
        return output.readByteArray().right()
    }

    private fun downloadError(
        downloadUrl: String,
        error: Throwable,
    ): Either<DomainError, ByteArray> {
        logger.e(error) { "Failed to download provider from: $downloadUrl" }
        return DomainError.Network("Failed to download provider from $downloadUrl: ${error.message.orEmpty()}", error).left()
    }
}
