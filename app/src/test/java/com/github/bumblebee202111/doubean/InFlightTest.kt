package com.github.bumblebee202111.doubean

import com.github.bumblebee202111.doubean.data.CatalogHttp
import com.github.bumblebee202111.doubean.data.InFlight
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class InFlightTest {
    @Test(timeout = 8000) fun readersShareOnlyWhileOverlapping() = runBlocking {
        val pool = InFlight<Pair<String,String>,String>()
        val key = "url" to "A"
        val start = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<String>()
        val first = async(start = CoroutineStart.UNDISPATCHED) {
            pool.read(key) { start.complete(Unit); gate.await() }
        }
        start.await()
        val second = async(start = CoroutineStart.UNDISPATCHED) {
            pool.read(key) { error("second upstream request") }
        }
        first.cancelAndJoin()
        assertEquals("other",pool.read("url" to "B") { "other" })
        gate.complete("first")
        assertEquals("first",second.await())
        assertEquals("fresh",pool.read(key) { "fresh" })
    }

    @Test(timeout = 8000) fun lastReaderStopsWorkAndFailureIsNotRetained() = runBlocking {
        val pool = InFlight<Int,Int>()
        val start = CompletableDeferred<Unit>()
        val stopped = CompletableDeferred<Unit>()
        val reader = launch(start = CoroutineStart.UNDISPATCHED) {
            pool.read(1) {
                start.complete(Unit)
                try { awaitCancellation() } finally { stopped.complete(Unit) }
            }
        }
        start.await()
        reader.cancelAndJoin()
        stopped.await()
        for (status in listOf(403,429)) {
            val error = runCatching { pool.read(1) { throw CatalogHttp(status) } }.exceptionOrNull()
            assertEquals(status,(error as CatalogHttp).status)
        }
        assertEquals(42,pool.read(1) { 42 })
    }
}
