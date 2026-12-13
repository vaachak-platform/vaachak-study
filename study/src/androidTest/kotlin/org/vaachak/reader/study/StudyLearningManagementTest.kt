package org.vaachak.reader.study

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.vaachak.study.core.vault.CardDraft
import org.vaachak.study.core.vault.CardRating
import org.vaachak.study.core.vault.LearningCard
import org.vaachak.study.core.vault.LearningSession
import org.vaachak.study.core.vault.LearningSnapshot
import org.vaachak.study.core.vault.QuestionChoices
import org.vaachak.study.core.vault.QuestionDraft
import org.vaachak.study.core.vault.QuestionType
import org.vaachak.study.core.vault.examHeaders

@RunWith(AndroidJUnit4::class)
class StudyLearningManagementTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun editMoveRenameAndDeleteRetainRatings() = withNotesProfile(rule) {
        val x = ManagementExercise(rule)
        x.open()
        x.seed {
            val deck = deck("First").decks.single()
            val original = card(deck.id, CardDraft("Original", "Answer")).cards.single()
            rate(original.id, original.revision, CardRating.GOOD)
            deck("Second")
        }
        val deck = x.data().decks.single { (it.content as org.vaachak.study.core.vault.LearningDeck).name == "First" }
        val second = x.data().decks.single { it.id != deck.id }
        val card = x.data().cards.single()
        x.click("learning-decks")
        rule.onNodeWithTag("learning-delete-${deck.id}").assertIsNotEnabled()
        x.click("learning-rename-${deck.id}")
        x.ui.type("learning-deck-name", "Renamed")
        x.click("learning-save-deck")
        x.ui.awaitText("Renamed")
        x.click("learning-deck-${deck.id}")
        x.click("learning-card-${card.id}")
        x.ui.type("learning-front", "Edited")
        x.click("learning-cancel")
        x.click("learning-keep")
        x.click("learning-reset-schedule")
        x.click("learning-card-deck-${second.id}")
        x.click("learning-save-card")
        x.idle()
        val edited = x.data().cards.single().content as LearningCard
        assertEquals(second.id, edited.deck)
        assertEquals("Edited", edited.draft.front)
        assertEquals(0, edited.schedule.days)
        x.click("learning-decks-back")
        x.click("learning-delete-${deck.id}")
        x.click("learning-keep-${deck.id}")
        x.click("learning-delete-${deck.id}")
        x.click("learning-confirm-delete-${deck.id}")
        x.click("learning-deck-${second.id}")
        x.click("learning-card-${card.id}")
        x.ui.type("learning-front", "Discarded edit")
        x.click("learning-cancel")
        x.click("learning-discard")
        x.ui.awaitText("Edited")
        x.click("learning-delete-${card.id}")
        x.click("learning-confirm-delete-${card.id}")
        x.idle()
        assertTrue(x.data().cards.isEmpty())
        assertEquals(1, x.data().reviews.size)
        x.click("learning-decks-back")
        x.click("learning-hub")
        x.click("learning-history")
        x.ui.awaitText("1 recorded card ratings · 0 completed practice attempts")
        x.closeFromHub()
    }

    @Test fun multiAnswerEditorAndHistoryDiscardAndDeletion() = withNotesProfile(rule) {
        val x = ManagementExercise(rule)
        x.open()
        val questionId = editMultiAnswerQuestion(x)
        exercisePracticeHistory(x)
        x.click("learning-hub")
        x.click("learning-bank")
        x.click("learning-delete-$questionId")
        x.click("learning-confirm-delete-$questionId")
        x.idle()
        assertEquals(1, x.data().questions.size)
        x.closeFromHub()
    }

    private fun editMultiAnswerQuestion(x: ManagementExercise): UUID {
        x.click("learning-bank")
        x.click("learning-new-question")
        x.ui.type("learning-topic", "Topic")
        x.ui.type("learning-prompt", "Objective")
        x.click("learning-question-type-TRUE_FALSE")
        x.click("learning-key-1")
        x.click("learning-question-type-MULTIPLE")
        x.ui.type("learning-option-0", "A")
        x.ui.type("learning-option-1", "B")
        x.click("learning-add-option")
        x.ui.type("learning-option-2", "C")
        x.click("learning-key-2")
        x.click("learning-remove-option")
        x.click("learning-key-0")
        x.click("learning-key-1")
        x.click("learning-key-1")
        x.ui.type("learning-explain", "Explanation")
        x.click("learning-save-question")
        x.ui.awaitText("Objective")
        val q = x.data().questions.single()
        assertEquals(setOf(0), (q.content as QuestionDraft).correct)
        x.click("learning-question-${q.id}")
        x.click("learning-add-option")
        x.ui.type("learning-option-2", "C")
        x.click("learning-key-2")
        x.click("learning-save-question")
        x.seed { question(QuestionDraft("Topic", QuestionType.MULTIPLE, "Second objective",
            QuestionChoices(listOf("A", "B", "C"), setOf(0, 2)), "Second explanation")) }
        return q.id
    }

    private fun exercisePracticeHistory(x: ManagementExercise) {
        x.click("learning-hub")
        x.click("learning-practice-setup")
        x.click("learning-topic-0")
        x.click("learning-topic-all")
        x.ui.type("learning-practice-count", "0")
        rule.onNodeWithTag("learning-start-practice").assertIsNotEnabled()
        x.ui.type("learning-practice-count", "2")
        x.click("learning-start-practice")
        x.click("learning-practice-exit")
        x.click("learning-keep-practice")
        x.click("learning-answer-0")
        x.click("learning-answer-0")
        x.click("learning-answer-1")
        x.click("learning-check-answer")
        x.ui.awaitText("Incorrect")
        x.click("learning-practice-next")
        x.ui.awaitText("Practice 2 of 2 · untimed")
        x.click("learning-answer-0")
        x.click("learning-answer-2")
        x.click("learning-check-answer")
        x.ui.awaitText("Correct")
        x.click("learning-practice-next")
        x.ui.awaitText("Practice · 1 / 2")
        x.ui.clickText("Practice · 1 / 2")
        x.click("learning-retry-missed")
        x.click("learning-practice-exit")
        x.click("learning-discard-practice")
        x.ui.awaitText("Practice · 1 / 2")
        x.ui.clickText("Practice · 1 / 2")
        x.click("learning-delete-attempt")
        x.click("learning-keep-attempt")
        x.click("learning-delete-attempt")
        x.click("learning-confirm-attempt")
        x.ui.awaitText("No completed practice yet.")
        assertTrue(x.data().attempts.isEmpty())
    }

    @Test fun validatedImportsCancelCommitAndRejectDuplicate() = withNotesProfile(rule) {
        val x = ManagementExercise(rule)
        x.open()
        x.seed { deck("Imported") }
        val deck = x.data().decks.single().id
        val cards = """[{"front":"Import front","back":"Import answer"}]"""
        val questions = """[{"topic":"T","type":"boolean","prompt":"Import question","options":["True","False"],""" +
            """"correct":[1],"explain":"E"}]"""
        x.preview(deck, cards)
        x.ui.awaitText("Review import · no records written yet")
        assertTrue(x.data().cards.isEmpty())
        x.click("learning-import-preview-cancel")
        assertTrue(x.data().cards.isEmpty())
        x.preview(deck, cards)
        x.click("learning-import-confirm")
        x.idle()
        assertEquals(1, x.data().cards.size)
        x.preview(null, questions)
        x.click("learning-import-confirm")
        x.idle()
        assertEquals(1, x.data().questions.size)
        x.preview(null, questions)
        x.ui.awaitText("Invalid or duplicate learning data, or capacity reached. Nothing committed.")
        assertEquals(1, x.data().questions.size)
        x.click("learning-refresh")
        x.click("learning-lock")
        x.ui.click("nav-today", scroll = false)
        x.ui.awaitUnprotected()
    }

    @Test fun completedExaminationHistoryCanBeKeptAndDeleted() = withNotesProfile(rule) {
        val x = ManagementExercise(rule)
        x.open()
        x.seed { question(QuestionDraft("Topic", QuestionType.TRUE_FALSE, "Boolean exam",
            QuestionChoices(listOf("True", "False"), setOf(0)), "Explanation")) }
        x.click("exam-setup")
        x.click("exam-review-rules")
        x.click("exam-start")
        x.ui.awaitTag("exam-timer")
        x.click("exam-submit")
        x.click("exam-confirm-submit")
        x.ui.awaitTag("exam-result-back")
        x.click("exam-result-back")
        x.click("learning-history")
        val id = x.data().examHeaders().single().id
        x.click("exam-result-$id")
        x.click("exam-delete")
        x.click("exam-keep-result")
        x.click("exam-delete")
        x.click("exam-confirm-delete")
        x.idle()
        assertTrue(x.data().examHeaders().isEmpty())
        x.closeFromHub()
    }
}

private class ManagementExercise(private val rule: NotesRule) {
    val ui = NotesExercise(rule)
    private fun model() = ViewModelProvider(rule.activity)[StudyViewModel::class.java].learningUi
    fun idle() {
        rule.waitUntil(NOTES_UI_TIMEOUT) { rule.runOnIdle { !model().busy } }
        rule.waitForIdle()
    }
    fun click(tag: String) { idle(); ui.click(tag) }
    fun open() {
        ui.click("nav-practice", scroll = false)
        click("learning-enter")
        ui.awaitTag("learning-decks")
        ui.assertProtected()
    }
    fun data(): LearningSnapshot { idle(); return rule.runOnIdle { checkNotNull(model().data) } }
    fun seed(action: suspend LearningSession.() -> LearningSnapshot) {
        idle()
        rule.runOnIdle { model().save(action) }
        idle()
        assertTrue(rule.runOnIdle { model().message == null })
    }
    fun preview(deck: UUID?, json: String) {
        idle()
        rule.runOnIdle {
            val model = model()
            model.task({ readImport(deck, model.importDispatcher) { json.byteInputStream() } }, model::showPreview)
        }
        idle()
    }
    fun closeFromHub() {
        // Some callers are on history, others on bank. Both expose the hub button.
        if (rule.runOnIdle { model().submittedExam != null }) click("exam-result-back")
        if (rule.onAllNodesWithTag("learning-hub").fetchSemanticsNodes().isNotEmpty()) click("learning-hub")
        click("learning-lock")
        ui.click("nav-today", scroll = false)
        ui.awaitUnprotected()
    }
}
