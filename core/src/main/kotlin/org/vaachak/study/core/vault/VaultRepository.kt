package org.vaachak.study.core.vault

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.vaachak.study.core.StudyDatabase
import java.util.UUID
import java.util.concurrent.Callable
import javax.crypto.SecretKey

internal class VaultConflict : IllegalStateException("Vault revision conflict")
internal class VaultNotebookNotEmpty : IllegalStateException("Notebook contains notes")
internal class VaultReferenceUnavailable : IllegalStateException("Vault reference unavailable")
internal class VaultRecord(val identity: VaultIdentity, val payload: VaultPayload)

/** Shared session-authorized transaction boundary. No decrypted data is published here. */
internal abstract class VaultTransaction(
    private val db: StudyDatabase,
    private val session: VaultSession,
    private val ioDispatcher: CoroutineDispatcher,
) {
    protected val registry = VaultKeyRegistry(AndroidRegistryKeys)
    protected val keys get() = db.vaultRegistry()
    protected val rows get() = db.vaultRecords()

    protected fun existingKey(profile: UUID): SecretKey =
        registry.open(RegistryTransaction(keys), profile) ?: throw VaultReferenceUnavailable()

    private fun requireActive(token: VaultSessionToken) {
        session.requireCurrent(token)
        if (keys.activeCount() != 1 || !keys.isActive(token.profile.toString())) throw VaultSessionExpired()
    }

    /**
     * Room commits synchronously after the Callable returns. Acquire the same
     * revocation lock only at the final check and hold it until that call returns.
     * Do not nest this operation inside an enclosing transaction.
     */
    protected suspend fun <T> transaction(token: VaultSessionToken, action: () -> T): T {
        val result = withContext(ioDispatcher) {
            coroutineContext.ensureActive()
            session.requireCurrent(token)
            check(!db.inTransaction()) { "Vault transaction must own commit" }
            var locked = false
            try {
                db.runInTransaction(Callable {
                    requireActive(token)
                    val value = action()
                    session.lockCommit()
                    locked = true
                    coroutineContext.ensureActive()
                    requireActive(token)
                    value
                })
            } finally {
                if (locked) session.unlockCommit()
            }
        }
        session.requireCurrent(token)
        return result
    }
}

/** Only synthetic callers until lifecycle integration and export acceptance. */
internal class VaultRepository(
    db: StudyDatabase,
    session: VaultSession,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : VaultTransaction(db, session, ioDispatcher) {
    suspend fun createNotebook(token: VaultSessionToken, title: String): UUID = transaction(token) {
        val id = UUID.randomUUID()
        val identity = VaultIdentity(token.profile, id, VaultKind.NOTEBOOK, EPOCH, FIRST_REVISION)
        val key = registry.initialize(RegistryTransaction(keys), token.profile)
        val encrypted = encrypt(key, identity, VaultPayload(title))
        rows.insertNotebook(VaultNotebookRow(token.profile.toString(), id.toString(), EPOCH, FIRST_REVISION, encrypted))
        id
    }

    suspend fun createNote(token: VaultSessionToken, notebook: UUID, payload: VaultPayload,
                           source: UUID? = null, kind: VaultKind = VaultKind.NOTE): UUID = transaction(token) {
        require(kind != VaultKind.NOTEBOOK && kind != VaultKind.LEARNING) { "Invalid note kind" }
        val profile = token.profile.toString()
        val key = existingKey(token.profile)
        val parent = rows.notebook(profile, notebook.toString()) ?: throw VaultReferenceUnavailable()
        // Authenticate the parent, not just its existence in SQL.
        decrypt(key, parent.identity(), parent.envelope)
        validateSource(rows, profile, source, payload)
        val identity = VaultIdentity(token.profile, UUID.randomUUID(), kind, EPOCH, FIRST_REVISION, notebook, source)
        rows.insertNote(identity.toRow(encrypt(key, identity, payload)))
        identity.record
    }

    suspend fun readNotebook(token: VaultSessionToken, id: UUID): VaultRecord? = transaction(token) {
        val key = registry.open(RegistryTransaction(keys), token.profile)
        rows.notebook(token.profile.toString(), id.toString())?.let {
            decrypt(requireNotNull(key), it.identity(), it.envelope)
        }
    }

    suspend fun readNote(token: VaultSessionToken, id: UUID): VaultRecord? = transaction(token) {
        val key = registry.open(RegistryTransaction(keys), token.profile)
        rows.note(token.profile.toString(), id.toString())?.let {
            decrypt(requireNotNull(key), it.identity(), it.envelope)
        }
    }

    suspend fun renameNotebook(token: VaultSessionToken, id: UUID, expected: Long, title: String): Long =
        transaction(token) {
            val profile = token.profile.toString()
            val key = existingKey(token.profile)
            val row = rows.notebook(profile, id.toString()) ?: throw VaultReferenceUnavailable()
            val previous = decrypt(key, row.identity(), row.envelope)
            val identity = nextRevision(previous.identity, expected)
            val encrypted = encrypt(key, identity, VaultPayload(title))
            checkUpdated(rows.updateNotebook(profile, id.toString(), expected, identity.revision, encrypted))
            identity.revision
        }

    suspend fun updateNote(token: VaultSessionToken, id: UUID, expected: Long, payload: VaultPayload): Long =
        transaction(token) {
            val profile = token.profile.toString()
            val key = existingKey(token.profile)
            val row = rows.note(profile, id.toString()) ?: throw VaultReferenceUnavailable()
            val previous = decrypt(key, row.identity(), row.envelope)
            // Content edits preserve the original source edition even after document deletion.
            require(previous.payload.sourceSha256 == payload.sourceSha256) { "Source edition cannot change" }
            require(previous.payload.locator == payload.locator) { "Source locator cannot change" }
            if (previous.identity.kind == VaultKind.INK) {
                require(InkCodec.decode(previous.payload.details).pdf == InkCodec.decode(payload.details).pdf) {
                    "PDF geometry cannot change"
                }
            }
            val identity = nextRevision(previous.identity, expected)
            val encrypted = encrypt(key, identity, payload)
            checkUpdated(rows.updateNote(profile, id.toString(), expected, identity.revision, encrypted))
            identity.revision
        }

    suspend fun listNotebooks(token: VaultSessionToken, request: VaultPageRequest): VaultPage = transaction(token) {
        val key = registry.open(RegistryTransaction(keys), token.profile)
        val page = rows.notebookPage(token.profile.toString(), request.afterKey, request.fetchLimit)
        request.page(page.map { decrypt(requireNotNull(key), it.identity(), it.envelope) })
    }

    suspend fun listNotes(token: VaultSessionToken, notebook: UUID, request: VaultPageRequest): VaultPage =
        transaction(token) {
            val profile = token.profile.toString()
            val key = existingKey(token.profile)
            val parent = rows.notebook(profile, notebook.toString()) ?: throw VaultReferenceUnavailable()
            decrypt(key, parent.identity(), parent.envelope)
            val page = rows.notePage(profile, notebook.toString(), request.afterKey, request.fetchLimit)
            request.page(page.map { decrypt(key, it.identity(), it.envelope) })
        }

    suspend fun deleteNote(token: VaultSessionToken, id: UUID, expected: Long): Unit = transaction(token) {
        val profile = token.profile.toString()
        val key = existingKey(token.profile)
        val row = rows.note(profile, id.toString()) ?: throw VaultReferenceUnavailable()
        val previous = decrypt(key, row.identity(), row.envelope)
        if (previous.identity.revision != expected) throw VaultConflict()
        checkUpdated(rows.deleteNote(profile, id.toString(), expected))
    }

    suspend fun deleteNotebook(token: VaultSessionToken, id: UUID, expected: Long): Unit = transaction(token) {
        val profile = token.profile.toString()
        val key = existingKey(token.profile)
        val row = rows.notebook(profile, id.toString()) ?: throw VaultReferenceUnavailable()
        val previous = decrypt(key, row.identity(), row.envelope)
        if (previous.identity.revision != expected) throw VaultConflict()
        if (rows.notePage(profile, id.toString(), "", 1).isNotEmpty()) throw VaultNotebookNotEmpty()
        checkUpdated(rows.deleteEmptyNotebook(profile, id.toString(), expected))
    }

    private companion object {
        const val EPOCH = 1
        const val FIRST_REVISION = 1L
    }
}

internal class RegistryTransaction(private val dao: VaultRegistryDao) : VaultRegistryTransaction {
    override fun registration(profile: UUID): VaultRegistration? = dao.registration(profile.toString())?.let {
        VaultRegistration(it.epoch, it.proof)
    }

    override fun hasRecords(profile: UUID): Boolean = dao.hasRecords(profile.toString())

    override fun insert(profile: UUID, registration: VaultRegistration) {
        dao.insert(VaultKeyRow(profile.toString(), registration.epoch, registration.proof))
    }
}

private fun VaultNotebookRow.identity() = VaultIdentity(
    canonicalUuid(profileId), recordUuid(id), VaultKind.NOTEBOOK, epoch, revision,
)

private fun VaultNoteRow.identity(): VaultIdentity {
    val type = VaultKind.entries.singleOrNull {
        it.wire.toInt() == kind && it != VaultKind.NOTEBOOK && it != VaultKind.LEARNING
    }
    requireNotNull(type) { "Unknown note kind" }
    return VaultIdentity(canonicalUuid(profileId), recordUuid(id), type, epoch, revision,
        recordUuid(notebookId), sourceId?.let(::canonicalUuid))
}

private fun VaultIdentity.toRow(envelope: ByteArray) = VaultNoteRow(
    profile.toString(), record.toString(), requireNotNull(parent).toString(), source?.toString(),
    kind.wire.toInt(), epoch, revision, envelope,
)

private fun nextRevision(identity: VaultIdentity, expected: Long): VaultIdentity {
    if (identity.revision != expected || expected == Long.MAX_VALUE) throw VaultConflict()
    return identity.copy(revision = expected + 1)
}

private fun checkUpdated(count: Int) {
    if (count != 1) throw VaultConflict()
}

private fun encrypt(key: SecretKey, identity: VaultIdentity, payload: VaultPayload): ByteArray {
    validatePayload(identity, payload)
    val bytes = VaultPayloadCodec.encode(payload)
    try {
        return VaultCipher.encrypt(key, identity, bytes)
    } finally {
        bytes.fill(0)
    }
}

private fun decrypt(key: SecretKey, identity: VaultIdentity, envelope: ByteArray): VaultRecord {
    val bytes = VaultCipher.decrypt(key, identity, envelope)
    try {
        val payload = VaultPayloadCodec.decode(bytes)
        validatePayload(identity, payload)
        return VaultRecord(identity, payload)
    } finally {
        bytes.fill(0)
    }
}

private fun canonicalUuid(value: String): UUID = UUID.fromString(value).also {
    require(it.toString() == value) { "Invalid routing UUID" }
}

private fun recordUuid(value: String): UUID = canonicalUuid(value).also {
    require(it != UUID(0, 0)) { "Reserved record ID" }
}

private fun validatePayload(identity: VaultIdentity, payload: VaultPayload) {
    if (identity.kind == VaultKind.INK) {
        require(payload.title.isNotBlank() && payload.excerpt.isEmpty()) { "Invalid ink note metadata" }
        val ink = InkCodec.decode(payload.details)
        if (ink.pdf != null) {
            require(identity.source != null && payload.locator.startsWith("pdf:v1:")) { "PDF markup requires source" }
        }
    }
    if (identity.kind == VaultKind.NOTEBOOK) {
        require(payload.body.isEmpty() && payload.excerpt.isEmpty() && payload.details.isEmpty()) {
            "Invalid notebook payload"
        }
    }
    require((identity.source == null) == payload.sourceSha256.isEmpty()) { "Invalid source binding" }
    require(identity.source != null || payload.locator.isEmpty()) { "Invalid source locator" }
}
