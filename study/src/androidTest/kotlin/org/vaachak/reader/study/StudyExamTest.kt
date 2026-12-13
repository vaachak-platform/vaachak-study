package org.vaachak.reader.study

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StudyExamTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun savesLeavesResumesAndReviewsNegativeScore() = withNotesProfile(rule) {
        val exercise = ExamExercise(rule)
        exercise.start()
        exercise.chooseWrongAndFlag()
        exercise.leaveAndResume()
        exercise.submit()
        exercise.ui.awaitText("Examination result · -0.25 / 1")
        exercise.ui.awaitText("0 correct · 1 incorrect · 0 unanswered")
        exercise.ui.awaitText("Synthetic explanation")
        exercise.click("exam-retry")
        exercise.ui.awaitText("Practice 1 of 1 · untimed")
        exercise.click("learning-answer-0")
        exercise.click("learning-check-answer")
        exercise.ui.awaitText("Correct")
        exercise.click("learning-practice-next")
        exercise.ui.awaitText("Practice · 1 / 1")
        exercise.closeFromHistory()
    }

    @Test fun recreationPreservesAnswerAndClearLeavesUnanswered() = withNotesProfile(rule) {
        val exercise = ExamExercise(rule)
        exercise.start()
        exercise.chooseWrongAndFlag()
        rule.activityRule.scenario.recreate()
        exercise.open()
        exercise.ui.awaitText("Selected: B")
        exercise.ui.awaitText("Remove flag")
        exercise.click("exam-clear")
        exercise.ui.awaitText("0 answered · 1 flagged")
        exercise.submit()
        exercise.ui.awaitText("Examination result · 0 / 1")
        exercise.ui.awaitText("0 correct · 0 incorrect · 1 unanswered")
        exercise.click("exam-result-back")
        exercise.click("learning-lock")
        exercise.ui.click("nav-today", scroll = false)
        exercise.ui.awaitUnprotected()
    }
}

private class ExamExercise(private val rule: NotesRule) {
    val ui = NotesExercise(rule)

    fun click(tag: String) {
        rule.waitUntil(NOTES_UI_TIMEOUT) {
            rule.runOnIdle { !ViewModelProvider(rule.activity)[StudyViewModel::class.java].learningUi.busy }
        }
        ui.click(tag)
    }

    fun open() {
        ui.awaitTag("learning-enter")
        click("learning-enter")
        ui.awaitTag("exam-timer")
        ui.assertProtected()
    }

    fun start() {
        ui.click("nav-practice", scroll = false)
        click("learning-enter")
        click("learning-bank")
        click("learning-new-question")
        ui.type("learning-topic", "Synthetic topic")
        ui.type("learning-prompt", "Synthetic prompt")
        ui.type("learning-option-0", "A")
        ui.type("learning-option-1", "B")
        click("learning-key-0")
        ui.type("learning-explain", "Synthetic explanation")
        click("learning-save-question")
        ui.awaitText("Synthetic prompt")
        click("learning-hub")
        click("exam-setup")
        click("exam-penalty-1")
        click("exam-review-rules")
        click("exam-start")
        ui.awaitTag("exam-timer")
        ui.assertProtected()
        rule.onNodeWithTag("learning-bank").assertDoesNotExist()
        rule.onNodeWithText("Synthetic explanation").assertDoesNotExist()
    }

    fun chooseWrongAndFlag() {
        click("exam-answer-1")
        ui.awaitText("Selected: B")
        click("exam-flag")
        ui.awaitText("Remove flag")
    }

    fun leaveAndResume() {
        click("exam-leave")
        ui.awaitTag("today-learning")
        ui.awaitUnprotected()
        click("today-learning")
        open()
        ui.awaitText("Selected: B")
        ui.awaitText("Remove flag")
    }

    fun submit() {
        click("exam-submit")
        click("exam-confirm-submit")
        ui.awaitTag("exam-result-back")
        rule.onNodeWithTag("exam-answer-0").assertDoesNotExist()
    }

    fun closeFromHistory() {
        click("learning-hub")
        click("learning-lock")
        ui.click("nav-today", scroll = false)
        ui.awaitUnprotected()
    }
}
