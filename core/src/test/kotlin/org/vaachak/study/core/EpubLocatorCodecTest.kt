package org.vaachak.study.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class EpubLocatorCodecTest {
    private val identity = EpubIdentity("00000000-0000-0000-0000-000000000001",
        "00000000-0000-0000-0000-000000000002", "a".repeat(64))
    private val href = "OPS/two.xhtml"
    private val spine = setOf("OPS/one.xhtml", href)
    private val location = EpubLocation(href, """{"href":"OPS/two.xhtml","title":"पाठ"}""")

    @Test fun canonicalRoundTrip() {
        val record = EpubLocatorCodec.encode(identity, spine, location)
        assertEquals(location, EpubLocatorCodec.decode(identity, spine, record))
        assertEquals(record, EpubLocatorCodec.encode(identity, spine, EpubLocatorCodec.decode(identity, spine, record)))
    }

    @Test fun rejectsInvalidScopeAndResource() {
        val record = EpubLocatorCodec.encode(identity, spine, location)
        for (changed in listOf(identity.copy(profile = identity.document), identity.copy(document = identity.profile),
            identity.copy(sha256 = "b".repeat(64)))) {
            assertThrows(IllegalArgumentException::class.java) { EpubLocatorCodec.decode(changed, spine, record) }
        }
        for (bad in listOf("../two.xhtml", "/two.xhtml", "file:/two.xhtml", "OPS/%74wo.xhtml", "OPS/two.xhtml#x")) {
            assertThrows(IllegalArgumentException::class.java) {
                EpubLocatorCodec.encode(identity, setOf(bad), location.copy(href = bad))
            }
        }
        assertThrows(IllegalArgumentException::class.java) { EpubLocatorCodec.decode(identity, emptySet(), record) }
        assertThrows(IllegalArgumentException::class.java) {
            EpubLocatorCodec.encode(identity.copy(sha256 = "A".repeat(64)), spine, location)
        }
        assertThrows(IllegalArgumentException::class.java) {
            EpubLocatorCodec.encode(identity.copy(profile = "not-a-uuid"), spine, location)
        }
    }

    @Test fun rejectsNoncanonicalAndOversizedRecords() {
        val record = EpubLocatorCodec.encode(identity, spine, location)
        for (bad in listOf("page:2", "pdf:v1:2", record + "=", record + ":extra", "x".repeat(12001),
            record.substringBeforeLast(':') + ":_w", record.substringBeforeLast(':') + ":*")) {
            assertThrows(IllegalArgumentException::class.java) { EpubLocatorCodec.decode(identity, spine, bad) }
        }
        for (bad in listOf("", "x".repeat(8193), "\ud800")) {
            assertThrows(IllegalArgumentException::class.java) {
                EpubLocatorCodec.encode(identity, spine, location.copy(json = bad))
            }
        }
        val largest = location.copy(json = "x".repeat(8192))
        assertEquals(largest, EpubLocatorCodec.decode(
            identity, spine, EpubLocatorCodec.encode(identity, spine, largest),
        ))
    }
}
