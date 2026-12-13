package org.vaachak.study.core.vault

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.vaachak.study.core.ImportResult
import org.vaachak.study.core.LibraryRepository
import org.vaachak.study.core.ReaderSourceAnchor

@RunWith(AndroidJUnit4::class)
class LearningCollectionsNativeTest {
    @Test fun previewsAreReadOnlyAndImportBatchesCommitAtomically() = runBlocking {
        VaultFixture().use { f ->
            val access = access(f, f.initialize())
            val deck = access.deck("Import deck").decks.single()
            val cards = listOf(CardDraft("One", "A"), CardDraft("Two", "B"))
            val questions = listOf(question("One"), question("Two", "Other"))
            assertEquals(cards, access.validateCards(deck.id, cards))
            assertEquals(questions, access.validateQuestions(questions))
            assertTrue(access.snapshot().cards.isEmpty())
            assertTrue(access.snapshot().questions.isEmpty())
            assertEquals(2, access.importCards(deck.id, cards).cards.size)
            assertEquals(2, access.importQuestions(questions).questions.size)
            rejects<IllegalArgumentException> { access.validateCards(deck.id, cards) }
            rejects<IllegalArgumentException> { access.validateQuestions(questions) }
            rejects<IllegalArgumentException> { access.importQuestions(listOf(question("Three"), question("one"))) }
            assertEquals(2, access.snapshot().questions.size)
            rejects<IllegalArgumentException> { access.validateCards(deck.id, emptyList()) }
            rejects<IllegalArgumentException> { access.validateQuestions(emptyList()) }
            rejects<IllegalArgumentException> { access.importCards(deck.id, emptyList()) }
            rejects<IllegalArgumentException> { access.importQuestions(emptyList()) }
            rejects<IllegalArgumentException> { access.validateCards(UUID.randomUUID(), listOf(CardDraft("New", "B"))) }
            f.assertNoCanary("Import deck")
        }
    }

    @Test fun topicFilteringStaleLeaseAndCompletedHistoryDeletion() = runBlocking {
        VaultFixture().use { f ->
            val access = access(f, f.initialize())
            access.importQuestions(listOf(question("First"), question("Second", "Other")))
            rejects<IllegalArgumentException> { access.practice("Missing", 1) }
            rejects<IllegalArgumentException> { access.practice(null, 0) }
            rejects<IllegalArgumentException> { access.practice(null, LearningLimits.MAX_BATCH + 1) }
            val round = access.practice("Other", 2)
            assertEquals("Second", (round.questions.single().content as QuestionDraft).prompt)
            assertEquals(NotesSource.Standalone, access.practiceSource(round, 0))
            access.finish(round, listOf(setOf(0)))
            rejects<IllegalArgumentException> { access.retry(round.id) }
            rejects<VaultReferenceUnavailable> { access.retry(UUID.randomUUID()) }
            val item = access.snapshot().questions.first()
            assertEquals(NotesSource.Standalone, access.source(item.id, item.revision))
            rejects<VaultConflict> { access.source(item.id, item.revision + 1) }
            access.deleteAttempt(round.id)
            assertTrue(access.snapshot().attempts.isEmpty())
            val abandoned = access.practice(null, 1)
            f.session.invalidate()
            val reopened = access(f, f.session.begin(f.profile))
            rejects<IllegalArgumentException> { reopened.finish(abandoned, listOf(setOf(0))) }
            rejects<IllegalArgumentException> { reopened.practiceSource(abandoned, 0) }
            assertTrue(reopened.snapshot().attempts.isEmpty())
        }
    }

    @Test fun examinationRetryAndDeleteUseFrozenQuestions() = runBlocking {
        VaultFixture().use { f ->
            val access = access(f, f.initialize())
            val q = access.question(question("Frozen")).questions.single()
            val view = (access.startExam("Topic", ExamRules(1, 2, 2)) as ExamWorkspace.Active).view
            val result = access.examAction(view.id, view.revision, ExamAction.Submit) as ExamWorkspace.Ready
            val header = result.snapshot.examHeaders().single()
            access.question(question("Edited"), q)
            rejects<IllegalArgumentException> { access.retryExam(UUID.randomUUID()) }
            val retry = access.retryExam(header.id)
            assertEquals("Frozen", (retry.questions.single().content as QuestionDraft).prompt)
            access.finish(retry, listOf(setOf(0)))
            rejects<VaultConflict> { access.deleteExam(header.id, header.revision + 1) }
            val deleted = access.deleteExam(header.id, header.revision) as ExamWorkspace.Ready
            assertTrue(deleted.snapshot.examHeaders().isEmpty())
            assertTrue(deleted.snapshot.examItems(header.id).isEmpty())
            assertEquals(1, deleted.snapshot.attempts.size)
            val next = (access.startExam(null, ExamRules(1, 2, 0)) as ExamWorkspace.Active).view
            val answered = (access.examAction(next.id, next.revision,
                ExamAction.Select(setOf(0))) as ExamWorkspace.Active).view
            access.examAction(answered.id, answered.revision, ExamAction.Submit)
            rejects<IllegalArgumentException> { access.retryExam(next.id) }
        }
    }

    @Test fun linkedQuestionPracticeAndMissingEditionStayBound() = runBlocking {
        VaultFixture().use { f ->
            val token = f.initialize()
            val library = library(f)
            val access = access(f, token, library)
            val deck = access.deck("Sources").decks.single()
            val doc = (library.importStream(f.profile.toString(), "synthetic.pdf") {
                InstrumentationRegistry.getInstrumentation().context.assets.open("s02/text.pdf")
            } as ImportResult.Added).document
            try {
                val anchor = library.openPdf(doc.profileId, doc.id).use { it.anchor(1) }
                val q = access.question(question("Linked", source = anchor)).questions.single()
                val round = access.practice("Topic", 1)
                assertTrue(access.practiceSource(round, 0) is NotesSource.Available)
                rejects<IllegalArgumentException> {
                    access.importCards(deck.id, listOf(CardDraft("Linked", "A", anchor)))
                }
                rejects<IllegalArgumentException> {
                    access.validateCards(deck.id, listOf(CardDraft("Linked", "A", anchor)))
                }
                rejects<IllegalArgumentException> { access.importQuestions(listOf(question("Other", source = anchor))) }
                rejects<IllegalArgumentException> {
                    access.validateQuestions(listOf(question("Other", source = anchor)))
                }
                rejects<IllegalArgumentException> { access.question(question("Altered"), q) }
                library.remove(doc.profileId, doc.id)
                assertEquals(NotesSource.Missing, access.practiceSource(round, 0))
                rejects<VaultReferenceUnavailable> { access.question(question("Lost", source = anchor)) }
                rejects<VaultReferenceUnavailable> { access.card(deck.id, CardDraft("Lost", "B", anchor)) }
                val saved = access.finish(round, listOf(setOf(1)))
                val item = saved.attempts.getValue(round.id).single()
                assertEquals(NotesSource.Missing, access.source(item.id, item.revision))
                assertEquals("Linked", (item.content as PracticeItem).question.prompt)
            } finally {
                if (f.db.library().find(doc.profileId, doc.id) != null) library.remove(doc.profileId, doc.id)
            }
        }
    }

    private fun question(prompt: String, topic: String = "Topic", source: ReaderSourceAnchor? = null) =
        QuestionDraft(topic, QuestionType.SINGLE, prompt, QuestionChoices(listOf("A", "B"), setOf(0)), "E", source)
    private fun library(f: VaultFixture) = LibraryRepository(f.db,
        ApplicationProvider.getApplicationContext<Context>(), Dispatchers.IO)
    private fun access(f: VaultFixture, token: VaultSessionToken, library: LibraryRepository = library(f)) =
        LearningSession(LearningRepository(f.db, f.session, Dispatchers.IO),
            VaultLinkedNotes(f.db, f.session, f.repository, library), token,
            examClock = ExamClock { ExamMoment(100_000, 200_000, 1) })
}
