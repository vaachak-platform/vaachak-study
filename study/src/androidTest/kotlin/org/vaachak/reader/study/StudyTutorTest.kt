package org.vaachak.reader.study

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StudyTutorTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>(effectContext = StandardTestDispatcher())

    @Test fun curriculumPersistsAndClearsOnBackground() = withNotesProfile(rule) {
        val ui = NotesExercise(rule)
        navigateTutorQa(rule, ui, "tutor")
        rule.onNodeWithText("Synthetic subject").assertDoesNotExist()
        ui.click("tutor-enter")
        ui.awaitTag("tutor-curriculum")
        ui.assertProtected()
        ui.click("tutor-curriculum")
        ui.type("tutor-subject-name", "Synthetic subject")
        ui.click("tutor-save-subject")
        ui.awaitTag("tutor-curriculum")
        ui.click("tutor-curriculum")
        ui.clickText("Synthetic subject")
        ui.click("tutor-new-topic")
        ui.type("tutor-topic-title", "Synthetic topic")
        ui.type("tutor-objective-0", "Synthetic objective")
        ui.click("tutor-save-topic")
        ui.awaitTag("tutor-curriculum")
        ui.click("tutor-curriculum")
        ui.clickText("Synthetic subject")
        ui.awaitText("Synthetic topic")
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        ui.awaitTag("tutor-enter")
        rule.onNodeWithText("Synthetic topic").assertDoesNotExist()
        ui.click("tutor-enter")
        ui.awaitTag("tutor-curriculum")
        ui.click("tutor-curriculum")
        ui.clickText("Synthetic subject")
        ui.awaitText("Synthetic topic")
        ui.click("tutor-hub")
        ui.click("tutor-lock")
        navigateTutorQa(rule, ui, "today")
        ui.awaitUnprotected()
    }

    @Test fun submittedDiagnosticHistoryAndRepeatLabel() = withNotesProfile(rule) {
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
        ui.click("tutor-diagnostic")
        ui.click("tutor-history")
        ui.clickText("Result · 1 / 1")
        ui.awaitText("Historical topic revision 1 · frozen question revisions")
        ui.click("tutor-diagnostic-done")
        ui.click("tutor-diagnostic")
        ui.clickText("Synthetic topic")
        ui.awaitText("Repeat diagnostic: 1 previously submitted question revisions; not new evidence.")
        ui.click("tutor-diagnostic-skip")
        ui.click("tutor-hub")
        ui.click("tutor-lock")
        navigateTutorQa(rule, ui, "today")
        ui.awaitUnprotected()
    }

    @Test fun selectedEpubContentsImportAndCancel() = withNotesProfile(rule) {
        val ui = NotesExercise(rule)
        LibraryNativeFixture().use { fixture ->
            val book = fixture.seed(listOf("long.epub"), assetFolder = "s024d").single()
            openToc(ui)
            ui.click("tutor-toc-document-${book.id}")
            ui.awaitTag("tutor-toc-row-0")
            checkpoint("toc-preview-ready")
            ui.click("tutor-toc-row-0")
            ui.click("tutor-toc-cancel")
            ui.awaitText("No topics. Add a manually authored topic.")
            ui.click("tutor-toc-open")
            ui.click("tutor-toc-document-${book.id}")
            ui.awaitTag("tutor-toc-row-0")
            ui.click("tutor-toc-row-0")
            ui.type("tutor-toc-title-0", "Selected synthetic chapter")
            ui.type("tutor-toc-objective-0", "Review the selected chapter")
            ui.click("tutor-toc-confirm")
            ui.awaitTag("tutor-curriculum")
            ui.click("tutor-curriculum")
            ui.clickText("Synthetic TOC subject")
            ui.awaitText("Selected synthetic chapter")
            checkpoint("toc-import-confirmed")
            ui.click("tutor-hub")
            ui.click("tutor-lock")
            navigateTutorQa(rule, ui, "today")
            ui.awaitUnprotected()
            checkpoint("toc-unprotected")
        }
        checkpoint("toc-fixture-closed")
    }

    @Test fun missingAuthoredContentsDoesNotImportTopics() = withNotesProfile(rule) {
        val ui = NotesExercise(rule)
        LibraryNativeFixture().use { fixture ->
            val book = fixture.seed(listOf("book.epub")).single()
            openToc(ui)
            ui.click("tutor-toc-document-${book.id}")
            val model = rule.runOnIdle { ViewModelProvider(rule.activity)[StudyViewModel::class.java].learningUi }
            rule.waitUntil(NOTES_UI_TIMEOUT) { rule.runOnIdle { !model.busy } }
            rule.onNodeWithTag("tutor-toc-row-0").assertDoesNotExist()
            val rejected = rule.runOnIdle { model.message != null }
            if (!rejected) ui.awaitText("No admitted contents. Cancel and author topics manually.")
            ui.click("tutor-toc-cancel")
            ui.awaitText("No topics. Add a manually authored topic.")
            ui.click("tutor-hub")
            ui.click("tutor-lock")
            navigateTutorQa(rule, ui, "today")
            ui.awaitUnprotected()
        }
    }

    @After fun recordTestCleanup() {
        checkpoint("junit-after-entered")
    }

    private fun checkpoint(stage: String) {
        android.util.Log.i("S05TutorQa", stage)
    }

    private fun openToc(ui: NotesExercise) {
        navigateTutorQa(rule, ui, "tutor")
        ui.click("tutor-enter")
        ui.click("tutor-curriculum")
        ui.type("tutor-subject-name", "Synthetic TOC subject")
        ui.click("tutor-save-subject")
        ui.awaitTag("tutor-curriculum")
        ui.click("tutor-curriculum")
        ui.clickText("Synthetic TOC subject")
        ui.click("tutor-toc-open")
    }
}

internal fun navigateTutorQa(rule: NotesRule, ui: NotesExercise, destination: String) {
    val tag = "nav-$destination"
    ui.awaitTag(tag)
    val node = rule.onNodeWithTag(tag)
    val largeFont = rule.runOnIdle { rule.activity.resources.configuration.fontScale >= StudyLayout.LARGE_FONT }
    if (largeFont) node.performScrollTo()
    node.assertIsDisplayed().performClick()
    node.assertIsSelected()
    ui.awaitTag("screen-$destination")
    rule.onNodeWithTag("screen-$destination").assertIsDisplayed()
}

internal fun createDiagnosticTopic(rule: NotesRule, ui: NotesExercise) {
    navigateTutorQa(rule, ui, "practice")
    ui.click("learning-enter")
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
    navigateTutorQa(rule, ui, "tutor")
    ui.click("tutor-enter")
    ui.click("tutor-curriculum")
    ui.type("tutor-subject-name", "Synthetic subject")
    ui.click("tutor-save-subject")
    ui.click("tutor-curriculum")
    ui.clickText("Synthetic subject")
    ui.click("tutor-new-topic")
    ui.type("tutor-topic-title", "Synthetic topic")
    ui.type("tutor-objective-0", "Synthetic objective")
    ui.clickText("Synthetic prompt")
    ui.click("tutor-save-topic")
    ui.awaitTag("tutor-curriculum")
}
