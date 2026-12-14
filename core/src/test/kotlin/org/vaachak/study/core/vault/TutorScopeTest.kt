package org.vaachak.study.core.vault

import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.vaachak.study.core.ReaderEdition
import org.vaachak.study.core.ReaderSourceAnchor

class TutorScopeTest {
    @Test fun tocSelectionUsesExplicitObjectivesAndNoInferredEdges() {
        val ledger = TutorLedger(emptyList())
        val subject = ledger.subject("Physics")
        val source = anchor()
        val rows = listOf(TutorTocSelection("Chapter A", "Explain A", source))
        val values = tutorTocTopics(subject.id, emptyList(), rows)
        assertEquals("Explain A", values.single().objectives.single().label)
        assertTrue(values.single().prerequisites.isEmpty())
        assertTrue(values.single().questions.isEmpty())
        assertEquals(source, values.single().source)
        ledger.importTopics(values)
        assertThrows(IllegalArgumentException::class.java) {
            tutorTocTopics(subject.id, ledger.snapshot.entries, listOf(TutorTocSelection(" chapter a ", "B", source)))
        }
    }

    @Test fun tocRejectsDuplicateOrMixedEditionBatch() {
        val subject = UUID.randomUUID()
        val source = anchor()
        val first = TutorTocSelection("Café", "A", source)
        assertThrows(IllegalArgumentException::class.java) {
            tutorTocTopics(subject, emptyList(), listOf(first, TutorTocSelection("CAFE\u0301", "B", source)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            tutorTocTopics(subject, emptyList(), listOf(first, TutorTocSelection("Other", "B", anchor())))
        }
    }

    @Test fun submittedHistoryDistinguishesRepeatRevisionsFromDrafts() {
        val question = LearningEntry(UUID.randomUUID(), 1, QuestionDraft("Topic", QuestionType.SINGLE, "Prompt",
            QuestionChoices(listOf("A", "B"), setOf(0)), "Explanation"))
        val ledger = TutorLedger(listOf(question))
        val subject = ledger.subject("Physics")
        val objective = TutorObjective(UUID.randomUUID(), "Explain")
        val topic = ledger.topic(TutorTopic(subject.id, "Topic", 0,
            TutorTopicLinks(emptyList(), listOf(objective), listOf(question.ref()))))
        val initial = ledger.startDiagnostic(topic)
        assertTrue(ledger.history().diagnostics.isEmpty())
        assertFalse(initial.repeated.single())
        val answered = ledger.diagnosticAnswer(initial.ref, setOf(0), 0)
        val submitted = ledger.submitDiagnostic(answered.ref, 1L)
        assertEquals(1, submitted.score?.correct)
        assertEquals(1, ledger.history().diagnostics.size)
        assertEquals(1, ledger.history().repeatedQuestions(listOf(question.ref())))
        assertEquals(0, ledger.history().repeatedQuestions(listOf(TutorRef(question.id, 2))))
        val repeat = ledger.startDiagnostic(topic)
        assertTrue(repeat.repeated.single())
        assertTrue(repeat.correctChoices.isEmpty())
        assertTrue(repeat.explanations.isEmpty())
        ledger.discardDiagnostic(repeat.ref)
        assertEquals(1, ledger.history().diagnostics.size)
    }

    private fun anchor() = ReaderSourceAnchor.Epub(
        ReaderEdition(UUID.randomUUID().toString(), UUID.randomUUID().toString(), "a".repeat(64)), "locator")
}
