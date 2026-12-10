package org.vaachak.study.core.vault

import java.security.GeneralSecurityException
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class VaultCipherTest {
    private val key = SecretKeySpec(ByteArray(32) { it.toByte() }, "AES")
    private val identity = VaultIdentity(UUID.randomUUID(), UUID.randomUUID(), VaultKind.NOTE, 1, 1)
    private val payload = "synthetic vault canary \u00e9".toByteArray(Charsets.UTF_8)

    @Test
    fun roundTripAndRandomNonce() {
        val first = VaultCipher.encrypt(key, identity, payload)
        val second = VaultCipher.encrypt(key, identity, payload)
        assertFalse(first.copyOfRange(14, 26).contentEquals(second.copyOfRange(14, 26)))
        assertFalse(first.contentEquals(second))
        assertArrayEquals(payload, VaultCipher.decrypt(key, identity, first))
        assertArrayEquals(payload, VaultCipher.decrypt(key, identity, second))
    }

    @Test
    fun routingFieldsAreAuthenticated() {
        val changed = listOf(
            identity.copy(profile = UUID.randomUUID()),
            identity.copy(record = UUID.randomUUID()),
            identity.copy(kind = VaultKind.NOTEBOOK),
            identity.copy(revision = 2),
            identity.copy(parent = UUID(0, 0)),
            identity.copy(source = UUID(0, 0)),
        )
        val encrypted = VaultCipher.encrypt(key, identity, payload)
        changed.forEach {
            assertThrows(GeneralSecurityException::class.java) { VaultCipher.decrypt(key, it, encrypted) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            VaultCipher.decrypt(key, identity.copy(epoch = 2), encrypted)
        }
        val alteredEpoch = encrypted.copyOf().apply { this[8] = 2 }
        assertThrows(GeneralSecurityException::class.java) {
            VaultCipher.decrypt(key, identity.copy(epoch = 2), alteredEpoch)
        }
    }

    @Test
    fun presentParentAndSourceCannotBeSubstituted() {
        val linked = identity.copy(parent = UUID.randomUUID(), source = UUID.randomUUID())
        val encrypted = VaultCipher.encrypt(key, linked, payload)
        assertArrayEquals(payload, VaultCipher.decrypt(key, linked, encrypted))
        for (changed in listOf(linked.copy(parent = null), linked.copy(source = null),
            linked.copy(parent = linked.source, source = linked.parent))) {
            assertThrows(GeneralSecurityException::class.java) { VaultCipher.decrypt(key, changed, encrypted) }
        }
    }

    @Test
    fun wrongKeyAndTamperedNonceCiphertextTagFail() {
        val encrypted = VaultCipher.encrypt(key, identity, payload)
        val wrong = SecretKeySpec(ByteArray(32), "AES")
        assertThrows(GeneralSecurityException::class.java) { VaultCipher.decrypt(wrong, identity, encrypted) }
        for (index in listOf(14, 25, 26, encrypted.lastIndex)) {
            val altered = encrypted.copyOf().apply { this[index] = (this[index].toInt() xor 1).toByte() }
            assertThrows(GeneralSecurityException::class.java) { VaultCipher.decrypt(key, identity, altered) }
        }
    }

    @Test
    fun malformedEnvelopeAndLengthsFailBeforeDecryption() {
        val encrypted = VaultCipher.encrypt(key, identity, payload)
        val altered = listOf(
            encrypted.copyOf().apply { this[0] = 0 },
            encrypted.copyOf().apply { this[4] = 2 },
            encrypted.copyOf().apply { this[9] = 11 },
            encrypted.copyOf().apply { this[10] = 0x7f },
            encrypted.copyOf().apply { this[10] = -1 },
            encrypted.copyOf(encrypted.size - 1),
            encrypted + byteArrayOf(0),
            ByteArray(0),
        )
        altered.forEach {
            assertThrows(IllegalArgumentException::class.java) { VaultCipher.decrypt(key, identity, it) }
        }
    }

    @Test
    fun sizeBounds() {
        val maximum = ByteArray(256 * 1024) { (it % 251).toByte() }
        assertArrayEquals(maximum, VaultCipher.decrypt(key, identity, VaultCipher.encrypt(key, identity, maximum)))
        assertArrayEquals(
            byteArrayOf(),
            VaultCipher.decrypt(key, identity, VaultCipher.encrypt(key, identity, byteArrayOf())),
        )
        assertThrows(IllegalArgumentException::class.java) {
            VaultCipher.encrypt(key, identity, ByteArray(maximum.size + 1))
        }
        assertThrows(IllegalArgumentException::class.java) {
            VaultCipher.decrypt(key, identity, ByteArray(maximum.size + 43))
        }
        assertThrows(IllegalArgumentException::class.java) { identity.copy(epoch = 0) }
        assertThrows(IllegalArgumentException::class.java) { identity.copy(revision = 0) }
    }

    @Test
    fun aes256GcmKnownAnswer() {
        // Published zero-key/zero-IV AES-256-GCM vector; test-only fixed IV, never used to encrypt production data.
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(ByteArray(32), "AES"), GCMParameterSpec(128, ByteArray(12)))
        val hex = "cea7403d4d606b6e074ec5d3baf39d18d0d1c8a799996bf0265b98b5d48ab919"
        val encrypted = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        assertArrayEquals(ByteArray(16), cipher.doFinal(encrypted))
    }

    @Test
    fun stableWireVector() {
        val fixed = VaultIdentity(UUID(1, 2), UUID(3, 4), VaultKind.NOTE, 1, 1)
        // Independently assembled wire data, with test-only fixed nonce.
        val aad = "org.vaachak.study.vault.record".toByteArray(Charsets.US_ASCII) +
            java.nio.ByteBuffer.allocate(80).apply {
                put(1.toByte())
                put(2.toByte())
                putInt(1)
                putLong(1)
                putLong(1)
                putLong(2)
                putLong(3)
                putLong(4)
                put(0.toByte())
                putLong(0)
                putLong(0)
                put(0.toByte())
                putLong(0)
                putLong(0)
            }.array()
        val nonce = ByteArray(12)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, nonce))
        cipher.updateAAD(aad)
        val ciphertext = cipher.doFinal(payload)
        val envelope = java.nio.ByteBuffer.allocate(26 + ciphertext.size).apply {
            putInt(0x56535459)
            put(1.toByte())
            putInt(1)
            put(12.toByte())
            putInt(ciphertext.size)
            put(nonce)
            put(ciphertext)
        }.array()
        assertArrayEquals(payload, VaultCipher.decrypt(key, fixed, envelope))
        assertEquals((26 + payload.size + 16).toLong(), envelope.size.toLong())
    }
}
