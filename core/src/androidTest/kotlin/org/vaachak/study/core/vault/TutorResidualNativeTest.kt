package org.vaachak.study.core.vault

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.vaachak.study.core.ImportResult
import org.vaachak.study.core.LibraryRepository

@RunWith(AndroidJUnit4::class)
class TutorResidualNativeTest {
    @Test fun lessonResumesFrozenProgressAfterDatabaseReopen() = runBlocking {
        VaultFixture().use { f ->
            val access = tutorNativeSession(f, f.initialize())
            val objective = TutorObjective(UUID.randomUUID(), "Synthetic objective")
            val subject = access.saveTutorSubject("Synthetic lesson curriculum")
            val question = access.question(draft("Frozen synthetic question")).questions.single()
            val topic = access.saveTutorTopic(TutorTopic(subject.id, "Lesson topic", 0,
                TutorTopicLinks(emptyList(), listOf(objective), listOf(question.ref()))))
            val lesson = access.saveTutorLesson(TutorLesson(topic, listOf(
                TutorBlock(TutorBlockKind.SELF_REVIEW, objective.id, "Review privately",
                    listOf("Synthetic lesson hint"), "Synthetic private example"),
                TutorBlock(TutorBlockKind.QUESTION, objective.id, "Check privately", question = question.ref()))))
            val initial = access.startTutorLesson(lesson)
            assertNull(initial.example)
            assertTrue(initial.hints.isEmpty())
            rejects<IllegalArgumentException> { access.tutorLessonAction(initial.ref, TutorLessonAction.Finish) }
            val hinted = access.tutorLessonAction(initial.ref, TutorLessonAction.Hint)
            assertEquals(listOf("Synthetic lesson hint"), hinted.hints)
            val revealed = access.tutorLessonAction(hinted.ref, TutorLessonAction.Reveal)
            val ack = access.tutorLessonAction(revealed.ref, TutorLessonAction.Acknowledge)
            val next = access.tutorLessonAction(ack.ref, TutorLessonAction.Navigate(1))
            val saved = access.tutorLessonAction(next.ref, TutorLessonAction.Select(setOf(0)))
            f.assertNoCanary("Synthetic private example")
            f.reopen()
            verifyResumedLesson(f, access, saved, lesson)
        }
    }

    private suspend fun verifyResumedLesson(f: VaultFixture, old: LearningSession,
                                           saved: TutorLessonView, lesson: TutorRef) {
        val reopened = tutorNativeSession(f, f.session.begin(f.profile))
        rejects<VaultSessionExpired> { old.tutorWorkspace() }
        val view = (reopened.tutorWorkspace() as TutorWorkspace.Lesson).view
        assertEquals(saved.ref.id, view.ref.id)
        assertEquals(saved.ref.revision, view.ref.revision)
        assertEquals(1, view.cursor)
        assertEquals(lesson.revision, view.frozenLessonRevision)
        assertEquals(setOf(0), view.selected)
        assertTrue(view.correctChoices.isEmpty())
        assertNull(view.explanation)
        assertFalse(view.completed)
        assertFalse(view.readyToFinish)
        val checked = reopened.tutorLessonAction(view.ref, TutorLessonAction.Check)
        assertEquals(true, checked.correctness)
        assertEquals(setOf(0), checked.correctChoices)
        val ack = reopened.tutorLessonAction(checked.ref, TutorLessonAction.Acknowledge)
        assertTrue(ack.readyToFinish)
        assertFalse(ack.completed)
        val done = reopened.tutorLessonAction(ack.ref, TutorLessonAction.Finish)
        assertTrue(done.completed)
        assertEquals(done.ref.id, (reopened.tutorWorkspace() as TutorWorkspace.Browse).completed.single().id)
        f.assertNoCanary("Synthetic private example")
    }

    @Test fun diagnosticHistorySurvivesQuestionEditAndDelete() = runBlocking {
        VaultFixture().use { f ->
            val access = tutorNativeSession(f, f.initialize())
            val question = access.question(draft("Original synthetic prompt")).questions.single()
            val subject = access.saveTutorSubject("History curriculum")
            val topic = access.saveTutorTopic(TutorTopic(subject.id, "History topic", 0,
                TutorTopicLinks(emptyList(), listOf(TutorObjective(UUID.randomUUID(), "Explain")),
                    listOf(question.ref()))))
            val opened = access.startTutorDiagnostic(topic)
            val answered = access.tutorDiagnosticAnswer(opened.ref, setOf(0), 0)
            val result = access.submitTutorDiagnostic(answered.ref)
            val edited = access.question(draft("Edited synthetic prompt", setOf(1)), question).questions.single()
            assertEquals(0, (access.tutorWorkspace() as TutorWorkspace.Browse).history
                .repeatedQuestions(listOf(edited.ref())))
            access.delete(edited.id, edited.revision)
            f.reopen()
            val reopened = tutorNativeSession(f, f.session.begin(f.profile))
            val browse = reopened.tutorWorkspace() as TutorWorkspace.Browse
            assertTrue(browse.questions.isEmpty())
            assertEquals(1, browse.history.diagnostics.size)
            val history = reopened.reviewTutorDiagnostic(result.ref)
            assertEquals(question.revision, history.questionRefs.single().revision)
            assertEquals("Original synthetic prompt", history.prompts.single().prompt)
            assertEquals(setOf(0), history.correctChoices.single())
            assertEquals(1, history.score?.correct)
            rejects<VaultReferenceUnavailable> { reopened.startTutorDiagnostic(topic) }
            reopened.removeTutorRecord(topic)
            assertTrue((reopened.tutorWorkspace() as TutorWorkspace.Browse).topics.isEmpty())
            assertEquals(1, reopened.reviewTutorDiagnostic(result.ref).score?.correct)
        }
    }

    @Test fun tutorSourceRemainsBoundAfterOriginalRemoval() = runBlocking {
        VaultFixture().use { f ->
            val access = tutorNativeSession(f, f.initialize())
            val library = LibraryRepository(f.db, ApplicationProvider.getApplicationContext<Context>(), Dispatchers.IO)
            val doc = (library.importStream(f.profile.toString(), "synthetic.pdf") {
                InstrumentationRegistry.getInstrumentation().context.assets.open("s02/text.pdf")
            } as ImportResult.Added).document
            try {
                val anchor = library.openPdf(doc.profileId, doc.id).use { it.anchor(1) }
                val subject = access.saveTutorSubject("Source curriculum")
                val objective = TutorObjective(UUID.randomUUID(), "Explain")
                val links = TutorTopicLinks(emptyList(), listOf(objective), emptyList())
                val topic = access.saveTutorTopic(TutorTopic(subject.id, "Linked topic", 0, links, anchor))
                assertEquals(anchor, (access.tutorTopicSource(topic) as NotesSource.Available).anchor)
                library.remove(doc.profileId, doc.id)
                assertEquals(NotesSource.Missing, access.tutorTopicSource(topic))
                rejects<VaultReferenceUnavailable> {
                    access.saveTutorTopic(TutorTopic(subject.id, "Rejected topic", 1, links, anchor))
                }
                val saved = (access.tutorWorkspace() as TutorWorkspace.Browse).topics.single()
                assertEquals(topic.id, saved.id)
                assertEquals(anchor, (saved.content as TutorTopic).source)
            } finally {
                if (f.db.library().find(doc.profileId, doc.id) != null) library.remove(doc.profileId, doc.id)
            }
        }
    }

    @Test fun missingTutorKeyNeverReplacesEncryptedRows() = runBlocking {
        VaultFixture().use { f ->
            val access = tutorNativeSession(f, f.initialize())
            val subject = access.saveTutorSubject("Synthetic key loss canary")
            val before = withContext(Dispatchers.IO) {
                f.db.learning().page(f.profile.toString(), LearningLimits.MAX_RECORDS).single()
            }
            f.assertNoCanary("Synthetic key loss canary")
            f.removeKey(f.profile)
            rejects<VaultRegistryException> { access.tutorWorkspace() }
            rejects<VaultRegistryException> { access.saveTutorSubject("Replacement", subject) }
            val after = withContext(Dispatchers.IO) {
                f.db.learning().page(f.profile.toString(), LearningLimits.MAX_RECORDS).single()
            }
            assertEquals(before.id, after.id)
            assertEquals(before.revision, after.revision)
            assertTrue(before.envelope.contentEquals(after.envelope))
            rejects<MissingVaultKey> { AndroidVaultKeys.existing(f.profile, 1) }
        }
    }

    @Test fun tutorRecordsRemainProfileIsolatedAcrossLeases() = runBlocking {
        VaultFixture().use { f ->
            val access = tutorNativeSession(f, f.initialize())
            val subject = access.saveTutorSubject("Synthetic profile A curriculum")
            f.db.profiles().activate(f.other.toString())
            f.active = f.other
            f.session.invalidate()
            rejects<VaultSessionExpired> { access.tutorWorkspace() }
            val other = tutorNativeSession(f, f.session.begin(f.other))
            val browse = other.tutorWorkspace() as TutorWorkspace.Browse
            assertTrue(browse.subjects.isEmpty())
            assertTrue(browse.topics.isEmpty())
            rejects<VaultReferenceUnavailable> { other.removeTutorRecord(subject) }
            f.db.profiles().activate(f.profile.toString())
            f.active = f.profile
            f.session.invalidate()
            val reopened = tutorNativeSession(f, f.session.begin(f.profile))
            assertEquals(subject.id, (reopened.tutorWorkspace() as TutorWorkspace.Browse).subjects.single().id)
        }
    }

    private fun draft(prompt: String, correct: Set<Int> = setOf(0)) = QuestionDraft(
        "Synthetic topic", QuestionType.SINGLE, prompt, QuestionChoices(listOf("A", "B"), correct),
        "Synthetic explanation")
}
