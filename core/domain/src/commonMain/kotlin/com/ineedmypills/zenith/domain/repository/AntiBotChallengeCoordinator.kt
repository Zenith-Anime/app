package com.ineedmypills.zenith.domain.repository

import com.ineedmypills.zenith.domain.model.AntiBotChallengeRequest
import com.ineedmypills.zenith.domain.model.AntiBotClearance
import com.ineedmypills.zenith.provider.model.ProviderId
import kotlinx.coroutines.flow.StateFlow

public interface AntiBotChallengeCoordinator {
    public val activeChallenge: StateFlow<AntiBotChallengeRequest?>

    public fun getClearance(
        providerId: ProviderId,
        host: String,
    ): AntiBotClearance?

    public fun saveClearance(
        providerId: ProviderId,
        clearance: AntiBotClearance,
    )

    public fun clearClearance(
        providerId: ProviderId,
        host: String,
    )

    public suspend fun requestUserVerification(
        request: AntiBotChallengeRequest,
    ): AntiBotClearance?

    public fun completeChallenge(clearance: AntiBotClearance)

    public fun cancelChallenge()
}
