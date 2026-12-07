package org.vaachak.study.core

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** One probe at a time. A failed transport is quarantined for the life of this process. */
internal class PdfProbeGate(private val timeoutMillis: Long) {
    private val mutex = Mutex()
    private var quarantined = false

    suspend fun <T : Any> execute(exchange: suspend () -> T): T = mutex.withLock {
        ensureImport(!quarantined, "PDF service unavailable. Restart Study before trying again.")
        var completed = false
        try {
            val reply = withTimeoutOrNull(timeoutMillis) { exchange() }
                ?: throw ImportFailure("PDF validation timed out. Restart Study before trying again.")
            completed = true
            reply
        } finally {
            // Cancellation, disconnection and timeouts are not evidence of native interruption.
            if (!completed) quarantined = true
        }
    }
}
