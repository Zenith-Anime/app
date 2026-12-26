package com.ineedmypills.zenith.feature.settings.store

import com.arkivanov.mvikotlin.core.store.Reducer
import com.arkivanov.mvikotlin.core.store.SimpleBootstrapper
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.CoroutineExecutor
import com.ineedmypills.zenith.domain.model.StorageAnimeItem
import com.ineedmypills.zenith.domain.model.StorageStats
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.DownloadRepository
import com.ineedmypills.zenith.domain.repository.StorageManager
import com.ineedmypills.zenith.provider.model.MediaId
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject
import java.io.IOException

public class MemoryManagementStoreFactory
    @Inject
    constructor(
        private val storeFactory: StoreFactory,
        private val storageManager: StorageManager,
        private val downloadRepository: DownloadRepository,
        private val appDispatchers: AppDispatchers,
    ) {
        public fun create(): MemoryManagementStore =
            object :
                MemoryManagementStore,
                Store<MemoryManagementStore.Intent, MemoryManagementStore.State, MemoryManagementStore.Label> by storeFactory.create(
                    name = "MemoryManagementStore",
                    initialState = MemoryManagementStore.State(),
                    bootstrapper = SimpleBootstrapper(Unit),
                    executorFactory = ::ExecutorImpl,
                    reducer = ReducerImpl,
                ) {}

        private sealed interface Message {
            data class SetLoading(val isLoading: Boolean,) : Message

            data class SetStats(val stats: StorageStats, val downloadedAnimes: List<StorageAnimeItem>,) : Message

            data class SetError(val error: String?,) : Message
        }

        private inner class ExecutorImpl :
            CoroutineExecutor<MemoryManagementStore.Intent, Unit, MemoryManagementStore.State, Message, MemoryManagementStore.Label>(
                mainContext = appDispatchers.main,
            ) {
            override fun executeAction(action: Unit) {
                loadStats()
            }

            override fun executeIntent(intent: MemoryManagementStore.Intent) {
                when (intent) {
                    is MemoryManagementStore.Intent.LoadStats -> loadStats()

                    is MemoryManagementStore.Intent.ClearCoilCache -> clearCoilCache()

                    is MemoryManagementStore.Intent.ClearMetadataCache -> clearMetadataCache()

                    is MemoryManagementStore.Intent.DeleteAnime -> deleteAnime(intent.animeId)

                    is MemoryManagementStore.Intent.DeleteVoiceover ->
                        deleteVoiceover(
                            intent.animeId,
                            intent.voiceoverName,
                            intent.quality,
                        )
                }
            }

            private fun launchStorageAction(
                resetLoadingOnError: Boolean = false,
                block: suspend () -> Unit,
            ) {
                scope.launch {
                    try {
                        block()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: IOException) {
                        handleStorageError(e, resetLoadingOnError)
                    } catch (e: SecurityException) {
                        handleStorageError(e, resetLoadingOnError)
                    } catch (e: IllegalStateException) {
                        handleStorageError(e, resetLoadingOnError)
                    } catch (e: IllegalArgumentException) {
                        handleStorageError(e, resetLoadingOnError)
                    }
                }
            }

            private fun handleStorageError(
                error: Throwable,
                resetLoading: Boolean,
            ) {
                dispatch(Message.SetError(error.localizedMessage))
                if (resetLoading) dispatch(Message.SetLoading(false))
            }

            private fun loadStats() {
                dispatch(Message.SetLoading(true))
                launchStorageAction {
                    val stats = withContext(appDispatchers.io) { storageManager.getStorageStats() }
                    val animes = withContext(appDispatchers.io) { storageManager.getDownloadedAnimeItems() }
                    dispatch(Message.SetStats(stats, animes))
                }
            }

            private fun clearCoilCache() {
                launchStorageAction {
                    storageManager.clearCoilCache()
                    publish(MemoryManagementStore.Label.ShowMessage("Кэш изображений очищен"))
                    loadStats()
                }
            }

            private fun clearMetadataCache() {
                launchStorageAction {
                    withContext(appDispatchers.io) { storageManager.clearMetadataCache() }
                    publish(MemoryManagementStore.Label.ShowMessage("Кэш метаданных очищен"))
                    loadStats()
                }
            }

            private fun deleteAnime(animeId: Int) {
                dispatch(Message.SetLoading(true))
                launchStorageAction(resetLoadingOnError = true) {
                    withContext(appDispatchers.io) {
                        val mediaId = MediaId(animeId.toString())
                        val downloads = downloadRepository.getDownloadsForAnime(mediaId)
                        downloadRepository.deleteDownloads(
                            mediaId,
                            downloads.map { it.episodeNumber },
                        )
                    }
                    publish(MemoryManagementStore.Label.ShowMessage("Аниме удалено с устройства"))
                    loadStats()
                }
            }

            private fun deleteVoiceover(
                animeId: Int,
                voiceoverName: String,
                quality: String,
            ) {
                dispatch(Message.SetLoading(true))
                launchStorageAction(resetLoadingOnError = true) {
                    withContext(appDispatchers.io) {
                        val mediaId = MediaId(animeId.toString())
                        val downloads = downloadRepository.getDownloadsForAnime(mediaId)
                        val filtered =
                            downloads.filter { item ->
                                val itemQuality =
                                    if (item.videoUrl.contains("?quality=")) {
                                        item.videoUrl.substringAfter("?quality=")
                                    } else {
                                        ""
                                    }
                                item.voiceoverName == voiceoverName && itemQuality == quality
                            }
                        downloadRepository.deleteDownloads(
                            mediaId,
                            filtered.map { it.episodeNumber },
                        )
                    }
                    publish(MemoryManagementStore.Label.ShowMessage("Озвучка удалена с устройства"))
                    loadStats()
                }
            }
        }

        private object ReducerImpl : Reducer<MemoryManagementStore.State, Message> {
            override fun MemoryManagementStore.State.reduce(msg: Message): MemoryManagementStore.State =
                when (msg) {
                    is Message.SetLoading -> copy(isLoading = msg.isLoading)

                    is Message.SetStats ->
                        copy(
                            stats = msg.stats,
                            downloadedAnimes = msg.downloadedAnimes.toImmutableList(),
                            isLoading = false,
                            error = null,
                        )

                    is Message.SetError ->
                        copy(
                            error = msg.error,
                            isLoading = false,
                        )
                }
        }
    }
