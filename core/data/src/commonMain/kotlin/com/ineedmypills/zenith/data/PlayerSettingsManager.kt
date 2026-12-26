package com.ineedmypills.zenith.data

import androidx.datastore.core.DataStore
import com.ineedmypills.zenith.data.local.dao.ZenithWatchHistoryDao
import com.ineedmypills.zenith.data.repository.PlayerSettingsRepositoryImpl
import com.ineedmypills.zenith.di.AppScope
import com.ineedmypills.zenith.domain.model.AppPreferences
import com.ineedmypills.zenith.domain.model.ThemeSettingsDelegate
import com.ineedmypills.zenith.domain.model.VapourSynthEnvironmentProber
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import kotlinx.coroutines.CoroutineScope
import me.tatarka.inject.annotations.Inject

@AppScope
public open class PlayerSettingsManager
    @Inject
    constructor(
        dataStore: DataStore<AppPreferences>,
        watchHistoryDao: ZenithWatchHistoryDao,
        themeSettingsDelegateLazy: () -> ThemeSettingsDelegate,
        googleDriveManagerLazy: () -> GoogleDriveManager,
        applicationScope: CoroutineScope,
        appDispatchers: AppDispatchers,
        vapourSynthProber: VapourSynthEnvironmentProber? = null,
    ) : PlayerSettingsRepositoryImpl(
            dataStore = dataStore,
            watchHistoryDao = watchHistoryDao,
            themeSettingsDelegateLazy = themeSettingsDelegateLazy,
            googleDriveManagerLazy = googleDriveManagerLazy,
            applicationScope = applicationScope,
            appDispatchers = appDispatchers,
            vapourSynthProber = vapourSynthProber,
        )
