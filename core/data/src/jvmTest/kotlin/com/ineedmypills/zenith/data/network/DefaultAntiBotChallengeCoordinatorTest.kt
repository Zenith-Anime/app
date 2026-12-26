package com.ineedmypills.zenith.data.network

import com.ineedmypills.zenith.domain.model.AntiBotChallengeRequest
import com.ineedmypills.zenith.domain.model.AntiBotClearance
import com.ineedmypills.zenith.domain.repository.ProviderSettingsRepository
import com.ineedmypills.zenith.provider.model.ProviderId
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class DefaultAntiBotChallengeCoordinatorTest {
    private class MapSettingsRepository : ProviderSettingsRepository {
        private val store = mutableMapOf<Pair<String, String>, String>()

        override fun getSetting(
            providerId: ProviderId,
            key: String,
            defaultValue: String?,
        ): String? = store[providerId.value to key] ?: defaultValue

        override fun setSetting(
            providerId: ProviderId,
            key: String,
            value: String?,
        ) {
            if (value == null) store.remove(providerId.value to key) else store[providerId.value to key] = value
        }

        override fun observeSetting(
            providerId: ProviderId,
            key: String,
            defaultValue: String?,
        ): Flow<String?> = flowOf(getSetting(providerId, key, defaultValue))
    }

    @Test
    fun saveGetAndClearClearance_normalizesHostCaseInsensitively() {
        val coordinator = DefaultAntiBotChallengeCoordinator(MapSettingsRepository())
        val id = ProviderId("hdrezka")
        val clearance = AntiBotClearance("HDREZKA.AG", "cf_clearance=abc", "UA/1.0")

        coordinator.saveClearance(id, clearance)
        val loaded = coordinator.getClearance(id, "hdrezka.ag")
        assertNotNull(loaded)
        assertEquals("hdrezka.ag", loaded.host)
        assertEquals("cf_clearance=abc", loaded.cookies)
        assertEquals("UA/1.0", loaded.userAgent)

        coordinator.clearClearance(id, "  HDREZKA.AG  ")
        assertNull(coordinator.getClearance(id, "hdrezka.ag"))
    }

    @Test
    fun requestUserVerification_persistsOnCompleteAndClearsActiveChallenge() =
        runTest {
            val coordinator = DefaultAntiBotChallengeCoordinator(MapSettingsRepository())
            val req = AntiBotChallengeRequest("animego", "animego.org", "https://animego.org/")

            val deferred = async { coordinator.requestUserVerification(req) }
            testScheduler.runCurrent()

            assertEquals(req, coordinator.activeChallenge.value)
            coordinator.completeChallenge(AntiBotClearance("animego.org", "cf_clearance=xyz", "Mozilla/5.0"))

            val result = deferred.await()
            assertNotNull(result)
            assertEquals("cf_clearance=xyz", result.cookies)
            assertNull(coordinator.activeChallenge.value)
            assertEquals(result, coordinator.getClearance(ProviderId("animego"), "animego.org"))
        }

    @Test
    fun requestUserVerification_returnsNullWhenCancelled() =
        runTest {
            val coordinator = DefaultAntiBotChallengeCoordinator(MapSettingsRepository())
            val req = AntiBotChallengeRequest("animego", "animego.org", "https://animego.org/")

            val deferred = async { coordinator.requestUserVerification(req) }
            testScheduler.runCurrent()

            coordinator.cancelChallenge()
            assertNull(deferred.await())
            assertNull(coordinator.activeChallenge.value)
        }
}
