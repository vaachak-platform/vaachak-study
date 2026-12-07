package org.vaachak.study.core

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class PdfProbeGateTest {
    @Test fun healthyRequestsAreSerialized() = runBlocking {
        val gate = PdfProbeGate(2_000)
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val first = async { gate.execute { started.complete(Unit); release.await(); 1 } }
        started.await()
        val second = async { gate.execute { 2 } }
        delay(10)
        assertFalse(second.isCompleted)
        release.complete(Unit)
        assertEquals(1, first.await())
        assertEquals(2, second.await())
    }

    @Test fun timeoutQuarantinesWithoutRetry() {
        val gate = PdfProbeGate(20)
        assertThrows(ImportFailure::class.java) {
            runBlocking { gate.execute<Int> { awaitCancellation() } }
        }
        assertThrows(ImportFailure::class.java) {
            runBlocking { gate.execute<Int> { error("Quarantined exchange must not run") } }
        }
    }

    @Test fun transportFailureQuarantinesWithoutRetry() {
        val gate = PdfProbeGate(2_000)
        assertThrows(ImportFailure::class.java) {
            runBlocking { gate.execute<Int> { throw ImportFailure("Simulated disconnect") } }
        }
        assertThrows(ImportFailure::class.java) {
            runBlocking { gate.execute<Int> { error("Quarantined exchange must not run") } }
        }
    }

    @Test fun cancellationQuarantinesWithoutRetry() = runBlocking {
        val gate = PdfProbeGate(2_000)
        val started = CompletableDeferred<Unit>()
        val job = launch { gate.execute<Int> { started.complete(Unit); awaitCancellation() } }
        started.await()
        job.cancelAndJoin()
        assertThrows(ImportFailure::class.java) {
            runBlocking { gate.execute<Int> { error("Quarantined exchange must not run") } }
        }
        Unit
    }

    @Test fun ordinaryInvalidReplyDoesNotQuarantine() = runBlocking {
        val gate = PdfProbeGate(2_000)
        val reply = gate.execute { PdfProbeReply(PdfProbeProtocol.INVALID, 0, 2, 3, false, false) }
        reply.requireIsolation(1, 1)
        assertThrows(ImportFailure::class.java) { reply.requireValidPdf() }
        assertEquals(1, gate.execute { 1 })
    }
}
