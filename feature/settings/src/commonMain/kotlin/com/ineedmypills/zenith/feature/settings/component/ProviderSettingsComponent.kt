package com.ineedmypills.zenith.feature.settings.component

import com.arkivanov.decompose.ComponentContext
import com.ineedmypills.zenith.domain.model.MirrorEvaluation
import com.ineedmypills.zenith.domain.repository.MirrorRepository
import com.ineedmypills.zenith.domain.repository.ProviderRegistry
import com.ineedmypills.zenith.domain.repository.ProviderSettingsRepository
import com.ineedmypills.zenith.provider.ZenithProvider
import com.ineedmypills.zenith.provider.model.AuthMethod
import com.ineedmypills.zenith.provider.model.ProviderAccountProfile
import com.ineedmypills.zenith.provider.model.ProviderAuthPayload
import com.ineedmypills.zenith.provider.model.ProviderId
import com.ineedmypills.zenith.provider.model.ProviderMirrorSpec
import com.ineedmypills.zenith.provider.model.ProviderResult
import com.ineedmypills.zenith.provider.model.ProviderTestResult
import com.ineedmypills.zenith.ui.system.SystemStatusManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import me.tatarka.inject.annotations.Assisted
import me.tatarka.inject.annotations.Inject

public interface ProviderSettingsComponent {
    public val providerId: String
    public val isDebug: Boolean
    public val provider: ZenithProvider?

    public suspend fun testProvider(): ProviderTestResult?

    public suspend fun executeAction(actionId: String): ProviderResult<String>?

    public suspend fun completeOAuthCallback(params: Map<String, String>): ProviderResult<String>? = null

    public suspend fun getAccountProfile(): ProviderResult<ProviderAccountProfile>? = null

    public suspend fun authenticate(
        method: AuthMethod,
        payload: ProviderAuthPayload,
    ): ProviderResult<ProviderAccountProfile>? = null

    public suspend fun logout(): ProviderResult<Unit>? = null

    public fun observeSetting(
        key: String,
        defaultValue: String? = null
    ): Flow<String?>

    public fun setSetting(
        key: String,
        value: String?
    )

    public fun getMirrors(): List<ProviderMirrorSpec>

    public fun isAutoMirror(): Flow<Boolean>

    public fun getManualMirror(): Flow<String?>

    public fun setAutoMirror(auto: Boolean)

    public fun setManualMirror(url: String?)

    public fun observeMirrorEvaluations(): StateFlow<List<MirrorEvaluation>>

    public suspend fun probeMirrors(forceRefresh: Boolean)
}

public class DefaultProviderSettingsComponent
    @Inject
    constructor(
        @Assisted componentContext: ComponentContext,
        @Assisted override val providerId: String,
        private val providerSettingsRepository: ProviderSettingsRepository,
        private val mirrorRepository: MirrorRepository,
        private val providerRegistry: ProviderRegistry,
        private val systemStatusManager: SystemStatusManager
    ) : ProviderSettingsComponent,
        ComponentContext by componentContext {
        override val isDebug: Boolean get() = systemStatusManager.isDebug

        override val provider: ZenithProvider? get() = providerRegistry.getProvider(ProviderId(providerId))

        override suspend fun testProvider(): ProviderTestResult? = providerRegistry.testProvider(ProviderId(providerId))

        override suspend fun executeAction(actionId: String): ProviderResult<String>? = providerRegistry.executeProviderAction(ProviderId(providerId), actionId)

        override suspend fun completeOAuthCallback(params: Map<String, String>): ProviderResult<String>? =
            providerRegistry.handleOAuthCallback(ProviderId(providerId), params)

        override suspend fun getAccountProfile(): ProviderResult<ProviderAccountProfile>? =
            providerRegistry.getAccountProfile(ProviderId(providerId))

        override suspend fun authenticate(
            method: AuthMethod,
            payload: ProviderAuthPayload,
        ): ProviderResult<ProviderAccountProfile>? =
            providerRegistry.authenticate(ProviderId(providerId), method, payload)

        override suspend fun logout(): ProviderResult<Unit>? =
            providerRegistry.logout(ProviderId(providerId))

        override fun observeSetting(
            key: String,
            defaultValue: String?
        ): Flow<String?> = providerSettingsRepository.observeSetting(ProviderId(providerId), key, defaultValue)

        override fun setSetting(
            key: String,
            value: String?
        ) {
            providerSettingsRepository.setSetting(ProviderId(providerId), key, value)
        }

        override fun getMirrors(): List<ProviderMirrorSpec> = mirrorRepository.getAvailableMirrors(providerId)

        override fun isAutoMirror(): Flow<Boolean> = mirrorRepository.isAutoMirror(providerId)

        override fun getManualMirror(): Flow<String?> = mirrorRepository.getManualMirror(providerId)

        override fun setAutoMirror(auto: Boolean) {
            mirrorRepository.setAutoMirror(providerId, auto)
        }

        override fun setManualMirror(url: String?) {
            mirrorRepository.setManualMirror(providerId, url)
        }

        override fun observeMirrorEvaluations(): StateFlow<List<MirrorEvaluation>> = mirrorRepository.observeMirrorEvaluations(providerId)

        override suspend fun probeMirrors(forceRefresh: Boolean) {
            mirrorRepository.probeMirrors(providerId, forceRefresh)
        }
    }
