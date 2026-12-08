package org.vaachak.study.core

import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.util.Base64

/** Scope comes from the verified local document, never from a book or UI-supplied path. */
internal data class EpubIdentity(val profile: String, val document: String, val sha256: String)

internal data class EpubLocation(val href: String, val json: String)

/** Same envelope as the qualified strict-epub-v1 probe. No PDF locator reinterpretation. */
internal object EpubLocatorCodec {
    const val POLICY = "strict-epub-v1"
    private const val MAX_PAYLOAD = 8192
    private const val MAX_RECORD = 12000
    private const val MAX_HREF = 240
    private const val FIELD_COUNT = 8
    private const val HREF_INDEX = 6
    private const val PAYLOAD_INDEX = 7
    private val hash = Regex("[0-9a-f]{64}")
    private val segment = Regex("[A-Za-z0-9_-][A-Za-z0-9_.-]{0,79}")
    private val encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder = Base64.getUrlDecoder()

    private fun prefix(identity: EpubIdentity): String {
        ProfileRules.id(identity.profile)
        ProfileRules.id(identity.document)
        require(hash.matches(identity.sha256)) { "Invalid EPUB identity" }
        return "epub:v1:$POLICY:${identity.profile}:${identity.document}:${identity.sha256}"
    }

    fun encode(identity: EpubIdentity, spine: Set<String>, location: EpubLocation): String {
        val href = location.href
        require(href.length in 1..MAX_HREF && href in spine && href.endsWith(".xhtml") &&
            href.split('/').all { segment.matches(it) }) { "Invalid EPUB reading resource" }
        val bytes = location.json.toByteArray(Charsets.UTF_8)
        require(bytes.size in 1..MAX_PAYLOAD && utf8(bytes) == location.json) { "Invalid EPUB locator payload" }
        return "${prefix(identity)}:${encoder.encodeToString(href.toByteArray(Charsets.UTF_8))}:" +
            encoder.encodeToString(bytes)
    }

    fun decode(identity: EpubIdentity, spine: Set<String>, record: String): EpubLocation {
        require(record.length in 1..MAX_RECORD) { "Invalid EPUB locator length" }
        val parts = record.split(':')
        require(parts.size == FIELD_COUNT && parts.take(HREF_INDEX).joinToString(":") == prefix(identity)) {
            "Invalid EPUB locator identity"
        }
        val location = EpubLocation(utf8(decoder.decode(parts[HREF_INDEX])), utf8(decoder.decode(parts[PAYLOAD_INDEX])))
        require(encode(identity, spine, location) == record) { "Invalid EPUB locator encoding" }
        return location
    }

    private fun utf8(bytes: ByteArray): String = try {
        Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
    } catch (_: java.nio.charset.CharacterCodingException) {
        throw IllegalArgumentException("Invalid EPUB locator encoding")
    }
}
