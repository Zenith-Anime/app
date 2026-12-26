package com.ineedmypills.zenith.data.quickjs

import co.touchlab.kermit.Logger
import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.QuickJsException
import com.ineedmypills.zenith.domain.repository.AppDispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject
import kotlin.concurrent.Volatile
import kotlin.time.Clock

@Inject
public class DefaultQuickJsRuntimePool(
    private val appDispatchers: AppDispatchers,
    override val config: QuickJsPoolConfig = QuickJsPoolConfig(),
    coroutineScope: CoroutineScope? = null,
    private val timeProvider: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) : QuickJsRuntimePool {
    private val logger = Logger.withTag("QuickJsRuntimePool")
    private val mutex = Mutex()
    private val instances = mutableMapOf<String, ManagedInstance>()

    @Volatile
    private var isPoolClosed = false

    private val poolScope = coroutineScope ?: CoroutineScope(SupervisorJob() + appDispatchers.default)

    private val reapJob = if (config.reapIntervalMillis > 0L) {
        poolScope.launch {
            while (isActive) {
                delay(config.reapIntervalMillis)
                try {
                    reapIdle(timeProvider())
                } catch (e: CancellationException) {
                    throw e
                } catch (e: IllegalStateException) {
                    logger.w(e) { "Error during periodic idle QuickJS runtime reap" }
                } catch (e: QuickJsException) {
                    logger.w(e) { "Error during periodic idle QuickJS runtime reap" }
                }
            }
        }
    } else {
        null
    }

    override val activeRuntimeCount: Int
        get() = instances.values.count { (it.leaseMutex.isLocked || it.waiters > 0) && !it.isDisposed }

    override val idleRuntimeCount: Int
        get() = instances.values.count { !it.leaseMutex.isLocked && it.waiters == 0 && !it.isDisposed }

    override val totalRuntimeCount: Int
        get() = instances.values.count { !it.isDisposed }

    override suspend fun acquire(key: String): QuickJsRuntimeLease {
        while (true) {
            val instance = mutex.withLock { getOrCreateInstance(key) }
            instance.leaseMutex.lock()
            val valid =
                mutex.withLock {
                    instance.waiters = (instance.waiters - 1).coerceAtLeast(0)
                    val isUsable = !isPoolClosed && !instance.isDisposed && !instance.quickJs.isClosed
                    if (isUsable) instance.lastUsedEpochMillis = timeProvider()
                    isUsable
                }
            if (valid) return LeaseImpl(instance)
            instance.leaseMutex.unlock()
            check(!isPoolClosed) { "QuickJsRuntimePool is closed" }
        }
    }

    private suspend fun getOrCreateInstance(key: String): ManagedInstance {
        check(!isPoolClosed) { "QuickJsRuntimePool is closed" }
        val existing = instances[key]
        if (existing != null && !existing.isDisposed && !existing.quickJs.isClosed) {
            existing.waiters++
            return existing
        }
        val isolatedDispatcher = appDispatchers.default.limitedParallelism(1)
        val quickJs =
            withContext(isolatedDispatcher) {
                QuickJs.create(isolatedDispatcher).apply {
                    memoryLimit = config.memoryLimitBytes
                    evaluationTimeoutMillis = config.defaultTimeoutMillis
                }
            }
        val created =
            ManagedInstance(
                key = key,
                dispatcher = isolatedDispatcher,
                quickJs = quickJs,
                waiters = 1,
                lastUsedEpochMillis = timeProvider(),
            )
        instances[key] = created
        return created
    }

    override suspend fun evict(key: String) {
        val instance = mutex.withLock {
            instances.remove(key)
        }
        instance?.close()
    }

    override suspend fun reapIdle(nowMillis: Long): Int {
        val toClose = mutableListOf<ManagedInstance>()
        mutex.withLock {
            if (isPoolClosed) return 0
            val iterator = instances.entries.iterator()
            while (iterator.hasNext()) {
                val entry = iterator.next()
                val instance = entry.value
                val isIdle = !instance.leaseMutex.isLocked && instance.waiters == 0
                val idleDuration = nowMillis - instance.lastUsedEpochMillis
                if (isIdle && idleDuration >= config.idleTimeoutMillis) {
                    iterator.remove()
                    toClose.add(instance)
                }
            }
        }
        for (instance in toClose) {
            logger.d { "Reaped idle QuickJS runtime for '${instance.key}'" }
            instance.close()
        }
        return toClose.size
    }

    override fun close() {
        isPoolClosed = true
        reapJob?.cancel()
        val toClose = mutableListOf<ManagedInstance>()
        if (mutex.tryLock()) {
            try {
                toClose.addAll(instances.values)
                instances.clear()
            } finally {
                mutex.unlock()
            }
            for (instance in toClose) {
                instance.close()
            }
        } else {
            poolScope.launch {
                mutex.withLock {
                    toClose.addAll(instances.values)
                    instances.clear()
                }
                for (instance in toClose) {
                    instance.close()
                }
            }
        }
    }

    private inner class LeaseImpl(private val instance: ManagedInstance,) : QuickJsRuntimeLease {
        private var released = false

        override val key: String get() = instance.key
        override val quickJs: QuickJs get() = instance.quickJs
        override val dispatcher: CoroutineDispatcher get() = instance.dispatcher
        override val isClosed: Boolean get() = released || instance.isDisposed || instance.quickJs.isClosed

        override suspend fun <T> runConfined(block: suspend (QuickJs) -> T): T {
            check(!isClosed) { "QuickJS lease for '$key' is closed" }
            return withContext(dispatcher) {
                block(quickJs)
            }
        }

        override suspend fun release() {
            doRelease()
        }

        override fun close() {
            doRelease()
        }

        private fun doRelease() {
            if (released) return
            released = true
            instance.lastUsedEpochMillis = timeProvider()
            if (instance.leaseMutex.isLocked) {
                instance.leaseMutex.unlock()
            }
        }
    }

    internal class ManagedInstance(
        val key: String,
        val dispatcher: CoroutineDispatcher,
        val quickJs: QuickJs,
        val leaseMutex: Mutex = Mutex(),
        var waiters: Int = 0,
        var lastUsedEpochMillis: Long,
        var isDisposed: Boolean = false,
    ) {
        fun close() {
            if (isDisposed) return
            isDisposed = true
            runCatching { quickJs.close() }.onFailure { e ->
                Logger.withTag("QuickJsRuntimePool").w(e) { "Failed to close QuickJS runtime for '$key'" }
            }
        }
    }
}
