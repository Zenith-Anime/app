package com.ineedmypills.zenith.feature.details.store

import com.arkivanov.mvikotlin.core.store.Reducer
import com.ineedmypills.zenith.domain.model.Anime
import com.ineedmypills.zenith.domain.model.PlaybackMode
import com.ineedmypills.zenith.domain.model.RelatedAnime
import com.ineedmypills.zenith.domain.model.VideoSource
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap

internal sealed interface DetailsMessage {
    data class SetLoading(val isLoading: Boolean,) : DetailsMessage

    data class SetAnime(val anime: Anime,) : DetailsMessage

    data class SetResolvedPoster(val url: String?, val provider: String? = null,) : DetailsMessage

    data class SetAlPoster(val url: String?,) : DetailsMessage

    data class SetRelated(val related: List<RelatedAnime>,) : DetailsMessage

    data class SetRelatedPosters(val posters: Map<Int, String>,) : DetailsMessage

    data class SetImmersiveColor(val color: Long?,) : DetailsMessage

    data class SetBookmarkData(val isBookmarked: Boolean, val status: String?,) : DetailsMessage

    data class SetError(val error: String?,) : DetailsMessage

    data class SetHasVideoProvider(val hasVideo: Boolean,) : DetailsMessage

    data class SetPlaybackMode(val mode: PlaybackMode,) : DetailsMessage

    data class SetTorrentReleases(val releases: List<VideoSource>, val isLoading: Boolean,) : DetailsMessage

    data class SetSelectedTorrentRelease(val release: VideoSource?,) : DetailsMessage

    data object ResetForNewAnime : DetailsMessage
}

internal object DetailsReducer : Reducer<DetailsStore.State, DetailsMessage> {
    override fun DetailsStore.State.reduce(msg: DetailsMessage): DetailsStore.State =
        when (msg) {
            is DetailsMessage.ResetForNewAnime -> DetailsStore.State(hasVideoProvider = hasVideoProvider, playbackMode = playbackMode)

            is DetailsMessage.SetLoading -> copy(isLoading = msg.isLoading, error = null)

            is DetailsMessage.SetAnime -> copy(anime = mergeAnimePreservingPopulated(anime, msg.anime), error = null)

            is DetailsMessage.SetResolvedPoster -> applyResolvedPoster(msg.url, msg.provider)

            is DetailsMessage.SetAlPoster -> if (msg.url.isNullOrBlank()) this else copy(resolvedPosterUrl = msg.url)

            is DetailsMessage.SetRelated -> copy(relatedAnime = msg.related.toImmutableList())

            is DetailsMessage.SetRelatedPosters -> copy(relatedPosters = (relatedPosters + msg.posters).toImmutableMap())

            is DetailsMessage.SetImmersiveColor -> copy(immersiveColor = msg.color)

            is DetailsMessage.SetBookmarkData -> copy(isBookmarked = msg.isBookmarked, bookmarkStatus = msg.status)

            is DetailsMessage.SetError -> copy(error = msg.error, isLoading = false)

            is DetailsMessage.SetHasVideoProvider -> copy(hasVideoProvider = msg.hasVideo)

            is DetailsMessage.SetPlaybackMode -> copy(playbackMode = msg.mode)

            is DetailsMessage.SetTorrentReleases ->
                copy(torrentReleases = msg.releases.toImmutableList(), isTorrentReleasesLoading = msg.isLoading)

            is DetailsMessage.SetSelectedTorrentRelease -> copy(selectedTorrentRelease = msg.release)
        }

    private fun DetailsStore.State.applyResolvedPoster(
        url: String?,
        provider: String?,
    ): DetailsStore.State =
        if (url.isNullOrBlank()) {
            this
        } else {
            copy(
                resolvedPosterUrl = url,
                resolvedPosterProvider = provider ?: resolvedPosterProvider,
            )
        }

    private fun mergeAnimePreservingPopulated(
        existing: Anime?,
        incoming: Anime,
    ): Anime {
        if (existing == null || existing.id != incoming.id) return incoming
        return incoming.copy(
            malId = incoming.malId ?: existing.malId,
            name = incoming.name.ifBlank { existing.name },
            russian = incoming.russian.ifNotBlankOr(existing.russian),
            image = incoming.image ?: existing.image,
            poster = incoming.poster ?: existing.poster,
            kind = incoming.kind.ifNotBlankOr(existing.kind),
            status = incoming.status.ifNotBlankOr(existing.status),
            score = incoming.score.ifNotBlankOr(existing.score),
            episodes = if (incoming.episodes > 0) incoming.episodes else existing.episodes,
            episodesAired = incoming.episodesAired ?: existing.episodesAired,
            rating = incoming.rating.ifNotBlankOr(existing.rating),
            description = incoming.description.ifNotBlankOr(existing.description),
            genres = incoming.genres.ifNotEmptyOr(existing.genres),
            studios = incoming.studios.ifNotEmptyOr(existing.studios),
            mediaRef =
                incoming.mediaRef.copy(
                    externalIds = existing.mediaRef.externalIds + incoming.mediaRef.externalIds,
                    title = incoming.mediaRef.title.ifBlank { existing.mediaRef.title },
                    alternateTitles = incoming.mediaRef.alternateTitles.ifEmpty { existing.mediaRef.alternateTitles },
                ),
            posterUrl = incoming.posterUrl.ifNotBlankOr(existing.posterUrl),
            bannerUrl = incoming.bannerUrl.ifNotBlankOr(existing.bannerUrl),
        )
    }

    private fun String?.ifNotBlankOr(fallback: String?): String? = this?.takeIf { it.isNotBlank() } ?: fallback

    private fun <T> List<T>?.ifNotEmptyOr(fallback: List<T>?): List<T>? = this?.takeIf { it.isNotEmpty() } ?: fallback
}
