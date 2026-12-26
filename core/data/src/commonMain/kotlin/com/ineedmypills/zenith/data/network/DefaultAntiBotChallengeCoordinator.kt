package com.ineedmypills.zenith.data.network

import com.ineedmypills.zenith.di.AppScope
import com.ineedmypills.zenith.domain.model.AntiBotChallengeRequest
import com.ineedmypills.zenith.domain.model.AntiBotClearance
import com.ineedmypills.zenith.domain.repository.AntiBotChallengeCoordinator
import com.ineedmypills.zenith.domain.repository.ProviderSettingsRepository
import com.ineedmypills.zenith.provider.model.ProviderId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import me.tatarka.inject.annotations.Inject

@AppScope
@Inject
public class DefaultAntiBotChallengeCoordinator(
    private val settingsRepository: ProviderSettingsRepository,
    private val timeoutMillis: Long = DEFAULT_CHALLENGE_TIMEOUT_MS,
) : AntiBotChallengeCoordinator {
    private val json = Json { ignoreUnknownKeys = true }
    private val promptMutex = Mutex()
    private val _activeChallenge = MutableStateFlow<AntiBotChallengeRequest?>(null)
    override val activeChallenge: StateFlow<AntiBotChallengeRequest?> = _activeChallenge.asStateFlow()
    private var pendingDeferred: CompletableDeferred<AntiBotClearance?>? = null

    override fun getClearance(
        providerId: ProviderId,
        host: String,
    ): AntiBotClearance? {
        val raw = settingsRepository.getSetting(providerId, storageKey(host)) ?: return null
        return runCatching { json.decodeFromString(AntiBotClearance.serializer(), raw) }.getOrNull()
    }

    override fun saveClearance(
        providerId: ProviderId,
        clearance: AntiBotClearance,
    ) {
        val normalized = clearance.copy(host = normalizeHost(clearance.host))
        val encoded = json.encodeToString(AntiBotClearance.serializer(), normalized)
        settingsRepository.setSetting(providerId, storageKey(normalized.host), encoded)
    }

    override fun clearClearance(
        providerId: ProviderId,
        host: String,
    ) {
        settingsRepository.setSetting(providerId, storageKey(host), null)
    }

    override suspend fun requestUserVerification(
        request: AntiBotChallengeRequest,
    ): AntiBotClearance? =
        promptMutex.withLock {
            val providerId = ProviderId(request.providerId)
            val normalizedHost = normalizeHost(request.host)
            getClearance(providerId, normalizedHost)?.let { return@withLock it }

            val deferred = CompletableDeferred<AntiBotClearance?>()
            pendingDeferred = deferred
            _activeChallenge.value = request.copy(host = normalizedHost)
            try {
                withTimeoutOrNull(timeoutMillis) { deferred.await() }
            } finally {
                if (pendingDeferred === deferred) {
                    pendingDeferred = null
                }
                _activeChallenge.value = null
            }
        }

    override fun completeChallenge(clearance: AntiBotClearance) {
        val request = _activeChallenge.value ?: return
        val normalized = clearance.copy(host = normalizeHost(request.host))
        saveClearance(ProviderId(request.providerId), normalized)
        pendingDeferred?.complete(normalized)
    }

    override fun cancelChallenge() {
        pendingDeferred?.complete(null)
    }

    private fun normalizeHost(host: String): String = host.trim().lowercase()

    private fun storageKey(host: String): String = "$STORAGE_KEY_PREFIX${normalizeHost(host)}"

    private companion object {
        const val STORAGE_KEY_PREFIX = "__cf_clearance__:"
        const val DEFAULT_CHALLENGE_TIMEOUT_MS = 120_000L
    }
}
