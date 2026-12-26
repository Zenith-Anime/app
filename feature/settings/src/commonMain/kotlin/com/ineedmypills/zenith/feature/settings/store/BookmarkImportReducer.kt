package com.ineedmypills.zenith.feature.settings.store

import com.arkivanov.mvikotlin.core.store.Reducer
import com.ineedmypills.zenith.domain.model.BookmarkImportState
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

internal object BookmarkImportReducer : Reducer<BookmarkImportStore.State, BookmarkImportMessage> {
    private const val PROGRESS_PREPARING = "Подготовка к импорту…"

    override fun BookmarkImportStore.State.reduce(msg: BookmarkImportMessage): BookmarkImportStore.State =
        when (msg) {
            is BookmarkImportMessage.SyncWithManager -> syncWithManager(msg.managerState)

            is BookmarkImportMessage.SetAvailableProviders ->
                copy(
                    availableProviders = msg.providers,
                    selectedProviderId = selectedProviderId ?: msg.selectedProviderId,
                )

            is BookmarkImportMessage.SelectProvider -> copy(selectedProviderId = msg.providerId)

            is BookmarkImportMessage.SetFilter -> copy(activeFilter = msg.filter)

            is BookmarkImportMessage.StartManualMatching -> applyStartManualMatching(msg)

            is BookmarkImportMessage.UpdateSearchQuery -> copy(searchQuery = msg.query)

            is BookmarkImportMessage.SetSearching -> copy(isSearching = msg.isSearching)

            is BookmarkImportMessage.SetSearchResults -> copy(searchResults = msg.results)

            is BookmarkImportMessage.MatchResolved -> applyMatchResolved(msg)

            is BookmarkImportMessage.MatchSkipped -> applyMatchSkipped(msg)

            is BookmarkImportMessage.CloseManualMatching ->
                copy(
                    isManualMatching = false,
                    currentMatchRecord = null,
                    searchResults = persistentListOf(),
                    isSearching = false,
                )
        }

    private fun BookmarkImportStore.State.syncWithManager(ms: BookmarkImportState): BookmarkImportStore.State =
        when (ms.status) {
            BookmarkImportState.Status.IDLE -> applyIdleState(ms)

            BookmarkImportState.Status.IMPORTING -> applyImportingState(ms)

            BookmarkImportState.Status.COMPLETED -> applyCompletedState(ms)

            BookmarkImportState.Status.ERROR ->
                copy(
                    isImporting = false,
                    error = ms.error ?: "Ошибка импорта",
                    isManualMatching = false,
                )
        }

    private fun BookmarkImportStore.State.applyIdleState(ms: BookmarkImportState): BookmarkImportStore.State =
        copy(
            fileBytes = ms.fileBytes,
            fileName = ms.fileName,
            fileExtension = ms.fileExtension,
            sourceName = ms.sourceName,
            totalCount = ms.total,
            isImporting = false,
            progress = 0f,
            progressText = "",
            error = null,
            isManualMatching = false,
            currentMatchRecord = null,
        )

    private fun BookmarkImportStore.State.applyImportingState(ms: BookmarkImportState): BookmarkImportStore.State {
        val text =
            if (ms.currentAnimeName.isNotEmpty()) {
                if (ms.current > 0) {
                    "Импортировано ${ms.current} из ${ms.total}: ${ms.currentAnimeName}"
                } else {
                    ms.currentAnimeName
                }
            } else {
                PROGRESS_PREPARING
            }
        return copy(
            fileBytes = ms.fileBytes ?: fileBytes,
            fileName = ms.fileName ?: fileName,
            fileExtension = ms.fileExtension ?: fileExtension,
            sourceName = ms.sourceName ?: sourceName,
            totalCount = ms.total,
            isImporting = true,
            progress = ms.progress,
            progressText = text,
            error = null,
            isManualMatching = false,
        )
    }

    private fun BookmarkImportStore.State.applyCompletedState(ms: BookmarkImportState): BookmarkImportStore.State {
        val report = ms.report
        return copy(
            fileBytes = ms.fileBytes ?: fileBytes,
            fileName = ms.fileName ?: fileName,
            fileExtension = ms.fileExtension ?: fileExtension,
            sourceName = report?.sourceName ?: ms.sourceName ?: sourceName,
            totalCount = ms.total,
            isImporting = false,
            progress = 1f,
            records = report?.records?.toImmutableList() ?: records,
            successCount = report?.successCount ?: successCount,
            unmatchedCount = report?.unmatchedCount ?: unmatchedCount,
            existsCount = report?.existsCount ?: existsCount,
            errorCount = report?.errorCount ?: errorCount,
            error = null,
        )
    }

    private fun BookmarkImportStore.State.applyStartManualMatching(
        msg: BookmarkImportMessage.StartManualMatching,
    ): BookmarkImportStore.State =
        copy(
            isManualMatching = true,
            currentMatchRecord = msg.firstRecord,
            currentMatchIndex = 1,
            totalUnmatchedCount = msg.unmatchedRecords.size,
            searchQuery = msg.initialQuery,
            searchResults = persistentListOf(),
            isSearching = false,
        )

    private fun BookmarkImportStore.State.applyMatchResolved(
        msg: BookmarkImportMessage.MatchResolved,
    ): BookmarkImportStore.State =
        copy(
            records = msg.updatedRecords,
            successCount = msg.successCount,
            unmatchedCount = msg.unmatchedCount,
            currentMatchRecord = msg.nextRecord,
            currentMatchIndex = msg.nextIndex,
            searchQuery = msg.nextQuery,
            searchResults = persistentListOf(),
            isSearching = false,
            isManualMatching = msg.nextRecord != null,
        )

    private fun BookmarkImportStore.State.applyMatchSkipped(
        msg: BookmarkImportMessage.MatchSkipped,
    ): BookmarkImportStore.State =
        copy(
            currentMatchRecord = msg.nextRecord,
            currentMatchIndex = msg.nextIndex,
            searchQuery = msg.nextQuery,
            searchResults = persistentListOf(),
            isSearching = false,
            isManualMatching = msg.nextRecord != null,
        )
}
