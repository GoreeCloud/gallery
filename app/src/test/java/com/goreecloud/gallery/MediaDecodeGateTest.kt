package com.goreecloud.gallery

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class MediaDecodeGateTest {
    @Test fun onlyTwoOperationsEnterUntilPermitReleased() = runBlocking {
        withTimeout(5000) {
            val gate = MediaDecodeGate(2)
            val first = CompletableDeferred<Unit>()
            val second = CompletableDeferred<Unit>()
            var thirdEntered = false
            val a = launch { gate.run { first.await() } }
            val b = launch { gate.run { second.await() } }
            yield()
            val c = launch { gate.run { thirdEntered = true } }
            yield()
            assertFalse(thirdEntered)
            first.complete(Unit)
            c.join()
            assertTrue(thirdEntered)
            second.complete(Unit)
            a.join()
            b.join()
        }
    }
    @Test fun canceledWaiterDoesNotRunAndPermitCanBeReused() = runBlocking {
        withTimeout(5000) {
            val gate = MediaDecodeGate(1)
            val release = CompletableDeferred<Unit>()
            val entered = CompletableDeferred<Unit>()
            val a = launch { gate.run { entered.complete(Unit); release.await() } }
            entered.await()
            var ran = false
            val canceled = launch { gate.run { ran = true } }
            yield()
            canceled.cancelAndJoin()
            release.complete(Unit)
            a.join()
            assertFalse(ran)
            assertEquals(42, gate.run { 42 })
        }
    }
}
