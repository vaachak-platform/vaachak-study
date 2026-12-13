package org.vaachak.reader.study

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StudyLearningTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun cardRevealRateAndLockReopen() = withNotesProfile(rule) {
        val ui = NotesExercise(rule)
        open(ui)
        ui.click("learning-decks")
        ui.click("learning-new-deck")
        ui.type("learning-deck-name", "Synthetic deck")
        ui.click("learning-save-deck")
        ui.clickText("Synthetic deck")
        ui.click("learning-new-card")
        ui.type("learning-front", "Synthetic front")
        ui.type("learning-back", "Synthetic answer")
        ui.click("learning-save-card")
        ui.click("learning-decks-back")
        ui.click("learning-hub")
        ui.click("learning-review")
        rule.onNodeWithTag("learning-rate-GOOD").assertDoesNotExist()
        ui.click("learning-reveal")
        ui.awaitText("Synthetic answer")
        ui.click("learning-rate-GOOD")
        ui.awaitText("Review complete · 1 ratings saved")
        ui.click("learning-review-done")
        ui.awaitText("0 cards due")
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        ui.awaitTag("learning-enter")
        ui.click("learning-enter")
        ui.awaitText("0 cards due")
        ui.click("learning-lock")
        ui.click("nav-today", scroll = false)
        ui.awaitUnprotected()
    }

    @Test fun practiceFeedbackAttemptAndHistoricalRetry() = withNotesProfile(rule) {
        val ui = NotesExercise(rule)
        open(ui)
        createQuestion(ui)
        ui.click("learning-hub")
        ui.click("learning-practice-setup")
        ui.click("learning-start-practice")
        ui.click("learning-answer-1")
        ui.click("learning-check-answer")
        ui.awaitText("Incorrect")
        ui.awaitText("Synthetic explanation")
        ui.click("learning-practice-next")
        ui.clickText("Practice · 0 / 1")
        ui.click("learning-retry-missed")
        ui.click("learning-answer-0")
        ui.click("learning-check-answer")
        ui.awaitText("Correct")
        ui.click("learning-practice-next")
        ui.awaitText("Practice · 1 / 1")
        ui.click("learning-hub")
        ui.click("learning-lock")
        ui.click("nav-today", scroll = false)
        ui.awaitUnprotected()
    }

    private fun open(ui: NotesExercise) {
        ui.click("nav-practice", scroll = false)
        ui.click("learning-enter")
        ui.awaitTag("learning-decks")
        ui.assertProtected()
    }

    private fun createQuestion(ui: NotesExercise) {
        ui.click("learning-bank")
        ui.click("learning-new-question")
        ui.type("learning-topic", "Synthetic topic")
        ui.type("learning-prompt", "Synthetic prompt")
        ui.type("learning-option-0", "A")
        ui.type("learning-option-1", "B")
        ui.click("learning-key-0")
        ui.type("learning-explain", "Synthetic explanation")
        ui.click("learning-save-question")
        ui.awaitText("Synthetic prompt")
    }
}
