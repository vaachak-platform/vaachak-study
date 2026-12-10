package org.vaachak.study.core.vault

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.vaachak.study.core.LibraryDocument
import org.vaachak.study.core.Profile
import org.vaachak.study.core.StudyDatabase
import java.security.KeyStore
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.AEADBadTagException

@RunWith(AndroidJUnit4::class)
class VaultRepositoryTest {
    @Test fun encryptedRoundTripRevisionConflictAndReopen() = runBlocking {
        VaultFixture().use { fixture ->
            val token = fixture.initialize()
            val canary = "synthetic-private-${UUID.randomUUID()}"
            val notebook = fixture.repository.createNotebook(token, canary)
            val note = fixture.repository.createNote(token, notebook, VaultPayload(canary, body = canary))
            assertEquals(2L, fixture.repository.renameNotebook(token, notebook, 1, canary + " edited"))
            assertEquals(2L, fixture.repository.updateNote(token, note, 1, VaultPayload(canary, body = canary)))
            rejects<VaultConflict> { fixture.repository.updateNote(token, note, 1, VaultPayload("Stale")) }
            fixture.assertNoCanary(canary)
            fixture.reopen()
            val reopened = fixture.session.begin(fixture.profile)
            val record = checkNotNull(fixture.repository.readNote(reopened, note))
            assertEquals(2L, record.identity.revision)
            assertEquals(canary, record.payload.body)
            assertEquals(canary + " edited", fixture.repository.readNotebook(reopened, notebook)?.payload?.title)
            fixture.assertNoCanary(canary)
        }
    }

    @Test fun sourceDeletionDoesNotCascadeAndCrossProfileIsDenied() = runBlocking {
        VaultFixture().use { fixture ->
            val token = fixture.initialize()
            val notebook = fixture.repository.createNotebook(token, "Notebook")
            val source = UUID.randomUUID()
            val profile = fixture.profile.toString()
            val hash = "a".repeat(64)
            val payload = VaultPayload("Note", locator = "pdf:v1:1", sourceSha256 = hash)
            fixture.db.library().insert(LibraryDocument(source.toString(), profile, hash, "PDF", "a.pdf",
                "Title", null, 100, 10))
            val note = fixture.repository.createNote(token, notebook, payload, source)
            rejects<VaultReferenceUnavailable> {
                fixture.repository.createNote(token, notebook, VaultPayload("Changed", sourceSha256 = "b".repeat(64)),
                    source)
            }
            fixture.db.library().markRemoval(profile, source.toString())
            assertEquals(1, fixture.db.library().finishRemoval(profile, source.toString()))
            assertEquals(hash, fixture.repository.readNote(token, note)?.payload?.sourceSha256)
            assertEquals(2L, fixture.repository.updateNote(token, note, 1, payload))
            verifyIsolation(fixture, token, notebook, note)
        }
    }

    private suspend fun verifyIsolation(fixture: VaultFixture, token: VaultSessionToken, notebook: UUID, note: UUID) {
        // Deliberately leave the in-memory eligibility stale; SQL must independently deny the old profile.
        fixture.db.profiles().activate(fixture.other.toString())
        rejects<VaultSessionExpired> { fixture.repository.readNote(token, note) }
        fixture.session.invalidate()
        fixture.active = fixture.other
        val other = fixture.session.begin(fixture.other)
        assertNull(fixture.repository.readNote(other, note))
        val own = fixture.repository.createNotebook(other, "Other notebook")
        rejects<VaultReferenceUnavailable> { fixture.repository.createNote(other, notebook, VaultPayload("Wrong")) }
        assertNotNull(fixture.repository.readNotebook(other, own))
        rejects<VaultSessionExpired> { fixture.repository.readNotebook(token, notebook) }
    }

    @Test fun concurrentFirstWritesShareRegistration() = runBlocking {
        VaultFixture().use { fixture ->
            val token = fixture.initialize()
            val first = async { fixture.repository.createNotebook(token, "First") }
            val second = async { fixture.repository.createNotebook(token, "Second") }
            assertEquals("First", fixture.repository.readNotebook(token, first.await())?.payload?.title)
            assertEquals("Second", fixture.repository.readNotebook(token, second.await())?.payload?.title)
            val key = withContext(Dispatchers.IO) {
                fixture.db.vaultRegistry().registration(fixture.profile.toString())
            }
            assertNotNull(key)
            assertEquals(1, key?.epoch)
        }
    }

    @Test fun corruptCiphertextAndMissingKeyNeverOverwriteRows() = runBlocking {
        VaultFixture().use { fixture ->
            val token = fixture.initialize()
            val notebook = fixture.repository.createNotebook(token, "Notebook")
            val note = fixture.repository.createNote(token, notebook, VaultPayload("Private"))
            val original = fixture.noteRow(note)
            val corrupt = original.envelope.copyOf().apply {
                this[lastIndex] = (this[lastIndex].toInt() xor 1).toByte()
            }
            withContext(Dispatchers.IO) {
                assertEquals(1, fixture.db.vaultRecords().updateNote(fixture.profile.toString(), note.toString(),
                    original.revision, original.revision, corrupt))
            }
            rejects<AEADBadTagException> { fixture.repository.readNote(token, note) }
            rejects<AEADBadTagException> { fixture.repository.updateNote(token, note, 1, VaultPayload("Replacement")) }
            assertArrayEquals(corrupt, fixture.noteRow(note).envelope)
            fixture.removeKey(fixture.profile)
            rejects<VaultRegistryException> { fixture.repository.createNotebook(token, "Never replace") }
            assertArrayEquals(corrupt, fixture.noteRow(note).envelope)
            rejects<MissingVaultKey> { AndroidVaultKeys.existing(fixture.profile, 1) }
        }
    }

    @Test fun invalidatedCommitRollsBackRegistrationAndRecoversOrphan() = runBlocking {
        VaultFixture().use { fixture ->
            fixture.initialize()
            val checks = AtomicInteger(3)
            val expiring = VaultSession {
                VaultEligibility(fixture.profile, checks.getAndDecrement() > 0, true, false)
            }
            val token = expiring.begin(fixture.profile)
            val repository = VaultRepository(fixture.db, expiring)
            rejects<VaultSessionExpired> { repository.createNotebook(token, "Rolled back") }
            withContext(Dispatchers.IO) {
                assertNull(fixture.db.vaultRegistry().registration(fixture.profile.toString()))
                assertFalse(fixture.db.vaultRegistry().hasRecords(fixture.profile.toString()))
            }
            val orphan = AndroidVaultKeys.existing(fixture.profile, 1)
            val identity = VaultIdentity(fixture.profile, UUID.randomUUID(), VaultKind.NOTEBOOK, 1, 1)
            val proof = VaultCipher.encrypt(orphan, identity, byteArrayOf(1))
            val fresh = fixture.session.begin(fixture.profile)
            val notebook = fixture.repository.createNotebook(fresh, "Recovered")
            assertEquals("Recovered", fixture.repository.readNotebook(fresh, notebook)?.payload?.title)
            assertArrayEquals(byteArrayOf(1), VaultCipher.decrypt(AndroidVaultKeys.existing(fixture.profile, 1),
                identity, proof))
        }
    }
}

internal inline fun <reified T : Throwable> rejects(crossinline action: suspend () -> Unit) {
    assertThrows(T::class.java) { runBlocking { action() } }
}

internal class VaultFixture : AutoCloseable {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "vault-test-${UUID.randomUUID()}.db"
    val profile = UUID.randomUUID()
    val other = UUID.randomUUID()
    @Volatile var active = profile
    val session = VaultSession { VaultEligibility(active, true, true, false) }
    var db = open()
        private set
    var repository = VaultRepository(db, session)
        private set

    private fun open() = Room.databaseBuilder(context, StudyDatabase::class.java, name).build()

    suspend fun initialize(): VaultSessionToken {
        db.profiles().insert(Profile(profile.toString(), "A", true))
        db.profiles().insert(Profile(other.toString(), "B", false))
        return session.begin(profile)
    }

    fun reopen() {
        session.invalidate()
        db.close()
        db = open()
        repository = VaultRepository(db, session)
    }

    suspend fun noteRow(id: UUID) = withContext(Dispatchers.IO) {
        checkNotNull(db.vaultRecords().note(profile.toString(), id.toString()))
    }

    fun assertNoCanary(canary: String) {
        val path = context.getDatabasePath(name)
        for (suffix in listOf("", "-wal", "-shm")) {
            val file = java.io.File(path.path + suffix)
            if (file.isFile) {
                assertFalse(file.readBytes().toString(Charsets.ISO_8859_1).contains(canary))
            }
        }
    }

    fun removeKey(id: UUID) {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        store.deleteEntry(AndroidVaultKeys.alias(id, 1))
    }

    override fun close() {
        session.invalidate()
        db.close()
        context.deleteDatabase(name)
        removeKey(profile)
        removeKey(other)
        org.vaachak.study.core.deleteMetadataKeys(profile.toString())
        org.vaachak.study.core.deleteMetadataKeys(other.toString())
    }
}
