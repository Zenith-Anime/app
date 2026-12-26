package com.ineedmypills.zenith.provider

import com.ineedmypills.zenith.provider.model.MediaRef
import com.ineedmypills.zenith.provider.model.ProviderResult

public interface PosterSourceProvider : ZenithProvider {
    public suspend fun getPoster(mediaRef: MediaRef): ProviderResult<String?>
}
