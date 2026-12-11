package org.vaachak.reader.study

import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkedEntryPolicyTest {
    @Test fun firstUseAndOneShotEntry() {
        val policy = LinkedEntryPolicy()
        policy.profileChanged("first")
        policy.request("first")
        assertFalse(policy.take("first"))
        policy.acknowledge("first")
        policy.request("first")
        assertTrue(policy.take("first"))
        assertFalse(policy.take("first"))
    }

    @Test fun profileAndCancellationClearPendingEntry() {
        val policy = LinkedEntryPolicy()
        val notebook = UUID.randomUUID()
        policy.profileChanged("first")
        policy.acknowledge("first")
        policy.saved("first", notebook)
        assertEquals(notebook, policy.suggestion("first"))
        assertNull(policy.suggestion("other"))
        policy.request("first")
        policy.cancel()
        assertFalse(policy.take("first"))
        policy.request("first")
        policy.profileChanged("other")
        assertFalse(policy.take("first"))
        assertNull(policy.suggestion("first"))
        assertNull(policy.suggestion("other"))
        policy.request("other")
        assertFalse(policy.take("other"))
    }
}
