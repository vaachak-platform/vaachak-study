package org.vaachak.study.core.vault

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.vaachak.study.core.LibraryRepository

@RunWith(AndroidJUnit4::class)
class ProtectedNotesNativeTest {
    @Test fun bridgeRevokesAndReopensWithoutStalePublication() = runBlocking {
        VaultFixture().use { fixture ->
            fixture.initialize()
            withContext(Dispatchers.Main) {
                val lifecycle = VaultLifecycle()
                val access = bridge(fixture, lifecycle)
                var clears = 0
                val clear = { clears++; Unit }
                assertFalse(access.open(fixture.profile.toString(), clear))
                foreground(fixture, lifecycle)
                assertTrue(access.open(fixture.profile.toString(), clear))
                val notebook = success(access) { createNotebook("Synthetic") }
                val note = success(access) { createNote(notebook, NoteDraft("Private", "Body"), null) }
                assertEquals("Body", success(access) { note(note) }.draft.body)
                verifyRevocation(access, lifecycle)
                assertEquals(1, clears)
                foreground(fixture, lifecycle)
                assertTrue(access.open(fixture.profile.toString(), clear))
                assertEquals(note, success(access) { notes(notebook) }.items.single().id)
                access.close()
                assertEquals(2, clears)
            }
        }
    }

    @Test fun exportHandoffRequiresFreshProfileAndRevision() = runBlocking {
        VaultFixture().use { fixture ->
            fixture.initialize()
            withContext(Dispatchers.Main) {
                val lifecycle = VaultLifecycle()
                val access = bridge(fixture, lifecycle)
                foreground(fixture, lifecycle)
                assertTrue(access.open(fixture.profile.toString()) {})
                val notebook = success(access) { createNotebook("Synthetic") }
                val note = success(access) { createNote(notebook, NoteDraft("Title", "Synthetic text"), null) }
                val ticket = NoteExportTicket(fixture.profile, note, 1, NotesExportType.MARKDOWN)
                access.close()
                assertFalse(access.guarded { error("Revoked lease accepted") })
                assertTrue(access.open(fixture.profile.toString()) {})
                val output = ByteArrayOutputStream()
                success(access) { write(ticket) { output } }
                assertTrue(output.toString("UTF-8").contains("    Synthetic text"))
                success(access) { updateNote(note, 1, NoteDraft("New title", "Updated")) }
                assertEquals(NotesFailure.CONFLICT, failure(access) { write(ticket) { error("Stale write") } })
                val wrong = NoteExportTicket(UUID.randomUUID(), note, 2, NotesExportType.TEXT)
                assertEquals(NotesFailure.INVALID, failure(access) { write(wrong) { error("Wrong profile write") } })
                access.close()
            }
        }
    }

    @Test fun scopedCollectionsSearchAndPlaintextFailure() = runBlocking {
        VaultFixture().use { fixture ->
            fixture.initialize()
            withContext(Dispatchers.Main) {
                val lifecycle = VaultLifecycle()
                val access = bridge(fixture, lifecycle)
                foreground(fixture, lifecycle)
                assertTrue(access.open(fixture.profile.toString()) {})
                try {
                    val notebook = success(access) { createNotebook("Synthetic collection") }
                    val note = success(access) { createNote(notebook, NoteDraft("Needle", "CAFÉ"), null) }
                    assertEquals(notebook, success(access) { notebook(notebook) }.id)
                    assertEquals(note, success(access) { find("cafe\u0301") }.items.single().id)
                    assertFalse(success(access) { find("not present") }.incomplete)
                    assertTrue(success(access) { find("not present") }.items.isEmpty())
                    assertEquals(NotesSource.Standalone, success(access) { source(note) })
                    assertEquals(NotesFailure.UNAVAILABLE, failure(access) { note(UUID.randomUUID()); Unit })
                    val ticket = NoteExportTicket(fixture.profile, note, 1, NotesExportType.TEXT)
                    val output = ByteArrayOutputStream()
                    success(access) { write(ticket) { output } }
                    assertTrue(output.toString("UTF-8").contains("CAFÉ"))
                    assertEquals(NotesFailure.FAILED, failure(access) {
                        write(ticket) { throw java.io.IOException("Synthetic destination unavailable") }
                    })
                    success(access) { deleteNote(note, 1) }
                    success(access) { renameNotebook(notebook, 1, "Renamed") }
                    assertEquals("Renamed", success(access) { notebook(notebook) }.title)
                    success(access) { deleteNotebook(notebook, 2) }
                    assertTrue(success(access) { notebooks() }.items.isEmpty())
                } finally { access.close() }
            }
        }
    }

    private suspend fun verifyRevocation(access: ProtectedNotes, lifecycle: VaultLifecycle) {
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var published = false
        access.run({ entered.complete(Unit); release.await() }, { published = true }, { published = true })
        withTimeout(TIMEOUT_MS) { entered.await() }
        lifecycle.background()
        release.complete(Unit)
        yield()
        assertFalse(published)
        assertFalse(access.guarded { error("Closed lease accepted") })
    }

    private fun foreground(fixture: VaultFixture, lifecycle: VaultLifecycle) {
        lifecycle.foreground { VaultEligibility(fixture.active, true, true, false) }
    }

    private fun bridge(fixture: VaultFixture, lifecycle: VaultLifecycle): ProtectedNotes {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val library = LibraryRepository(fixture.db, context, Dispatchers.IO)
        return ProtectedNotes(fixture.db, lifecycle, library, Dispatchers.IO)
    }

    private suspend fun <T> success(access: ProtectedNotes, action: suspend NotesSession.() -> T): T {
        val result = CompletableDeferred<T>()
        access.run(action, { result.complete(it) },
            { result.completeExceptionally(IllegalStateException(it.name)) })
        return withTimeout(TIMEOUT_MS) { result.await() }
    }

    private suspend fun failure(access: ProtectedNotes, action: suspend NotesSession.() -> Unit): NotesFailure {
        val result = CompletableDeferred<NotesFailure>()
        access.run(action, { result.completeExceptionally(IllegalStateException("Unexpected success")) },
            { result.complete(it) })
        return withTimeout(TIMEOUT_MS) { result.await() }
    }

    private companion object { const val TIMEOUT_MS = 30_000L }
}
