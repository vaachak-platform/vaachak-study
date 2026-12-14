package org.vaachak.reader.study

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StudyTutorPlanningTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    @Before fun recordIdentity() = QaFrames.recordIdentity()

    @Test fun planPreviewAdmissionSubmissionAndRecovery() = withNotesProfile(rule) {
        val ui = NotesExercise(rule)
        createDiagnosticTopic(rule, ui)
        ui.click("tutor-planner")
        ui.awaitText("No accepted plan. Generate and confirm a preview.")
        ui.type("tutor-plan-minutes", "5")
        ui.click("tutor-plan-preview")
        ui.awaitText("2 / 5 estimated minutes · 3 unused")
        ui.click("tutor-plan-accept")
        ui.awaitText("0 / 1 tasks complete · 0 estimated minutes")
        ui.click("tutor-plan-start-0")
        ui.awaitText("Diagnostic · 1 of 1")
        rule.onNodeWithText("Synthetic explanation").assertDoesNotExist()
        ui.click("tutor-diagnostic-answer-0")
        ui.click("tutor-diagnostic-submit")
        ui.click("tutor-diagnostic-confirm")
        ui.awaitText("Diagnostic submitted · 1 correct / 1")
        ui.click("tutor-diagnostic-done")
        ui.click("tutor-planner")
        ui.awaitText("1 / 1 tasks complete · 2 estimated minutes")
        ui.click("tutor-plan-save-progress")
        ui.click("tutor-hub")
        ui.click("tutor-lock")
        navigateTutorQa(rule, ui, "today")
        ui.awaitUnprotected()
        rule.onNodeWithText("Synthetic prompt").assertDoesNotExist()
        ui.click("today-tutor")
        ui.click("tutor-enter")
        ui.click("tutor-planner")
        ui.awaitText("1 / 1 tasks complete · 2 estimated minutes")
        ui.assertProtected()
    }

    @Test fun planResetConfirmationPreservesEvidenceAndTodayEntry() = withNotesProfile(rule) {
        val ui = NotesExercise(rule)
        createDiagnosticTopic(rule, ui)
        ui.click("tutor-planner")
        ui.type("tutor-plan-minutes", "5")
        ui.click("tutor-plan-preview")
        ui.click("tutor-plan-accept")
        ui.awaitText("0 / 1 tasks complete · 0 estimated minutes")
        ui.click("tutor-plan-start-0")
        ui.awaitText("Diagnostic · 1 of 1")
        ui.click("tutor-diagnostic-answer-0")
        ui.click("tutor-diagnostic-submit")
        ui.click("tutor-diagnostic-confirm")
        ui.awaitText("Diagnostic submitted · 1 correct / 1")
        ui.click("tutor-diagnostic-done")
        ui.click("tutor-planner")
        ui.awaitText("1 / 1 tasks complete · 2 estimated minutes")
        ui.click("tutor-plan-reset")
        ui.click("tutor-plan-reset-cancel")
        ui.awaitText("1 / 1 tasks complete · 2 estimated minutes")
        ui.click("tutor-plan-reset")
        ui.click("tutor-plan-reset-confirm")
        ui.awaitText("No accepted plan. Generate and confirm a preview.")
        ui.click("tutor-hub")
        ui.click("tutor-lock")
        navigateTutorQa(rule, ui, "today")
        ui.awaitUnprotected()
        rule.onNodeWithText("Synthetic prompt").assertDoesNotExist()
        ui.click("today-tutor")
        ui.awaitTag("tutor-enter")
        ui.click("tutor-enter")
        ui.click("tutor-evidence")
        ui.clickText("Synthetic topic")
        ui.awaitText("Understanding · Limited evidence")
        assertTutorTransitionRedacted(rule, "reset-evidence")
    }

    @Test fun evidenceResetDoesNotCreateOrRewriteHistory() = withNotesProfile(rule) {
        val ui = NotesExercise(rule)
        createDiagnosticTopic(rule, ui)
        ui.click("tutor-diagnostic")
        ui.clickText("Synthetic topic")
        ui.click("tutor-start-diagnostic")
        ui.click("tutor-diagnostic-answer-0")
        ui.click("tutor-diagnostic-submit")
        ui.click("tutor-diagnostic-confirm")
        ui.awaitText("Diagnostic submitted · 1 correct / 1")
        ui.click("tutor-diagnostic-done")
        ui.click("tutor-evidence")
        ui.clickText("Synthetic topic")
        ui.awaitText("Understanding · Limited evidence")
        ui.click("tutor-reset-evidence")
        ui.click("tutor-confirm-evidence-reset")
        ui.awaitText("Understanding · Not assessed")
        ui.click("tutor-hub")
        ui.click("tutor-diagnostic")
        ui.click("tutor-history")
        ui.awaitText("Result · 1 / 1")
        rule.onNodeWithTag("tutor-enter").assertDoesNotExist()
        ui.assertProtected()
    }
}
