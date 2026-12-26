package com.ineedmypills.zenith.feature.bookmarks.store

import com.arkivanov.mvikotlin.core.store.Store
import com.ineedmypills.zenith.domain.model.Anime
import com.ineedmypills.zenith.domain.model.BookmarkItem
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.persistentSetOf

public interface BookmarksStore : Store<BookmarksStore.Intent, BookmarksStore.State, BookmarksStore.Label> {
    public sealed interface Intent {
        public data object LoadBookmarks : Intent

        public data class UpdateBookmarkStatus(val anime: Anime, val status: String?,) : Intent

        public data class FilterByStatus(val status: String,) : Intent

        public data object SyncToOnline : Intent

        public data class ToggleBookmark(val anime: Anime,) : Intent

        public data class ToggleFavorite(val animeId: Int,) : Intent

        public data class SetListView(val isListView: Boolean,) : Intent
    }

    public data class State(
        val bookmarks: ImmutableList<BookmarkItem> = persistentListOf(),
        val isLoading: Boolean = false,
        val isUserLoggedIn: Boolean = false,
        val selectedStatus: String = "all",
        val error: String? = null,
        val resolvedPosters: ImmutableMap<Int, String> = persistentMapOf(),
        val favoriteIds: ImmutableSet<Int> = persistentSetOf(),
        val isListView: Boolean = false,
    )

    public sealed interface Label {
        public data class ShowMessage(val message: String,) : Label
    }
}
