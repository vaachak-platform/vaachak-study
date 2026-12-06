package org.vaachak.study.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryRulesTest {
    private val profile = "profile"
    private fun document(index: Int, format: String) = LibraryDocument("$format-$index", profile,
        "$format-$index", format, "file-$index.$format", "Title $index", "Author $index", 10, index.toLong())

    private val mixed = (1..100).flatMap { listOf(document(it, "PDF"), document(it, "EPUB")) }

    @Test fun collectionFilteringNeverLeavesSlots() {
        val pdf = LibraryRules.visible(mixed, DocumentFilter.PDF, "", DocumentSort.RECENT)
        val epub = LibraryRules.visible(mixed, DocumentFilter.EPUB, "", DocumentSort.RECENT)
        assertEquals(100, pdf.size)
        assertEquals(100, epub.size)
        assertTrue(pdf.all { it.format == "PDF" })
        assertTrue(epub.all { it.format == "EPUB" })
        assertEquals(200, LibraryRules.visible(mixed, DocumentFilter.ALL, "", DocumentSort.RECENT).size)
        assertTrue(LibraryRules.visible(epub, DocumentFilter.PDF, "", DocumentSort.RECENT).isEmpty())
        assertEquals("PDF-100", pdf.first().id)
        assertEquals("PDF-1", pdf.last().id)
    }

    @Test fun filterSearchSortAndNonmatchingImport() {
        val original = LibraryRules.visible(mixed, DocumentFilter.PDF, "AUTHOR 1", DocumentSort.TITLE)
        assertEquals(12, original.size)
        assertEquals(original, LibraryRules.visible(mixed + document(111, "EPUB"),
            DocumentFilter.PDF, "AUTHOR 1", DocumentSort.TITLE))
        assertEquals("PDF-1", original.first().id)
        assertEquals(1, LibraryRules.visible(mixed, DocumentFilter.PDF, "file-7.PDF", DocumentSort.RECENT).size)
        assertEquals(emptyList<LibraryDocument>(),
            LibraryRules.visible(mixed, DocumentFilter.PDF, "not present", DocumentSort.TITLE))
    }

    @Test fun safeFilenameFallbackAndMetadata() {
        assertEquals("report.pdf", LibraryRules.filename("../folder/report.pdf"))
        assertEquals("report.pdf", LibraryRules.filename("C:\\folder\\report.pdf"))
        assertEquals("Document", LibraryRules.filename("\u0000"))
        assertEquals("a.pdf", LibraryRules.filename("a\u202e.pdf"))
        assertEquals("Document", LibraryRules.title(".pdf"))
        assertEquals("report", LibraryRules.title("report.pdf"))
        assertEquals(LibraryRules.MAX_NAME, LibraryRules.clean("x".repeat(500))?.length)
        assertEquals(null, LibraryRules.clean("  "))
    }
}
