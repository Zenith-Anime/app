package com.ineedmypills.zenith.data.repository

import co.touchlab.kermit.Logger
import com.ineedmypills.zenith.data.context.DefaultProviderContext
import com.ineedmypills.zenith.di.AppScope
import com.ineedmypills.zenith.domain.model.ProviderAvailability
import com.ineedmypills.zenith.domain.model.toProviderAvailability
import com.ineedmypills.zenith.domain.repository.ProviderRegistry
import com.ineedmypills.zenith.domain.repository.ProviderSettingsRepository
import com.ineedmypills.zenith.provider.ImportProvider
import com.ineedmypills.zenith.provider.ZenithProvider
import com.ineedmypills.zenith.provider.context.ProviderContext
import com.ineedmypills.zenith.provider.model.ProviderId
import com.ineedmypills.zenith.provider.model.ProviderResult
import com.ineedmypills.zenith.provider.model.ProviderTestResult
import io.ktor.client.HttpClient
import io.ktor.client.plugins.ResponseException
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import me.tatarka.inject.annotations.Inject
import okio.FileSystem
import okio.IOException
import okio.Path

@AppScope
@Inject
public class DefaultProviderRegistry(
    initialProviders: List<ZenithProvider> = emptyList(),
    private val client: HttpClient? = null,
    private val settings: ProviderSettingsRepository? = null,
) : ProviderRegistry {
    private val logger = Logger.withTag("ProviderRegistry")
    private val mutex = Mutex()
    private val _providers =
        MutableStateFlow<ImmutableList<ZenithProvider>>(initialProviders.toImmutableList())
    override val providers: StateFlow<ImmutableList<ZenithProvider>> = _providers.asStateFlow()

    private val _availability =
        MutableStateFlow(initialProviders.toProviderAvailability())
    override val availability: StateFlow<ProviderAvailability> = _availability.asStateFlow()

    private val assetDirs = mutableMapOf<String, Path>()

    public fun registerAssetsDir(
        providerId: ProviderId,
        assetsDir: Path,
    ) {
        assetDirs[providerId.value] = assetsDir
    }

    override fun resolveAssetPath(
        providerId: ProviderId,
        relativePath: String,
    ): String? {
        if (!relativePath.startsWith("assets/") || ".." in relativePath || '\\' in relativePath) return null
        val fileName = relativePath.removePrefix("assets/")
        if (fileName.isBlank() || '/' in fileName) return null
        val lower = fileName.lowercase()
        if (!lower.endsWith(".svg") && !lower.endsWith(".png")) return null
        val dir = assetDirs[providerId.value] ?: return null
        val target = dir / fileName
        return if (FileSystem.SYSTEM.exists(target)) target.toString() else null
    }

    private fun createContext(provider: ZenithProvider): ProviderContext? {
        val httpClient = client ?: return null
        val providerSettings = settings ?: return null
        return DefaultProviderContext(
            providerId = provider.manifest.id,
            rawHttpClient = httpClient,
            settingsRepository = providerSettings,
            allowedHosts = provider.manifest.hosts,
        )
    }

    override fun findImportProvider(extension: String): ImportProvider? =
        importProviders().firstOrNull { provider ->
            provider.supportedExtensions.any { it.equals(extension, ignoreCase = true) }
        }

    override fun getProvider(id: ProviderId): ZenithProvider? =
        _providers.value.find { candidate ->
            candidate.manifest.id == id ||
                candidate.manifest.id.value
                    .equals(id.value, ignoreCase = true) ||
                candidate.manifest.name.equals(id.value, ignoreCase = true)
        }

    override suspend fun register(provider: ZenithProvider) {
        var replacedProvider: ZenithProvider? = null
        mutex.withLock {
            val sameInstanceAlreadyRegistered = _providers.value.any { it === provider }
            if (sameInstanceAlreadyRegistered) return@withLock
            createContext(provider)?.let { context -> provider.initialize(context) }
            replacedProvider = _providers.value.firstOrNull {
                it.manifest.id == provider.manifest.id && it !== provider
            }
            _providers.update { current ->
                val next = (current.filterNot { it.manifest.id == provider.manifest.id } + provider).toImmutableList()
                _availability.value = next.toProviderAvailability()
                next
            }
        }
        logger.i {
            "Registered provider ${provider.manifest.name} (${provider.manifest.id.value}, total=${_providers.value.size})"
        }
        replacedProvider?.let { disposeProvider(it) }
    }

    override suspend fun unregister(id: ProviderId) {
        val removedProviders = mutex.withLock {
            val removed = _providers.value.filter { it.manifest.id == id }
            _providers.update { current ->
                val next = current.filterNot { it.manifest.id == id }.toImmutableList()
                _availability.value = next.toProviderAvailability()
                next
            }
            removed
        }
        logger.i { "Unregistered provider ${id.value} (remaining=${_providers.value.size})" }
        removedProviders.forEach { disposeProvider(it) }
    }

    private suspend fun disposeProvider(provider: ZenithProvider) {
        try {
            provider.dispose()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            logger.e(e) { "Provider ${provider.manifest.id.value} failed to dispose cleanly" }
        } catch (e: IllegalStateException) {
            logger.e(e) { "Provider ${provider.manifest.id.value} failed to dispose cleanly" }
        } catch (e: IllegalArgumentException) {
            logger.e(e) { "Provider ${provider.manifest.id.value} failed to dispose cleanly" }
        } catch (e: UnsupportedOperationException) {
            logger.e(e) { "Provider ${provider.manifest.id.value} failed to dispose cleanly" }
        }
    }

    override suspend fun testProvider(id: ProviderId): ProviderTestResult? {
        val provider = getProvider(id) ?: return null
        val context = createContext(provider)
        if (context != null) {
            return runProviderTest(provider, context)
        }

        val fallbackClient = HttpClient()
        val fallbackContext = createFallbackContext(provider, fallbackClient)
        return try {
            runProviderTest(provider, fallbackContext)
        } finally {
            fallbackContext.httpClient.close()
            fallbackClient.close()
        }
    }

    private fun createFallbackContext(
        provider: ZenithProvider,
        fallbackClient: HttpClient,
    ): ProviderContext {
        val dummySettings =
            object : ProviderSettingsRepository {
                override fun getSetting(
                    providerId: ProviderId,
                    key: String,
                    defaultValue: String?,
                ): String? = defaultValue

                override fun setSetting(
                    providerId: ProviderId,
                    key: String,
                    value: String?,
                ) {}

                override fun observeSetting(
                    providerId: ProviderId,
                    key: String,
                    defaultValue: String?,
                ): kotlinx.coroutines.flow.Flow<String?> = kotlinx.coroutines.flow.flowOf(defaultValue)
            }
        return DefaultProviderContext(provider.manifest.id, fallbackClient, dummySettings, allowedHosts = provider.manifest.hosts)
    }

    private suspend fun <T> runProviderOperation(
        timeoutMessage: String,
        failureMessage: String,
        onFailure: (message: String, cause: Throwable?) -> T,
        block: suspend () -> T,
    ): T {
        fun fail(
            e: Throwable,
            fallback: String = failureMessage,
        ): T = onFailure(e.message ?: fallback, e)

        return try {
            block()
        } catch (e: TimeoutCancellationException) {
            fail(e, timeoutMessage)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            fail(e)
        } catch (e: SerializationException) {
            fail(e)
        } catch (e: ResponseException) {
            fail(e)
        } catch (e: IllegalArgumentException) {
            fail(e)
        } catch (e: IllegalStateException) {
            fail(e)
        } catch (e: UnsupportedOperationException) {
            fail(e)
        }
    }

    private suspend fun runProviderTest(
        provider: ZenithProvider,
        context: ProviderContext,
    ): ProviderTestResult =
        runProviderOperation(
            timeoutMessage = "Test timed out",
            failureMessage = "Test failed",
            onFailure = { msg, _ -> ProviderTestResult.Failure(msg) },
        ) {
            provider.test(context)
        }

    override suspend fun executeProviderAction(
        id: ProviderId,
        actionId: String
    ): ProviderResult<String>? {
        val provider = getProvider(id) ?: return null
        val context = createContext(provider) ?: return ProviderResult.Failure("Provider context is unavailable")
        return runProviderOperation(
            timeoutMessage = "Action execution timed out",
            failureMessage = "Action execution failed",
            onFailure = { msg, cause -> ProviderResult.Failure(msg, cause) },
        ) {
            provider.executeAction(actionId, context)
        }
    }

    override suspend fun handleOAuthCallback(
        id: ProviderId,
        params: Map<String, String>,
    ): ProviderResult<String>? {
        val provider = getProvider(id) ?: return null
        val context = createContext(provider) ?: return ProviderResult.Failure("Provider context is unavailable")
        return runProviderOperation(
            timeoutMessage = "OAuth callback timed out",
            failureMessage = "OAuth callback failed",
            onFailure = { msg, cause -> ProviderResult.Failure(msg, cause) },
        ) {
            provider.onOAuthCallback(params, context)
        }
    }

    override suspend fun getAccountProfile(
        id: ProviderId,
    ): ProviderResult<com.ineedmypills.zenith.provider.model.ProviderAccountProfile>? {
        val provider = getProvider(id) ?: return null
        val context = createContext(provider) ?: return ProviderResult.Failure("Provider context is unavailable")
        return runProviderOperation(
            timeoutMessage = "Account profile check timed out",
            failureMessage = "Account profile check failed",
            onFailure = { msg, cause -> ProviderResult.Failure(msg, cause) },
        ) {
            provider.getAccountProfile(context)
        }
    }

    override suspend fun authenticate(
        id: ProviderId,
        method: com.ineedmypills.zenith.provider.model.AuthMethod,
        payload: com.ineedmypills.zenith.provider.model.ProviderAuthPayload,
    ): ProviderResult<com.ineedmypills.zenith.provider.model.ProviderAccountProfile>? {
        val provider = getProvider(id) ?: return null
        val context = createContext(provider) ?: return ProviderResult.Failure("Provider context is unavailable")
        return runProviderOperation(
            timeoutMessage = "Authentication timed out",
            failureMessage = "Authentication failed",
            onFailure = { msg, cause -> ProviderResult.Failure(msg, cause) },
        ) {
            provider.authenticate(method, payload, context)
        }
    }

    override suspend fun logout(
        id: ProviderId,
    ): ProviderResult<Unit>? {
        val provider = getProvider(id) ?: return null
        val context = createContext(provider) ?: return ProviderResult.Failure("Provider context is unavailable")
        return runProviderOperation(
            timeoutMessage = "Logout timed out",
            failureMessage = "Logout failed",
            onFailure = { msg, cause -> ProviderResult.Failure(msg, cause) },
        ) {
            provider.logout(context)
        }
    }
}
