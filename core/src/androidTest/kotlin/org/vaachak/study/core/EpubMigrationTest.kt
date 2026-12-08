package org.vaachak.study.core

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EpubMigrationTest {
    @Test fun migratesRealVersionTwoSchemaWithoutLosingData() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-v2-${UUID.randomUUID()}.db"
        val path = context.getDatabasePath(name)
        check(path.parentFile?.let { it.isDirectory || it.mkdirs() } == true)
        val profile = UUID.randomUUID().toString()
        val pdf = UUID.randomUUID().toString()
        val epub = UUID.randomUUID().toString()
        val pdfHash = "a".repeat(64)
        val epubHash = "b".repeat(64)
        SQLiteDatabase.openOrCreateDatabase(path, null).use { old ->
            old.execSQL("CREATE TABLE profiles (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, " +
                "active INTEGER NOT NULL, goal TEXT NOT NULL)")
            old.execSQL("""CREATE TABLE documents (
                id TEXT NOT NULL, profileId TEXT NOT NULL, sha256 TEXT NOT NULL, format TEXT NOT NULL,
                filename TEXT NOT NULL, title TEXT NOT NULL, author TEXT, sizeBytes INTEGER NOT NULL,
                addedAt INTEGER NOT NULL, pendingRemoval INTEGER NOT NULL, readingPosition TEXT,
                PRIMARY KEY(id), FOREIGN KEY(profileId) REFERENCES profiles(id)
                ON UPDATE NO ACTION ON DELETE RESTRICT)""".trimIndent())
            old.execSQL("CREATE UNIQUE INDEX index_documents_profileId_sha256 ON documents(profileId, sha256)")
            old.execSQL("INSERT INTO profiles VALUES (?, ?, ?, ?)",
                arrayOf<Any>(profile, "Migration", 1, "Preserve goal"))
            old.execSQL("INSERT INTO documents VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                arrayOf<Any>(pdf, profile, pdfHash, "PDF", "a.pdf", "PDF title", "Author", 100, 10, 0, "page:3"))
            old.execSQL("INSERT INTO documents VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                arrayOf<Any>(epub, profile, epubHash, "EPUB", "b.epub", "EPUB title", "Author", 200, 20, 0, "legacy"))
            old.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
            old.execSQL("INSERT INTO room_master_table VALUES (42, '1148b3be0992b58310a84c820875c8c2')")
            old.version = 2
        }
        val db = Room.databaseBuilder(context, StudyDatabase::class.java, name)
            .addMigrations(StudyDatabase.MIGRATION_1_2, StudyDatabase.MIGRATION_2_3).build()
        try {
            assertEquals(Profile(profile, "Migration", true, "Preserve goal"), db.profiles().observe().first().single())
            assertEquals(LibraryDocument(pdf, profile, pdfHash, "PDF", "a.pdf", "PDF title", "Author", 100, 10,
                readingPosition = "page:3"), db.library().find(profile, pdf))
            assertEquals(LibraryDocument(epub, profile, epubHash, "EPUB", "b.epub", "EPUB title", "Author", 200, 20,
                readingPosition = "legacy"), db.library().find(profile, epub))
            assertTrue(db.epubBookmarks().list(profile, epub, epubHash).isEmpty())
            val bookmark = EpubBookmark(UUID.randomUUID().toString(), epub, profile, epubHash, "synthetic-db-test", 30)
            db.epubBookmarks().insert(bookmark)
            assertEquals(listOf(bookmark), db.epubBookmarks().list(profile, epub, epubHash))
            db.library().markRemoval(profile, epub)
            assertEquals(1, db.library().finishRemoval(profile, epub))
            assertTrue(db.epubBookmarks().list(profile, epub, epubHash).isEmpty())
            assertEquals("page:3", db.library().find(profile, pdf)?.readingPosition)
        } finally { db.close(); context.deleteDatabase(name) }
        Unit
    }
}
