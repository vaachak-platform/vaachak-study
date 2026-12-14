package org.vaachak.study.core.vault

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.vaachak.study.core.LibraryRepository

@RunWith(AndroidJUnit4::class)
class TutorNativeTest {
    @Test fun encryptedDiagnosticResumesAndCommitsOnceAcrossLeases() = runBlocking {
        VaultFixture().use { fixture ->
            val access = tutorNativeSession(fixture, fixture.initialize())
            val question = access.question(draft()).questions.single()
            val subject = access.saveTutorSubject("Synthetic private curriculum canary")
            val topic = access.saveTutorTopic(topic(subject, question.ref()))
            val opened = access.startTutorDiagnostic(topic)
            val answered = access.tutorDiagnosticAnswer(opened.ref, setOf(0), 0)
            assertTrue(answered.correctChoices.isEmpty())
            fixture.assertNoCanary("Synthetic private curriculum canary")
            withContext(Dispatchers.IO) {
                val rows = fixture.db.learning().page(fixture.profile.toString(), LearningLimits.MAX_RECORDS)
                assertEquals(5, rows.size)
                assertTrue(rows.none { String(it.envelope, Charsets.ISO_8859_1).contains("curriculum canary") })
            }
            fixture.session.invalidate()
            val reopened = tutorNativeSession(fixture, fixture.session.begin(fixture.profile))
            rejects<VaultSessionExpired> { access.tutorWorkspace() }
            val resumed = (reopened.tutorWorkspace() as TutorWorkspace.Diagnostic).view
            assertEquals(answered.ref.id, resumed.ref.id)
            assertEquals(setOf(0), resumed.prompts.single().selected)
            val result = reopened.submitTutorDiagnostic(resumed.ref)
            assertEquals(1, result.score?.correct)
            assertEquals(result.ref.revision, reopened.submitTutorDiagnostic(resumed.ref).ref.revision)
            assertEquals(1, (reopened.tutorWorkspace() as TutorWorkspace.Browse).completed.size)
        }
    }

    @Test fun failedBatchRollsBackAndExamBlocksTutorAccess() = runBlocking {
        VaultFixture().use { fixture ->
            val access = tutorNativeSession(fixture, fixture.initialize())
            val question = access.question(draft()).questions.single()
            val subject = access.saveTutorSubject("Physics")
            val original = access.saveTutorTopic(topic(subject, question.ref()))
            rejects<IllegalArgumentException> {
                access.importTutorTopics(listOf(topic(subject, question.ref(), "New"), topic(subject, question.ref())))
            }
            assertEquals(1, (access.tutorWorkspace() as TutorWorkspace.Browse).topics.size)
            val exam = (access.startExam(null, ExamRules(1, 1, 0)) as ExamWorkspace.Active).view
            rejects<IllegalArgumentException> { access.tutorWorkspace() }
            rejects<IllegalArgumentException> { access.startTutorDiagnostic(original) }
            access.examAction(exam.id, exam.revision, ExamAction.Submit)
            assertEquals(1, (access.tutorWorkspace() as TutorWorkspace.Browse).topics.size)
        }
    }

    @Test fun submittedHistoryAndRepeatRemainPrivateAcrossLeases() = runBlocking {
        VaultFixture().use { fixture ->
            val access = tutorNativeSession(fixture, fixture.initialize())
            val question = access.question(draft()).questions.single()
            val subject = access.saveTutorSubject("Synthetic history")
            val topic = access.saveTutorTopic(topic(subject, question.ref()))
            val opened = access.startTutorDiagnostic(topic)
            val answered = access.tutorDiagnosticAnswer(opened.ref, setOf(0), 0)
            val result = access.submitTutorDiagnostic(answered.ref)
            fixture.session.invalidate()
            val reopened = tutorNativeSession(fixture, fixture.session.begin(fixture.profile))
            rejects<VaultSessionExpired> { access.reviewTutorDiagnostic(result.ref) }
            val browse = reopened.tutorWorkspace() as TutorWorkspace.Browse
            assertEquals(1, browse.history.diagnostics.size)
            assertEquals(1, reopened.reviewTutorDiagnostic(result.ref).score?.correct)
            val repeat = reopened.startTutorDiagnostic(topic)
            assertTrue(repeat.repeated.single())
            assertTrue(repeat.correctChoices.isEmpty())
            rejects<IllegalArgumentException> { reopened.reviewTutorDiagnostic(result.ref) }
            reopened.discardTutorDiagnostic(repeat.ref)
            assertEquals(1, (reopened.tutorWorkspace() as TutorWorkspace.Browse).history.diagnostics.size)
        }
    }

    private fun topic(subject: TutorRef, question: TutorRef, title: String = "Density") =
        TutorTopic(subject.id, title, 0,
            TutorTopicLinks(emptyList(), listOf(TutorObjective(UUID.randomUUID(), "Define")), listOf(question)))

    private fun draft() = QuestionDraft("Density", QuestionType.SINGLE, "Synthetic question",
        QuestionChoices(listOf("A", "B"), setOf(0)), "Synthetic explanation")
}

internal fun tutorNativeSession(fixture: VaultFixture, token: VaultSessionToken): LearningSession {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val library = LibraryRepository(fixture.db, context, Dispatchers.IO)
    return LearningSession(LearningRepository(fixture.db, fixture.session, Dispatchers.IO),
        VaultLinkedNotes(fixture.db, fixture.session, fixture.repository, library), token,
        examClock = ExamClock { ExamMoment(100_000, 200_000, 1) })
}
