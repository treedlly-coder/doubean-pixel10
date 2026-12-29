package com.github.bumblebee202111.doubean.data

import kotlinx.coroutines.*

/** Only for idempotent public reads. Completed results, including failures, are never cached. */
internal class InFlight<K, V> {
    private class Entry<V>(val task: Deferred<V>, var readers: Int = 0)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pending = mutableMapOf<K, Entry<V>>()

    suspend fun read(key: K, load: suspend () -> V): V {
        currentCoroutineContext().ensureActive()
        val entry = synchronized(pending) {
            val running = pending[key]?.takeUnless { it.task.isCompleted }
            // No individual screen owns a shared transfer. The last reader cancels it below.
            val shared = running ?: Entry(scope.async(start = CoroutineStart.LAZY) {
                load()
            }).also { pending[key] = it }
            shared.readers++
            shared
        }
        return try {
            entry.task.await()
        } finally {
            val last = synchronized(pending) {
                entry.readers--
                if (entry.readers == 0 && pending[key] === entry) pending.remove(key)
                entry.readers == 0
            }
            if (last) entry.task.cancel()
        }
    }
}
