package org.vaachak.study.core.vault

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.AEADBadTagException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VaultCollectionTest {
    @Test fun pagingAndReopen() = runBlocking {
        VaultFixture().use { f ->
            val token = f.initialize()
            assertEquals(0, f.repository.listNotebooks(token, VaultPageRequest()).records.size)
            val notebook = f.repository.createNotebook(token, "Notebook")
            val other = f.repository.createNotebook(token, "Other")
            val ids = List(5) { f.repository.createNote(token, notebook, VaultPayload("Synthetic $it")) }
            f.repository.createNote(token, other, VaultPayload("Outside notebook"))
            val first = f.repository.listNotebooks(token, VaultPageRequest(limit = 1))
            assertEquals(1, first.records.size)
            val second = f.repository.listNotebooks(token, VaultPageRequest(first.nextAfter, 1))
            assertEquals(listOf(notebook, other).sortedBy(UUID::toString),
                (first.records + second.records).map { it.identity.record })
            assertNull(second.nextAfter)
            f.reopen()
            val fresh = f.session.begin(f.profile)
            val a = f.repository.listNotes(fresh, notebook, VaultPageRequest(limit = 2))
            val b = f.repository.listNotes(fresh, notebook, VaultPageRequest(a.nextAfter, 2))
            val c = f.repository.listNotes(fresh, notebook, VaultPageRequest(b.nextAfter, 2))
            assertEquals(ids.sortedBy(UUID::toString), (a.records + b.records + c.records).map { it.identity.record })
            assertNull(c.nextAfter)
        }
    }

    @Test fun deleteRequiresCurrentRevisionAndProfile() = runBlocking {
        VaultFixture().use { f ->
            val token = f.initialize()
            val notebook = f.repository.createNotebook(token, "Notebook")
            val note = f.repository.createNote(token, notebook, VaultPayload("Original"))
            f.repository.updateNote(token, note, 1, VaultPayload("Updated"))
            rejects<VaultConflict> { f.repository.deleteNote(token, note, 1) }
            assertEquals("Updated", f.repository.readNote(token, note)?.payload?.title)
            f.db.profiles().activate(f.other.toString())
            rejects<VaultSessionExpired> { f.repository.listNotebooks(token, VaultPageRequest()) }
            f.active = f.other
            val other = f.session.begin(f.other)
            assertEquals(0, f.repository.listNotebooks(other, VaultPageRequest()).records.size)
            f.repository.createNotebook(other, "Other")
            rejects<VaultReferenceUnavailable> { f.repository.deleteNote(other, note, 2) }
            rejects<VaultReferenceUnavailable> { f.repository.listNotes(other, notebook, VaultPageRequest()) }
            f.db.profiles().activate(f.profile.toString())
            f.active = f.profile
            val fresh = f.session.begin(f.profile)
            f.repository.deleteNote(fresh, note, 2)
            assertNull(f.repository.readNote(fresh, note))
            assertEquals(0, f.repository.listNotes(fresh, notebook, VaultPageRequest()).records.size)
            rejects<VaultReferenceUnavailable> { f.repository.deleteNote(fresh, note, 2) }
        }
    }

    @Test fun corruptLookaheadAndMissingKeyFailClosed() = runBlocking {
        VaultFixture().use { f ->
            val token = f.initialize()
            val notebook = f.repository.createNotebook(token, "Notebook")
            val ids = List(2) {
                f.repository.createNote(token, notebook, VaultPayload("Synthetic"))
            }.sortedBy(UUID::toString)
            val corruptId = ids.last()
            withContext(Dispatchers.IO) {
                val dao = f.db.vaultRecords()
                val row = checkNotNull(dao.note(f.profile.toString(), corruptId.toString()))
                val corrupt = row.envelope.copyOf().apply { this[lastIndex] = (this[lastIndex].toInt() xor 1).toByte() }
                assertEquals(1, dao.updateNote(row.profileId, row.id, row.revision, row.revision, corrupt))
            }
            rejects<AEADBadTagException> { f.repository.listNotes(token, notebook, VaultPageRequest(limit = 1)) }
            rejects<AEADBadTagException> { f.repository.deleteNote(token, corruptId, 1) }
            f.removeKey(f.profile)
            rejects<VaultRegistryException> { f.repository.listNotebooks(token, VaultPageRequest()) }
            rejects<VaultRegistryException> { f.repository.deleteNote(token, ids.first(), 1) }
            withContext(Dispatchers.IO) {
                assertEquals(2, f.db.vaultRecords().notePage(f.profile.toString(), notebook.toString(), "", 3).size)
            }
        }
    }

    @Test fun revocationAtCommitRollsBackDeletion() = runBlocking {
        VaultFixture().use { f ->
            val token = f.initialize()
            val notebook = f.repository.createNotebook(token, "Notebook")
            val note = f.repository.createNote(token, notebook, VaultPayload("Synthetic"))
            val checks = AtomicInteger(3)
            val expiring = VaultSession {
                VaultEligibility(f.profile, checks.getAndDecrement() > 0, true, false)
            }
            val temporary = expiring.begin(f.profile)
            val repository = VaultRepository(f.db, expiring)
            rejects<VaultSessionExpired> { repository.deleteNote(temporary, note, 1) }
            assertEquals(note, f.repository.readNote(token, note)?.identity?.record)
        }
    }

    /** Whole synthetic workload duration is captured in the native XML; no timing threshold. */
    @Test fun hundredNoteBoundedCollectionWorkload() = runBlocking {
        VaultFixture().use { f ->
            val token = f.initialize()
            val notebook = f.repository.createNotebook(token, "Notebook")
            val canary = "synthetic-collection-${UUID.randomUUID()}"
            val ids = List(100) { f.repository.createNote(token, notebook, VaultPayload("$canary $it")) }
            var after: UUID? = null
            val retrieved = mutableListOf<UUID>()
            repeat(5) {
                val page = f.repository.listNotes(token, notebook, VaultPageRequest(after, 20))
                assertEquals(20, page.records.size)
                retrieved.addAll(page.records.map { it.identity.record })
                after = page.nextAfter
            }
            assertNull(after)
            assertEquals(ids.sortedBy(UUID::toString), retrieved)
            f.assertNoCanary(canary)
        }
    }

    @Test fun revokedSessionCannotListOrDelete() = runBlocking {
        VaultFixture().use { f ->
            val token = f.initialize()
            val notebook = f.repository.createNotebook(token, "Notebook")
            val note = f.repository.createNote(token, notebook, VaultPayload("Synthetic"))
            f.session.invalidate()
            rejects<VaultSessionExpired> { f.repository.listNotes(token, notebook, VaultPageRequest()) }
            rejects<VaultSessionExpired> { f.repository.deleteNote(token, note, 1) }
            val fresh = f.session.begin(f.profile)
            assertEquals(
                note,
                f.repository.listNotes(fresh, notebook, VaultPageRequest()).records.single().identity.record,
            )
        }
    }
}
