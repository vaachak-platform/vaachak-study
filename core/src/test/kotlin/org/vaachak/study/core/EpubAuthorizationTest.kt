package org.vaachak.study.core

import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EpubAuthorizationTest {
    @Test fun revocationIsIndependentAndSticky() = runBlocking {
        val source = MutableStateFlow(true)
        val guard = EpubAuthorization(source)
        try {
            assertTrue(guard.authorized.first())
            source.value = false
            awaitRevocation(guard)
            source.value = true
            assertFalse(guard.authorized.first())
        } finally { guard.close() }
        guard.close()
        assertFalse(guard.valid.get())
    }

    @Test fun failedAndCompletedAuthorizationRevoke() = runBlocking {
        val failed = EpubAuthorization(flow { throw IOException("synthetic failure") })
        try {
            awaitRevocation(failed)
            assertFalse(failed.authorized.first())
        } finally { failed.close() }
        val completed = EpubAuthorization(flowOf(true))
        try {
            awaitRevocation(completed)
            assertFalse(completed.valid.get())
        } finally { completed.close() }
    }

    private suspend fun awaitRevocation(guard: EpubAuthorization) = withTimeout(REVOKE_TIMEOUT_MS) {
        while (guard.valid.get()) delay(POLL_MS)
    }

    private companion object {
        const val REVOKE_TIMEOUT_MS = 5_000L
        const val POLL_MS = 10L
    }
}
