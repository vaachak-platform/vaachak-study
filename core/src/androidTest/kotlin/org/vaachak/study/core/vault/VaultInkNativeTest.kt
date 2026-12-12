package org.vaachak.study.core.vault

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.vaachak.study.core.EpubTarget
import org.vaachak.study.core.ImportResult
import org.vaachak.study.core.LibraryRepository
import org.vaachak.study.core.ReaderSourceAnchor
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class VaultInkNativeTest {
    @Test fun encryptedRoundTripRevisionAndLegacyText() = runBlocking {
        VaultFixture().use { f ->
            val token = f.initialize()
            val access = scoped(f, library(f), token)
            val notebook = access.createNotebook("Synthetic ink notebook")
            val caption = "synthetic-ink-${UUID.randomUUID()}"
            val original = page()
            val ink = access.createNote(notebook, NoteDraft("Ink", caption, ink = original), null)
            val text = access.createNote(notebook, NoteDraft("Text", "Legacy body"), null)
            assertEquals(original, access.note(ink).draft.ink)
            assertEquals(null, access.note(text).draft.ink)
            assertTrue(access.notes(notebook).items.single { it.id == ink }.handwritten)
            assertFalse(access.notes(notebook).items.single { it.id == text }.handwritten)
            assertEquals(ink, access.find(caption).items.single().id)
            f.assertNoCanary(caption)
            f.assertNoCanary(InkCodec.encode(original))
            val erased = InkEraserGeometry.erase(original, InkPoint(500f, 400f, 0.5f),
                InkPoint(500f, 400f, 0.5f), InkEraser.MEDIUM)
            assertEquals(2L, access.updateNote(ink, 1, NoteDraft("Ink", caption, ink = erased)))
            rejects<VaultConflict> { access.updateNote(ink, 1, NoteDraft("Ink", caption, ink = original)) }
            rejects<IllegalArgumentException> { access.updateNote(ink, 2, NoteDraft("Wrong kind", caption)) }
            rejects<IllegalArgumentException> {
                access.updateNote(text, 1, NoteDraft("Wrong kind", "", ink = original))
            }
            assertEquals(erased, access.note(ink).draft.ink)
            assertEquals("Legacy body", access.note(text).draft.body)
        }
    }

    @Test fun inkRevocationProfileIsolationAndExportGuard() = runBlocking {
        VaultFixture().use { f ->
            val token = f.initialize()
            val access = scoped(f, library(f), token)
            val notebook = access.createNotebook("Synthetic")
            val ink = access.createNote(notebook, NoteDraft("Ink", "", ink = page()), null)
            rejects<IllegalArgumentException> {
                access.write(NoteExportTicket(f.profile, ink, 1, NotesExportType.TEXT)) { error("Ink export opened") }
            }
            f.session.invalidate()
            rejects<VaultSessionExpired> { access.note(ink) }
            f.db.profiles().activate(f.other.toString())
            f.active = f.other
            val other = scoped(f, library(f), f.session.begin(f.other))
            rejects<VaultReferenceUnavailable> { other.note(ink) }
            assertTrue(other.notebooks().items.isEmpty())
        }
    }

    @Test fun pdfAndEpubLinkedInkSurviveSourceDeletion() = runBlocking {
        VaultFixture().use { f ->
            val token = f.initialize()
            val library = library(f)
            val access = scoped(f, library, token)
            val notebook = access.createNotebook("Synthetic linked ink")
            for (asset in listOf("s02/text.pdf", "s024d/long.epub")) {
                val document = (library.importStream(f.profile.toString(), asset.substringAfterLast('/')) {
                    InstrumentationRegistry.getInstrumentation().context.assets.open(asset)
                } as ImportResult.Added).document
                try {
                    val anchor = if (asset.endsWith(".pdf")) {
                        library.openPdf(document.profileId, document.id).use { it.anchor(0) }
                    } else {
                        val reader = library.openEpub(document)
                        try { reader.source.anchor(EpubTarget(0)) } finally { reader.close() }
                    }
                    val note = access.createNote(notebook, NoteDraft("Linked ink", "", ink = page()), anchor)
                    assertTrue(access.source(note) is NotesSource.Available)
                    assertEquals(page(), access.note(note).draft.ink)
                    val foreign = when (anchor) {
                        is ReaderSourceAnchor.Pdf -> ReaderSourceAnchor.Pdf(
                            anchor.edition.copy(profileId = f.other.toString()), anchor.page)
                        is ReaderSourceAnchor.Epub -> ReaderSourceAnchor.Epub(
                            anchor.edition.copy(profileId = f.other.toString()), anchor.locator)
                    }
                    rejects<IllegalArgumentException> {
                        access.createNote(notebook, NoteDraft("Wrong profile", "", ink = page()), foreign)
                    }
                    library.remove(document.profileId, document.id)
                    assertEquals(NotesSource.Missing, access.source(note))
                    assertEquals(page(), access.note(note).draft.ink)
                    access.deleteNote(note, 1)
                } finally {
                    if (f.db.library().find(document.profileId, document.id) != null) {
                        library.remove(document.profileId, document.id)
                    }
                }
            }
        }
    }

    private fun library(f: VaultFixture) = LibraryRepository(f.db,
        ApplicationProvider.getApplicationContext<Context>(), Dispatchers.IO)

    private fun scoped(f: VaultFixture, library: LibraryRepository, token: VaultSessionToken) = NotesSession(
        f.repository, VaultLinkedNotes(f.db, f.session, f.repository, library),
        VaultNoteSearch(f.repository, f.session, Dispatchers.IO),
        VaultNoteExport(f.repository, f.session, Dispatchers.IO), token)

    private fun page() = InkPage(strokes = listOf(InkStroke(InkTool.PEN, InkWidth.MEDIUM,
        listOf(InkPoint(100f, 400f, 0.2f), InkPoint(900f, 400f, 0.8f)))))
}
