package org.vaachak.study.core.vault

import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class VaultPageTest {
    @Test fun boundedLookaheadAndCursor() {
        val request = VaultPageRequest(limit = 2)
        val page = request.page(listOf(record(1), record(2), record(3)))
        assertEquals(listOf(id(1), id(2)), page.records.map { it.identity.record })
        assertEquals(id(2), page.nextAfter)
        assertEquals(3, request.fetchLimit)
        assertEquals("", request.afterKey)
        val tail = VaultPageRequest(page.nextAfter, 2).page(listOf(record(3)))
        assertEquals(listOf(id(3)), tail.records.map { it.identity.record })
        assertNull(tail.nextAfter)
    }

    @Test fun emptyAndExactLimitHaveNoContinuation() {
        val request = VaultPageRequest(limit = 1)
        assertNull(request.page(emptyList()).nextAfter)
        assertNull(request.page(listOf(record(1))).nextAfter)
    }

    @Test fun invalidBoundsAndOrderingAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { VaultPageRequest(limit = 0) }
        assertThrows(IllegalArgumentException::class.java) { VaultPageRequest(limit = 21) }
        assertThrows(IllegalArgumentException::class.java) { VaultPageRequest(UUID(0, 0)) }
        val request = VaultPageRequest(id(1), 1)
        assertThrows(IllegalArgumentException::class.java) { request.page(listOf(record(1))) }
        assertThrows(IllegalArgumentException::class.java) { request.page(listOf(record(3), record(2))) }
        assertThrows(IllegalArgumentException::class.java) { request.page(listOf(record(2), record(2))) }
        assertThrows(IllegalArgumentException::class.java) { request.page(listOf(record(2), record(3), record(4))) }
    }

    @Test fun cursorUsesCanonicalStringOrderNotSignedUuidOrder() {
        val low = UUID(0, 1)
        val high = UUID(Long.MIN_VALUE, 1)
        val records = listOf(low, high).map {
            VaultRecord(VaultIdentity(id(99), it, VaultKind.NOTEBOOK, 1, 1), VaultPayload("Synthetic"))
        }
        assertEquals(low, VaultPageRequest(limit = 1).page(records).nextAfter)
        assertEquals(high.toString(), VaultPageRequest(high).afterKey)
    }

    private fun id(n: Long) = UUID(0, n)
    private fun record(n: Long) = VaultRecord(VaultIdentity(id(99), id(n), VaultKind.NOTEBOOK, 1, 1),
        VaultPayload("Synthetic"))
}
