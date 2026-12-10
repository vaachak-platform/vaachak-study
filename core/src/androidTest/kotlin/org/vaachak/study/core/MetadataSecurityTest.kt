package org.vaachak.study.core

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import java.security.KeyStore
import java.util.UUID
import javax.crypto.AEADBadTagException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.vaachak.study.core.vault.VaultCanaryInspector

@RunWith(AndroidJUnit4::class)
class MetadataSecurityTest {
    private companion object { const val BULK_DOCUMENT_COUNT = 100 }

    @Test fun freshDatabaseRoundTripAndNoPlaintext() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = "secure-metadata-${UUID.randomUUID()}.db"
        val profile = UUID.randomUUID().toString()
        val other = UUID.randomUUID().toString()
        val doc = UUID.randomUUID().toString()
        val epub = UUID.randomUUID().toString()
        val space = UUID.randomUUID().toString()
        val marker = "synthetic-metadata-${UUID.randomUUID()}"
        val hash = "ab".repeat(32)
        val scanner = VaultCanaryInspector(context, marker)
        scanner.verifyScanner()
        var db = Room.databaseBuilder(context, StudyDatabase::class.java, file)
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING).build()
        try {
            db.profiles().insert(Profile(profile, "$marker-name", true, "$marker-goal"))
            db.profiles().insert(Profile(other, "Other", false))
            val document = LibraryDocument(doc, profile, hash, "EPUB", "$marker.epub", "$marker-title",
                "$marker-author", 123, 456, readingPosition = "$marker-position")
            db.library().insert(document)
            db.workspaces().insert(Workspace(space, profile, "$marker-workspace"))
            db.workspaces().add(WorkspaceMember(space, doc))
            db.epubBookmarks().insert(EpubBookmark(epub, doc, profile, hash, "$marker-locator", 789))
            db.pdfBookmarks().insert(PdfBookmark(doc, profile, hash, 3))
            db.pdfBookmarks().insert(PdfBookmark(doc, profile, hash, 1))
            assertEquals(document, db.library().duplicate(profile, hash))
            assertEquals(null, db.library().duplicate(other, hash))
            assertEquals(listOf(1, 3), db.pdfBookmarks().pages(profile, doc, hash))
            assertTrue(runCatching { db.pdfBookmarks().insert(PdfBookmark(doc, profile, hash, 3)) }.isFailure)
            scanner.inspectLiveDatabase(context.getDatabasePath(file))
            assertNoMarker(context, file, marker, hash)
            db.close()
            db = Room.databaseBuilder(context, StudyDatabase::class.java, file)
                .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING).build()
            assertEquals(document, db.library().find(profile, doc))
            assertEquals("$marker-goal", db.profiles().observe().first().single { it.id == profile }.goal)
            assertEquals("$marker-workspace", db.workspaces().find(profile, space)?.name)
            assertEquals("$marker-locator", db.epubBookmarks().list(profile, doc, hash).single().locator)
            assertEquals(listOf(1, 3), db.pdfBookmarks().pages(profile, doc, hash))
            assertEquals(1, db.pdfBookmarks().remove(profile, doc, hash, 3))
            assertEquals(listOf(1), db.pdfBookmarks().pages(profile, doc, hash))
            scanner.inspectLiveDatabase(context.getDatabasePath(file))
            assertNoMarker(context, file, marker, hash)
            assertEquals(1, db.library().markRemoval(profile, doc))
            assertEquals(1, db.library().finishRemoval(profile, doc))
            assertTrue(db.epubBookmarks().list(profile, doc, hash).isEmpty())
            assertTrue(db.pdfBookmarks().pages(profile, doc, hash).isEmpty())
            assertTrue(db.workspaces().observeMembers(profile).first().isEmpty())
            scanner.inspectLiveDatabase(context.getDatabasePath(file))
            assertNoMarker(context, file, marker, hash)
        } finally {
            db.close()
            context.deleteDatabase(file)
            deleteMetadataKeys(profile)
            deleteMetadataKeys(other)
        }
        Unit
    }

    @Test fun wrongIdentityTamperAndMissingKeyFailClosed() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val profile = UUID.randomUUID().toString()
        val other = UUID.randomUUID().toString()
        val db = Room.inMemoryDatabaseBuilder(context, StudyDatabase::class.java).build()
        try {
            db.profiles().insert(Profile(profile, "Private", true, "Goal"))
            db.profiles().insert(Profile(other, "Other", false))
            val key = MetadataKeys.existing(profile)
            val first = key.seal("value", "document", "id", "title")
            val second = key.seal("value", "document", "id", "title")
            assertFalse(first.contentEquals(second))
            assertNotEquals(key.token("edition", "hash"), MetadataKeys.existing(other).token("edition", "hash"))
            val wrongField = runCatching { key.open(first, "document", "id", "author") }
            assertTrue(wrongField.exceptionOrNull() is AEADBadTagException)
            val wrongProfile = runCatching { MetadataKeys.existing(other).open(first, "document", "id", "title") }
            assertTrue(wrongProfile.isFailure)
            val corrupt = first.copyOf().apply { this[lastIndex] = (this[lastIndex].toInt() xor 1).toByte() }
            assertTrue(runCatching { key.open(corrupt, "document", "id", "title") }.isFailure)
            deleteMetadataKeys(profile)
            assertTrue(runCatching { db.profiles().observe().first() }.isFailure)
            assertTrue(runCatching { db.profiles().updateActiveGoal(profile, "replacement") }.isFailure)
            assertTrue(runCatching { db.profiles().insert(Profile(profile, "Replacement", true)) }.isFailure)
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            assertFalse(store.containsAlias(MetadataKeys.alias(profile, "aes")))
            assertFalse(store.containsAlias(MetadataKeys.alias(profile, "mac")))
        } finally {
            db.close()
            deleteMetadataKeys(profile)
            deleteMetadataKeys(other)
        }
        Unit
    }

    /** Synthetic workload: JUnit duration is recorded on each qualified API level. */
    @Test fun bulkLibraryRoundTripAndFreshKeyValidation() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val profile = UUID.randomUUID().toString()
        val db = Room.inMemoryDatabaseBuilder(context, StudyDatabase::class.java).build()
        try {
            db.profiles().insert(Profile(profile, "Bulk fixture", true))
            val expected = (0 until BULK_DOCUMENT_COUNT).map { index ->
                val id = UUID.randomUUID().toString()
                val hash = index.toString(16).padStart(64, '0')
                LibraryDocument(id, profile, hash, "PDF", "$index.pdf", "Title $index", null,
                    100, index.toLong())
            }
            expected.forEach { db.library().insert(it) }
            val sorted = expected.reversed()
            assertEquals(sorted, db.library().observe(profile).first())
            val document = sorted.first()
            assertEquals(1, db.library().updatePosition(profile, document.id, "page:3"))
            assertEquals(listOf(document.copy(readingPosition = "page:3")) + sorted.drop(1),
                db.library().observe(profile).first())
            deleteMetadataKeys(profile)
            assertTrue(runCatching { db.library().observe(profile).first() }.isFailure)
        } finally {
            db.close()
            deleteMetadataKeys(profile)
        }
        Unit
    }

    private fun assertNoMarker(context: Context, database: String, vararg values: String) {
        val main = context.getDatabasePath(database)
        assertTrue(main.isFile)
        assertTrue(File(main.path + "-wal").isFile)
        assertTrue(File(main.path + "-shm").isFile)
        val patterns = values.flatMap { value ->
            listOf(Charsets.UTF_8, Charsets.UTF_16LE, Charsets.UTF_16BE).map { encoding ->
                value.toByteArray(encoding).toString(Charsets.ISO_8859_1)
            }
        }
        for (suffix in listOf("", "-wal", "-shm")) {
            val bytes = File(main.path + suffix).readBytes().toString(Charsets.ISO_8859_1)
            assertFalse("Plaintext in database artifact $suffix", patterns.any { it in bytes })
        }
    }
}

internal fun deleteMetadataKeys(profile: String) {
    val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    keys.deleteEntry(MetadataKeys.alias(profile, "aes"))
    keys.deleteEntry(MetadataKeys.alias(profile, "mac"))
}
