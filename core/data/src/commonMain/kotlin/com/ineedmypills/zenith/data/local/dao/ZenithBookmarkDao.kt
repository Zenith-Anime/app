package com.ineedmypills.zenith.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.ineedmypills.zenith.data.local.BookmarkEntity
import kotlinx.coroutines.flow.Flow

@Dao
public interface ZenithBookmarkDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun insertBookmark(bookmark: BookmarkEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    public suspend fun insertBookmarks(bookmarks: List<BookmarkEntity>)

    @Query("SELECT * FROM bookmarkEntity WHERE mediaId = :mediaId LIMIT 1")
    public suspend fun getBookmarkById(mediaId: String): BookmarkEntity?

    @Query("SELECT * FROM bookmarkEntity ORDER BY timestamp DESC")
    public fun getAllBookmarks(): Flow<List<BookmarkEntity>>

    @Query("DELETE FROM bookmarkEntity WHERE mediaId = :mediaId")
    public suspend fun deleteBookmark(mediaId: String)

    @Query("DELETE FROM bookmarkEntity")
    public suspend fun deleteAllBookmarks()
}
