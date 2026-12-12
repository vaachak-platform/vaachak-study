package org.vaachak.study.core.vault

import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class InkCodecTest {
    @Test fun roundTripAndDefensiveCopies() {
        val points = mutableListOf(InkPoint(10f, 20f, 0.25f), InkPoint(100f, 500f, 0.75f))
        val strokes = mutableListOf(InkStroke(InkTool.PEN, InkWidth.THICK, points),
            InkStroke(InkTool.HIGHLIGHTER, InkWidth.THIN, points))
        val page = InkPage(InkPaper.BLANK, strokes)
        points.clear()
        strokes.clear()
        assertEquals(4, page.pointCount)
        val encoded = InkCodec.encode(page)
        assertEquals(page, InkCodec.decode(encoded))
        assertEquals(encoded, InkCodec.encode(InkCodec.decode(encoded)))
        assertFalse(page.strokes.first().points.first().toString().contains("10.0"))
    }

    @Test fun maximumPageFitsEncryptedDetailsField() {
        val page = InkPage(strokes = listOf(InkStroke(InkTool.PEN, InkWidth.MEDIUM,
            List(InkLimits.MAX_POINTS) { InkPoint(10f, 20f, 0.5f) })))
        val encoded = InkCodec.encode(page)
        assertTrue(encoded.toByteArray(Charsets.UTF_8).size < 128 * 1024)
        assertEquals(page, InkCodec.decode(encoded))
        rejects { page.append(InkStroke(InkTool.PEN, InkWidth.THIN, listOf(InkPoint(0f, 0f, 0f)))) }
        assertEquals(InkPage(), InkCodec.decode(InkCodec.encode(InkPage())))
    }

    @Test fun rejectsInvalidWireAndCoordinates() {
        val page = InkPage(strokes = listOf(InkStroke(InkTool.PEN, InkWidth.THIN, listOf(InkPoint(0f, 0f, 0f)))))
        val raw = Base64.getDecoder().decode(InkCodec.encode(page).substringAfter("ink:v1:"))
        fun wire(bytes: ByteArray) = "ink:v1:" + Base64.getEncoder().encodeToString(bytes)
        rejects { InkCodec.decode("ink:v2:AAAA") }
        rejects { InkCodec.decode("ink:v1:%%%%") }
        rejects { InkCodec.decode(wire(raw.copyOf(raw.size - 1))) }
        rejects { InkCodec.decode(wire(raw + byteArrayOf(0))) }
        for (offset in listOf(0, 3, 4)) {
            rejects { InkCodec.decode(wire(raw.copyOf().apply { this[offset] = 99 })) }
        }
        rejects { InkCodec.decode(wire(raw.copyOf().apply { this[6] = 0 })) }
        rejects { InkPoint(Float.NaN, 0f, 0f) }
        rejects { InkPoint(0f, InkLimits.HEIGHT + 1f, 0f) }
        rejects { InkPoint(0f, 0f, 2f) }
        rejects { InkStroke(InkTool.PEN, InkWidth.THIN, emptyList()) }
    }

    @Test fun allWidthsAndToolsPreserved() {
        val page = InkPage(InkPaper.RULED, InkTool.entries.flatMap { tool ->
            InkWidth.entries.map { width -> InkStroke(tool, width, listOf(InkPoint(1f, 2f, 1f))) }
        })
        assertEquals(page, InkCodec.decode(InkCodec.encode(page)))
    }

    private fun rejects(action: () -> Unit) {
        try { action(); fail("Expected invalid input") } catch (_: IllegalArgumentException) { }
    }
}
