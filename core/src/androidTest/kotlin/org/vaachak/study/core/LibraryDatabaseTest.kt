package org.vaachak.study.core

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class LibraryDatabaseTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun migrationPreservesProfilesAndGoals() = runBlocking {
        val name = "migration-${UUID.randomUUID()}.db"
        val path = context.getDatabasePath(name)
        check(path.parentFile?.let { it.isDirectory || it.mkdirs() } == true)
        val id = UUID.randomUUID().toString()
        SQLiteDatabase.openOrCreateDatabase(path, null).use { old ->
            old.execSQL("CREATE TABLE profiles (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, " +
                "active INTEGER NOT NULL, goal TEXT NOT NULL)")
            old.execSQL("INSERT INTO profiles VALUES (?, ?, ?, ?)", arrayOf<Any>(id, "Original", 1, "Preserve goal"))
            old.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
            old.execSQL("INSERT INTO room_master_table VALUES (42, '58d45e716fc2e2bfb7922d964d7de0a4')")
            old.version = 1
        }
        val db = Room.databaseBuilder(context, StudyDatabase::class.java, name)
            .addMigrations(StudyDatabase.MIGRATION_1_2, StudyDatabase.MIGRATION_2_3,
                StudyDatabase.MIGRATION_3_4, StudyDatabase.MIGRATION_4_5, StudyDatabase.MIGRATION_5_6).build()
        try {
            val profile = db.profiles().observe().first().single()
            assertEquals(Profile(id, "Original", true, "Preserve goal"), profile)
            assertTrue(db.library().observe(id).first().isEmpty())
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
        Unit
    }

    @Test fun importDuplicateIsolationPositionAndRemoval() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, StudyDatabase::class.java).build()
        val a = UUID.randomUUID().toString()
        val b = UUID.randomUUID().toString()
        val root = File(context.noBackupFilesDir, "study-documents-v1")
        val repository = LibraryRepository(db, context, Dispatchers.IO)
        val source = asset("text.pdf")
        try {
            db.profiles().insert(Profile(a, "A", true))
            db.profiles().insert(Profile(b, "B", false))
            val first = repository.importStream(a, "original.pdf") { source.inputStream() } as ImportResult.Added
            val entry = first.document
            val local = File(File(root, a), "${entry.id}.document")
            assertArrayEquals(source, local.readBytes())
            val duplicate = repository.importStream(a, "renamed.pdf") { source.inputStream() } as ImportResult.Duplicate
            assertEquals(entry.id, duplicate.document.id)
            repository.savePosition(a, entry.id, "page:3")
            assertEquals("page:3", db.library().find(a, entry.id)?.readingPosition)
            assertTrue(repository.observe(b).first().isEmpty())
            db.profiles().activate(b)
            assertThrows(ImportFailure::class.java) { runBlocking { repository.remove(a, entry.id) } }
            val second = repository.importStream(b, "fake.epub") { source.inputStream() } as ImportResult.Added
            assertEquals("PDF", second.document.format)
            assertFalse(entry.id == second.document.id)
            repository.remove(b, second.document.id)
            assertTrue(local.exists())
            db.profiles().activate(a)
            repository.remove(a, entry.id)
            assertNull(db.library().find(a, entry.id))
            assertFalse(local.exists())
        } finally {
            db.close()
            File(root, a).deleteRecursively()
            File(root, b).deleteRecursively()
        }
        Unit
    }

    @Test fun validatesEpubAndRejectsMalformedInputWithoutPublishedFiles() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, StudyDatabase::class.java).build()
        val id = UUID.randomUUID().toString()
        val directory = File(context.noBackupFilesDir, "study-documents-v1/$id")
        val repository = LibraryRepository(db, context, Dispatchers.IO)
        try {
            db.profiles().insert(Profile(id, "Validation", true))
            val invalid = listOf(
                "invalid.pdf", "locked.pdf", "bad.epub", "unsafe.epub", "dtd.epub", "missing-spine.epub",
            )
            for (name in invalid) {
                assertThrows(ImportFailure::class.java) { runBlocking {
                    repository.importStream(id, name) { asset(name).inputStream() }
                } }
                assertTrue(repository.observe(id).first().isEmpty())
                assertTrue(directory.listFiles()?.isEmpty() == true)
            }
            val imported = repository.importStream(id, "book.pdf") {
                asset("book.epub").inputStream()
            } as ImportResult.Added
            assertEquals("EPUB", imported.document.format)
            assertEquals("Synthetic Study Book", imported.document.title)
            assertEquals("Test Author", imported.document.author)
            val orphan = File(directory, "${UUID.randomUUID()}.part").apply { writeText("staged") }
            repository.importStream(id, "book.epub") { asset("book.epub").inputStream() }
            assertFalse(orphan.exists())
            // Simulate the process stopping after the removal marker was committed.
            db.library().markRemoval(id, imported.document.id)
            assertTrue(repository.observe(id).first().single().pendingRemoval)
            repository.remove(id, imported.document.id)
            assertTrue(directory.listFiles()?.isEmpty() == true)
        } finally {
            db.close()
            directory.deleteRecursively()
        }
        Unit
    }

    private fun asset(name: String): ByteArray = androidx.test.platform.app.InstrumentationRegistry
        .getInstrumentation().context.assets.open("s02/$name").use { it.readBytes() }
}
