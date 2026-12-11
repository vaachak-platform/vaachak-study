package org.vaachak.study.core.vault

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.File
import org.vaachak.study.core.ImportFailure
import org.vaachak.study.core.LibraryDocument
import java.io.OutputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.vaachak.study.core.EpubTarget
import org.vaachak.study.core.ImportResult
import org.vaachak.study.core.LibraryRepository
import org.vaachak.study.core.ReaderSourceAnchor

@RunWith(AndroidJUnit4::class)
class VaultIntegratedNotesTest {
    @Test fun pdfAnchorEditResolveAndRemoval() = runBlocking {
        VaultFixture().use { f ->
            val token = f.initialize()
            val library = library(f)
            val document = importFixture(library, f, "s02/text.pdf")
            val notebook = f.repository.createNotebook(token, "Synthetic")
            val linked = VaultLinkedNotes(f.db, f.session, f.repository, library)
            try {
                val note = library.openPdf(document.profileId, document.id).use {
                    linked.createPdf(token, notebook, NoteText("Title", "Body"), it, 0)
                }
                assertEquals(0, (linked.resolve(token, note) as NoteSourceResolution.Pdf).page)
                val access = scoped(f, linked, token)
                val source = access.source(note) as NotesSource.Available
                assertEquals(0, (source.anchor as ReaderSourceAnchor.Pdf).page)
                verifyExactRestore(library, document, access, note)
                val anchor = library.openPdf(document.profileId, document.id).use { it.anchor(1) }
                val reopened = linked.createFromAnchor(token, notebook, NoteText("Reopened", "Text"), anchor)
                assertEquals(1, (linked.resolve(token, reopened) as NoteSourceResolution.Pdf).page)
                rejects<IllegalArgumentException> {
                    linked.createFromAnchor(token, notebook, NoteText("Wrong", ""),
                        ReaderSourceAnchor.Pdf(anchor.edition.copy(profileId = f.other.toString()), 1))
                }
                assertEquals(2L, linked.edit(token, note, 1, NoteText("Edited", "Body")))
                library.remove(document.profileId, document.id)
                assertEquals(NoteSourceResolution.Missing, linked.resolve(token, note))
                assertEquals(NotesSource.Missing, access.source(note))
                assertEquals("Edited", f.repository.readNote(token, note)?.payload?.title)
            } finally {
                if (f.db.library().find(document.profileId, document.id) != null) {
                    library.remove(document.profileId, document.id)
                }
            }
        }
    }

    @Test fun epubAnchorResolvesThroughAdmittedSession() = runBlocking {
        VaultFixture().use { f ->
            val token = f.initialize()
            val library = library(f)
            val document = importFixture(library, f, "s024d/long.epub")
            val notebook = f.repository.createNotebook(token, "Synthetic")
            val linked = VaultLinkedNotes(f.db, f.session, f.repository, library)
            try {
                val reader = library.openEpub(document)
                val note = try {
                    linked.createEpub(token, notebook, NoteText("Title", "Body"), reader, EpubTarget(0))
                } finally { reader.close() }
                assertEquals(0, (linked.resolve(token, note) as NoteSourceResolution.Epub).target.chapter)
                val resolved = scoped(f, linked, token).source(note) as NotesSource.Available
                assertTrue(resolved.anchor is ReaderSourceAnchor.Epub)
                val source = library.openEpub(document)
                val anchor = try { source.source.anchor(EpubTarget(1)) } finally { source.close() }
                val reopened = linked.createFromAnchor(token, notebook, NoteText("Reopened", "Text"), anchor)
                assertEquals(1, (linked.resolve(token, reopened) as NoteSourceResolution.Epub).target.chapter)
            } finally { library.remove(document.profileId, document.id) }
        }
    }

    @Test fun boundedSearchAndExplicitExport() = runBlocking {
        VaultFixture().use { f ->
            val token = f.initialize()
            val notebook = f.repository.createNotebook(token, "Synthetic")
            val canary = "synthetic-needle-${UUID.randomUUID()}"
            val note = f.repository.createNote(token, notebook, VaultPayload("Title", body = "$canary CAFE\u0301"))
            val search = VaultNoteSearch(f.repository, f.session, Dispatchers.IO)
            assertEquals(note, search.find(token, "café").hits.single().id)
            val export = VaultNoteExport(f.repository, f.session, Dispatchers.IO)
            val output = ByteArrayOutputStream()
            export.write(token, note, 1, NoteExportFormat.TEXT) { output }
            assertTrue(output.toString("UTF-8").contains(canary))
            f.assertNoCanary(canary)
            f.session.invalidate()
            rejects<VaultSessionExpired> { search.find(token, "café") }
            rejects<VaultSessionExpired> {
                export.write(token, note, 1, NoteExportFormat.TEXT) { error("Revoked export opened") }
            }
        }
    }

    @Test fun emptyNotebookDeletionRequiresRevision() = runBlocking {
        VaultFixture().use { f ->
            val token = f.initialize()
            val notebook = f.repository.createNotebook(token, "Synthetic")
            val note = f.repository.createNote(token, notebook, VaultPayload("Title"))
            rejects<VaultNotebookNotEmpty> { f.repository.deleteNotebook(token, notebook, 1) }
            f.repository.deleteNote(token, note, 1)
            f.repository.renameNotebook(token, notebook, 1, "Renamed")
            rejects<VaultConflict> { f.repository.deleteNotebook(token, notebook, 1) }
            f.repository.deleteNotebook(token, notebook, 2)
            assertNull(f.repository.readNotebook(token, notebook))
        }
    }

    @Test fun searchReportsTruncatedResultsAndRejectsOtherProfile() = runBlocking {
        VaultFixture().use { f ->
            val token = f.initialize()
            val notebook = f.repository.createNotebook(token, "Synthetic")
            repeat(21) { f.repository.createNote(token, notebook, VaultPayload("Needle $it")) }
            val search = VaultNoteSearch(f.repository, f.session, Dispatchers.IO)
            val result = search.find(token, "needle")
            assertEquals(20, result.hits.size)
            assertTrue(result.incomplete)
            f.db.profiles().activate(f.other.toString())
            f.active = f.other
            rejects<VaultSessionExpired> { search.find(token, "needle") }
            assertTrue(search.find(f.session.begin(f.other), "needle").hits.isEmpty())
        }
    }

    @Test fun exportRevisionAndRevocationNeverReportSuccess() = runBlocking {
        VaultFixture().use { f ->
            val token = f.initialize()
            val notebook = f.repository.createNotebook(token, "Synthetic")
            val note = f.repository.createNote(token, notebook, VaultPayload("Title", body = "x".repeat(8192)))
            val export = VaultNoteExport(f.repository, f.session, Dispatchers.IO)
            rejects<VaultConflict> {
                export.write(token, note, 2, NoteExportFormat.TEXT) { error("Stale export opened") }
            }
            rejects<IOException> {
                export.write(token, note, 1, NoteExportFormat.TEXT) { FailingSink() }
            }
            val sink = RevokingSink(f.session)
            rejects<VaultSessionExpired> { export.write(token, note, 1, NoteExportFormat.TEXT) { sink } }
            assertTrue(sink.closed && sink.written in 1..4096)
        }
    }

    private suspend fun verifyExactRestore(library: LibraryRepository, document: LibraryDocument,
                                           access: NotesSession, note: UUID) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val copy = File(context.noBackupFilesDir,
            "study-documents-v1/${document.profileId}/${document.id}.document")
        assertTrue(copy.delete())
        assertEquals(NotesSource.Unavailable, access.source(note))
        rejects<ImportFailure> {
            library.relink.restoreStream(document.profileId, document.id) {
                "Different synthetic edition".byteInputStream()
            }
        }
        assertEquals(NotesSource.Unavailable, access.source(note))
        library.relink.restoreStream(document.profileId, document.id) {
            InstrumentationRegistry.getInstrumentation().context.assets.open("s02/text.pdf")
        }
        val restored = access.source(note) as NotesSource.Available
        assertEquals(0, (restored.anchor as ReaderSourceAnchor.Pdf).page)
    }

    private class FailingSink : OutputStream() {
        override fun write(b: Int) { throw IOException("Synthetic provider failure") }
    }

    private class RevokingSink(private val session: VaultSession) : OutputStream() {
        var written = 0
            private set
        var closed = false
            private set
        override fun write(b: Int) { error("Expected bounded write") }
        override fun write(b: ByteArray, off: Int, len: Int) {
            written += len
            session.invalidate()
        }
        override fun close() { closed = true }
    }

    private fun scoped(f: VaultFixture, linked: VaultLinkedNotes, token: VaultSessionToken) = NotesSession(
        f.repository, linked, VaultNoteSearch(f.repository, f.session, Dispatchers.IO),
        VaultNoteExport(f.repository, f.session, Dispatchers.IO), token)

    private fun library(f: VaultFixture) = LibraryRepository(f.db,
        ApplicationProvider.getApplicationContext<Context>(), Dispatchers.IO)

    private suspend fun importFixture(library: LibraryRepository, f: VaultFixture, asset: String) =
        (library.importStream(f.profile.toString(), asset.substringAfterLast('/')) {
            InstrumentationRegistry.getInstrumentation().context.assets.open(asset)
        } as ImportResult.Added).document
}
