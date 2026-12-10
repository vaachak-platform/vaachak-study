package org.vaachak.study.core.vault

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class VaultPayloadTest {
    @Test fun roundTripPrivateFields() {
        val hash = "a".repeat(64)
        val payload = VaultPayload("पुस्तक", "Body\u0000\n🙂", "Excerpt", "pdf:v1:2", hash, "Research")
        val result = VaultPayloadCodec.decode(VaultPayloadCodec.encode(payload))
        assertEquals(payload.title, result.title)
        assertEquals(payload.body, result.body)
        assertEquals(payload.excerpt, result.excerpt)
        assertEquals(payload.locator, result.locator)
        assertEquals(hash, result.sourceSha256)
        assertEquals(payload.details, result.details)
    }

    @Test fun byteLimitsNotCharacterCounts() {
        val title = "é".repeat(512)
        assertEquals(title, VaultPayloadCodec.decode(VaultPayloadCodec.encode(VaultPayload(title))).title)
        rejects { VaultPayloadCodec.encode(VaultPayload(title + "x")) }
        rejects { VaultPayloadCodec.encode(VaultPayload("", body = "x".repeat(64 * 1024 + 1))) }
        rejects { VaultPayloadCodec.encode(VaultPayload("", excerpt = "x".repeat(16 * 1024 + 1))) }
        rejects { VaultPayloadCodec.encode(VaultPayload("", locator = "x".repeat(16 * 1024 + 1))) }
        rejects { VaultPayloadCodec.encode(VaultPayload("", details = "x".repeat(128 * 1024 + 1))) }
    }

    @Test fun malformedLengthsVersionsAndTrailingBytesRejected() {
        val valid = VaultPayloadCodec.encode(VaultPayload("abc"))
        rejects { VaultPayloadCodec.decode(byteArrayOf()) }
        rejects { VaultPayloadCodec.decode(valid.copyOf().apply { this[0] = 2 }) }
        rejects { VaultPayloadCodec.decode(valid + 0.toByte()) }
        rejects { VaultPayloadCodec.decode(valid.copyOf(valid.size - 1)) }
        rejects { VaultPayloadCodec.decode(valid.copyOf().apply { ByteBuffer.wrap(this).putInt(1, -1) }) }
        rejects { VaultPayloadCodec.decode(valid.copyOf().apply { ByteBuffer.wrap(this).putInt(1, Int.MAX_VALUE) }) }
    }

    @Test fun invalidUtf8AndUnpairedSurrogateRejected() {
        val invalid = VaultPayloadCodec.encode(VaultPayload("a")).apply { this[5] = 0xff.toByte() }
        assertThrows(CharacterCodingException::class.java) { VaultPayloadCodec.decode(invalid) }
        assertThrows(CharacterCodingException::class.java) { VaultPayloadCodec.encode(VaultPayload("\uD800")) }
    }

    @Test fun sourceHashValidatedBothDirections() {
        rejects { VaultPayloadCodec.encode(VaultPayload("", sourceSha256 = "A".repeat(64))) }
        val encoded = VaultPayloadCodec.encode(VaultPayload("", sourceSha256 = "a".repeat(64)))
        encoded[encoded.indexOf('a'.code.toByte())] = 'z'.code.toByte()
        rejects { VaultPayloadCodec.decode(encoded) }
    }

    private fun rejects(block: () -> Unit) {
        assertThrows(IllegalArgumentException::class.java) { block() }
    }
}
