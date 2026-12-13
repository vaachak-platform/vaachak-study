package org.vaachak.study.core.vault

import java.nio.ByteBuffer
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

// Wire codes are immutable; keep these values stable across versions.
private const val WIRE_NOTEBOOK: Byte = 1
private const val WIRE_NOTE: Byte = 2
private const val WIRE_HIGHLIGHT: Byte = 3
private const val WIRE_UNDERLINE: Byte = 4
private const val WIRE_RESEARCH: Byte = 5
private const val WIRE_TECHNICAL: Byte = 6
private const val WIRE_INK: Byte = 7
private const val WIRE_LEARNING: Byte = 8

/** Wire codes are immutable; do not serialize enum ordinals. */
internal enum class VaultKind(val wire: Byte) {
    NOTEBOOK(WIRE_NOTEBOOK), NOTE(WIRE_NOTE), HIGHLIGHT(WIRE_HIGHLIGHT),
    UNDERLINE(WIRE_UNDERLINE), RESEARCH(WIRE_RESEARCH), TECHNICAL(WIRE_TECHNICAL), INK(WIRE_INK),
    LEARNING(WIRE_LEARNING),
}

/** Every cleartext routing field is authenticated. Source edition belongs in encrypted payload. */
internal data class VaultIdentity(
    val profile: UUID,
    val record: UUID,
    val kind: VaultKind,
    val epoch: Int,
    val revision: Long,
    val parent: UUID? = null,
    val source: UUID? = null,
) {
    init {
        require(epoch > 0 && revision > 0) { "Invalid vault identity" }
    }
}

/** Internal cryptographic primitive, not a session-authorized repository API. */
internal object VaultCipher {
    private const val MAGIC = 0x56535459 // VSTY
    private const val VERSION: Byte = 1
    private const val NONCE_BYTES = 12
    private const val TAG_BYTES = 16
    private const val TAG_BITS = TAG_BYTES * Byte.SIZE_BITS
    private const val MAX_PAYLOAD = 256 * 1024
    private const val HEADER_BYTES = Int.SIZE_BYTES + Byte.SIZE_BYTES + Int.SIZE_BYTES +
        Byte.SIZE_BYTES + Int.SIZE_BYTES
    private const val UUID_BYTES = 2 * Long.SIZE_BYTES
    private const val OPTIONAL_UUID_BYTES = Byte.SIZE_BYTES + UUID_BYTES
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private val domain = "org.vaachak.study.vault.record".toByteArray(Charsets.US_ASCII)

    private fun ByteBuffer.putUuid(value: UUID) {
        putLong(value.mostSignificantBits)
        putLong(value.leastSignificantBits)
    }

    private fun ByteBuffer.putOptionalUuid(value: UUID?) {
        put(if (value == null) 0.toByte() else 1.toByte())
        putLong(value?.mostSignificantBits ?: 0L)
        putLong(value?.leastSignificantBits ?: 0L)
    }

    private fun aad(identity: VaultIdentity): ByteArray = ByteBuffer.allocate(
        domain.size + 2 * Byte.SIZE_BYTES + Int.SIZE_BYTES + Long.SIZE_BYTES +
            2 * UUID_BYTES + 2 * OPTIONAL_UUID_BYTES
    ).apply {
        put(domain)
        put(VERSION)
        put(identity.kind.wire)
        putInt(identity.epoch)
        putLong(identity.revision)
        putUuid(identity.profile)
        putUuid(identity.record)
        putOptionalUuid(identity.parent)
        putOptionalUuid(identity.source)
    }.array()

    fun encrypt(key: SecretKey, identity: VaultIdentity, payload: ByteArray): ByteArray {
        require(payload.size <= MAX_PAYLOAD) { "Vault payload exceeds limit" }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        // No caller-provided IV during encryption. AndroidKeyStore generates a fresh random IV.
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val nonce = cipher.iv
        check(nonce.size == NONCE_BYTES) { "Unexpected vault nonce length" }
        cipher.updateAAD(aad(identity))
        val ciphertext = cipher.doFinal(payload)
        check(ciphertext.size == payload.size + TAG_BYTES) { "Unexpected vault tag length" }
        return ByteBuffer.allocate(HEADER_BYTES + NONCE_BYTES + ciphertext.size).apply {
            putInt(MAGIC)
            put(VERSION)
            putInt(identity.epoch)
            put(NONCE_BYTES.toByte())
            putInt(ciphertext.size)
            put(nonce)
            put(ciphertext)
        }.array()
    }

    fun decrypt(key: SecretKey, identity: VaultIdentity, envelope: ByteArray): ByteArray {
        val minimum = HEADER_BYTES + NONCE_BYTES + TAG_BYTES
        require(envelope.size in minimum..(minimum + MAX_PAYLOAD)) { "Invalid vault envelope size" }
        val input = ByteBuffer.wrap(envelope)
        require(input.int == MAGIC && input.get() == VERSION) { "Unknown vault envelope" }
        require(input.int == identity.epoch) { "Vault epoch mismatch" }
        require(input.get().toInt() == NONCE_BYTES) { "Invalid vault nonce length" }
        val ciphertextSize = input.int
        require(ciphertextSize in TAG_BYTES..(TAG_BYTES + MAX_PAYLOAD) &&
            input.remaining() == NONCE_BYTES + ciphertextSize) { "Invalid vault ciphertext size" }
        val nonce = ByteArray(NONCE_BYTES).also { input.get(it) }
        val ciphertext = ByteArray(ciphertextSize).also { input.get(it) }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, nonce))
        cipher.updateAAD(aad(identity))
        // doFinal authenticates before any plaintext is returned. Never use streaming update output.
        return cipher.doFinal(ciphertext)
    }
}
