package com.ineedmypills.zenith.provider

import com.ineedmypills.zenith.provider.model.MediaRef
import com.ineedmypills.zenith.provider.model.ProviderResult
import com.ineedmypills.zenith.provider.model.UserMediaStatus
import kotlinx.serialization.Serializable

@Serializable
public data class UserMediaEntry(
    val status: UserMediaStatus,
    val progress: Int = 0,
    val score: Int? = null,
    val rewatches: Int? = null,
)

@Serializable
public data class UserLibraryItem(
    val mediaRef: MediaRef,
    val title: String,
    val entry: UserMediaEntry,
    val posterUrl: String? = null,
    val totalEpisodes: Int? = null,
)

@Serializable
public data class UserLibraryPage(val items: List<UserLibraryItem> = emptyList(), val hasNextPage: Boolean = false,)

public interface TrackerProvider : ZenithProvider {
    public suspend fun onEpisodeWatched(
        mediaRef: MediaRef,
        episode: Int,
    ): ProviderResult<Unit>

    public suspend fun syncStatus(
        mediaRef: MediaRef,
        status: UserMediaStatus,
    ): ProviderResult<Unit>

    public suspend fun getUserMediaStatus(
        mediaRef: MediaRef,
    ): ProviderResult<UserMediaEntry?> = ProviderResult.Success(null)

    public suspend fun updateUserMediaEntry(
        mediaRef: MediaRef,
        entry: UserMediaEntry,
    ): ProviderResult<Unit> = ProviderResult.Failure("Not supported")

    public suspend fun pullUserLibrary(
        status: UserMediaStatus? = null,
        page: Int = 1,
    ): ProviderResult<UserLibraryPage> = ProviderResult.Success(UserLibraryPage())
}
