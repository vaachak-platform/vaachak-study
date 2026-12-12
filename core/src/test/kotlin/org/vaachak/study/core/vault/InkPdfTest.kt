package org.vaachak.study.core.vault

import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class InkPdfTest {
    private val geometry = InkPdfGeometry(1400, 700)
    private fun point(x: Float, y: Float) = InkPoint(x, y, 0.5f)
    private fun page() = InkPage(InkPaper.BLANK, listOf(InkStroke(InkTool.PEN, InkWidth.MEDIUM,
        listOf(point(100f, 700f), point(900f, 700f)))), geometry)

    @Test fun legacyAndMarkupWireRoundTrip() {
        assertEquals("ink:v1:AgAA", InkCodec.encode(InkPage()))
        assertEquals(InkPage(), InkCodec.decode("ink:v1:AgAA"))
        val value = InkCodec.encode(page())
        assertTrue(value.startsWith("ink:v2:"))
        assertEquals(page(), InkCodec.decode(value))
        assertEquals(value, InkCodec.encode(InkCodec.decode(value)))
        assertEquals(1000f, geometry.width, 0.001f)
        assertEquals(500f, geometry.height, 0.001f)
        assertEquals(450f, geometry.top, 0.001f)
    }

    @Test fun invalidGeometryAndPaperAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { InkPdfGeometry(0, 1) }
        assertThrows(IllegalArgumentException::class.java) { InkPdfGeometry(Int.MAX_VALUE, 1) }
        assertThrows(IllegalArgumentException::class.java) { page().withPaper(InkPaper.RULED) }
        assertThrows(IllegalArgumentException::class.java) {
            page().append(InkStroke(InkTool.PEN, InkWidth.THIN, listOf(point(5f, 5f))))
        }
        val raw = Base64.getDecoder().decode(InkCodec.encode(page()).substringAfter("ink:v2:"))
        raw.fill(0, 3, 7)
        assertThrows(IllegalArgumentException::class.java) {
            InkCodec.decode("ink:v2:" + Base64.getEncoder().encodeToString(raw))
        }
    }

    @Test fun erasingAndHistoryPreserveSourceGeometry() {
        val original = page()
        val cut = InkEraserGeometry.erase(original, point(500f, 650f), point(500f, 750f), InkEraser.MEDIUM)
        assertEquals(geometry, cut.pdf)
        assertEquals(2, cut.strokes.size)
        assertEquals(4, cut.pointCount)
        val history = InkHistory(original)
        history.commit(cut)
        assertEquals(original, history.undo())
        assertEquals(cut, history.redo())
    }
}
