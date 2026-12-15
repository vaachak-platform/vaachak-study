package org.vaachak.study.core.vault

import java.util.UUID
import org.vaachak.study.core.ReaderSourceAnchor

/** A practice snapshot belongs to one live lease and cannot be fabricated by the UI module. */
class PracticeRound internal constructor(internal val token: VaultSessionToken, val id: UUID,
                                         entries: List<LearningEntry>, internal val independent: Boolean = false) {
    val questions = entries.toList()
}

open class LearningCollections internal constructor(internal val repository: LearningRepository,
    private val linked: VaultLinkedNotes, internal val token: VaultSessionToken,
    internal val clock: () -> Long = System::currentTimeMillis) {

    suspend fun snapshot() = repository.snapshot(token)
    suspend fun deck(name: String, previous: LearningEntry? = null) = repository.mutate(token) { deck(name, previous) }

    suspend fun card(deck: UUID, draft: CardDraft, previous: LearningEntry? = null, reset: Boolean = false):
        LearningSnapshot {
        if (previous == null) admit(draft.source)
        return repository.mutate(token) { card(deck, draft, clock(), previous, reset) }
    }

    suspend fun question(draft: QuestionDraft, previous: LearningEntry? = null): LearningSnapshot {
        if (previous == null) admit(draft.source)
        return repository.mutate(token) { question(draft, previous) }
    }

    suspend fun rate(id: UUID, revision: Long, rating: CardRating) =
        repository.mutate(token) { rate(id, revision, rating, clock()) }
    suspend fun delete(id: UUID, revision: Long) = repository.mutate(token) { delete(id, revision) }
    suspend fun deleteAttempt(id: UUID) = repository.mutate(token) { deleteAttempt(id) }

    suspend fun source(id: UUID, revision: Long): NotesSource {
        val entry = snapshot().entries.singleOrNull { it.id == id && it.revision == revision }
            ?: throw VaultConflict()
        return resolve(sourceOf(entry.content))
    }

    private suspend fun admit(anchor: ReaderSourceAnchor?) {
        if (anchor != null && resolve(anchor) !is NotesSource.Available) throw VaultReferenceUnavailable()
    }

    internal suspend fun resolve(anchor: ReaderSourceAnchor?): NotesSource {
        if (anchor == null) return NotesSource.Standalone
        require(anchor.edition.profileId == token.profile.toString())
        return when (val result = linked.resolveAnchor(token, anchor)) {
            NoteSourceResolution.Standalone -> NotesSource.Standalone
            NoteSourceResolution.Missing -> NotesSource.Missing
            NoteSourceResolution.Changed -> NotesSource.Changed
            NoteSourceResolution.Unavailable -> NotesSource.Unavailable
            is NoteSourceResolution.Pdf -> NotesSource.Available(result.anchor)
            is NoteSourceResolution.Epub -> NotesSource.Available(result.anchor)
        }
    }
}

class LearningSession internal constructor(repository: LearningRepository, linked: VaultLinkedNotes,
    token: VaultSessionToken, clock: () -> Long = System::currentTimeMillis,
    internal val examClock: ExamClock = ExamClock { ExamMoment(0, 0, -1) }) :
    LearningCollections(repository, linked, token, clock) {
    suspend fun importCards(deck: UUID, drafts: List<CardDraft>): LearningSnapshot {
        require(drafts.size in 1..LearningLimits.MAX_BATCH && drafts.all { it.source == null })
        return repository.mutate(token) { drafts.forEach { card(deck, it, clock()) } }
    }

    suspend fun importQuestions(drafts: List<QuestionDraft>): LearningSnapshot {
        require(drafts.size in 1..LearningLimits.MAX_BATCH && drafts.all { it.source == null })
        return repository.mutate(token) { drafts.forEach { question(it) } }
    }

    suspend fun practice(topic: String?, count: Int): PracticeRound {
        require(count in 1..LearningLimits.MAX_BATCH)
        val items = snapshot().questions.filter { topic == null || (it.content as QuestionDraft).topic == topic }
            .take(count)
        require(items.isNotEmpty()) { "No eligible questions" }
        return PracticeRound(token, UUID.randomUUID(), items, true)
    }

    suspend fun retry(attempt: UUID): PracticeRound {
        val items = snapshot().attempts[attempt] ?: throw VaultReferenceUnavailable()
        val missed = items.map { it.content as PracticeItem }.filterNot { it.correct }.sortedBy { it.position }
        require(missed.isNotEmpty()) { "No missed questions" }
        return PracticeRound(token, UUID.randomUUID(), missed.map {
            LearningEntry(it.questionId, it.questionRevision, it.question)
        })
    }

    suspend fun finish(round: PracticeRound, answers: List<Set<Int>>): LearningSnapshot {
        require(round.token === token) { "Practice lease expired" }
        return repository.mutate(token) { finish(round.id, round.questions, answers, clock(), round.independent) }
    }

    suspend fun practiceSource(round: PracticeRound, position: Int): NotesSource {
        require(round.token === token)
        snapshot() // An active examination blocks earlier practice source access.
        return resolve(sourceOf(round.questions[position].content))
    }

}

suspend fun LearningSession.validateCards(deck: UUID, drafts: List<CardDraft>): List<CardDraft> {
    require(drafts.size in 1..LearningLimits.MAX_BATCH && drafts.all { it.source == null })
    val ledger = LearningLedger(snapshot().entries)
    drafts.forEach { ledger.card(deck, it, clock()) }
    return drafts
}

suspend fun LearningSession.validateQuestions(drafts: List<QuestionDraft>): List<QuestionDraft> {
    require(drafts.size in 1..LearningLimits.MAX_BATCH && drafts.all { it.source == null })
    val ledger = LearningLedger(snapshot().entries)
    drafts.forEach { ledger.question(it) }
    return drafts
}
