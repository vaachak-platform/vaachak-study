package org.vaachak.study.core.vault

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.security.KeyStore
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.vaachak.study.core.Profile
import org.vaachak.study.core.StudyDatabase
import org.vaachak.study.core.deleteMetadataKeys

/** Synthetic fixture only: reconstruct v7 by removing the sole additive v8 table and restoring v7 identity. */
@RunWith(AndroidJUnit4::class)
class LearningMigrationTest {
    @Test fun additiveMigrationPreservesVaultCiphertext() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val profile = UUID.randomUUID()
        val name = "learning-migration-$profile.db"
        val session = VaultSession { VaultEligibility(profile, true, true, false) }
        var db = Room.databaseBuilder(context, StudyDatabase::class.java, name).build()
        try {
            db.profiles().insert(Profile(profile.toString(), "Synthetic v7", true))
            val token = session.begin(profile)
            val repo = VaultRepository(db, session)
            val book = repo.createNotebook(token, "Existing notebook")
            val note = repo.createNote(token, book, VaultPayload("Existing note", "Existing body"))
            val before = withContext(Dispatchers.IO) { noteEnvelope(db, profile, note) }
            db.close()
            restoreFixtureV7(context, name)
            db = Room.databaseBuilder(context, StudyDatabase::class.java, name).build()
            val reopened = VaultRepository(db, session)
            assertEquals("Existing body", reopened.readNote(token, note)?.payload?.body)
            withContext(Dispatchers.IO) {
                assertArrayEquals(before, noteEnvelope(db, profile, note))
                assertEquals(0, db.learning().count(profile.toString()))
            }
            val learning = LearningRepository(db, session, Dispatchers.IO)
            assertEquals(1, learning.mutate(token) { deck("New deck") }.decks.size)
        } finally {
            session.invalidate()
            db.close()
            context.deleteDatabase(name)
            KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(AndroidVaultKeys.alias(profile, 1))
            deleteMetadataKeys(profile.toString())
        }
    }

    private fun noteEnvelope(db: StudyDatabase, profile: UUID, note: UUID) =
        checkNotNull(db.vaultRecords().note(profile.toString(), note.toString())).envelope

    private fun restoreFixtureV7(context: Context, name: String) {
        SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("DROP TABLE vault_learning")
            db.execSQL("UPDATE room_master_table SET identity_hash = ? WHERE id = 42", arrayOf(V7_IDENTITY))
            db.version = 7
        }
    }

    private companion object { const val V7_IDENTITY = "c057e49a0a50fe43617c801ea68810e8" }
}
