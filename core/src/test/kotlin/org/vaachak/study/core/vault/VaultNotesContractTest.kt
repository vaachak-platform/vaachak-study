package org.vaachak.study.core.vault

import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test
import org.vaachak.study.core.EpubIdentity
import org.vaachak.study.core.EpubLocation
import org.vaachak.study.core.EpubLocatorCodec
import org.vaachak.study.core.ReaderEdition
import org.vaachak.study.core.ReaderSourceAnchor

class VaultNotesContractTest {
    private val edition = ReaderEdition(UUID.randomUUID().toString(), UUID.randomUUID().toString(), "a".repeat(64))

    @Test fun canonicalPdfAnchor() {
        val anchor = ReaderSourceAnchor.Pdf(edition, 12)
        assertEquals(anchor, VaultNoteAnchors.decode(edition, VaultNoteAnchors.encode(anchor)))
        listOf("pdf:v1:-1", "pdf:v1:01", "pdf:v1:+1", "pdf:v2:1", "pdf:v1:2147483648").forEach {
            assertThrows(IllegalArgumentException::class.java) { VaultNoteAnchors.decode(edition, it) }
        }
    }

    @Test fun epubEditionAndEncodingAreBound() {
        val identity = EpubIdentity(edition.profileId, edition.documentId, edition.sha256)
        val locator = EpubLocatorCodec.encode(identity, setOf("chapter.xhtml"), EpubLocation("chapter.xhtml", "{}"))
        val anchor = ReaderSourceAnchor.Epub(edition, locator)
        assertEquals(anchor, VaultNoteAnchors.decode(edition, VaultNoteAnchors.encode(anchor)))
        assertThrows(IllegalArgumentException::class.java) {
            VaultNoteAnchors.decode(edition.copy(sha256 = "b".repeat(64)), locator)
        }
        assertThrows(IllegalArgumentException::class.java) { VaultNoteAnchors.decode(edition, "$locator=") }
    }

    @Test fun unicodeSearchNormalization() {
        assertEquals("café", normalizedNoteText("CAFE\u0301"))
        assertEquals("abc", normalizedNoteText("ＡＢＣ"))
    }

    @Test fun markdownFieldsAreLiteralBlocks() {
        val payload = VaultPayload("# heading", body = "<script>\n[link](https://example.invalid)\r\n```")
        val text = formatNote(payload, NoteExportFormat.MARKDOWN)
        assertTrue(text.contains("    # heading\n"))
        assertTrue(text.contains("    <script>\n    [link](https://example.invalid)\n    ```\n"))
        assertTrue(formatNote(payload, NoteExportFormat.TEXT).contains(payload.body))
    }
    @Test fun draftAndErrorContracts() {
        assertThrows(IllegalArgumentException::class.java) { NoteDraft(" ", "Body").text() }
        assertEquals("Title", NoteDraft(" Title ", "Body", "Quote").text().title)
        assertEquals(NotesFailure.CONFLICT, NotesFailure.of(VaultConflict()))
        assertEquals(NotesFailure.CONFLICT, NotesFailure.of(VaultNotebookNotEmpty()))
        assertEquals(NotesFailure.UNAVAILABLE, NotesFailure.of(VaultReferenceUnavailable()))
        assertEquals(NotesFailure.INVALID, NotesFailure.of(IllegalArgumentException()))
        assertEquals(NotesFailure.FAILED, NotesFailure.of(IllegalStateException()))
    }
}
