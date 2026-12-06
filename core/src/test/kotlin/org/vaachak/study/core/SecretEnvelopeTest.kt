package org.vaachak.study.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import javax.crypto.AEADBadTagException
import javax.crypto.KeyGenerator

class SecretEnvelopeTest {
    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val aad = "profile:provider".encodeToByteArray()
    private val data = "synthetic-token".encodeToByteArray()

    @Test fun encryptsAndAuthenticates() {
        val sealed = SecretEnvelope.seal(key, aad, data)
        assertArrayEquals(data, SecretEnvelope.open(key, aad, sealed))
        assertFalse(sealed.contentEquals(SecretEnvelope.seal(key, aad, data)))
        assertThrows(AEADBadTagException::class.java) { SecretEnvelope.open(key, "other".encodeToByteArray(), sealed) }
        sealed[sealed.lastIndex] = (sealed.last().toInt() xor 1).toByte()
        assertThrows(AEADBadTagException::class.java) { SecretEnvelope.open(key, aad, sealed) }
    }
    @Test fun rejectsInvalidEnvelopes() {
        assertThrows(IllegalArgumentException::class.java) { SecretEnvelope.seal(key, aad, byteArrayOf()) }
        assertThrows(IllegalArgumentException::class.java) {
            SecretEnvelope.seal(key, aad, ByteArray(SecretEnvelope.MAX_SECRET + 1))
        }
        assertThrows(IllegalArgumentException::class.java) { SecretEnvelope.open(key, aad, byteArrayOf()) }
        val sealed = SecretEnvelope.seal(key, aad, data)
        sealed[0] = 0
        assertThrows(IllegalArgumentException::class.java) { SecretEnvelope.open(key, aad, sealed) }
    }
}
