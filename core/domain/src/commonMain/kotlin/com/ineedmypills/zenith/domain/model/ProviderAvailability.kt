package com.ineedmypills.zenith.domain.model

import com.ineedmypills.zenith.provider.BalancerProvider
import com.ineedmypills.zenith.provider.CatalogProvider
import com.ineedmypills.zenith.provider.ImportProvider
import com.ineedmypills.zenith.provider.MediaSourceProvider
import com.ineedmypills.zenith.provider.PosterSourceProvider
import com.ineedmypills.zenith.provider.SkipTimingsProvider
import com.ineedmypills.zenith.provider.SubtitleSourceProvider
import com.ineedmypills.zenith.provider.TorrentSourceProvider
import com.ineedmypills.zenith.provider.TrackerProvider
import com.ineedmypills.zenith.provider.ZenithProvider
import com.ineedmypills.zenith.provider.model.ProviderCapability
import kotlinx.serialization.Serializable

@Serializable
public data class ProviderAvailability(
    val hasCatalog: Boolean = false,
    val hasVideo: Boolean = false,
    val hasSubtitles: Boolean = false,
    val hasSkipTimings: Boolean = false,
    val hasPosters: Boolean = false,
    val hasTrackers: Boolean = false,
    val hasImport: Boolean = false,
    val hasStreaming: Boolean = false,
    val hasTorrents: Boolean = false,
    val hasBalancer: Boolean = false,
) {
    public val hasAny: Boolean
        get() = hasCatalog || hasVideo || hasSubtitles || hasSkipTimings || hasPosters || hasTrackers || hasImport ||
            hasBalancer

    public companion object {
        public val NONE: ProviderAvailability = ProviderAvailability()
    }
}

public fun Collection<ZenithProvider>.toProviderAvailability(): ProviderAvailability {
    val hasStreaming = hasCapability(ProviderCapability.MEDIA_SOURCE) { it is MediaSourceProvider }
    val hasTorrents = hasCapability(ProviderCapability.TORRENT_SOURCE) { it is TorrentSourceProvider }
    return ProviderAvailability(
        hasCatalog = hasCapability(ProviderCapability.CATALOG) { it is CatalogProvider },
        hasVideo = hasStreaming || hasTorrents,
        hasSubtitles = hasCapability(ProviderCapability.SUBTITLES) { it is SubtitleSourceProvider },
        hasSkipTimings = hasCapability(ProviderCapability.SKIP_TIMINGS) { it is SkipTimingsProvider },
        hasPosters = hasCapability(ProviderCapability.POSTER_SOURCE) { it is PosterSourceProvider },
        hasTrackers = hasCapability(ProviderCapability.TRACKER) { it is TrackerProvider },
        hasImport = hasCapability(ProviderCapability.IMPORT) { it is ImportProvider },
        hasStreaming = hasStreaming,
        hasTorrents = hasTorrents,
        hasBalancer = hasCapability(ProviderCapability.BALANCER) { it is BalancerProvider },
    )
}

private inline fun Collection<ZenithProvider>.hasCapability(
    capability: ProviderCapability,
    predicate: (ZenithProvider) -> Boolean,
): Boolean = any { capability in it.manifest.capabilities || predicate(it) }
