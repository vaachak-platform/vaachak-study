package org.vaachak.reader.study

import android.graphics.Color
import android.view.WindowManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.util.UUID
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StudyNotesTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun encryptedEditorSearchAndDeletion() = withNotesProfile(rule) {
        val ui = NotesExercise(rule)
        ui.openNotes()
        ui.createNotebook()
        ui.createNote()
        ui.assertProtected()
        ui.editAndCancelExport()
        ui.searchAndDelete()
        ui.click("nav-today", scroll = false)
        ui.awaitUnprotected()
    }

    @Test fun discardAndSearchExpiryKeepSavedRevision() = withNotesProfile(rule) {
        val ui = NotesExercise(rule)
        ui.openNotes()
        ui.createNotebook()
        ui.createNote()
        ui.click("notes-edit-note")
        ui.type("notes-body", "Draft not committed")
        ui.click("notes-cancel", scroll = false)
        ui.awaitText("Discard unsaved changes? Saved notes remain unchanged.")
        ui.click("notes-keep")
        ui.awaitTag("notes-body")
        ui.click("notes-cancel", scroll = false)
        ui.click("notes-confirm")
        ui.clickText("Synthetic title")
        ui.awaitText("Synthetic body")
        ui.click("notes-cancel")
        ui.click("notes-all-notebooks")
        ui.type("notes-search-query", "Synthetic title")
        ui.click("notes-search")
        ui.awaitText("Synthetic title")
        val model = rule.runOnIdle { ViewModelProvider(rule.activity)[StudyViewModel::class.java].notesUi }
        rule.runOnIdle {
            val version = model.searchVersion
            model.expireSearch(version - 1)
            check(model.matches != null)
            model.expireSearch(version)
            check(model.matches == null && model.queryText.isEmpty())
        }
        rule.onNodeWithText("Synthetic title").assertDoesNotExist()
        ui.click("notes-lock")
        ui.click("nav-today", scroll = false)
        ui.awaitUnprotected()
    }

    @Test fun backgroundClearsDraftAndRequiresExplicitReentry() = withNotesProfile(rule) {
        val ui = NotesExercise(rule)
        ui.openNotes()
        ui.createNotebook()
        ui.createNote()
        ui.click("notes-edit-note")
        ui.type("notes-body", "Unsaved synthetic replacement")
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        ui.awaitTag("notes-enter")
        rule.onNodeWithTag("notes-body").assertDoesNotExist()
        ui.awaitText("Notes locked. Unsaved changes were discarded.")
        ui.click("notes-enter")
        ui.clickText("Synthetic notebook")
        ui.clickText("Synthetic title")
        ui.awaitText("Synthetic body")
        rule.onNodeWithText("Synthetic body", substring = false).performScrollTo().assertIsDisplayed()
        ui.click("notes-lock")
        ui.click("nav-today", scroll = false)
        ui.awaitUnprotected()
    }

}

internal fun withNotesProfile(rule: NotesRule, action: () -> Unit) {
    awaitStudyText(rule, "Save goal")
    val model = rule.runOnIdle { ViewModelProvider(rule.activity)[StudyViewModel::class.java] }
    val original = rule.runOnIdle { model.profiles.value.single { it.active }.id }
    val name = "Notes QA ${UUID.randomUUID().toString().take(8)}"
    try {
        rule.runOnIdle { model.createProfile(name) }
        rule.waitUntil(NOTES_UI_TIMEOUT) { model.profiles.value.singleOrNull { it.active }?.name == name }
        action()
    } finally {
        rule.runOnIdle {
            model.notesUi.close()
            model.selectProfile(original)
        }
        rule.waitUntil(NOTES_UI_TIMEOUT) { model.profiles.value.singleOrNull { it.active }?.id == original }
    }
}

internal const val NOTES_UI_TIMEOUT = 30_000L
internal typealias NotesRule = androidx.compose.ui.test.junit4.AndroidComposeTestRule<
    androidx.test.ext.junit.rules.ActivityScenarioRule<MainActivity>, MainActivity>

internal class NotesExercise(private val rule: NotesRule) {
    fun awaitTag(tag: String) = rule.waitUntil(NOTES_UI_TIMEOUT) {
        rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }

    fun awaitText(text: String) = rule.waitUntil(NOTES_UI_TIMEOUT) {
        rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    fun click(tag: String, scroll: Boolean = true) {
        rule.waitUntil("Unique enabled tagged control", NOTES_UI_TIMEOUT) {
            rule.onAllNodes(hasTestTag(tag) and isEnabled()).fetchSemanticsNodes().size == 1
        }
        val node = rule.onNodeWithTag(tag)
        if (scroll) node.performScrollTo()
        node.assertIsEnabled().performClick()
    }

    fun clickText(text: String) {
        rule.waitUntil("Unique enabled text control", NOTES_UI_TIMEOUT) {
            rule.onAllNodes(hasText(text) and isEnabled()).fetchSemanticsNodes().size == 1
        }
        rule.onNodeWithText(text).performScrollTo().assertIsEnabled().performClick()
    }

    fun type(tag: String, text: String) {
        awaitTag(tag)
        rule.onNodeWithTag(tag).performScrollTo().performTextReplacement(text)
        rule.runOnIdle {
            val activity = rule.activity
            val manager = activity.getSystemService(android.view.inputmethod.InputMethodManager::class.java)
            manager.hideSoftInputFromWindow(activity.window.decorView.windowToken, 0)
        }
        rule.waitUntil(NOTES_UI_TIMEOUT) {
            rule.runOnIdle {
                val insets = rule.activity.window.decorView.rootWindowInsets
                insets != null && !insets.isVisible(android.view.WindowInsets.Type.ime()) &&
                    insets.getInsets(android.view.WindowInsets.Type.ime()).bottom == 0
            }
        }
        rule.waitForIdle()
    }

    fun openNotes() {
        click("nav-notes", scroll = false)
        click("notes-enter")
        awaitTag("notes-new-notebook")
    }

    fun createNotebook() {
        click("notes-new-notebook")
        type("notes-notebook-title", "Synthetic notebook")
        click("notes-save-notebook")
        awaitTag("notes-new-note")
    }

    fun createNote() {
        click("notes-new-note")
        type("notes-title", "Synthetic title")
        type("notes-body", "Synthetic body")
        rule.onNodeWithTag("notes-save-note").assertIsDisplayed().assertIsEnabled()
        click("notes-save-note", scroll = false)
        awaitTag("notes-export")
    }

    fun editAndCancelExport() {
        click("notes-edit-note")
        type("notes-body", "Synthetic edited body")
        click("notes-save-note", scroll = false)
        awaitTag("notes-export")
        click("notes-export")
        click("notes-export-text")
        awaitTag("notes-export-choose")
        click("notes-export-cancel")
        click("notes-cancel")
        click("notes-rename-notebook")
        type("notes-notebook-title", "Renamed synthetic notebook")
        click("notes-save-notebook")
        awaitText("Renamed synthetic notebook")
    }

    fun searchAndDelete() {
        click("notes-delete-notebook")
        click("notes-confirm")
        awaitText("Saved revision changed or notebook is not empty. Reopen and retry.")
        click("notes-all-notebooks")
        type("notes-search-query", "edited body")
        click("notes-search")
        clickText("Synthetic title")
        click("notes-delete-note")
        click("notes-confirm")
        awaitText("No notes on this page")
        click("notes-delete-notebook")
        click("notes-confirm")
        awaitText("No notebooks on this page")
    }

    fun assertProtected() {
        rule.runOnIdle { check(secure()) }
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        try {
            // Secure content must not be visible in the central application viewport.
            val x = bitmap.width / 2
            val y = bitmap.height / 2
            check((x - SAMPLE_RADIUS..x + SAMPLE_RADIUS).all { column ->
                (y - SAMPLE_RADIUS..y + SAMPLE_RADIUS).all { row -> bitmap.getPixel(column, row) == Color.BLACK }
            }) { "Protected screenshot was not redacted" }
        } finally { bitmap.recycle() }
    }

    fun awaitUnprotected() = rule.waitUntil(NOTES_UI_TIMEOUT) { rule.runOnIdle { !secure() } }

    private fun secure() = rule.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0

    private companion object { const val SAMPLE_RADIUS = 32 }
}
