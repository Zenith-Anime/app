package com.ineedmypills.zenith.di

import com.ineedmypills.zenith.data.PlatformContext
import com.ineedmypills.zenith.data.local.dao.ZenithDownloadDao
import com.ineedmypills.zenith.data.torrent.TorrentCacheManager
import com.ineedmypills.zenith.data.torrent.engine.impl.JLibtorrentClient
import com.ineedmypills.zenith.data.torrent.proxy.StreamProxy
import com.ineedmypills.zenith.data.torrent.proxy.impl.LocalStreamProxy
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.TorrentClient
import me.tatarka.inject.annotations.Provides

public interface SharedTorrentComponent {
    @Provides
    @AppScope
    public fun provideTorrentCacheManager(context: PlatformContext): TorrentCacheManager = TorrentCacheManager(context)

    @Provides
    @AppScope
    public fun provideStreamProxy(
        appDispatchers: AppDispatchers,
    ): StreamProxy = LocalStreamProxy(appDispatchers)

    @Provides
    @AppScope
    public fun provideJLibtorrentClient(
        context: PlatformContext,
        cacheManager: TorrentCacheManager,
        httpClient: BootstrapHttpClient,
        appDispatchers: AppDispatchers,
        dao: ZenithDownloadDao,
        streamProxy: StreamProxy,
    ): JLibtorrentClient = JLibtorrentClient(context, cacheManager, httpClient, appDispatchers, dao, streamProxy)

    @Provides
    @AppScope
    public fun provideTorrentClient(client: JLibtorrentClient): TorrentClient = client
}
