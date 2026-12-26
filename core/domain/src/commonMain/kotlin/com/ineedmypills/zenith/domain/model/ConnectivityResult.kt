package com.ineedmypills.zenith.domain.model

/** Represents the outcome of a network/connectivity check. Lives in domain so both
 * [core:data] (NetworkDiagnosticsManager) and [core:ui] (ZenithStatusBadge) can reference it
 * without creating a circular module dependency. */
public sealed class ConnectivityResult {
    public data object Idle : ConnectivityResult()

    public data object Loading : ConnectivityResult()

    public data class Success(val pingMs: Long,) : ConnectivityResult()

    public data class Error(val message: String? = null,) : ConnectivityResult()
}
