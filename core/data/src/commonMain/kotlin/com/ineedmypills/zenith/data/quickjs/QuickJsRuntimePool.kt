package com.ineedmypills.zenith.data.quickjs

import arrow.core.Either
import arrow.core.left
import arrow.core.right
import com.dokar.quickjs.QuickJsException
import com.dokar.quickjs.QuickJsInterruptedException
import com.ineedmypills.zenith.domain.model.DomainError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.isActive
import kotlinx.serialization.SerializationException
import okio.IOException
import kotlin.coroutines.coroutineContext
import kotlin.time.Clock

/**
 * Manages an in-process pool of isolated [com.dokar.quickjs.QuickJs] runtimes.
 *
 * Each runtime enforces:
 * - Strict thread confinement: dedicated single-threaded dispatcher (`limitedParallelism(1)`).
 * - Dedicated heap ceiling: capped at 64 MiB by default (`JS_SetMemoryLimit`).
 * - Execution deadline preemption: `JS_SetInterruptHandler` aborts runaway loops or ReDoS.
 * - Automatic disposal: idle runtimes are closed and garbage-collected after 30 seconds of inactivity.
 */
public interface QuickJsRuntimePool : AutoCloseable {
    public val config: QuickJsPoolConfig
    public val activeRuntimeCount: Int
    public val idleRuntimeCount: Int
    public val totalRuntimeCount: Int

    /**
     * Acquires a lease on an isolated runtime for [key].
     * Creates a new isolated runtime if none currently exists.
     */
    public suspend fun acquire(key: String): QuickJsRuntimeLease

    /**
     * Evicts and terminates the runtime for [key], freeing its native resources immediately.
     */
    public suspend fun evict(key: String)

    /**
     * Scans for and disposes runtimes that have been idle longer than [QuickJsPoolConfig.idleTimeoutMillis].
     * @param nowMillis Epoch milliseconds against which idle durations are evaluated.
     * @return Number of runtimes disposed during this sweep.
     */
    public suspend fun reapIdle(nowMillis: Long = Clock.System.now().toEpochMilliseconds()): Int

    override fun close()
}

/**
 * Borrows an isolated runtime for [key], invokes [block], and reliably releases the lease in `finally`.
 */
public suspend inline fun <T> QuickJsRuntimePool.withRuntime(
    key: String,
    crossinline block: suspend (QuickJsRuntimeLease) -> T,
): T {
    val lease = acquire(key)
    return try {
        block(lease)
    } finally {
        lease.release()
    }
}

/**
 * Executes [block] on an isolated runtime for [key], mapping any runtime error into a typed [DomainError].
 */
@Suppress("SuspendFunSwallowedCancellation") // human-approved-suppress: distinguishes coroutine cancellation from QuickJS timeout
public suspend inline fun <T> QuickJsRuntimePool.execute(
    key: String,
    timeoutMillis: Long? = null,
    crossinline block: suspend (QuickJsRuntimeLease) -> T,
): Either<DomainError, T> =
    try {
        withRuntime(key) { lease ->
            runWithOptionalTimeout(lease, timeoutMillis, block).right()
        }
    } catch (e: CancellationException) {
        if (!coroutineContext.isActive) throw e
        DomainError.Unknown("QuickJS runtime for '$key' was interrupted or closed: ${e.message.orEmpty()}", cause = e).left()
    } catch (e: QuickJsInterruptedException) {
        DomainError.ProviderExecutionTimeout(key, timeoutMillis ?: config.defaultTimeoutMillis, cause = e).left()
    } catch (e: QuickJsException) {
        mapQuickJsFailure(key, timeoutMillis, e).left()
    } catch (e: IllegalStateException) {
        DomainError.Unknown("QuickJS unexpected error in '$key': ${e.message.orEmpty()}", cause = e).left()
    } catch (e: SerializationException) {
        DomainError.Unknown("QuickJS unexpected error in '$key': ${e.message.orEmpty()}", cause = e).left()
    } catch (e: IllegalArgumentException) {
        DomainError.Unknown("QuickJS unexpected error in '$key': ${e.message.orEmpty()}", cause = e).left()
    } catch (e: IOException) {
        DomainError.Unknown("QuickJS unexpected error in '$key': ${e.message.orEmpty()}", cause = e).left()
    }

@PublishedApi
internal suspend inline fun <T> runWithOptionalTimeout(
    lease: QuickJsRuntimeLease,
    timeoutMillis: Long?,
    crossinline block: suspend (QuickJsRuntimeLease) -> T,
): T {
    if (timeoutMillis == null) return block(lease)
    val previousTimeout = lease.quickJs.evaluationTimeoutMillis
    lease.quickJs.evaluationTimeoutMillis = timeoutMillis
    return try {
        block(lease)
    } finally {
        lease.quickJs.evaluationTimeoutMillis = previousTimeout
    }
}

@PublishedApi
internal suspend fun QuickJsRuntimePool.mapQuickJsFailure(
    key: String,
    timeoutMillis: Long?,
    error: QuickJsException,
): DomainError =
    when {
        error.message?.contains("out of memory", ignoreCase = true) == true -> {
            evict(key)
            DomainError.ProviderOutOfMemory(key, config.memoryLimitBytes, cause = error)
        }

        error.message?.contains("interrupted", ignoreCase = true) == true ->
            DomainError.ProviderExecutionTimeout(key, timeoutMillis ?: config.defaultTimeoutMillis, cause = error)

        else -> DomainError.Parsing("QuickJS evaluation error in '$key': ${error.message.orEmpty()}", cause = error)
    }
