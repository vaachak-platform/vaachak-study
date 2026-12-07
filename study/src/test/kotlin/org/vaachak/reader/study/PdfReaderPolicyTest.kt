package org.vaachak.reader.study

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PdfReaderPolicyTest {
    @Test fun jumpBoundsAndFormat() {
        assertEquals(0, jumpIndex("1", 12))
        assertEquals(11, jumpIndex(" 12 ", 12))
        for (bad in listOf("", "0", "13", "-1", "+1", "1.5", "99999999999")) assertNull(jumpIndex(bad, 12))
        assertNull(jumpIndex("1", 0))
    }

    @Test fun resolutionBudget() {
        assertEquals(READER_MIN_EDGE, readerEdge(1))
        assertEquals(READER_MAX_EDGE, readerEdge(3))
        check(READER_MAX_EDGE * READER_MAX_EDGE * 4 < 8 * 1024 * 1024)
    }
}
