package com.ineedmypills.zenith.domain.repository

import com.ineedmypills.zenith.domain.model.Anime
import com.ineedmypills.zenith.domain.model.BookmarkItem
import com.ineedmypills.zenith.provider.model.MediaId
import kotlinx.coroutines.flow.Flow

public interface BookmarkRepository {
    public fun observeBookmarks(): Flow<List<BookmarkItem>>

    public suspend fun getBookmarks(): List<BookmarkItem>

    public suspend fun getBookmark(mediaId: MediaId): BookmarkItem?

    public suspend fun updateBookmark(
        anime: Anime,
        status: String?,
    )
}
