package org.vaachak.study.core.vault

import java.security.GeneralSecurityException
import java.util.UUID
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

class VaultKeyRegistryTest {
    private val profile = UUID.randomUUID()
    private val keys = TestKeys()
    private val transaction = TestRegistry()
    private val registry = VaultKeyRegistry(keys)

    @Test
    fun readDoesNotInitialize() {
        assertNull(registry.open(transaction, profile))
        assertEquals(0, keys.created)
        assertEquals(0, transaction.rows.size)
    }

    @Test
    fun initializesAndReopensSameKey() {
        val key = registry.initialize(transaction, profile)
        assertSame(key, registry.open(transaction, profile))
        assertSame(key, registry.initialize(transaction, profile))
        assertEquals(1, keys.created)
        assertEquals(1, transaction.rows.size)
    }

    @Test
    fun interruptedPublicationAdoptsOrphan() {
        transaction.failInsert = true
        assertThrows(IllegalStateException::class.java) { registry.initialize(transaction, profile) }
        val key = keys.find(profile, 1)
        assertNull(registry.open(transaction, profile))
        transaction.failInsert = false
        assertSame(key, registry.initialize(transaction, profile))
        assertEquals(1, keys.created)
    }

    @Test
    fun missingRegistryWithRecordsNeverCreates() {
        transaction.records = true
        assertProblem(VaultKeyProblem.MISSING_REGISTRY) { registry.open(transaction, profile) }
        assertProblem(VaultKeyProblem.MISSING_REGISTRY) { registry.initialize(transaction, profile) }
        assertEquals(0, keys.created)
    }

    @Test
    fun registeredMissingKeyNeverCreatesEvenWithoutRecords() {
        registry.initialize(transaction, profile)
        keys.values.clear()
        val previous = transaction.rows[profile]
        assertProblem(VaultKeyProblem.MISSING_KEY) { registry.open(transaction, profile) }
        assertProblem(VaultKeyProblem.MISSING_KEY) { registry.initialize(transaction, profile) }
        assertSame(previous, transaction.rows[profile])
        assertEquals(1, keys.created)
    }

    @Test
    fun replacementKeyAndCorruptProofFailClosed() {
        registry.initialize(transaction, profile)
        val original = keys.values.getValue(profile)
        keys.values[profile] = SecretKeySpec(ByteArray(32), "AES")
        assertProblem(VaultKeyProblem.INVALID_PROOF) { registry.initialize(transaction, profile) }
        keys.values[profile] = original
        transaction.rows.getValue(profile).proof[0] = 0
        assertProblem(VaultKeyProblem.INVALID_PROOF) { registry.open(transaction, profile) }
        assertEquals(1, keys.created)
    }

    @Test
    fun proofCannotBeMovedBetweenProfiles() {
        registry.initialize(transaction, profile)
        val other = UUID.randomUUID()
        keys.values[other] = keys.values.getValue(profile)
        transaction.rows[other] = transaction.rows.getValue(profile)
        assertProblem(VaultKeyProblem.INVALID_PROOF) { registry.open(transaction, other) }
    }

    @Test
    fun unsupportedEpochNeverCreates() {
        registry.initialize(transaction, profile)
        transaction.rows[profile] = VaultRegistration(2, transaction.rows.getValue(profile).proof)
        assertProblem(VaultKeyProblem.UNSUPPORTED_EPOCH) { registry.initialize(transaction, profile) }
        assertEquals(1, keys.created)
    }

    @Test
    fun providerErrorIsNotAnAbsentAlias() {
        keys.failFind = true
        assertThrows(GeneralSecurityException::class.java) { registry.initialize(transaction, profile) }
        assertEquals(0, keys.created)
        assertEquals(0, transaction.rows.size)
    }

    private fun assertProblem(problem: VaultKeyProblem, block: () -> Unit) {
        val error = assertThrows(VaultRegistryException::class.java) { block() }
        assertEquals(problem, error.problem)
    }

    private class TestKeys : VaultKeyAccess {
        val values = mutableMapOf<UUID, SecretKey>()
        var created = 0
        var failFind = false

        override fun find(profile: UUID, epoch: Int): SecretKey? {
            check(epoch == 1)
            if (failFind) throw GeneralSecurityException("Synthetic provider failure")
            return values[profile]
        }

        override fun createNew(profile: UUID, epoch: Int): SecretKey {
            check(epoch == 1 && !values.containsKey(profile))
            created++
            return SecretKeySpec(ByteArray(32) { created.toByte() }, "AES").also { values[profile] = it }
        }
    }

    private class TestRegistry : VaultRegistryTransaction {
        val rows = mutableMapOf<UUID, VaultRegistration>()
        var records = false
        var failInsert = false

        override fun registration(profile: UUID) = rows[profile]
        override fun hasRecords(profile: UUID) = records
        override fun insert(profile: UUID, registration: VaultRegistration) {
            check(!failInsert && !rows.containsKey(profile))
            rows[profile] = registration
        }
    }
}
