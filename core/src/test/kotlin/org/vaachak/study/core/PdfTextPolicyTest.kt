package org.vaachak.study.core

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PdfTextPolicyTest {
    @Test fun boundsRequestsAndReplies() {
        val request = PdfTextRequest(7, 8, "term")
        assertEquals(7..9, request.range(10))
        PdfTextReply(7, 3, listOf(7, 9), null).requireMatches(request, 10)
        assertThrows(IllegalArgumentException::class.java) { PdfTextRequest(0, 9, "term") }
        assertThrows(IllegalArgumentException::class.java) { PdfTextRequest(0, 1, " ") }
        assertThrows(IllegalArgumentException::class.java) { PdfTextRequest(-1, 1, null) }
        assertThrows(IllegalArgumentException::class.java) { PdfTextRequest(0, 2, null) }
        assertThrows(IllegalArgumentException::class.java) { PdfTextReply(7, 3, listOf(10), null)
            .requireMatches(request, 10) }
        assertThrows(IllegalArgumentException::class.java) { PdfTextReply(7, 3, listOf(7, 7), null)
            .requireMatches(request, 10) }
        assertThrows(IllegalArgumentException::class.java) { PdfTextReply(7, 2, emptyList(), null)
            .requireMatches(request, 10) }
        assertThrows(IllegalArgumentException::class.java) { PdfTextReply(7, 3, emptyList(), "bad")
            .requireMatches(request, 10) }
        val text = PdfTextRequest(0, 1, null)
        PdfTextReply(0, 1, emptyList(), "", true).requireMatches(text, 10)
        assertThrows(IllegalArgumentException::class.java) { PdfTextReply(0, 1, emptyList(), null)
            .requireMatches(text, 10) }
        assertThrows(IllegalArgumentException::class.java) { PdfTextReply(0, 1, emptyList(), "x".repeat(16_385))
            .requireMatches(text, 10) }
    }

    @Test fun scansBoundedWindowsWithoutLosingPageNumbers() = runBlocking {
        val starts = mutableListOf<Int>()
        suspend fun read(request: PdfTextRequest): PdfTextReply {
            starts.add(request.first)
            val range = request.range(70)
            return PdfTextReply(request.first, range.count(), listOf(range.last), null)
        }
        val first = searchPdfWindow("text", 0, 70, ::read)
        assertEquals(PdfSearchResult(0, 64, (7..63 step 8).toList()), first)
        assertEquals(PdfSearchResult(64, 70, listOf(69)), searchPdfWindow("text", 64, 70, ::read))
        assertEquals((0..64 step 8).toList(), starts)
    }

    @Test fun boundsExtractedTextAndReportsTruncation() {
        assertEquals(BoundedPageText("", false), boundedPageText(emptySequence()))
        assertEquals(BoundedPageText("first\nsecond", false), boundedPageText(sequenceOf("first", "second")))
        val full = "a".repeat(PDF_TEXT_CHAR_LIMIT)
        assertEquals(BoundedPageText(full, false), boundedPageText(sequenceOf(full)))
        assertEquals(BoundedPageText(full, true), boundedPageText(sequenceOf(full + "b")))
        assertEquals(BoundedPageText(full, true), boundedPageText(sequenceOf(full, "b")))
        val shorter = full.dropLast(1)
        assertEquals(BoundedPageText(shorter + "\n", true), boundedPageText(sequenceOf(shorter, "b")))
    }

    @Test fun anchorsDoNotCrossEditionsOrProfiles() {
        val edition = ReaderEdition("00000000-0000-0000-0000-000000000001",
            "00000000-0000-0000-0000-000000000002", "a".repeat(64))
        val anchor = ReaderSourceAnchor.Pdf(edition, 2)
        assertEquals(2, anchor.pageFor(edition, 3))
        assertThrows(IllegalArgumentException::class.java) { anchor.pageFor(edition, 2) }
        assertThrows(IllegalArgumentException::class.java) { anchor.pageFor(edition.copy(sha256 = "b".repeat(64)), 3) }
        assertThrows(IllegalArgumentException::class.java) {
            anchor.pageFor(edition.copy(profileId = edition.documentId), 3)
        }
        assertThrows(IllegalArgumentException::class.java) { ReaderSourceAnchor.Pdf(edition, -1) }
        assertThrows(IllegalArgumentException::class.java) { edition.copy(sha256 = "invalid") }
        assertThrows(IllegalArgumentException::class.java) { ReaderSourceAnchor.Epub(edition, "") }
    }
}
