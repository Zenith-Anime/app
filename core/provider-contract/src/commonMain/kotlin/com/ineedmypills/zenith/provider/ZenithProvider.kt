package com.ineedmypills.zenith.provider

import com.ineedmypills.zenith.provider.context.ProviderContext
import com.ineedmypills.zenith.provider.model.AuthMethod
import com.ineedmypills.zenith.provider.model.PluginManifest
import com.ineedmypills.zenith.provider.model.ProviderAccountProfile
import com.ineedmypills.zenith.provider.model.ProviderAuthPayload
import com.ineedmypills.zenith.provider.model.ProviderResult
import com.ineedmypills.zenith.provider.model.ProviderStatusInfo
import com.ineedmypills.zenith.provider.model.ProviderTestResult

public interface ZenithProvider {
    public val manifest: PluginManifest

    public val icon: String?
        get() = manifest.icon

    public suspend fun initialize(context: ProviderContext) {}

    public suspend fun dispose()

    public suspend fun test(context: ProviderContext): ProviderTestResult = ProviderTestResult.Success("Provider is available and ready")

    public suspend fun executeAction(
        actionId: String,
        context: ProviderContext,
    ): ProviderResult<String> = ProviderResult.Failure("Action $actionId is not supported")

    public suspend fun onOAuthCallback(
        params: Map<String, String>,
        context: ProviderContext,
    ): ProviderResult<String> = ProviderResult.Failure("OAuth callback is not supported")

    public suspend fun getAccountProfile(
        context: ProviderContext,
    ): ProviderResult<ProviderAccountProfile> = ProviderResult.Success(ProviderAccountProfile(isAuthenticated = false))

    public suspend fun authenticate(
        method: AuthMethod,
        payload: ProviderAuthPayload,
        context: ProviderContext,
    ): ProviderResult<ProviderAccountProfile> = ProviderResult.Failure("Authentication via $method is not supported")

    public suspend fun logout(
        context: ProviderContext,
    ): ProviderResult<Unit> = ProviderResult.Success(Unit)

    public suspend fun probeStatus(
        context: ProviderContext,
    ): ProviderResult<ProviderStatusInfo> = ProviderResult.Success(ProviderStatusInfo(status = "OK"))
}
