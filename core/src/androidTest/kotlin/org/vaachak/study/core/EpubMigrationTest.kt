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
    @Test fun migratesRealVersionTwoSchemaWithoutLosingData() = runBlocking { verifyMigration(false) }

    @Test fun migratesVersionThreeWithoutLosingExistingBookmarks() = runBlocking { verifyMigration(true) }

    @Test fun migratesVersionFourWithBothBookmarkTypes() = runBlocking { verifyMigration(true, true) }

    private suspend fun verifyMigration(withEpubBookmark: Boolean, withPdfBookmark: Boolean = false) {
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
            if (withEpubBookmark) {
                seedVersionThree(old, epub, profile, epubHash)
                if (withPdfBookmark) seedVersionFour(old, pdf, profile, pdfHash)
            } else {
                old.execSQL("INSERT INTO room_master_table VALUES (42, '1148b3be0992b58310a84c820875c8c2')")
                old.version = 2
            }
        }
        val db = Room.databaseBuilder(context, StudyDatabase::class.java, name)
            .addMigrations(StudyDatabase.MIGRATION_1_2, StudyDatabase.MIGRATION_2_3,
                StudyDatabase.MIGRATION_3_4, StudyDatabase.MIGRATION_4_5, StudyDatabase.MIGRATION_5_6).build()
        try {
            assertEquals(Profile(profile, "Migration", true, "Preserve goal"), db.profiles().observe().first().single())
            assertEquals(LibraryDocument(pdf, profile, pdfHash, "PDF", "a.pdf", "PDF title", "Author", 100, 10,
                readingPosition = "page:3"), db.library().find(profile, pdf))
            assertEquals(LibraryDocument(epub, profile, epubHash, "EPUB", "b.epub", "EPUB title", "Author", 200, 20,
                readingPosition = "legacy"), db.library().find(profile, epub))
            val existing = db.epubBookmarks().list(profile, epub, epubHash)
            if (withEpubBookmark) {
                assertEquals("existing-epub-bookmark", existing.single().locator)
                assertEquals(1, db.epubBookmarks().remove(profile, epub, epubHash, epub))
            } else assertTrue(existing.isEmpty())
            val bookmark = EpubBookmark(UUID.randomUUID().toString(), epub, profile, epubHash, "synthetic-db-test", 30)
            db.epubBookmarks().insert(bookmark)
            assertEquals(listOf(bookmark), db.epubBookmarks().list(profile, epub, epubHash))
            db.library().markRemoval(profile, epub)
            assertEquals(1, db.library().finishRemoval(profile, epub))
            assertTrue(db.epubBookmarks().list(profile, epub, epubHash).isEmpty())
            verifyPdfBookmarkCascade(db, profile, pdf, pdfHash, withPdfBookmark)
        } finally { db.close(); context.deleteDatabase(name) }
    }

    private fun seedVersionThree(old: SQLiteDatabase, epub: String, profile: String, epubHash: String) {
        old.execSQL("""CREATE TABLE epub_bookmarks (
            id TEXT NOT NULL PRIMARY KEY, documentId TEXT NOT NULL, profileId TEXT NOT NULL,
            sourceSha256 TEXT NOT NULL, locator TEXT NOT NULL, addedAt INTEGER NOT NULL,
            FOREIGN KEY(documentId) REFERENCES documents(id) ON UPDATE NO ACTION ON DELETE CASCADE)"""
            .trimIndent())
        old.execSQL("CREATE INDEX index_epub_bookmarks_documentId_profileId_sourceSha256 " +
            "ON epub_bookmarks(documentId, profileId, sourceSha256)")
        old.execSQL("INSERT INTO epub_bookmarks VALUES (?, ?, ?, ?, ?, ?)",
            arrayOf<Any>(epub, epub, profile, epubHash, "existing-epub-bookmark", 29))
        old.execSQL("INSERT INTO room_master_table VALUES (42, '47bbbb40de8beaefe1fb7e48bce03636')")
        old.version = 3
    }

    private fun seedVersionFour(old: SQLiteDatabase, pdf: String, profile: String, pdfHash: String) {
        old.execSQL("""CREATE TABLE pdf_bookmarks (
            documentId TEXT NOT NULL, profileId TEXT NOT NULL, sourceSha256 TEXT NOT NULL, page INTEGER NOT NULL,
            PRIMARY KEY(documentId, profileId, sourceSha256, page),
            FOREIGN KEY(documentId) REFERENCES documents(id) ON UPDATE NO ACTION ON DELETE CASCADE)"""
            .trimIndent())
        old.execSQL("CREATE INDEX index_pdf_bookmarks_documentId ON pdf_bookmarks(documentId)")
        old.execSQL("INSERT INTO pdf_bookmarks VALUES (?, ?, ?, ?)", arrayOf<Any>(pdf, profile, pdfHash, 1))
        old.execSQL("UPDATE room_master_table SET identity_hash = '00d9f5e20e04acb3c1d36192f9f79488' WHERE id = 42")
        old.version = 4
    }

    private suspend fun verifyPdfBookmarkCascade(db: StudyDatabase, profile: String, pdf: String,
                                                 pdfHash: String, existing: Boolean) {
        assertEquals("page:3", db.library().find(profile, pdf)?.readingPosition)
        assertEquals(if (existing) listOf(1) else emptyList<Int>(), db.pdfBookmarks().pages(profile, pdf, pdfHash))
        val organizer = LibraryOrganizer(db)
        val workspace = organizer.create(profile, "Migrated workspace")
        organizer.setMember(profile, workspace.id, pdf, true)
        assertEquals(setOf(pdf), organizer.observe(profile).first().documents(workspace.id))
        val pdfBookmark = PdfBookmark(pdf, profile, pdfHash, 2)
        db.pdfBookmarks().insert(pdfBookmark)
        assertEquals(if (existing) listOf(1, 2) else listOf(2), db.pdfBookmarks().pages(profile, pdf, pdfHash))
        db.library().markRemoval(profile, pdf)
        assertEquals(1, db.library().finishRemoval(profile, pdf))
        assertTrue(db.pdfBookmarks().pages(profile, pdf, pdfHash).isEmpty())
        assertTrue(organizer.observe(profile).first().documents(workspace.id).isEmpty())
        organizer.delete(profile, workspace.id)
    }
}
