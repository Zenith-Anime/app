package com.ineedmypills.zenith.data.network

import arrow.resilience.Schedule
import kotlin.math.pow
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

internal data class BackoffPolicy(
    val maxRetries: Int,
    val baseDelay: Duration,
    val maxDelay: Duration,
    val multiplier: Double,
    val jitter: Boolean,
    val random: Random,
)

public object ProviderResilienceSchedule {
    /**
     * Creates an Arrow Resilience [Schedule] configured for exponential backoff with full jitter,
     * honoring [RateLimitExceededException.retryAfterMs] headers when present.
     */
    public fun create(
        maxRetries: Int = 3,
        baseDelay: Duration = 1000.milliseconds,
        maxDelay: Duration = 10000.milliseconds,
        multiplier: Double = 2.0,
        jitter: Boolean = true,
        random: Random = Random,
    ): Schedule<Throwable, Duration> =
        scheduleStep(
            attempt = 0,
            policy = BackoffPolicy(
                maxRetries = maxRetries,
                baseDelay = baseDelay,
                maxDelay = maxDelay,
                multiplier = multiplier,
                jitter = jitter,
                random = random,
            ),
        )

    private fun scheduleStep(
        attempt: Int,
        policy: BackoffPolicy,
    ): Schedule<Throwable, Duration> =
        Schedule { error ->
            if (attempt >= policy.maxRetries) {
                Schedule.Decision.Done(Duration.ZERO)
            } else {
                val delay = calculateDelay(error = error, attempt = attempt, policy = policy)
                Schedule.Decision.Continue(
                    output = delay,
                    delay = delay,
                    step = scheduleStep(attempt = attempt + 1, policy = policy)::invoke,
                )
            }
        }

    internal fun calculateDelay(
        error: Throwable,
        attempt: Int,
        policy: BackoffPolicy,
    ): Duration {
        if (error is RateLimitExceededException && error.retryAfterMs != null && error.retryAfterMs > 0L) {
            return error.retryAfterMs.milliseconds.coerceIn(policy.baseDelay, policy.maxDelay)
        }
        val expFactor = policy.multiplier.pow(attempt.toDouble())
        val expMs = (policy.baseDelay.inWholeMilliseconds.toDouble() * expFactor).toLong()
        val boundedExp = expMs.milliseconds.coerceIn(policy.baseDelay, policy.maxDelay)
        return if (policy.jitter) {
            val minDelay = 0L
            val maxDelayMs = boundedExp.inWholeMilliseconds
            val jitteredMs = if (maxDelayMs > minDelay) {
                policy.random.nextLong(minDelay, maxDelayMs + 1)
            } else {
                maxDelayMs
            }
            jitteredMs.milliseconds.coerceIn(Duration.ZERO, policy.maxDelay)
        } else {
            boundedExp
        }
    }
}
