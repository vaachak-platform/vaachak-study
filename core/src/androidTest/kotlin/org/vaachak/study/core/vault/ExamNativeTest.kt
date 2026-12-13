package org.vaachak.study.core.vault

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.vaachak.study.core.LibraryRepository
import java.util.UUID
import javax.crypto.AEADBadTagException

@RunWith(AndroidJUnit4::class)
class ExamNativeTest {
    @Test fun persistedAnswerFlagAndFrozenQuestionReopen() = runBlocking {
        VaultFixture().use { f ->
            val clock = ExamFixtureClock()
            val access = access(f, f.initialize(), clock)
            val marker = "synthetic-exam-${UUID.randomUUID()}"
            val question = access.question(draft(marker)).questions.single()
            val initial = active(access.startExam(null, ExamRules(1, 2, 1)))
            val answer = active(access.examAction(initial.id, initial.revision, ExamAction.Select(setOf(0))))
            val flag = active(access.examAction(answer.id, answer.revision, ExamAction.Flag))
            f.assertNoCanary(marker)
            f.reopen()
            clock.advance(1000)
            val reopened = access(f, f.session.begin(f.profile), clock)
            val resumed = active(reopened.examWorkspace())
            assertEquals(flag.id, resumed.id)
            assertEquals(flag.elapsedDeadline, resumed.elapsedDeadline)
            assertEquals(setOf(0), resumed.questions.single().selected)
            assertTrue(resumed.questions.single().flagged)
            val result = reopened.examAction(resumed.id, resumed.revision, ExamAction.Submit) as ExamWorkspace.Ready
            reopened.question(draft("Edited"), question)
            val saved = reopened.snapshot().examItems(checkNotNull(result.submitted)).single().content as ExamItem
            assertEquals(marker, saved.question.prompt)
            assertTrue(saved.pointsCorrect)
            f.assertNoCanary(marker)
        }
    }

    @Test fun expiryAndRebootFinalizeOnlySavedAnswers() = runBlocking {
        VaultFixture().use { f ->
            val clock = ExamFixtureClock()
            val access = access(f, f.initialize(), clock)
            access.question(draft("Deadline"))
            val view = active(access.startExam(null, ExamRules(1, 1, 4)))
            clock.advance(ExamRules.MINUTE_MS)
            val result = access.examAction(view.id, view.revision, ExamAction.Select(setOf(1))) as ExamWorkspace.Ready
            val header = result.snapshot.examHeaders().single()
            assertEquals(ExamEnd.EXPIRED, (header.content as ExamHeader).end)
            assertTrue((result.snapshot.examItems(view.id).single().content as ExamItem).selected.isEmpty())
            val second = access.examAction(view.id, view.revision, ExamAction.Submit) as ExamWorkspace.Ready
            assertEquals(header.revision, second.snapshot.examHeaders().single().revision)
            val next = active(access.startExam(null, ExamRules(1, 2, 0)))
            clock.reboot()
            val recovery = access.examWorkspace() as ExamWorkspace.Ready
            assertEquals(next.id, recovery.submitted)
            assertEquals(ExamEnd.CLOCK_UNAVAILABLE,
                (recovery.snapshot.examHeaders().single { it.id == next.id }.content as ExamHeader).end)
        }
    }

    @Test fun activeExamBlocksLearningAndOtherProfiles() = runBlocking {
        VaultFixture().use { f ->
            val clock = ExamFixtureClock()
            val access = access(f, f.initialize(), clock)
            access.question(draft("Protected"))
            val view = active(access.startExam(null, ExamRules(1, 2, 0)))
            rejects<IllegalArgumentException> { access.snapshot() }
            rejects<IllegalArgumentException> { access.deck("Denied") }
            rejects<IllegalArgumentException> { access.practice(null, 1) }
            rejects<IllegalArgumentException> { access.startExam(null, ExamRules(1, 1, 0)) }
            f.db.profiles().activate(f.other.toString())
            rejects<VaultSessionExpired> { access.examAction(view.id, view.revision, ExamAction.Submit) }
            f.active = f.other
            f.session.invalidate()
            val other = access(f, f.session.begin(f.other), clock)
            assertTrue((other.examWorkspace() as ExamWorkspace.Ready).snapshot.entries.isEmpty())
            rejects<VaultReferenceUnavailable> { other.examAction(view.id, view.revision, ExamAction.Submit) }
        }
    }

    @Test fun tamperedExamFailsClosedWithoutReplacingCiphertext() = runBlocking {
        VaultFixture().use { f ->
            val access = access(f, f.initialize(), ExamFixtureClock())
            access.question(draft("Tamper"))
            val view = active(access.startExam(null, ExamRules(1, 2, 0)))
            val row = withContext(Dispatchers.IO) {
                f.db.learning().page(f.profile.toString(), LearningLimits.MAX_RECORDS)
                    .single { it.id == view.id.toString() }
            }
            val corrupt = row.envelope.copyOf().apply { this[lastIndex] = (this[lastIndex].toInt() xor 1).toByte() }
            withContext(Dispatchers.IO) {
                assertEquals(1, f.db.learning().update(row.profileId, row.id, row.revision, row.revision, corrupt))
            }
            rejects<AEADBadTagException> { access.examWorkspace() }
            rejects<AEADBadTagException> { access.examAction(view.id, view.revision, ExamAction.Submit) }
            withContext(Dispatchers.IO) {
                assertArrayEquals(corrupt, f.db.learning().page(row.profileId, LearningLimits.MAX_RECORDS)
                    .single { it.id == row.id }.envelope)
            }
        }
    }

    private fun active(result: ExamWorkspace) = (result as ExamWorkspace.Active).view
    private fun draft(prompt: String) = QuestionDraft("Synthetic", QuestionType.SINGLE, prompt,
        QuestionChoices(listOf("A", "B"), setOf(0)), "Synthetic explanation")
    private fun access(f: VaultFixture, token: VaultSessionToken, clock: ExamClock): LearningSession {
        val library = LibraryRepository(f.db, ApplicationProvider.getApplicationContext<Context>(), Dispatchers.IO)
        return LearningSession(LearningRepository(f.db, f.session, Dispatchers.IO),
            VaultLinkedNotes(f.db, f.session, f.repository, library), token, examClock = clock)
    }
}

private class ExamFixtureClock : ExamClock {
    private var moment = ExamMoment(100_000, 200_000, 1)
    override fun now() = moment
    fun advance(delta: Long) { moment = ExamMoment(moment.wall + delta, moment.elapsed + delta, moment.boot) }
    fun reboot() { moment = ExamMoment(moment.wall, 0, moment.boot + 1) }
}
