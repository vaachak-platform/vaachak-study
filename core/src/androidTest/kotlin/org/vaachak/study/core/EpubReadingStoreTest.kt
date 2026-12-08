package org.vaachak.study.core

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EpubReadingStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val spine = setOf("OPS/one.xhtml", "OPS/two.xhtml")
    private val root = File(context.noBackupFilesDir, "study-documents-v1")
    private val profile = UUID.randomUUID().toString()
    private val other = UUID.randomUUID().toString()

    private fun asset(name: String) = InstrumentationRegistry.getInstrumentation().context.assets.open("s024/$name")

    private fun location(name: String = "epub2") = EpubLocation("OPS/two.xhtml",
        asset("$name-locator.json").bufferedReader().use { it.readText().trim() })

    private suspend fun book(
        repo: LibraryRepository,
        name: String = "epub2",
        owner: String = profile,
    ): LibraryDocument =
        (repo.importStream(owner, "$name.epub") { asset("$name.epub") } as ImportResult.Added).document

    private suspend fun profiles(db: StudyDatabase) {
        db.profiles().insert(Profile(profile, "EPUB profile", true))
        db.profiles().insert(Profile(other, "Other profile", false))
    }

    private fun cleanup() {
        File(root, profile).deleteRecursively()
        File(root, other).deleteRecursively()
    }

    @Test fun actualImportPersistentResumeAndBookmarksSurviveReopen() = runBlocking {
        val name = "epub-state-${UUID.randomUUID()}.db"
        fun open() = Room.databaseBuilder(context, StudyDatabase::class.java, name).build()
        var db = open()
        try {
            profiles(db)
            val repo = LibraryRepository(db, context, Dispatchers.IO)
            val document = book(repo)
            val store = repo.epubReading
            val scope = store.authorize(profile, document.id)
            assertEquals(EpubReadingState(EpubResume.Empty, emptyList()), store.load(scope, spine))
            val position = location()
            store.save(scope, spine, position)
            val id = store.addBookmark(scope, spine, position)
            assertEquals(id, store.addBookmark(scope, spine, position))
            val record = db.library().find(profile, document.id)?.readingPosition
            assertEquals(EpubLocatorCodec.encode(scope, spine, position), record)
            assertTrue(record!!.startsWith("epub:v1:strict-epub-v1:"))
            db.close()
            db = open()
            val reopened = LibraryRepository(db, context, Dispatchers.IO)
            val restored = reopened.epubReading.authorize(profile, document.id)
            assertEquals(scope, restored)
            assertEquals(EpubReadingState(EpubResume.Saved(position), listOf(EpubSavedBookmark(id,
                EpubResume.Saved(position)))), reopened.epubReading.load(restored, spine))
            assertTrue(reopened.epubReading.removeBookmark(restored, id))
            assertFalse(reopened.epubReading.removeBookmark(restored, id))
            assertTrue(reopened.epubReading.load(restored, spine).bookmarks.isEmpty())
            assertEquals(EpubResume.Saved(position), reopened.epubReading.load(restored, spine).resume)
            val another = reopened.epubReading.addBookmark(restored, spine, position)
            reopened.remove(profile, document.id)
            assertTrue(db.epubBookmarks().list(profile, document.id, document.sha256).isEmpty())
            assertFalse(db.epubBookmarks().list(profile, document.id, document.sha256).any { it.id == another })
        } finally {
            db.close()
            context.deleteDatabase(name)
            cleanup()
        }
        Unit
    }

    @Test fun rejectsWrongProfileDocumentAndEditionWithoutChangingRecords() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, StudyDatabase::class.java).build()
        try {
            profiles(db)
            val repo = LibraryRepository(db, context, Dispatchers.IO)
            val first = book(repo)
            val second = book(repo, "epub3")
            val store = repo.epubReading
            val a = store.authorize(profile, first.id)
            val b = store.authorize(profile, second.id)
            store.save(a, spine, location())
            val id = store.addBookmark(a, spine, location())
            val original = store.load(a, spine)
            assertFalse(store.removeBookmark(b, id))
            assertThrows(ImportFailure::class.java) {
                runBlocking { store.load(a.copy(sha256 = "0".repeat(64)), spine) }
            }
            db.profiles().activate(other)
            assertThrows(ImportFailure::class.java) { runBlocking { store.authorize(profile, first.id) } }
            assertThrows(ImportFailure::class.java) { runBlocking { store.authorize(other, first.id) } }
            assertThrows(ImportFailure::class.java) { runBlocking { store.load(a, spine) } }
            assertThrows(ImportFailure::class.java) { runBlocking { store.save(a, spine, location()) } }
            assertThrows(ImportFailure::class.java) { runBlocking { store.addBookmark(a, spine, location()) } }
            assertThrows(ImportFailure::class.java) { runBlocking { store.removeBookmark(a, id) } }
            val duplicate = book(repo, owner = other)
            assertEquals(first.sha256, duplicate.sha256)
            val own = store.authorize(other, duplicate.id)
            assertEquals(EpubReadingState(EpubResume.Empty, emptyList()), store.load(own, spine))
            assertFalse(store.removeBookmark(own, id))
            db.profiles().activate(profile)
            assertEquals(original, store.load(a, spine))
            assertTrue(store.load(b, spine).bookmarks.isEmpty())
        } finally { db.close(); cleanup() }
        Unit
    }

    @Test fun rejectsMissingChangedAndPendingRemovalSources() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, StudyDatabase::class.java).build()
        try {
            profiles(db)
            val repo = LibraryRepository(db, context, Dispatchers.IO)
            val document = book(repo, "long")
            val store = repo.epubReading
            val scope = store.authorize(profile, document.id)
            store.save(scope, spine, location("long"))
            val record = db.library().find(profile, document.id)?.readingPosition
            val local = File(root, "$profile/${document.id}.document")
            val bytes = local.readBytes()
            local.writeBytes(bytes.reversedArray())
            assertThrows(ImportFailure::class.java) { runBlocking { store.authorize(profile, document.id) } }
            assertThrows(ImportFailure::class.java) { runBlocking { store.save(scope, spine, location("long")) } }
            assertEquals(record, db.library().find(profile, document.id)?.readingPosition)
            local.delete()
            assertThrows(ImportFailure::class.java) { runBlocking { store.load(scope, spine) } }
            local.writeBytes(bytes)
            assertEquals(EpubResume.Saved(location("long")), store.load(scope, spine).resume)
            db.library().markRemoval(profile, document.id)
            assertThrows(ImportFailure::class.java) { runBlocking { store.authorize(profile, document.id) } }
            assertThrows(ImportFailure::class.java) {
                runBlocking { store.addBookmark(scope, spine, location("long")) }
            }
        } finally { db.close(); cleanup() }
        Unit
    }

    @Test fun invalidLocatorDoesNotOverwriteAndLegacyPositionRemainsRecoverable() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, StudyDatabase::class.java).build()
        try {
            profiles(db)
            val repo = LibraryRepository(db, context, Dispatchers.IO)
            val document = book(repo)
            val store = repo.epubReading
            val scope = store.authorize(profile, document.id)
            val position = location()
            store.save(scope, spine, position)
            val original = store.load(scope, spine)
            val badPayloads = listOf("{}", "[]", "not-json", position.json + "garbage", "[".repeat(33) + "]".repeat(33),
                "/* comment */" + position.json,
                """{"href":"OPS/one.xhtml","type":"application/xhtml+xml","locations":""" +
                    """{"position":1,"progression":0,"totalProgression":0}}""",
                """{"href":"OPS/two.xhtml","type":"application/xhtml+xml","locations":{}}""",
                """{"href":"OPS/two.xhtml","type":"application/xhtml+xml","locations":""" +
                    """{"position":-1,"progression":2,"totalProgression":0}}""",
                """{"href":"OPS/two.xhtml","type":"application/xhtml+xml","locations":""" +
                    """{"position":1.5,"progression":0,"totalProgression":0}}""")
            for (bad in badPayloads) {
                assertThrows(IllegalArgumentException::class.java) {
                    runBlocking { store.save(scope, spine, position.copy(json = bad)) }
                }
                assertThrows(IllegalArgumentException::class.java) {
                    runBlocking { store.addBookmark(scope, spine, position.copy(json = bad)) }
                }
            }
            assertEquals(original, store.load(scope, spine))
            assertEquals(EpubResume.Invalid, store.load(scope, setOf("OPS/one.xhtml")).resume)
            assertThrows(ImportFailure::class.java) {
                runBlocking { repo.savePosition(profile, document.id, "page:2") }
            }
            assertEquals(original, store.load(scope, spine))
            db.library().updatePosition(profile, document.id, "page:2") // Pre-v3 arbitrary saved value.
            assertEquals(EpubResume.Invalid, store.load(scope, spine).resume)
            assertEquals("page:2", db.library().find(profile, document.id)?.readingPosition)
            store.save(scope, spine, position)
            assertEquals(original, store.load(scope, spine))
        } finally { db.close(); cleanup() }
        Unit
    }

    @Test fun bookmarkLimitAndInvalidStoredBookmarkRecovery() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, StudyDatabase::class.java).build()
        try {
            profiles(db)
            val repo = LibraryRepository(db, context, Dispatchers.IO)
            val document = book(repo)
            val store = repo.epubReading
            val scope = store.authorize(profile, document.id)
            // Simulate a near-full persisted collection without repeating 255 full source hashes.
            repeat(255) { index ->
                db.epubBookmarks().insert(EpubBookmark(UUID.randomUUID().toString(), document.id, profile,
                    scope.sha256, "legacy-invalid-$index", index.toLong()))
            }
            val position = location()
            val id = store.addBookmark(scope, spine, position)
            assertEquals(id, store.addBookmark(scope, spine, position))
            val different = position.copy(json = position.json.replace("\"position\":7", "\"position\":8"))
            assertFalse(position == different)
            assertThrows(ImportFailure::class.java) { runBlocking { store.addBookmark(scope, spine, different) } }
            val state = store.load(scope, spine)
            assertEquals(256, state.bookmarks.size)
            assertEquals(255, state.bookmarks.count { it.resume == EpubResume.Invalid })
            assertTrue(store.removeBookmark(scope, state.bookmarks.first { it.resume == EpubResume.Invalid }.id))
            store.addBookmark(scope, spine, different)
            assertEquals(256, store.load(scope, spine).bookmarks.size)
        } finally { db.close(); cleanup() }
        Unit
    }
}
