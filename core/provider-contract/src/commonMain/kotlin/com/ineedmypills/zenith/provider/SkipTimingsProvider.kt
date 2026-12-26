package com.ineedmypills.zenith.provider

import com.ineedmypills.zenith.provider.model.MediaRef
import com.ineedmypills.zenith.provider.model.ProviderResult
import com.ineedmypills.zenith.provider.model.SkipInterval

public interface SkipTimingsProvider : ZenithProvider {
    public suspend fun getSkipTimes(
        mediaRef: MediaRef,
        episodeNumber: Int,
        episodeLength: Double? = null,
        translationName: String? = null,
    ): ProviderResult<List<SkipInterval>>
}
