package com.ineedmypills.zenith.data.loader

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import com.ineedmypills.zenith.data.PlatformContext
import com.ineedmypills.zenith.data.isAndroid
import com.ineedmypills.zenith.domain.model.DomainError
import com.ineedmypills.zenith.domain.model.ProviderPackageArchive
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.provider.model.ProviderSdkInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext
import kotlinx.io.readByteArray
import okio.ByteString.Companion.toByteString
import okio.FileSystem
import okio.IOException
import okio.Path

private const val MAX_SYNC_PROVIDER_PACKAGE_BYTES = 128L * 1024 * 1024

internal class ProviderPackageArchiveStore(
    private val platformContext: PlatformContext,
    private val appDispatchers: AppDispatchers,
    private val fileSystem: FileSystem,
    private val packageParser: ZpkPackageParser,
) {
    suspend fun export(extensionsDir: Path): Either<DomainError, List<ProviderPackageArchive>> =
        withContext(appDispatchers.io) {
            if (!fileSystem.exists(extensionsDir)) return@withContext emptyList<ProviderPackageArchive>().right()
            val files = listExtensionFiles(extensionsDir)
            if (files is Either.Left) return@withContext files

            val packages = mutableListOf<ProviderPackageArchive>()
            var totalBytes = 0L
            for (file in (files as Either.Right).value.filter { it.name.endsWith(".zpk", ignoreCase = true) }) {
                val exported = exportSingleArchive(file, MAX_SYNC_PROVIDER_PACKAGE_BYTES - totalBytes)
                if (exported is Either.Left) return@withContext exported
                val archive = (exported as Either.Right).value
                totalBytes += archive.bytes.size
                packages.add(archive)
            }
            packages.right()
        }

    private fun listExtensionFiles(extensionsDir: Path): Either<DomainError, List<Path>> =
        try {
            fileSystem.list(extensionsDir).right()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            DomainError.Storage("Failed to list installed provider packages", e).left()
        }

    private fun exportSingleArchive(
        file: Path,
        remainingBytes: Long,
    ): Either<DomainError, ProviderPackageArchive> {
        val metadata = fileSystem.metadataOrNull(file)
            ?: return DomainError.Storage("Unable to inspect provider package $file").left()
        val size = metadata.size
            ?: return DomainError.Storage("Unable to determine provider package size: $file").left()
        if (size > remainingBytes) {
            return DomainError.Storage("Installed provider packages exceed the 128 MiB Google Drive backup limit").left()
        }
        val parsed =
            when (val result = packageParser.parse(file, preferAndroidDex = platformContext.isAndroid)) {
                is Either.Left -> return result.value.left()
                is Either.Right -> result.value
            }
        if (parsed.manifest.sdkVersion != ProviderSdkInfo.VERSION) {
            return DomainError
                .ProviderSdkIncompatible(
                    providerId = parsed.manifest.id.value,
                    providerSdkVersion = parsed.manifest.sdkVersion,
                    supportedSdkVersion = ProviderSdkInfo.VERSION,
                ).left()
        }
        val bytes =
            try {
                fileSystem.read(file) { readByteArray() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                return DomainError.Storage("Failed to read provider package $file", e).left()
            }
        return ProviderPackageArchive(
            providerId = parsed.manifest.id,
            sha256 = bytes.toByteString().sha256().hex(),
            bytes = bytes,
            modifiedAtMillis = metadata.lastModifiedAtMillis ?: 0L,
        ).right()
    }
}
