package com.ineedmypills.zenith.domain.repository

import kotlinx.coroutines.CoroutineDispatcher

/**
 * Interface representing the application's Coroutine dispatchers.
 */
public interface AppDispatchers {
    /** Dispatcher for main thread operations. */
    public val main: CoroutineDispatcher

    /** Dispatcher for I/O operations. */
    public val io: CoroutineDispatcher

    /** Dispatcher for CPU-intensive operations. */
    public val default: CoroutineDispatcher

    /** Unconfined dispatcher. */
    public val unconfined: CoroutineDispatcher
}
