package com.ineedmypills.zenith.data

import com.ineedmypills.zenith.data.local.DownloadEntity
import com.ineedmypills.zenith.data.local.dao.ZenithAnimeCacheDao
import com.ineedmypills.zenith.data.local.dao.ZenithDownloadDao
import com.ineedmypills.zenith.di.AppScope
import com.ineedmypills.zenith.domain.model.StorageAnimeItem
import com.ineedmypills.zenith.domain.model.StorageStats
import com.ineedmypills.zenith.domain.model.StorageVoiceoverItem
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.CoverColorRepository
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject
import okio.FileSystem
import okio.Path
import com.ineedmypills.zenith.domain.repository.StorageManager as DomainStorageManager

@AppScope
public class StorageManager
    @Inject
    constructor(
        private val context: PlatformContext,
        private val downloadDao: ZenithDownloadDao,
        private val animeCacheDao: ZenithAnimeCacheDao,
        private val appDispatchers: AppDispatchers,
        private val coverColorRepository: CoverColorRepository? = null,
    ) : DomainStorageManager {
        override suspend fun getStorageStats(): StorageStats =
            withContext(appDispatchers.io) {
                val downloadsDir = context.filesDir / "downloads"
                val (videoBytes, posterBytes) = calculateDownloadsSizes(downloadsDir)

                val coilCacheDir = context.cacheDir / "image_cache"
                val coilCacheBytes = getFolderSize(coilCacheDir)

                val freeBytes = context.freeDiskSpaceBytes
                val totalBytes = context.totalDiskSpaceBytes

                StorageStats(
                    videoBytes = videoBytes,
                    posterBytes = posterBytes,
                    coilCacheBytes = coilCacheBytes,
                    freeBytes = freeBytes,
                    totalBytes = totalBytes,
                )
            }

        private fun calculateDownloadsSizes(downloadsDir: Path): Pair<Long, Long> {
            val animeDirs =
                if (FileSystem.SYSTEM.exists(downloadsDir)) {
                    FileSystem.SYSTEM.listOrNull(downloadsDir).orEmpty()
                } else {
                    emptyList()
                }
            var videoBytes = 0L
            var posterBytes = 0L
            for (animeDir in animeDirs) {
                val (dirVideo, dirPoster) = calculateAnimeDirSizes(animeDir)
                videoBytes += dirVideo
                posterBytes += dirPoster
            }
            return Pair(videoBytes, posterBytes)
        }

        private fun calculateAnimeDirSizes(animeDir: Path): Pair<Long, Long> {
            val dirMeta = FileSystem.SYSTEM.metadataOrNull(animeDir)
            if (dirMeta == null || !dirMeta.isDirectory) return Pair(0L, 0L)
            var videoBytes = 0L
            var posterBytes = 0L
            for (file in FileSystem.SYSTEM.listOrNull(animeDir).orEmpty()) {
                val fileMeta = FileSystem.SYSTEM.metadataOrNull(file) ?: continue
                when {
                    file.name == "poster.jpg" -> posterBytes += fileMeta.size ?: 0L
                    fileMeta.isDirectory -> videoBytes += getFolderSize(file)
                    else -> videoBytes += fileMeta.size ?: 0L
                }
            }
            return Pair(videoBytes, posterBytes)
        }

        override suspend fun getDownloadedAnimeItems(): List<StorageAnimeItem> =
            withContext(appDispatchers.io) {
                val downloads = downloadDao.getDownloads()
                downloads
                    .groupBy { it.mediaId }
                    .map { (mediaIdStr, list) -> buildStorageAnimeItem(mediaIdStr, list) }
                    .filter { it.episodesCount > 0 }
            }

        private fun buildStorageAnimeItem(
            mediaIdStr: String,
            list: List<DownloadEntity>,
        ): StorageAnimeItem {
            val first = list.first()
            val animeDir = context.filesDir / "downloads/$mediaIdStr"
            val sizeBytes = if (FileSystem.SYSTEM.exists(animeDir)) getFolderSize(animeDir) else 0L
            val localPosterFile = animeDir / "poster.jpg"
            val posterUrl = if (FileSystem.SYSTEM.exists(localPosterFile)) "file://$localPosterFile" else null
            val voiceovers = buildVoiceoverItems(animeDir, list)
            return StorageAnimeItem(
                id = mediaIdStr.toIntOrNull() ?: 0,
                name = first.animeName,
                russian = first.russianName,
                episodesCount = list.count { it.status == "COMPLETED" || it.localPath != null },
                sizeBytes = sizeBytes,
                posterUrl = posterUrl,
                voiceovers = voiceovers,
            )
        }

        private fun buildVoiceoverItems(
            animeDir: Path,
            list: List<DownloadEntity>,
        ): List<StorageVoiceoverItem> =
            list
                .groupBy { item ->
                    val quality =
                        if (item.videoUrl.contains("?quality=")) {
                            item.videoUrl.substringAfter("?quality=")
                        } else {
                            "default"
                        }
                    item.voiceoverName to quality
                }.map { (pair, voList) ->
                    val (voName, quality) = pair
                    val groupSizeBytes = calculateVoiceoverSize(animeDir, voName)
                    StorageVoiceoverItem(
                        voiceoverName = voName,
                        quality = quality,
                        episodesCount = voList.count { it.status == "COMPLETED" || it.localPath != null },
                        sizeBytes = groupSizeBytes,
                    )
                }.filter { it.episodesCount > 0 }

        private fun calculateVoiceoverSize(
            animeDir: Path,
            voiceoverName: String,
        ): Long {
            if (!FileSystem.SYSTEM.exists(animeDir)) return 0L
            val sanitizedVoiceover = voiceoverName.replace("[^a-zA-Z0-9]".toRegex(), "_")
            return FileSystem.SYSTEM
                .listOrNull(animeDir)
                ?.filter { file ->
                    val meta = FileSystem.SYSTEM.metadataOrNull(file)
                    if (meta?.isDirectory == true) {
                        file.name.startsWith("ep_") && file.name.endsWith("_$sanitizedVoiceover")
                    } else {
                        file.name.contains("_$sanitizedVoiceover")
                    }
                }?.sumOf { file ->
                    val meta = FileSystem.SYSTEM.metadataOrNull(file)
                    if (meta?.isDirectory == true) getFolderSize(file) else meta?.size ?: 0L
                } ?: 0L
        }

        override suspend fun clearCoilCache() {
            withContext(appDispatchers.io) {
                try {
                    val coilCacheDir = context.cacheDir / "image_cache"
                    if (FileSystem.SYSTEM.exists(coilCacheDir)) {
                        FileSystem.SYSTEM.listOrNull(coilCacheDir)?.forEach { file ->
                            FileSystem.SYSTEM.deleteRecursively(file)
                        }
                    }
                    coverColorRepository?.clear()
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (ignored: Exception) {
                    co.touchlab.kermit.Logger
                        .e(ignored) { "Failed to clear Coil cache directory" }
                }
            }
        }

        override suspend fun clearMetadataCache() {
            withContext(appDispatchers.io) {
                try {
                    animeCacheDao.clearAnimeCacheByType("details")
                    animeCacheDao.clearAnimeCacheByType("search")
                    animeCacheDao.clearAnimeCacheByType("trending")
                    animeCacheDao.clearAnimeCacheByType("seasonal")
                    animeCacheDao.clearAnimeCacheByType("popular")
                    animeCacheDao.deleteExpiredPosters(Long.MAX_VALUE)
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (ignored: Exception) {
                    co.touchlab.kermit.Logger
                        .e(ignored) { "Failed to clear metadata cache" }
                }
            }
        }

        private fun getFolderSize(dir: Path): Long {
            if (!FileSystem.SYSTEM.exists(dir)) return 0L
            var size = 0L
            val queue = ArrayDeque<Path>()
            queue.add(dir)
            while (queue.isNotEmpty()) {
                val current = queue.removeFirst()
                val children = FileSystem.SYSTEM.listOrNull(current) ?: continue
                for (child in children) {
                    val meta = FileSystem.SYSTEM.metadataOrNull(child) ?: continue
                    if (meta.isDirectory) {
                        queue.add(child)
                    } else {
                        size += meta.size ?: 0L
                    }
                }
            }
            return size
        }
    }
