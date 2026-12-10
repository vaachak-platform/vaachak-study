package org.vaachak.study.core.vault

import java.security.GeneralSecurityException
import java.util.UUID
import javax.crypto.SecretKey

internal interface VaultKeyAccess {
    /** Null means the alias is absent, never a provider failure. */
    fun find(profile: UUID, epoch: Int): SecretKey?
    fun createNew(profile: UUID, epoch: Int): SecretKey
}

internal class VaultRegistration(val epoch: Int, val proof: ByteArray)

/** Implementations must serialize this entire operation in one database write transaction. */
internal interface VaultRegistryTransaction {
    fun registration(profile: UUID): VaultRegistration?
    fun hasRecords(profile: UUID): Boolean
    /** Insert only; duplicate registrations must abort, never replace. */
    fun insert(profile: UUID, registration: VaultRegistration)
}

internal enum class VaultKeyProblem { MISSING_REGISTRY, MISSING_KEY, UNSUPPORTED_EPOCH, INVALID_PROOF }

internal class VaultRegistryException(val problem: VaultKeyProblem) :
    GeneralSecurityException("Vault key unavailable: ${problem.name}")

/** No key creation on reads; initialization is allowed only by a session-authorized write. */
internal class VaultKeyRegistry(private val keys: VaultKeyAccess) {
    private companion object {
        const val INITIAL_EPOCH = 1
        // Reserved identity: no ordinary record may use this ID. Separate proof payload.
        val proofRecord = UUID(0, 0)
        val proofPayload = "org.vaachak.study.vault.registry.v1".toByteArray(Charsets.US_ASCII)
    }

    fun open(transaction: VaultRegistryTransaction, profile: UUID): SecretKey? {
        val registration = transaction.registration(profile)
        if (registration != null) return registeredKey(profile, registration)
        if (transaction.hasRecords(profile)) throw VaultRegistryException(VaultKeyProblem.MISSING_REGISTRY)
        return null
    }

    /** Call only within the serialized write transaction; nothing is persisted before proof verification. */
    fun initialize(transaction: VaultRegistryTransaction, profile: UUID): SecretKey {
        open(transaction, profile)?.let { return it }
        // If a prior transaction rolled back after generation, adopt that existing orphan key.
        // open() already proved that neither a registry nor ciphertext exists.
        val key = keys.find(profile, INITIAL_EPOCH) ?: keys.createNew(profile, INITIAL_EPOCH)
        val identity = proofIdentity(profile)
        val registration = VaultRegistration(INITIAL_EPOCH, VaultCipher.encrypt(key, identity, proofPayload))
        verifyProof(key, profile, registration)
        transaction.insert(profile, registration)
        return key
    }

    private fun registeredKey(profile: UUID, registration: VaultRegistration): SecretKey {
        if (registration.epoch != INITIAL_EPOCH) throw VaultRegistryException(VaultKeyProblem.UNSUPPORTED_EPOCH)
        val key = keys.find(profile, registration.epoch) ?: throw VaultRegistryException(VaultKeyProblem.MISSING_KEY)
        verifyProof(key, profile, registration)
        return key
    }

    private fun proofIdentity(profile: UUID) = VaultIdentity(
        profile, proofRecord, VaultKind.NOTEBOOK, INITIAL_EPOCH, 1,
    )

    private fun verifyProof(key: SecretKey, profile: UUID, registration: VaultRegistration) {
        val plaintext = decryptProof(key, profile, registration)
        try {
            if (!plaintext.contentEquals(proofPayload)) throw VaultRegistryException(VaultKeyProblem.INVALID_PROOF)
        } finally {
            plaintext.fill(0)
        }
    }

    private fun decryptProof(key: SecretKey, profile: UUID, registration: VaultRegistration): ByteArray =
        try {
            VaultCipher.decrypt(key, proofIdentity(profile), registration.proof)
        } catch (_: IllegalArgumentException) {
            throw VaultRegistryException(VaultKeyProblem.INVALID_PROOF)
        } catch (_: javax.crypto.AEADBadTagException) {
            throw VaultRegistryException(VaultKeyProblem.INVALID_PROOF)
        }
}
