package com.ineedmypills.zenith.domain.usecase.player

import com.ineedmypills.zenith.domain.model.ResolutionResult
import com.ineedmypills.zenith.provider.model.MediaId
import com.ineedmypills.zenith.provider.model.ProviderId

public interface ResolveEpisodeUrlUseCase {
    public suspend operator fun invoke(
        mediaId: MediaId,
        url: String,
        episodeNumber: Int,
        providerId: ProviderId,
    ): ResolutionResult
}
