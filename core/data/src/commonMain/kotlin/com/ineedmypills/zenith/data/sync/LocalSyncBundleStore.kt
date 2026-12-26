package com.ineedmypills.zenith.data.sync

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import com.ineedmypills.zenith.data.local.BookmarkEntity
import com.ineedmypills.zenith.data.local.dao.ZenithBookmarkDao
import com.ineedmypills.zenith.data.local.dao.ZenithSettingsDao
import com.ineedmypills.zenith.data.local.dao.ZenithWatchHistoryDao
import com.ineedmypills.zenith.data.local.entity.WatchHistoryEntity
import com.ineedmypills.zenith.domain.model.DomainError
import com.ineedmypills.zenith.domain.model.ProviderPackageArchive
import com.ineedmypills.zenith.domain.model.SyncAppSettings
import com.ineedmypills.zenith.domain.model.SyncBookmarkItem
import com.ineedmypills.zenith.domain.model.SyncExtensionState
import com.ineedmypills.zenith.domain.model.SyncHistoryItem
import com.ineedmypills.zenith.domain.model.SyncLibrary
import com.ineedmypills.zenith.domain.model.SyncProviderPackage
import com.ineedmypills.zenith.domain.model.ThemeMode
import com.ineedmypills.zenith.domain.model.ThemeSettingsDelegate
import com.ineedmypills.zenith.domain.model.ZenithSyncBundle
import com.ineedmypills.zenith.domain.repository.ExtensionRepoRepository
import com.ineedmypills.zenith.domain.repository.PlayerSettingsRepository
import com.ineedmypills.zenith.domain.repository.ProviderLoader
import com.ineedmypills.zenith.provider.model.ProviderId
import kotlinx.coroutines.flow.first
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString
import kotlin.time.Clock

private const val MAX_PROVIDER_PACKAGE_SYNC_BYTES = 128L * 1024 * 1024

public class LocalSyncBundleStore(
    private val bookmarkDao: ZenithBookmarkDao,
    private val watchHistoryDao: ZenithWatchHistoryDao,
    private val settingsDao: ZenithSettingsDao,
    private val playerSettingsRepositoryProvider: (() -> PlayerSettingsRepository)? = null,
    private val extensionRepoRepositoryProvider: (() -> ExtensionRepoRepository?)? = null,
    private val themeSettingsDelegateProvider: (() -> ThemeSettingsDelegate?)? = null,
    private val providerLoaderProvider: (() -> ProviderLoader?)? = null,
) {
    public suspend fun buildLocalSyncBundle(): Either<DomainError, ZenithSyncBundle> {
        val syncBookmarks = collectSyncBookmarks()
        val syncHistory = collectSyncHistory()
        val providerPackages =
            when (val result = collectProviderPackages()) {
                is Either.Left -> return result.value.left()
                is Either.Right -> result.value
            }
        val playerDto = playerSettingsRepositoryProvider?.invoke()?.getSettingsAsDto()
        val repos = extensionRepoRepositoryProvider?.invoke()?.getAllRepositories().orEmpty()
        val activeProviders = playerSettingsRepositoryProvider
            ?.invoke()
            ?.activeStreamingSources
            ?.value
            ?.toList()
            .orEmpty()
        val providerSettingsMap = settingsDao.getAllProviderSettings()

        return ZenithSyncBundle(
            version = 1,
            timestamp = Clock.System.now().toEpochMilliseconds(),
            library = SyncLibrary(bookmarks = syncBookmarks),
            history = syncHistory,
            appSettings = buildAppSettings(playerDto),
            extensionRepositories = repos,
            extensionState = SyncExtensionState(
                activeProviders = activeProviders,
                providerSettings = providerSettingsMap,
                providerPackages = providerPackages,
            ),
        ).right()
    }

    public suspend fun applyMergedSyncBundle(bundle: ZenithSyncBundle): Either<DomainError, Unit> {
        val packageBytes =
            when (val decoded = decodeAndVerifyPackages(bundle.extensionState.providerPackages)) {
                is Either.Left -> return decoded.value.left()
                is Either.Right -> decoded.value
            }
        when (val restored = restoreProviderPackages(packageBytes)) {
            is Either.Left -> return restored.value.left()
            is Either.Right -> Unit
        }
        applyLibraryAndHistory(bundle)
        applySettingsAndExtensions(bundle)
        return Unit.right()
    }

    private suspend fun collectSyncBookmarks(): List<SyncBookmarkItem> =
        bookmarkDao.getAllBookmarks().first().map { entity ->
            SyncBookmarkItem(
                mediaId = entity.mediaId,
                status = entity.status,
                animeJson = entity.animeJson,
                updatedAt = entity.timestamp,
            )
        }

    private suspend fun collectSyncHistory(): List<SyncHistoryItem> =
        watchHistoryDao.getAllWatchHistory().first().map { entity ->
            SyncHistoryItem(
                mediaId = entity.mediaId,
                episodeNumber = entity.episodeNumber,
                position = entity.position,
                duration = entity.duration,
                timestamp = entity.timestamp,
                isCompleted = entity.position >= entity.duration && entity.duration > 0,
            )
        }

    private suspend fun collectProviderPackages(): Either<DomainError, List<SyncProviderPackage>> {
        val packageArchives =
            when (val result = providerLoaderProvider?.invoke()?.exportInstalledPackages()) {
                null -> return DomainError.Storage("Provider package backup is unavailable on this platform").left()
                is Either.Left -> return result.value.left()
                is Either.Right -> result.value
            }
        val totalPackageBytes = packageArchives.sumOf { it.bytes.size.toLong() }
        if (totalPackageBytes > MAX_PROVIDER_PACKAGE_SYNC_BYTES) {
            return DomainError.Storage("Installed provider packages exceed the 128 MiB Google Drive backup limit").left()
        }
        return packageArchives.map { it.toSyncPackage() }.right()
    }

    private fun buildAppSettings(playerDto: com.ineedmypills.zenith.domain.model.SettingsDto?): SyncAppSettings {
        val themeDelegate = themeSettingsDelegateProvider?.invoke()
        return SyncAppSettings(
            playerSettings = playerDto,
            themeMode = themeDelegate?.getThemeMode()?.name ?: "ZENITH",
            isAmoled = themeDelegate?.isAmoledMode() ?: false,
            isBlurEnabled = themeDelegate?.isBlurEnabled() ?: true,
            updatedAt = playerDto?.updatedAt ?: 0L,
        )
    }

    private fun decodeAndVerifyPackages(
        providerPackages: List<SyncProviderPackage>,
    ): Either<DomainError, List<Pair<SyncProviderPackage, ByteArray>>> {
        if (providerPackages.map { it.providerId }.toSet().size != providerPackages.size) {
            return DomainError.Parsing("Duplicate provider package IDs in Google Drive backup").left()
        }
        val packageBytes = mutableListOf<Pair<SyncProviderPackage, ByteArray>>()
        var totalPackageBytes = 0L
        for (providerPackage in providerPackages) {
            val remaining = MAX_PROVIDER_PACKAGE_SYNC_BYTES - totalPackageBytes
            val maxEncodedChars = ((remaining + 2) / 3) * 4
            if (providerPackage.payloadBase64.length.toLong() > maxEncodedChars) {
                return DomainError.Storage("Provider packages in the Google Drive backup exceed the 128 MiB limit").left()
            }
            val bytes = providerPackage.payloadBase64.decodeBase64()?.toByteArray()
                ?: return DomainError.Parsing("Invalid base64 data for provider ${providerPackage.providerId}").left()
            if (totalPackageBytes > MAX_PROVIDER_PACKAGE_SYNC_BYTES - bytes.size) {
                return DomainError.Storage("Provider packages in the Google Drive backup exceed the 128 MiB limit").left()
            }
            totalPackageBytes += bytes.size
            val actualSha256 = bytes.toByteString().sha256().hex()
            if (!actualSha256.equals(providerPackage.sha256, ignoreCase = true)) {
                return DomainError.Security("Checksum mismatch for provider ${providerPackage.providerId} in Google Drive backup").left()
            }
            packageBytes.add(providerPackage to bytes)
        }
        return packageBytes.right()
    }

    private suspend fun restoreProviderPackages(
        packageBytes: List<Pair<SyncProviderPackage, ByteArray>>,
    ): Either<DomainError, Unit> {
        if (packageBytes.isEmpty()) return Unit.right()
        val providerLoader = providerLoaderProvider?.invoke()
            ?: return DomainError.Storage("Provider package restore is unavailable on this platform").left()
        val installedPackagesById =
            when (val result = providerLoader.exportInstalledPackages()) {
                is Either.Left -> return result.value.left()
                is Either.Right -> result.value.associateBy { it.providerId }
            }
        for ((providerPackage, bytes) in packageBytes) {
            val expectedId = ProviderId(providerPackage.providerId)
            val alreadyMatches =
                installedPackagesById[expectedId]?.sha256?.equals(providerPackage.sha256, ignoreCase = true) == true
            if (alreadyMatches) continue
            when (val result = providerLoader.installPackageArchive(expectedId, bytes, providerPackage.sha256)) {
                is Either.Left -> return result.value.left()

                is Either.Right -> if (result.value.manifest.id != expectedId) {
                    return DomainError.Security("Restored provider ID does not match ${expectedId.value}").left()
                }
            }
        }
        return Unit.right()
    }

    private suspend fun applyLibraryAndHistory(bundle: ZenithSyncBundle) {
        for (bookmark in bundle.library.bookmarks) {
            bookmarkDao.insertBookmark(
                BookmarkEntity(
                    mediaId = bookmark.mediaId,
                    status = bookmark.status,
                    animeJson = bookmark.animeJson,
                    timestamp = bookmark.updatedAt,
                ),
            )
        }
        val historyEntities = bundle.history.map { item ->
            WatchHistoryEntity(
                mediaId = item.mediaId,
                episodeNumber = item.episodeNumber,
                position = item.position,
                duration = item.duration,
                timestamp = item.timestamp,
            )
        }
        watchHistoryDao.insertWatchHistories(historyEntities)
    }

    private suspend fun applySettingsAndExtensions(bundle: ZenithSyncBundle) {
        bundle.appSettings.playerSettings?.let { dto ->
            playerSettingsRepositoryProvider?.invoke()?.updateFromDto(dto)
        }
        themeSettingsDelegateProvider?.invoke()?.let { delegate ->
            val mode = runCatching { ThemeMode.valueOf(bundle.appSettings.themeMode) }.getOrNull()
            if (mode != null) {
                delegate.setThemeMode(mode)
            }
            delegate.setAmoledMode(bundle.appSettings.isAmoled)
            delegate.setBlurEnabled(bundle.appSettings.isBlurEnabled)
        }
        for ((providerId, settingsMap) in bundle.extensionState.providerSettings) {
            for ((key, value) in settingsMap) {
                settingsDao.insertProviderSetting(providerId, key, value)
            }
        }
        val extensionRepo = extensionRepoRepositoryProvider?.invoke() ?: return
        for (repo in bundle.extensionRepositories) {
            extensionRepo.addRepository(repo)
        }
    }

    private fun ProviderPackageArchive.toSyncPackage(): SyncProviderPackage =
        SyncProviderPackage(
            providerId = providerId.value,
            sha256 = sha256,
            modifiedAtMillis = modifiedAtMillis,
            payloadBase64 = bytes.toByteString().base64(),
        )
}
