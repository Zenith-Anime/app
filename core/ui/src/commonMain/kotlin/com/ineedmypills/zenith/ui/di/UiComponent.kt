package com.ineedmypills.zenith.ui.di

import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.ineedmypills.zenith.di.AppScope
import com.ineedmypills.zenith.domain.model.PlatformInfoProvider
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import com.ineedmypills.zenith.domain.repository.CoverColorRepository
import com.ineedmypills.zenith.ui.DefaultPlatformInfoProvider
import com.ineedmypills.zenith.ui.haptic.HapticFeedbackManager
import com.ineedmypills.zenith.ui.permission.NotificationPermissionManager
import com.ineedmypills.zenith.ui.system.SystemStatusManager
import com.ineedmypills.zenith.ui.theme.CoverColorCalculator
import com.ineedmypills.zenith.ui.theme.PaletteCache
import me.tatarka.inject.annotations.Provides

public interface UiComponent {
    public val systemStatusManager: SystemStatusManager
    public val notificationPermissionManager: NotificationPermissionManager
    public val hapticFeedbackManager: HapticFeedbackManager
    public val paletteCache: PaletteCache
    public val platformInfoProvider: PlatformInfoProvider

    @Provides
    @AppScope
    public fun providePlatformInfoProvider(): PlatformInfoProvider = DefaultPlatformInfoProvider

    @Provides
    @AppScope
    public fun provideStoreFactory(): StoreFactory = DefaultStoreFactory()

    @Provides
    @AppScope
    public fun providePaletteCache(
        coverColorCalculator: CoverColorCalculator,
        coverColorRepository: CoverColorRepository,
        appDispatchers: AppDispatchers,
    ): PaletteCache =
        PaletteCache(
            colorCalculator = coverColorCalculator,
            coverColorRepository = coverColorRepository,
            appDispatchers = appDispatchers,
        )
}
