package com.ineedmypills.zenith.provider

import com.ineedmypills.zenith.provider.model.MediaRef
import com.ineedmypills.zenith.provider.model.ProviderResult
import com.ineedmypills.zenith.provider.model.ProviderTorrentSource

public interface TorrentSourceProvider : ZenithProvider {
    public suspend fun search(mediaRef: MediaRef): ProviderResult<List<ProviderTorrentSource>>
}
