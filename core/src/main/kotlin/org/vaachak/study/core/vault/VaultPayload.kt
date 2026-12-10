package org.vaachak.study.core.vault

import java.nio.ByteBuffer
import java.nio.CharBuffer

/** No generated toString containing private text. Source hash is encrypted with the content. */
internal class VaultPayload(
    val title: String,
    val body: String = "",
    val excerpt: String = "",
    val locator: String = "",
    val sourceSha256: String = "",
    val details: String = "",
)

/** Versioned, strict UTF-8, length-prefixed payload. No parsing before AEAD verification. */
internal object VaultPayloadCodec {
    private const val VERSION: Byte = 1
    private const val KIB = 1024
    private const val MAX_PAYLOAD = 256 * KIB
    private const val TITLE = KIB
    private const val BODY = 64 * KIB
    private const val EXCERPT = 16 * KIB
    private const val LOCATOR = 16 * KIB
    private const val HASH = 64
    private const val DETAILS = 128 * KIB
    private val limits = intArrayOf(TITLE, BODY, EXCERPT, LOCATOR, HASH, DETAILS)
    private val sha256 = Regex("[0-9a-f]{64}")

    fun encode(payload: VaultPayload): ByteArray {
        validateHash(payload.sourceSha256)
        val fields = listOf(payload.title, payload.body, payload.excerpt, payload.locator,
            payload.sourceSha256, payload.details)
        val bytes = fields.mapIndexed { index, field -> encodeField(field, limits[index]) }
        try {
            val size = Byte.SIZE_BYTES + bytes.sumOf { Int.SIZE_BYTES + it.size }
            require(size <= MAX_PAYLOAD) { "Vault payload exceeds limit" }
            return ByteBuffer.allocate(size).apply {
                put(VERSION)
                bytes.forEach { putInt(it.size); put(it) }
            }.array()
        } finally {
            bytes.forEach { it.fill(0) }
        }
    }

    fun decode(bytes: ByteArray): VaultPayload {
        require(bytes.isNotEmpty() && bytes.size <= MAX_PAYLOAD) { "Invalid vault payload size" }
        val input = ByteBuffer.wrap(bytes)
        require(input.get() == VERSION) { "Unsupported vault payload" }
        val fields = limits.map { decodeField(input, it) }.iterator()
        require(!input.hasRemaining()) { "Trailing vault payload data" }
        return VaultPayload(fields.next(), fields.next(), fields.next(), fields.next(), fields.next(),
            fields.next()).also { validateHash(it.sourceSha256) }
    }

    private fun validateHash(hash: String) {
        require(hash.isEmpty() || sha256.matches(hash)) { "Invalid source hash" }
    }

    private fun encodeField(field: String, limit: Int): ByteArray {
        require(field.length <= limit) { "Vault field exceeds limit" }
        val encoded = Charsets.UTF_8.newEncoder().encode(CharBuffer.wrap(field))
        require(encoded.remaining() <= limit) { "Vault field exceeds limit" }
        return ByteArray(encoded.remaining()).also { encoded.get(it) }
    }

    private fun decodeField(input: ByteBuffer, limit: Int): String {
        require(input.remaining() >= Int.SIZE_BYTES) { "Truncated vault field" }
        val size = input.int
        require(size in 0..limit && input.remaining() >= size) { "Invalid vault field length" }
        val encoded = input.slice().apply { limit(size) }
        val value = Charsets.UTF_8.newDecoder().decode(encoded).toString()
        input.position(input.position() + size)
        return value
    }
}
