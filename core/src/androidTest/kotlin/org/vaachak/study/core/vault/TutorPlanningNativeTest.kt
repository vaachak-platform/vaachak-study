package org.vaachak.study.core.vault

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class TutorPlanningNativeTest {
    @Test fun acceptedPlanSurvivesReopenAndRequiresCommittedWork() = runBlocking {
        VaultFixture().use { fixture ->
            val session = tutorNativeSession(fixture, fixture.initialize())
            val topic = planningTopic(session)
            val preview = session.previewTutorPlan(5, "UTC")
            assertTrue(session.tutorPlanWorkspace().current == null)
            val plan = session.acceptTutorPlan(preview, preview.tasks, false)
            fixture.reopen()
            val reopened = tutorNativeSession(fixture, fixture.session.begin(fixture.profile))
            rejects<VaultSessionExpired> { session.tutorPlanWorkspace() }
            assertEquals(plan.id, reopened.tutorPlanWorkspace().current?.ref?.id)
            val launch = reopened.launchTutorPlanTask(plan, 0) as TutorPlanLaunch.Diagnostic
            val answer = reopened.tutorDiagnosticAnswer(launch.view.ref, setOf(0), 0)
            reopened.submitTutorDiagnostic(answer.ref)
            reopened.refreshTutorPlanProgress()
            assertEquals(TutorTaskStatus.COMPLETED, reopened.tutorPlanWorkspace().current?.tasks?.single()?.status)
            assertEquals(1, reopened.tutorEvidence().single { it.topic.id == topic.id }.understanding.correct)
            fixture.assertNoCanary("Synthetic planning private")
        }
    }

    @Test fun mappingResetAndPracticeProvenanceStayEncryptedAndPrivate() = runBlocking {
        VaultFixture().use { fixture ->
            val session = tutorNativeSession(fixture, fixture.initialize())
            val topic = planningTopic(session)
            val deck = session.deck("Synthetic recall deck").decks.single()
            val card = session.card(deck.id, CardDraft("Synthetic recall front", "Synthetic recall back"))
                .cards.single()
            session.mapTutorCards(topic, listOf(card.id))
            assertEquals(1, session.tutorEvidence().single().recall.size)
            val first = session.practice(null, 1)
            session.finish(first, listOf(setOf(1)))
            assertEquals(1, session.tutorEvidence().single().understanding.total)
            val retry = session.retry(first.id)
            session.finish(retry, listOf(setOf(0)))
            assertEquals(0, session.tutorEvidence().single().understanding.correct)
            session.resetTutorUnderstanding(topic)
            assertEquals(0, session.tutorEvidence().single().understanding.total)
            assertEquals(2, session.snapshot().attempts.size)
            fixture.assertNoCanary("Synthetic recall front")
        }
    }

    @Test fun activeExamAndProfileChangeBlockPlanningAccess() = runBlocking {
        VaultFixture().use { fixture ->
            val session = tutorNativeSession(fixture, fixture.initialize())
            planningTopic(session)
            val preview = session.previewTutorPlan(5, "UTC")
            val exam = session.startExam(null, ExamRules(1, 1, 0)) as ExamWorkspace.Active
            rejects<IllegalArgumentException> { session.tutorEvidence() }
            rejects<IllegalArgumentException> { session.acceptTutorPlan(preview, preview.tasks, false) }
            session.examAction(exam.view.id, exam.view.revision, ExamAction.Submit)
            fixture.db.profiles().activate(fixture.other.toString())
            fixture.active = fixture.other
            fixture.session.invalidate()
            val other = tutorNativeSession(fixture, fixture.session.begin(fixture.other))
            assertTrue(other.tutorEvidence().isEmpty())
            assertTrue(other.tutorPlanWorkspace().current == null)
            rejects<VaultSessionExpired> { session.tutorPlanWorkspace() }
        }
    }

    @Test fun resetPlanHistoryReopensWithoutDeletingEvidence() = runBlocking {
        VaultFixture().use { fixture ->
            val session = tutorNativeSession(fixture, fixture.initialize())
            planningTopic(session)
            val preview = session.previewTutorPlan(5, "UTC")
            val plan = session.acceptTutorPlan(preview, preview.tasks, false)
            val launch = session.launchTutorPlanTask(plan, 0) as TutorPlanLaunch.Diagnostic
            val answered = session.tutorDiagnosticAnswer(launch.view.ref, setOf(0), 0)
            session.submitTutorDiagnostic(answered.ref)
            session.refreshTutorPlanProgress()
            session.resetTutorPlans(plan, 1)
            fixture.reopen()
            val restored = tutorNativeSession(fixture, fixture.session.begin(fixture.profile))
            assertTrue(restored.tutorPlanWorkspace().current == null)
            assertTrue(restored.tutorPlanWorkspace().history.isEmpty())
            assertEquals(1, restored.tutorEvidence().single().understanding.correct)
            fixture.assertNoCanary("Synthetic planning private")
        }
    }

    private suspend fun planningTopic(session: LearningSession): TutorRef {
        val question = session.question(QuestionDraft("Synthetic", QuestionType.SINGLE, "Synthetic planning private",
            QuestionChoices(listOf("A", "B"), setOf(0)), "Synthetic explanation")).questions.single()
        val subject = session.saveTutorSubject("Synthetic planning")
        return session.saveTutorTopic(TutorTopic(subject.id, "Synthetic topic", 0,
            TutorTopicLinks(emptyList(), listOf(TutorObjective(UUID.randomUUID(), "Review")), listOf(question.ref()))))
    }
}
