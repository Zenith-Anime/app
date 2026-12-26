package com.ineedmypills.zenith.provider.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.coroutines.cancellation.CancellationException

@Serializable
public sealed interface ProviderTestResult {
    @Serializable
    @SerialName("Success")
    public data class Success(val message: String, val latencyMs: Long = 0L,) : ProviderTestResult

    @Serializable
    @SerialName("Failure")
    public data class Failure(val error: String, val message: String? = null,) : ProviderTestResult
}

public suspend inline fun measureTest(
    crossinline block: suspend () -> String,
): ProviderTestResult {
    val mark = kotlin.time.TimeSource.Monotonic
        .markNow()
    return try {
        val message = block()
        ProviderTestResult.Success(message, mark.elapsedNow().inWholeMilliseconds)
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (rpcException: Throwable) {
        ProviderTestResult.Failure(rpcException.message ?: "Test failed", rpcException.stackTraceToString())
    }
}
