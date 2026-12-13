package org.vaachak.study.core.vault

import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import org.vaachak.study.core.LibraryRepository
import org.vaachak.study.core.StudyDatabase

/** Uses the same single-owner lifecycle as Notes. Opening either revokes the other. */
class ProtectedLearning(db: StudyDatabase, private val lifecycle: VaultLifecycle,
                        library: LibraryRepository, io: CoroutineDispatcher, private val examClock: ExamClock) {
    private val repository = LearningRepository(db, lifecycle.session, io)
    private val linked = VaultLinkedNotes(db, lifecycle.session, VaultRepository(db, lifecycle.session, io), library)
    private var current: VaultLease? = null

    fun open(profile: String, clear: () -> Unit): Boolean = try {
        current = lifecycle.enter(UUID.fromString(profile)) { current = null; clear() }
        true
    } catch (_: VaultSessionExpired) { false }

    fun close() { if (current != null) lifecycle.leaveProtected() }

    fun guarded(action: () -> Unit): Boolean {
        val lease = current ?: return false
        return try { lifecycle.publish(lease, action); true }
        catch (_: VaultSessionExpired) { false }
    }

    fun <T> run(action: suspend LearningSession.() -> T, publish: (T) -> Unit, failed: (NotesFailure) -> Unit) {
        val lease = current ?: return
        if (!guarded {}) return
        lifecycle.runProtected(lease,
            { LearningSession(repository, linked, lease.token, examClock = examClock).action() },
            publish, { reportFailure(lease, failed, it) }, { expire(lease) })
    }

    private fun expire(lease: VaultLease) {
        if (current === lease) close()
    }

    private fun reportFailure(lease: VaultLease, failed: (NotesFailure) -> Unit, failure: NotesFailure) {
        if (current === lease) guarded { failed(failure) }
    }
}
