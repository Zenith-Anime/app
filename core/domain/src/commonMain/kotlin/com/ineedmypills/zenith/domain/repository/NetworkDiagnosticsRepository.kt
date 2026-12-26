package com.ineedmypills.zenith.domain.repository

import com.ineedmypills.zenith.domain.model.ConnectivityResult
import kotlinx.coroutines.flow.StateFlow

public interface NetworkDiagnosticsRepository {
    public val providerStatuses: StateFlow<Map<String, ConnectivityResult>>

    public suspend fun checkProviderStatus(
        providerId: String,
        url: String,
    )

    public fun resetStatuses()
}
