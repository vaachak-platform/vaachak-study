package org.vaachak.reader.study

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.vaachak.study.core.vault.TutorBlockKind

@RunWith(AndroidJUnit4::class)
class StudyTutorResidualTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Before fun recordCandidateIdentity() = QaFrames.recordIdentity()

    @Test fun dependentTopicDeletionRequiresExplicitUnlink() = withNotesProfile(rule) {
        val x = TutorResidualExercise(rule)
        x.createSubject()
        x.openSubject()
        x.addTopic("Parent topic")
        x.openSubject()
        x.addTopic("Child topic", "Parent topic")
        x.openSubject()
        x.ui.clickText("Parent topic")
        x.ui.awaitText("Deletion impact: 1 dependent topics")
        rule.onNodeWithText("Delete topic").assertIsNotEnabled()
        x.ui.clickText("Discard draft and edit prerequisite mapping")
        x.ui.clickText("Selected: Parent topic")
        x.ui.click("tutor-save-topic")
        x.openSubject()
        x.ui.clickText("Parent topic")
        x.ui.awaitText("Deletion impact: 0 dependent topics")
        x.ui.clickText("Delete topic")
        x.ui.click("tutor-remove-confirm")
        x.openSubject()
        x.ui.awaitText("Child topic")
        rule.onNodeWithText("Parent topic").assertDoesNotExist()
        x.lock()
    }

    @Test fun authoredLessonResumesAndRequiresExplicitCompletion() = withNotesProfile(rule) {
        val x = TutorResidualExercise(rule)
        createDiagnosticTopic(rule, x.ui)
        x.authorLesson()
        x.ui.click("tutor-lessons")
        x.ui.clickText("Synthetic topic")
        x.ui.click("tutor-start-lesson")
        x.ui.awaitText("Lesson · 1 of 2 · frozen revision 1")
        x.ui.assertProtected()
        rule.onNodeWithText("Hint: Synthetic hint").assertDoesNotExist()
        rule.onNodeWithText("Author's example: Synthetic example · self-review only").assertDoesNotExist()
        rule.onNodeWithTag("tutor-lesson-finish").assertIsNotEnabled()
        x.ui.click("tutor-lesson-hint")
        x.ui.awaitText("Hint: Synthetic hint")
        x.ui.click("tutor-lesson-reveal")
        x.ui.awaitText("Author's example: Synthetic example · self-review only")
        x.ui.click("tutor-lesson-ack")
        x.ui.awaitText("Block acknowledged")
        x.ui.click("tutor-lesson-next")
        x.ui.awaitText("Lesson · 2 of 2 · frozen revision 1")
        x.ui.click("tutor-lesson-answer-0")
        x.ui.awaitText("Selected: A")
        x.recreateAndReopen()
        x.finishLesson()
        x.lock()
    }

    @Test fun diagnosticRecreationAndDiscardLeaveNoSubmittedHistory() = withNotesProfile(rule) {
        val x = TutorResidualExercise(rule)
        createDiagnosticTopic(rule, x.ui)
        x.ui.click("tutor-diagnostic")
        x.ui.clickText("Synthetic topic")
        x.ui.click("tutor-start-diagnostic")
        x.ui.awaitText("Diagnostic · 1 of 1")
        x.ui.click("tutor-diagnostic-answer-0")
        x.ui.awaitText("Selected: A")
        x.recreateAndReopen()
        x.ui.awaitText("Selected: A")
        rule.onNodeWithText("Synthetic explanation").assertDoesNotExist()
        rule.onNodeWithText("Correct: A").assertDoesNotExist()
        x.ui.click("tutor-discard")
        x.ui.click("tutor-confirm-discard")
        x.ui.click("tutor-diagnostic")
        x.ui.click("tutor-history")
        x.ui.awaitText("No submitted diagnostics.")
        x.lock()
    }

    @Test fun subjectPreferencesOverrideAndResetWithoutChangingDefaults() = withNotesProfile(rule) {
        val x = TutorResidualExercise(rule)
        x.createSubject()
        x.ui.click("tutor-preferences")
        x.ui.type("tutor-pref-goal", "Synthetic profile goal")
        x.ui.type("tutor-pref-language", "English")
        x.ui.type("tutor-pref-minutes", "181")
        rule.onNodeWithTag("tutor-save-preferences").assertIsNotEnabled()
        x.ui.type("tutor-pref-minutes", "30")
        x.ui.click("tutor-save-preferences")
        x.ui.click("tutor-preferences")
        x.ui.clickText("Residual curriculum")
        x.ui.type("tutor-pref-goal", "Synthetic subject goal")
        x.ui.type("tutor-pref-minutes", "45")
        x.ui.click("tutor-save-preferences")
        x.ui.click("tutor-preferences")
        x.ui.awaitText("Synthetic profile goal")
        x.ui.clickText("Residual curriculum")
        x.ui.awaitText("Synthetic subject goal")
        x.ui.clickText("Reset preferences")
        x.ui.click("tutor-remove-confirm")
        x.ui.click("tutor-preferences")
        x.ui.clickText("Residual curriculum")
        x.ui.awaitText("Synthetic profile goal")
        rule.onNodeWithText("Reset preferences").assertDoesNotExist()
        x.lock()
    }

    @Test fun activeExamTakesPrecedenceOnTutorAdmission() = withNotesProfile(rule) {
        val x = TutorResidualExercise(rule)
        createDiagnosticTopic(rule, x.ui)
        navigateTutorQa(rule, x.ui, "practice")
        x.ui.click("learning-enter")
        x.ui.click("exam-setup")
        x.ui.click("exam-review-rules")
        x.ui.click("exam-start")
        x.ui.awaitTag("exam-timer")
        x.ui.click("exam-answer-0")
        x.ui.awaitText("Selected: A")
        x.ui.click("exam-leave")
        x.ui.awaitTag("screen-today")
        x.ui.awaitUnprotected()
        navigateTutorQa(rule, x.ui, "tutor")
        x.ui.click("tutor-enter")
        x.ui.awaitTag("exam-timer")
        x.ui.assertProtected()
        x.ui.awaitText("Selected: A")
        rule.onNodeWithTag("tutor-curriculum").assertDoesNotExist()
        rule.onNodeWithTag("tutor-diagnostic").assertDoesNotExist()
        rule.onNodeWithText("Synthetic explanation").assertDoesNotExist()
        x.ui.click("exam-leave")
        x.ui.awaitTag("screen-today")
        x.ui.awaitUnprotected()
        navigateTutorQa(rule, x.ui, "practice")
        x.ui.click("learning-enter")
        x.ui.awaitTag("exam-timer")
        x.ui.click("exam-submit")
        x.ui.click("exam-confirm-submit")
        x.ui.awaitTag("exam-result-back")
        x.ui.click("exam-result-back")
        x.ui.click("learning-lock")
        navigateTutorQa(rule, x.ui, "today")
        x.ui.awaitUnprotected()
    }

    @Test fun pdfTocExplicitlyRequiresManualAuthoring() = withNotesProfile(rule) {
        val x = TutorResidualExercise(rule)
        LibraryNativeFixture().use { fixture ->
            val pdf = fixture.seed(listOf("text.pdf")).single()
            x.createSubject()
            x.openSubject()
            x.ui.click("tutor-toc-open")
            x.ui.awaitText("Choose a local document. Only admitted EPUB contents are supported; " +
                "PDFs use manual authoring.")
            x.ui.awaitText("No supported EPUB documents available. You can author topics manually.")
            rule.onNodeWithTag("tutor-toc-document-${pdf.id}").assertDoesNotExist()
            x.ui.click("tutor-toc-cancel")
            x.ui.awaitText("No topics. Add a manually authored topic.")
            x.addTopic("Manual PDF topic")
            x.openSubject()
            x.ui.awaitText("Manual PDF topic")
            x.lock()
        }
    }
}

private class TutorResidualExercise(private val rule: NotesRule) {
    val ui = NotesExercise(rule)

    fun createSubject() {
        navigateTutorQa(rule, ui, "tutor")
        ui.click("tutor-enter")
        ui.awaitTag("tutor-curriculum")
        ui.assertProtected()
        ui.click("tutor-curriculum")
        ui.type("tutor-subject-name", "Residual curriculum")
        ui.click("tutor-save-subject")
        ui.awaitTag("tutor-curriculum")
    }

    fun openSubject() {
        ui.click("tutor-curriculum")
        ui.clickText("Residual curriculum")
    }

    fun addTopic(title: String, prerequisite: String? = null) {
        ui.click("tutor-new-topic")
        ui.type("tutor-topic-title", title)
        ui.type("tutor-objective-0", "Synthetic objective")
        if (prerequisite != null) ui.clickText(prerequisite)
        ui.click("tutor-save-topic")
        ui.awaitTag("tutor-curriculum")
    }

    fun authorLesson() {
        ui.click("tutor-lessons")
        ui.clickText("Synthetic topic")
        ui.click("tutor-edit-lesson")
        ui.click("tutor-block-0-kind-${TutorBlockKind.SELF_REVIEW.ordinal}")
        ui.type("tutor-block-0-text", "Review this synthetic material")
        ui.type("tutor-block-0-example", "Synthetic example")
        ui.click("tutor-block-0-hint-add")
        ui.type("tutor-block-0-hint-0", "Synthetic hint")
        ui.click("tutor-block-add")
        ui.click("tutor-block-1-kind-${TutorBlockKind.QUESTION.ordinal}")
        ui.type("tutor-block-1-text", "Check this synthetic material")
        ui.clickText("Synthetic prompt")
        ui.click("tutor-save-lesson")
        ui.awaitTag("tutor-lessons")
    }

    fun recreateAndReopen() {
        ui.click("tutor-save-leave")
        ui.awaitTag("screen-today")
        ui.awaitUnprotected()
        rule.activityRule.scenario.recreate()
        ui.awaitTag("nav-tutor")
        navigateTutorQa(rule, ui, "tutor")
        ui.awaitTag("tutor-enter")
        rule.onNodeWithText("Selected: A").assertDoesNotExist()
        ui.click("tutor-enter")
        ui.assertProtected()
    }

    fun finishLesson() {
        ui.awaitText("Lesson · 2 of 2 · frozen revision 1")
        ui.awaitText("Selected: A")
        rule.onNodeWithText("Synthetic explanation").assertDoesNotExist()
        rule.onNodeWithText("Correct: A").assertDoesNotExist()
        rule.onNodeWithTag("tutor-lesson-finish").assertIsNotEnabled()
        ui.click("tutor-lesson-check")
        ui.awaitText("Correct: A")
        ui.awaitText("Synthetic explanation")
        ui.click("tutor-lesson-ack")
        ui.awaitText("Block acknowledged")
        ui.click("tutor-lesson-finish")
        ui.awaitText("Lesson completed · objectives acknowledged, not mastery")
        ui.click("tutor-completed")
        ui.awaitTag("tutor-lock")
    }

    fun lock() {
        // All callers return to the hub or a hub section after successful assertions.
        if (rule.onAllNodesWithTag("tutor-hub").fetchSemanticsNodes().isNotEmpty()) ui.click("tutor-hub")
        ui.click("tutor-lock")
        ui.awaitTag("tutor-enter")
        navigateTutorQa(rule, ui, "today")
        ui.awaitUnprotected()
        rule.onNodeWithTag("screen-today").assertIsDisplayed()
    }
}
