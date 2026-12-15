package org.vaachak.reader.study

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.vaachak.study.core.LibraryDocument

@RunWith(AndroidJUnit4::class)
class StudyTutorCloseoutTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>(effectContext = StandardTestDispatcher())

    @Before fun recordCandidateIdentity() = QaFrames.recordIdentity()

    @Test fun prerequisiteReassignmentRetainsChildAndReplacement() = withNotesProfile(rule) {
        val ui = NotesExercise(rule)
        navigateTutorQa(rule, ui, "tutor")
        ui.click("tutor-enter")
        ui.assertProtected()
        ui.click("tutor-curriculum")
        ui.type("tutor-subject-name", "Synthetic reassignment")
        ui.click("tutor-save-subject")
        addTopic(ui, "Old prerequisite")
        addTopic(ui, "New prerequisite")
        addTopic(ui, "Dependent topic", "Old prerequisite")
        subject(ui)
        ui.clickText("Old prerequisite")
        ui.awaitText("Deletion impact: 1 dependent topics")
        rule.onNodeWithText("Delete topic").assertIsNotEnabled()
        ui.clickText("Discard draft and edit prerequisite mapping")
        ui.clickText("Selected: Old prerequisite")
        ui.clickText("New prerequisite")
        ui.click("tutor-save-topic")
        subject(ui)
        ui.clickText("Old prerequisite")
        ui.awaitText("Deletion impact: 0 dependent topics")
        ui.clickText("Delete topic")
        ui.click("tutor-remove-confirm")
        subject(ui)
        ui.clickText("New prerequisite")
        ui.awaitText("Deletion impact: 1 dependent topics")
        rule.onNodeWithText("Delete topic").assertIsNotEnabled()
        ui.clickText("Discard draft and edit prerequisite mapping")
        ui.awaitText("Selected: New prerequisite")
        ui.click("tutor-save-topic")
        subject(ui)
        ui.awaitText("Dependent topic")
        rule.onNodeWithText("Old prerequisite").assertDoesNotExist()
        ui.click("tutor-hub")
        ui.click("tutor-lock")
        navigateTutorQa(rule, ui, "today")
        ui.awaitUnprotected()
    }

    @Test fun pdfTutorLinkReturnsToOriginalPageAndReportsMissing() = withNotesProfile(rule) {
        val exercise = TutorSourceCloseout(rule, "pdf")
        LibraryNativeFixture().use { fixture ->
            exercise.linkAndReopen(fixture.seed(listOf("text.pdf")).single())
        }
        exercise.verifyMissing()
    }

    @Test fun epubTutorLinkReturnsToOriginalChapterAndReportsMissing() = withNotesProfile(rule) {
        val exercise = TutorSourceCloseout(rule, "epub")
        LibraryNativeFixture().use { fixture ->
            exercise.linkAndReopen(fixture.seed(listOf("long.epub"), assetFolder = "s024d").single())
        }
        exercise.verifyMissing()
    }

    @Test fun liveExamExpiresWhileTutorOwnsAdmission() = withNotesProfile(rule) {
        val ui = NotesExercise(rule)
        createDiagnosticTopic(rule, ui)
        navigateTutorQa(rule, ui, "practice")
        ui.click("learning-enter")
        ui.click("exam-setup")
        ui.type("exam-count", "1")
        ui.type("exam-duration", "1")
        ui.click("exam-review-rules")
        ui.click("exam-start")
        ui.awaitTag("exam-timer")
        ui.click("exam-answer-0")
        ui.awaitText("Selected: A")
        ui.click("exam-leave")
        ui.awaitTag("screen-today")
        ui.awaitUnprotected()
        navigateTutorQa(rule, ui, "tutor")
        ui.click("tutor-enter")
        ui.awaitTag("exam-timer")
        ui.assertProtected()
        ui.awaitText("Selected: A")
        rule.onNodeWithTag("tutor-curriculum").assertDoesNotExist()
        rule.onNodeWithText("Synthetic explanation").assertDoesNotExist()
        // ExamActive uses real elapsed and wall clocks. Do not inject a clock or submit early.
        rule.waitUntil(EXPIRY_TIMEOUT_MS) {
            rule.onAllNodesWithTag("tutor-exam-result").fetchSemanticsNodes().isNotEmpty()
        }
        verifyExpiredResult(ui)
    }

    private fun verifyExpiredResult(ui: NotesExercise) {
        ui.awaitText("Examination finalized. Open Practice to review the saved result.")
        rule.onNodeWithTag("exam-answer-0").assertDoesNotExist()
        rule.onNodeWithTag("tutor-curriculum").assertDoesNotExist()
        ui.click("tutor-exam-result")
        ui.click("learning-enter")
        ui.click("learning-history")
        ui.clickText("Exam · 1 / 1")
        ui.awaitText("EXPIRED · observed performance, not mastery")
        ui.awaitText("1 correct · 0 incorrect · 0 unanswered")
        ui.awaitText("Submitted: A")
        ui.click("exam-result-back")
        ui.click("learning-hub")
        ui.click("learning-lock")
        navigateTutorQa(rule, ui, "today")
        ui.awaitUnprotected()
    }

    private fun subject(ui: NotesExercise) {
        ui.click("tutor-curriculum")
        ui.clickText("Synthetic reassignment")
    }

    private fun addTopic(ui: NotesExercise, title: String, prerequisite: String? = null) {
        subject(ui)
        ui.click("tutor-new-topic")
        ui.type("tutor-topic-title", title)
        ui.type("tutor-objective-0", "Synthetic objective")
        if (prerequisite != null) ui.clickText(prerequisite)
        ui.click("tutor-save-topic")
        ui.awaitTag("tutor-curriculum")
    }

    private companion object { const val EXPIRY_TIMEOUT_MS = 90_000L }
}

private class TutorSourceCloseout(private val rule: NotesRule, private val format: String) {
    private val ui = NotesExercise(rule)

    fun linkAndReopen(document: LibraryDocument) {
        navigateTutorQa(rule, ui, "library")
        ui.awaitTag("library-results")
        rule.onNodeWithTag("library-results").performScrollToKey(document.id)
        ui.click("document-${document.id}", scroll = false)
        ui.click("$format-open")
        awaitPosition(1)
        ui.click("$format-next", scroll = false)
        awaitPosition(2)
        ui.click("$format-link-tutor")
        ui.click("tutor-enter")
        assertTutorTransitionRedacted(rule, "admission")
        ui.awaitText("Reader position ready. In Curriculum, explicitly choose to link it to a topic.")
        rule.onNodeWithTag("$format-reader").assertDoesNotExist()
        assertTutorTransitionRedacted(rule, "published")
        saveLinkedTopic()
        openOriginal()
        awaitPosition(2)
        ui.click("$format-prev", scroll = false)
        awaitPosition(1)
        closeReader()
        reopenTopic()
        openOriginal()
        awaitPosition(2)
        closeReader()
    }

    private fun saveLinkedTopic() {
        ui.click("tutor-curriculum")
        ui.type("tutor-subject-name", "Synthetic source curriculum")
        ui.click("tutor-save-subject")
        subject()
        ui.click("tutor-new-topic")
        ui.type("tutor-topic-title", "Synthetic linked topic")
        ui.type("tutor-objective-0", "Synthetic objective")
        ui.click("tutor-topic-link")
        ui.awaitText("Selected: Link reader position")
        ui.click("tutor-save-topic")
        subject()
        ui.clickText("Synthetic linked topic")
    }

    private fun subject() {
        ui.click("tutor-curriculum")
        ui.clickText("Synthetic source curriculum")
    }

    private fun openOriginal() {
        ui.click("tutor-source-check")
        ui.awaitText("Original edition available")
        ui.click("tutor-source-open")
        ui.awaitTag("$format-reader")
        ui.awaitUnprotected()
    }

    private fun closeReader() {
        ui.click("$format-back", scroll = false)
        rule.waitUntil(NOTES_UI_TIMEOUT) { rule.onAllNodesWithTag("$format-reader").fetchSemanticsNodes().isEmpty() }
        ui.awaitUnprotected()
    }

    private fun awaitPosition(position: Int) {
        if (format == "pdf") {
            ui.awaitTag("pdf-raster")
            ui.awaitText("Page $position of 12")
            ui.awaitText("Saved page $position")
        } else {
            ui.awaitTag("epub-web")
            ui.awaitText("Chapter $position of 2")
            ui.awaitText("Reading position saved · approximate")
        }
    }

    private fun reopenTopic() {
        navigateTutorQa(rule, ui, "tutor")
        ui.click("tutor-enter")
        subject()
        ui.clickText("Synthetic linked topic")
    }

    fun verifyMissing() {
        reopenTopic()
        ui.click("tutor-source-check")
        ui.awaitText("Original source missing. Topic retained.")
        rule.onNodeWithTag("tutor-source-open").assertDoesNotExist()
        ui.click("tutor-topic-cancel")
        ui.awaitText("Synthetic linked topic")
        ui.click("tutor-hub")
        ui.click("tutor-lock")
        navigateTutorQa(rule, ui, "today")
        ui.awaitUnprotected()
    }
}
