package com.ineedmypills.zenith.data.repository

import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.data.notification.AppNotificationManager
import com.ineedmypills.zenith.di.AppScope
import com.ineedmypills.zenith.domain.model.BookmarkImportReport
import com.ineedmypills.zenith.domain.model.BookmarkImportState
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.BookmarkImportManager
import com.ineedmypills.zenith.domain.repository.ProviderRegistry
import com.ineedmypills.zenith.domain.usecase.bookmark.ImportBookmarksUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import me.tatarka.inject.annotations.Inject

@AppScope
public class BookmarkImportManagerImpl
    @Inject
    constructor(
        private val importBookmarksUseCase: ImportBookmarksUseCase,
        private val providerRegistry: ProviderRegistry,
        private val importNotificationManager: AppNotificationManager,
        private val appDispatchers: AppDispatchers,
        private val applicationScope: CoroutineScope,
    ) : BookmarkImportManager {
        private val logger = Logger.withTag("BookmarkImportManager")
        private val _state = MutableStateFlow(BookmarkImportState())
        override val state: StateFlow<BookmarkImportState> = _state.asStateFlow()

        private val mutex = Mutex()

        override fun selectFile(
            fileBytes: ByteArray,
            fileName: String,
            extension: String,
            totalCount: Int,
            sourceName: String?,
        ) {
            val cleanExt = extension.removePrefix(".").trim()
            val provider = providerRegistry.findImportProvider(cleanExt)
            val detectedSource = sourceName ?: provider?.manifest?.name
            _state.update { current ->
                current.copy(
                    status = BookmarkImportState.Status.IDLE,
                    fileBytes = fileBytes,
                    fileName = fileName,
                    fileExtension = cleanExt,
                    sourceName = detectedSource,
                    total = totalCount,
                    progress = 0f,
                    current = 0,
                    currentAnimeName = "",
                    report = null,
                    error = null,
                )
            }
        }

        override fun startImport() {
            val currentState = _state.value
            val fileBytes = currentState.fileBytes ?: return
            val fileExtension = currentState.fileExtension ?: return
            if (currentState.status == BookmarkImportState.Status.IMPORTING) return

            applicationScope.launch(appDispatchers.io) {
                mutex.withLock {
                    if (_state.value.status == BookmarkImportState.Status.IMPORTING) return@launch
                    markImportStarted(currentState.total)
                    val result =
                        importBookmarksUseCase.invoke(fileBytes, fileExtension) { current, total, name ->
                            handleImportProgress(current, total, name)
                        }
                    result
                        .onSuccess(::handleImportSuccess)
                        .onFailure(::handleImportFailure)
                }
            }
        }

        private fun markImportStarted(total: Int) {
            _state.update { current ->
                current.copy(
                    status = BookmarkImportState.Status.IMPORTING,
                    progress = 0f,
                    current = 0,
                    currentAnimeName = "Подготовка к импорту…",
                    error = null,
                )
            }
            importNotificationManager.showImportProgress(0, total, "Подготовка к импорту…")
        }

        private fun handleImportProgress(
            current: Int,
            total: Int,
            name: String,
        ) {
            val percentage = if (total > 0) current.toFloat() / total else 0f
            _state.update { state ->
                state.copy(
                    progress = percentage,
                    current = current,
                    total = total,
                    currentAnimeName = name,
                )
            }
            importNotificationManager.showImportProgress(current, total, name)
        }

        private fun handleImportSuccess(report: BookmarkImportReport) {
            logger.i { "Bookmark import finished successfully: ${report.successCount}/${report.totalCount}" }
            _state.update { current ->
                current.copy(
                    status = BookmarkImportState.Status.COMPLETED,
                    progress = 1f,
                    total = report.totalCount,
                    sourceName = report.sourceName,
                    report = report,
                    error = null,
                )
            }
            importNotificationManager.showImportSuccess(
                total = report.totalCount,
                success = report.successCount,
                unmatched = report.unmatchedCount,
                exists = report.existsCount,
                error = report.errorCount,
            )
        }

        private fun handleImportFailure(error: Throwable) {
            val errorMsg = error.localizedMessage ?: "Ошибка импорта"
            logger.e(error) { "Bookmark import failed: $errorMsg" }
            _state.update { current ->
                current.copy(
                    status = BookmarkImportState.Status.ERROR,
                    error = errorMsg,
                )
            }
            importNotificationManager.showImportError(errorMsg)
        }

        override fun reset() {
            importNotificationManager.dismissImport()
            _state.value = BookmarkImportState()
        }
    }
