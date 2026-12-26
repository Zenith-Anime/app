package com.ineedmypills.zenith.feature.settings.store

import com.ineedmypills.zenith.domain.model.Anime
import com.ineedmypills.zenith.domain.model.BookmarkImportRecord
import com.ineedmypills.zenith.domain.model.BookmarkImportState
import com.ineedmypills.zenith.provider.ImportProvider
import com.ineedmypills.zenith.provider.model.ProviderId
import kotlinx.collections.immutable.ImmutableList

internal sealed interface BookmarkImportMessage {
    data class SetAvailableProviders(
        val providers: ImmutableList<ImportProvider>,
        val selectedProviderId: ProviderId?,
    ) : BookmarkImportMessage

    data class SelectProvider(val providerId: ProviderId,) : BookmarkImportMessage

    data class SyncWithManager(val managerState: BookmarkImportState) : BookmarkImportMessage

    data class SetFilter(val filter: BookmarkImportStore.ResultFilter?) : BookmarkImportMessage

    data class StartManualMatching(
        val unmatchedRecords: List<BookmarkImportRecord>,
        val firstRecord: BookmarkImportRecord,
        val initialQuery: String,
    ) : BookmarkImportMessage

    data class UpdateSearchQuery(val query: String) : BookmarkImportMessage

    data class SetSearching(val isSearching: Boolean) : BookmarkImportMessage

    data class SetSearchResults(val results: ImmutableList<Anime>) : BookmarkImportMessage

    data class MatchResolved(
        val updatedRecords: ImmutableList<BookmarkImportRecord>,
        val nextRecord: BookmarkImportRecord?,
        val nextIndex: Int,
        val nextQuery: String,
        val successCount: Int,
        val unmatchedCount: Int,
    ) : BookmarkImportMessage

    data class MatchSkipped(val nextRecord: BookmarkImportRecord?, val nextIndex: Int, val nextQuery: String,) :
        BookmarkImportMessage

    data object CloseManualMatching : BookmarkImportMessage
}
