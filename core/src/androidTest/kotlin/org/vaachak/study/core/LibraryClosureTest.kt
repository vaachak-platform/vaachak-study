package org.vaachak.study.core

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LibraryClosureTest {
    @Test fun workspacesAndMetadataAreProfileBoundAndPreserveFiles() = runBlocking {
        ClosureFixture().use { fixture ->
            fixture.initialize()
            val organizer = fixture.repository.organizer
            val document = fixture.importDocument("s02/text.pdf")
            val first = organizer.create(fixture.a, "  Physics  ")
            val second = organizer.create(fixture.a, "Exam")
            assertEquals("Physics", first.name)
            organizer.rename(fixture.a, first.id, "Mechanics")
            organizer.setMember(fixture.a, first.id, document.id, true)
            organizer.setMember(fixture.a, first.id, document.id, true)
            organizer.setMember(fixture.a, second.id, document.id, true)
            assertEquals(2, organizer.observe(fixture.a).first().members.size)
            organizer.setMember(fixture.a, first.id, document.id, false)
            assertTrue(organizer.observe(fixture.a).first().documents(first.id).isEmpty())
            assertEquals(setOf(document.id), organizer.observe(fixture.a).first().documents(second.id))
            organizer.editMetadata(fixture.a, document.id, "Revised title", "New author")
            val edited = document.copy(title = "Revised title", author = "New author")
            assertEquals(edited, fixture.db.library().find(fixture.a, document.id))
            assertArrayEquals(fixture.asset("s02/text.pdf"), fixture.file(document).readBytes())
            organizer.editMetadata(fixture.a, document.id, "Revised title", "")
            assertEquals(edited.copy(author = null), fixture.db.library().find(fixture.a, document.id))
            verifyIsolation(fixture, document, second)
            organizer.delete(fixture.a, first.id)
            assertTrue(fixture.file(document).isFile)
            fixture.repository.remove(fixture.a, document.id)
            assertTrue(organizer.observe(fixture.a).first().members.isEmpty())
            organizer.delete(fixture.a, second.id)
            assertTrue(organizer.observe(fixture.a).first().workspaces.isEmpty())
        }
    }

    @Test fun restoresOnlyIdenticalMissingEditionAndKeepsProgressAndBookmarks() = runBlocking {
        ClosureFixture().use { fixture ->
            fixture.initialize()
            val pdf = fixture.importDocument("s02/text.pdf")
            fixture.repository.savePosition(fixture.a, pdf.id, "pdf:v1:2")
            fixture.repository.openPdf(fixture.a, pdf.id).use { it.setBookmark(2, true) }
            val workspace = fixture.repository.organizer.create(fixture.a, "Research")
            fixture.repository.organizer.setMember(fixture.a, workspace.id, pdf.id, true)
            verifyRestore(fixture, pdf, "s02/text.pdf")
            fixture.repository.openPdf(fixture.a, pdf.id).use { session ->
                assertEquals(2, session.initialPage)
                assertEquals(listOf(2), session.bookmarks())
            }
            assertEquals(setOf(pdf.id), fixture.repository.organizer.observe(fixture.a).first().documents(workspace.id))
            val epub = fixture.importDocument("s024d/long.epub")
            verifyRestore(fixture, epub, "s024d/long.epub")
            fixture.repository.openEpub(epub).let { session -> session.close() }
        }
    }

    @Test fun textRangeRoundTripsOnlyForAuthorizedUnchangedExtractedPage() = runBlocking {
        ClosureFixture().use { fixture ->
            fixture.initialize()
            val document = fixture.importDocument("s02/text.pdf")
            fixture.repository.openPdf(fixture.a, document.id).use { session ->
                if (session.textAvailable) verifyTextRange(fixture, session)
                else rejectsClosure { session.textRanges.capture(PdfPageText(0, "word", false), 0, 4) }
            }
        }
    }

    private suspend fun verifyIsolation(fixture: ClosureFixture, document: LibraryDocument, workspace: Workspace) {
        val organizer = fixture.repository.organizer
        fixture.db.profiles().activate(fixture.b)
        assertTrue(organizer.observe(fixture.a).first().workspaces.isEmpty())
        assertTrue(organizer.observe(fixture.b).first().members.isEmpty())
        val other = organizer.create(fixture.b, "Other")
        rejectsClosure { organizer.rename(fixture.a, workspace.id, "Wrong") }
        rejectsClosure { organizer.delete(fixture.b, workspace.id) }
        rejectsClosure { organizer.setMember(fixture.b, other.id, document.id, true) }
        rejectsClosure { organizer.setMember(fixture.b, workspace.id, document.id, true) }
        rejectsClosure { organizer.editMetadata(fixture.b, document.id, "Wrong", "") }
        rejectsClosure { organizer.editMetadata(fixture.a, document.id, "Wrong", "") }
        organizer.delete(fixture.b, other.id)
        fixture.db.profiles().activate(fixture.a)
        rejectsClosure { organizer.editMetadata(fixture.a, document.id, "  ", "") }
        fixture.db.library().markRemoval(fixture.a, document.id)
        rejectsClosure { organizer.setMember(fixture.a, workspace.id, document.id, false) }
        rejectsClosure { organizer.editMetadata(fixture.a, document.id, "Pending", "") }
    }

    private suspend fun verifyRestore(fixture: ClosureFixture, document: LibraryDocument, name: String) {
        val relink = fixture.repository.relink
        val source = fixture.asset(name)
        val before = fixture.db.library().find(fixture.a, document.id)
        val file = fixture.file(document)
        rejectsClosure { relink.restoreStream(fixture.a, document.id) { source.inputStream() } }
        assertTrue(file.delete())
        val changed = source.copyOf().apply { this[lastIndex] = (this[lastIndex].toInt() xor 1).toByte() }
        rejectsClosure { relink.restoreStream(fixture.a, document.id) { changed.inputStream() } }
        rejectsClosure { relink.restoreStream(fixture.a, document.id) { (source + 0.toByte()).inputStream() } }
        fixture.db.profiles().activate(fixture.b)
        rejectsClosure { relink.restoreStream(fixture.a, document.id) { source.inputStream() } }
        fixture.db.profiles().activate(fixture.a)
        rejectsClosure { relink.restoreStream(fixture.a, document.id) {
            runBlocking { fixture.db.profiles().activate(fixture.b) }
            source.inputStream()
        } }
        fixture.db.profiles().activate(fixture.a)
        assertFalse(file.exists())
        assertTrue(file.parentFile?.listFiles()?.none { it.name.endsWith(".part") } == true)
        relink.restoreStream(fixture.a, document.id) { source.inputStream() }
        assertArrayEquals(source, file.readBytes())
        assertEquals(before, fixture.db.library().find(fixture.a, document.id))
    }

    private suspend fun verifyTextRange(fixture: ClosureFixture, session: PdfReaderSession) {
        val page = session.pageText(0)
        val start = page.text.indexOfFirst { !it.isWhitespace() }
        val end = start + 1
        val range = session.textRanges.capture(page, start, end)
        assertEquals(page.text.substring(start, end), session.textRanges.resolve(range))
        assertThrows(IllegalArgumentException::class.java) { runBlocking {
            session.textRanges.capture(page.copy(text = page.text + "!"), start, end)
        } }
        fixture.db.profiles().activate(fixture.b)
        rejectsClosure { session.textRanges.resolve(range) }
        fixture.db.profiles().activate(fixture.a)
        session.close()
        rejectsClosure { session.textRanges.resolve(range) }
    }
}

private fun rejectsClosure(action: suspend () -> Unit) {
    assertThrows(ImportFailure::class.java) { runBlocking { action() } }
}

private class ClosureFixture : AutoCloseable {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    val db = Room.inMemoryDatabaseBuilder(context, StudyDatabase::class.java).build()
    val repository = LibraryRepository(db, context, Dispatchers.IO)
    val a = UUID.randomUUID().toString()
    val b = UUID.randomUUID().toString()
    private val root = File(context.noBackupFilesDir, "study-documents-v1")

    suspend fun initialize() {
        db.profiles().insert(Profile(a, "A", true))
        db.profiles().insert(Profile(b, "B", false))
    }

    fun asset(name: String) = InstrumentationRegistry.getInstrumentation().context.assets.open(name)
        .use { it.readBytes() }

    suspend fun importDocument(name: String) = (repository.importStream(a, name.substringAfterLast('/')) {
        asset(name).inputStream()
    } as ImportResult.Added).document

    fun file(document: LibraryDocument) = File(File(root, document.profileId), "${document.id}.document")

    override fun close() {
        db.close()
        File(root, a).deleteRecursively()
        File(root, b).deleteRecursively()
    }
}
