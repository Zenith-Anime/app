package com.ineedmypills.zenith.provider

import com.ineedmypills.zenith.provider.model.MediaRef
import com.ineedmypills.zenith.provider.model.ProviderEpisode
import com.ineedmypills.zenith.provider.model.ProviderMediaStream
import com.ineedmypills.zenith.provider.model.ProviderResult
import com.ineedmypills.zenith.provider.model.ProviderVideoSource

public interface MediaSourceProvider : ZenithProvider {
    public suspend fun getSources(
        mediaRef: MediaRef,
    ): ProviderResult<List<ProviderVideoSource>>

    public suspend fun resolveStream(
        episode: ProviderEpisode,
    ): ProviderResult<List<ProviderMediaStream>> =
        if (episode.url.contains(".m3u8") || episode.url.contains(".mp4") || episode.url.startsWith("file://")) {
            ProviderResult.Success(
                listOf(
                    ProviderMediaStream(
                        url = episode.url,
                        quality = "Auto",
                        isHls = episode.url.contains(".m3u8"),
                    ),
                ),
            )
        } else {
            ProviderResult.Failure("URL is not a direct stream, needs extractor: ${episode.url}")
        }
}
