package org.vaachak.reader.study

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Synthetic view events exercise native routing, not physical stylus behavior. */
@RunWith(AndroidJUnit4::class)
class StudyInkTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun partialEraseUndoRedoSaveAndReopen() = withNotesProfile(rule) {
        val ui = NotesExercise(rule)
        createInk(ui)
        rule.onNodeWithTag("ink-undo").assertIsNotEnabled()
        rule.onNodeWithTag("ink-redo").assertIsNotEnabled()
        draw(ui)
        rule.onNodeWithTag("ink-undo").assertIsEnabled()
        rule.onNodeWithTag("ink-redo").assertIsNotEnabled()
        ui.click("ink-tool-eraser")
        gesture(ui, true)
        ui.awaitText("4/6000 points · 2/256 strokes")
        ui.click("ink-undo")
        ui.awaitText("2/6000 points · 1/256 strokes")
        rule.onNodeWithTag("ink-redo").assertIsEnabled()
        ui.click("ink-redo")
        ui.awaitText("4/6000 points · 2/256 strokes")
        rule.onNodeWithTag("ink-undo").assertIsEnabled()
        rule.onNodeWithTag("ink-redo").assertIsNotEnabled()
        ui.click("notes-save-note", scroll = false)
        ui.awaitText("Handwritten note · 2 strokes")
        ui.assertProtected()
        ui.click("notes-cancel")
        ui.clickText("Synthetic ink · Handwritten")
        ui.awaitText("Handwritten note · 2 strokes")
        ui.click("notes-export")
        ui.click("notes-export-png")
        ui.awaitTag("notes-export-choose")
        ui.click("notes-export-cancel")
        ui.click("notes-lock")
        ui.click("nav-today", scroll = false)
        ui.awaitUnprotected()
    }

    @Test fun backgroundDiscardsUnsavedInk() = withNotesProfile(rule) {
        val ui = NotesExercise(rule)
        createInk(ui)
        draw(ui)
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        ui.awaitTag("notes-enter")
        rule.onNodeWithTag("ink-canvas").assertDoesNotExist()
        ui.awaitText("Notes locked. Unsaved changes were discarded.")
        ui.click("notes-enter")
        ui.clickText("Synthetic notebook")
        ui.awaitText("No notes on this page")
        ui.click("notes-lock")
    }

    private fun createInk(ui: NotesExercise) {
        ui.openNotes()
        ui.createNotebook()
        ui.click("notes-new-ink")
        ui.type("notes-title", "Synthetic ink")
        ui.click("ink-details")
        ui.click("ink-finger")
    }

    private fun draw(ui: NotesExercise) {
        gesture(ui, false)
        ui.awaitText("2/6000 points · 1/256 strokes")
    }

    private fun gesture(ui: NotesExercise, erase: Boolean) = InkTestInput(rule).gesture(ui, erase)
}
