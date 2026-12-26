package com.ineedmypills.zenith.feature.settings.store

import com.arkivanov.mvikotlin.core.store.Store
import com.ineedmypills.zenith.domain.model.StorageAnimeItem
import com.ineedmypills.zenith.domain.model.StorageStats
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

public interface MemoryManagementStore :
    Store<MemoryManagementStore.Intent, MemoryManagementStore.State, MemoryManagementStore.Label> {
    public sealed interface Intent {
        public data object LoadStats : Intent

        public data object ClearCoilCache : Intent

        public data object ClearMetadataCache : Intent

        public data class DeleteAnime(val animeId: Int,) : Intent

        /**
         * Intent to delete specific voiceover version.
         *
         * @property animeId Anime ID.
         * @property voiceoverName Name of voiceover.
         * @property quality Video quality.
         */
        public data class DeleteVoiceover(val animeId: Int, val voiceoverName: String, val quality: String,) : Intent
    }

    public data class State(
        val stats: StorageStats? = null,
        val downloadedAnimes: ImmutableList<StorageAnimeItem> = persistentListOf(),
        val isLoading: Boolean = false,
        val error: String? = null,
    )

    public sealed interface Label {
        public data class ShowMessage(val message: String,) : Label
    }
}
