package org.vaachak.study.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PdfRasterPolicyTest {
    @Test fun boundedAspectFit() {
        val spec = PdfRasterSpec(2, 1200, 1600)
        assertEquals(PdfRasterInfo(2, 600, 800, 1200, 1600), spec.fit(600, 800))
        assertEquals(PdfRasterInfo(2, 800, 400, 1200, 600), spec.fit(800, 400))
        assertEquals(PdfRasterInfo(2, 1, Int.MAX_VALUE, 1, 1600), spec.fit(1, Int.MAX_VALUE))
        assertEquals(16_777_216, PdfRasterSpec(0, 2048, 2048).bytes)
        assertEquals(4, PdfRasterSpec(0, 1, 1).fit(600, 800).bytes)
    }

    @Test fun invalidRequestAndResponseRejected() {
        assertThrows(IllegalArgumentException::class.java) { PdfRasterSpec(-1, 1, 1) }
        assertThrows(IllegalArgumentException::class.java) { PdfRasterSpec(0, 2049, 1) }
        assertThrows(IllegalArgumentException::class.java) { PdfRasterSpec(0, 1, 0) }
        val spec = PdfRasterSpec(0, 300, 400)
        val info = spec.fit(600, 800)
        info.requireMatches(spec, 1)
        assertThrows(IllegalArgumentException::class.java) { spec.fit(0, 800) }
        assertThrows(ImportFailure::class.java) { info.copy(page = 1).requireMatches(spec, 2) }
        assertThrows(ImportFailure::class.java) { info.copy(width = 301).requireMatches(spec, 1) }
        assertThrows(ImportFailure::class.java) { info.copy(sourceHeight = 0).requireMatches(spec, 1) }
        assertThrows(ImportFailure::class.java) { info.requireMatches(spec, 0) }
    }

    @Test fun restoresOnlyValidZeroBasedPositions() {
        assertEquals(2, restoredPdfPage("page:2", 3))
        assertEquals(2, restoredPdfPage("pdf:v1:2", 3))
        assertEquals(0, restoredPdfPage("pdf:v2:2", 3))
        assertEquals(0, restoredPdfPage("pdf:v1:+2", 3))
        for (bad in listOf(null, "", "epub:2", "page:-1", "page:3", "page:bad", "page:99999999999")) {
            assertEquals(0, restoredPdfPage(bad, 3))
        }
    }
}
