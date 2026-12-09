package org.vaachak.study.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PdfTextRangeTest {
    private val source = ReaderSourceAnchor.Pdf(ReaderEdition(
        "00000000-0000-0000-0000-000000000001", "00000000-0000-0000-0000-000000000002", "a".repeat(64)), 2)

    @Test fun exactOffsetDoesNotGuessBetweenRepeatedText() {
        val page = PdfPageText(2, "word word", false)
        val first = captureTextRange(source, page, 0, 4)
        val second = captureTextRange(source, page, 5, 9)
        assertEquals("word", resolveTextRange(first, page))
        assertEquals("word", resolveTextRange(second, page))
        assertEquals(5, second.start)
        assertThrows(IllegalArgumentException::class.java) { resolveTextRange(second, page.copy(text = "word bark")) }
        assertThrows(IllegalArgumentException::class.java) { resolveTextRange(first, page.copy(page = 3)) }
        assertThrows(IllegalArgumentException::class.java) { resolveTextRange(first, page.copy(truncated = true)) }
    }

    @Test fun rejectsEmptyOversizedTruncatedAndSplitSurrogateRanges() {
        val page = PdfPageText(2, "A😀 B", false)
        assertEquals("😀", resolveTextRange(captureTextRange(source, page, 1, 3), page))
        listOf(1 to 2, 2 to 3, -1 to 1, 0 to 0, 3 to 4, 0 to 6, 0 to 4097).forEach { (start, end) ->
            assertThrows(IllegalArgumentException::class.java) { captureTextRange(source, page, start, end) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            captureTextRange(source, page.copy(truncated = true), 0, 1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            captureTextRange(source, page.copy(text = "x".repeat(PDF_TEXT_CHAR_LIMIT + 1)), 0, 1)
        }
        assertThrows(IllegalArgumentException::class.java) { source.copy(page = -1) }
        assertThrows(IllegalArgumentException::class.java) { PdfTextRangeAnchor(source, 0, 1, "bad") }
    }
}
