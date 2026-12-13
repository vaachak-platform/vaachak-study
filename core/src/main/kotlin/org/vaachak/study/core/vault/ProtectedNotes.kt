package org.vaachak.study.core.vault

import java.security.GeneralSecurityException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.launch
import org.vaachak.study.core.LibraryRepository
import org.vaachak.study.core.StudyDatabase

/** Construct a new per-owner bridge from the application composition root. */
class ProtectedNotesFactory(private val db: StudyDatabase, private val library: LibraryRepository,
                            private val io: CoroutineDispatcher) {
    fun create(lifecycle: VaultLifecycle) = ProtectedNotes(db, lifecycle, library, io)
    fun createLearning(lifecycle: VaultLifecycle, clock: ExamClock) =
        ProtectedLearning(db, lifecycle, library, io, clock)
}

/** One owner-thread UI bridge; the token and raw repository never cross the module boundary. */
class ProtectedNotes(db: StudyDatabase, private val lifecycle: VaultLifecycle,
                     library: LibraryRepository, io: CoroutineDispatcher) {
    private val repository = VaultRepository(db, lifecycle.session, io)
    private val linked = VaultLinkedNotes(db, lifecycle.session, repository, library)
    private val search = VaultNoteSearch(repository, lifecycle.session, io)
    private val export = VaultNoteExport(repository, lifecycle.session, io)
    private var current: VaultLease? = null

    fun open(profile: String, clear: () -> Unit): Boolean = try {
        current = lifecycle.enter(UUID.fromString(profile)) {
            current = null
            clear()
        }
        true
    } catch (_: VaultSessionExpired) { false }

    fun close() = lifecycle.leaveProtected()

    /** Used for editor input and publication, not just for asynchronous reads. */
    fun guarded(action: () -> Unit): Boolean {
        val lease = current ?: return false
        return try {
            lifecycle.publish(lease, action)
            true
        } catch (_: VaultSessionExpired) { false }
    }

    fun <T> run(action: suspend NotesSession.() -> T, publish: (T) -> Unit, failed: (NotesFailure) -> Unit) {
        val lease = current ?: return
        if (!guarded {}) return
        val access = NotesSession(repository, linked, search, export, lease.token)
        lease.scope.launch {
            try {
                val result = access.action()
                lifecycle.publish(lease) { publish(result) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: VaultSessionExpired) {
                expire(lease)
            } catch (failure: IllegalStateException) {
                reportFailure(lease, failed, NotesFailure.of(failure))
            } catch (failure: IllegalArgumentException) {
                reportFailure(lease, failed, NotesFailure.of(failure))
            } catch (failure: GeneralSecurityException) {
                reportFailure(lease, failed, NotesFailure.of(failure))
            } catch (_: Exception) {
                reportFailure(lease, failed, NotesFailure.FAILED)
            }
        }
    }

    private fun expire(lease: VaultLease) {
        if (current === lease) close()
    }

    private fun reportFailure(lease: VaultLease, failed: (NotesFailure) -> Unit, failure: NotesFailure) {
        if (current === lease) guarded { failed(failure) }
    }
}

enum class NotesFailure {
    CONFLICT, UNAVAILABLE, INVALID, FAILED;

    internal companion object {
        fun of(error: Exception) = when (error) {
            is VaultConflict, is VaultNotebookNotEmpty -> CONFLICT
            is VaultReferenceUnavailable, is VaultRegistryException, is MissingVaultKey -> UNAVAILABLE
            is IllegalArgumentException -> INVALID
            else -> FAILED
        }
    }
}
