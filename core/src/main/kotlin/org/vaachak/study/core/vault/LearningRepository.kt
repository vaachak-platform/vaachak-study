package org.vaachak.study.core.vault

import java.util.UUID
import javax.crypto.SecretKey
import kotlinx.coroutines.CoroutineDispatcher
import org.vaachak.study.core.StudyDatabase
import org.vaachak.study.core.ReaderSourceAnchor

/** Same serialized commit/revocation fence and key registry as protected notes. */
internal class LearningRepository(db: StudyDatabase, session: VaultSession, io: CoroutineDispatcher) :
    VaultTransaction(db, session, io) {
    private val learning = db.learning()

    suspend fun snapshot(token: VaultSessionToken): LearningSnapshot = transaction(token) {
        LearningSnapshot(load(token.profile))
    }

    suspend fun mutate(token: VaultSessionToken, action: LearningLedger.() -> Unit): LearningSnapshot =
        transaction(token) {
            val original = load(token.profile)
            val ledger = LearningLedger(original)
            ledger.action()
            val result = ledger.snapshot
            store(token.profile, original, result.entries)
            result
        }

    private fun load(profile: UUID): List<LearningEntry> {
        val id = profile.toString()
        val key = registry.open(RegistryTransaction(keys), profile)
        val count = learning.count(id)
        require(count in 0..LearningLimits.MAX_RECORDS && learning.bytes(id) <= LearningLimits.MAX_TOTAL_BYTES)
        val page = learning.page(id, LearningLimits.MAX_RECORDS)
        check(page.size == count)
        return page.map { decode(profile, requireNotNull(key), it) }.also { validateCollection(it) }
    }

    private fun decode(profile: UUID, key: SecretKey, row: LearningRow): LearningEntry {
        require(row.profileId == profile.toString() && row.epoch == EPOCH)
        val id = UUID.fromString(row.id)
        require(row.id == id.toString() && id != UUID(0, 0))
        val plain = VaultCipher.decrypt(key, identity(profile, id, row.revision), row.envelope)
        try {
            val content = LearningWire.decode(plain)
            sourceOf(content)?.let { require(it.edition.profileId == profile.toString()) }
            return LearningEntry(id, row.revision, content)
        } finally { plain.fill(0) }
    }

    private fun validateCollection(entries: List<LearningEntry>) {
        val snapshot = LearningSnapshot(entries)
        val decks = snapshot.decks.map { it.id }.toSet()
        require(snapshot.cards.all { (it.content as LearningCard).deck in decks })
        snapshot.attempts.values.forEach { group ->
            val items = group.map { it.content as PracticeItem }
            require(items.all { it.count == items.size } && items.map { it.position }.toSet() == items.indices.toSet())
        }
    }

    private fun store(profile: UUID, before: List<LearningEntry>, after: List<LearningEntry>) {
        validateCollection(after)
        val previous = before.associateBy { it.id }
        val remaining = after.map { it.id }.toSet()
        val changed = after.filter { previous[it.id]?.revision != it.revision }
        val id = profile.toString()
        before.filter { it.id !in remaining }.forEach { checkCount(learning.delete(id, it.id.toString(), it.revision)) }
        if (changed.isEmpty()) return
        val key = registry.initialize(RegistryTransaction(keys), profile)
        changed.forEach { write(profile, key, it, previous[it.id]) }
        require(learning.bytes(id) <= LearningLimits.MAX_TOTAL_BYTES) { "Learning storage capacity reached" }
    }

    private fun write(profile: UUID, key: SecretKey, entry: LearningEntry, old: LearningEntry?) {
        val source = sourceOf(entry.content)
        if (old == null && entry.content !is PracticeItem && source != null) {
            require(source.edition.profileId == profile.toString())
            if (rows.sourceHash(profile.toString(), source.edition.documentId) != source.edition.sha256) {
                throw VaultReferenceUnavailable()
            }
        }
        val plain = LearningWire.encode(entry.content)
        try {
            val envelope = VaultCipher.encrypt(key, identity(profile, entry.id, entry.revision), plain)
            val id = profile.toString()
            if (old == null) learning.insert(LearningRow(id, entry.id.toString(), EPOCH, entry.revision, envelope))
            else checkCount(learning.update(id, entry.id.toString(), old.revision, entry.revision, envelope))
        } finally { plain.fill(0) }
    }

    private fun checkCount(count: Int) { if (count != 1) throw VaultConflict() }
    private fun identity(profile: UUID, id: UUID, revision: Long) =
        VaultIdentity(profile, id, VaultKind.LEARNING, EPOCH, revision)

    private companion object { const val EPOCH = 1 }
}

internal fun sourceOf(content: LearningContent): ReaderSourceAnchor? = when (content) {
    is LearningCard -> content.draft.source
    is QuestionDraft -> content.source
    is PracticeItem -> content.question.source
    else -> null
}
