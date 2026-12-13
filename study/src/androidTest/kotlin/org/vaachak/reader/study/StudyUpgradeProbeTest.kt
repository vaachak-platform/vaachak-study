package org.vaachak.reader.study

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/** Default CI covers normal reopen; dedicated old-APK upgrade supplies a verified synthetic profile ID. */
@RunWith(AndroidJUnit4::class)
class StudyUpgradeProbeTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun preservedNoteCanBeOpened() {
        val id = InstrumentationRegistry.getArguments().getString("upgradeProfile")
        if (id == null) withNotesProfile(rule) {
            val ui = NotesExercise(rule)
            ui.openNotes()
            ui.createNotebook()
            ui.createNote()
            close(ui)
            verify(ui)
        } else verifyUpgrade(id)
    }

    private fun verifyUpgrade(id: String) {
        require(UUID.fromString(id).toString() == id)
        awaitStudyText(rule, "Save goal")
        val model = rule.runOnIdle { ViewModelProvider(rule.activity)[StudyViewModel::class.java] }
        val original = rule.runOnIdle { model.profiles.value.single { it.active }.id }
        try {
            rule.runOnIdle {
                check(model.profiles.value.single { it.id == id }.name.startsWith("Notes QA "))
                model.selectProfile(id)
            }
            rule.waitUntil(NOTES_UI_TIMEOUT) { model.profiles.value.singleOrNull { it.active }?.id == id }
            verify(NotesExercise(rule))
        } finally {
            rule.runOnIdle { model.notesUi.close(); model.selectProfile(original) }
            rule.waitUntil(NOTES_UI_TIMEOUT) { model.profiles.value.singleOrNull { it.active }?.id == original }
        }
    }

    private fun verify(ui: NotesExercise) {
        ui.openNotes()
        ui.clickText("Synthetic notebook")
        ui.clickText("Synthetic title")
        ui.awaitText("Synthetic body")
        ui.assertProtected()
        close(ui)
    }

    private fun close(ui: NotesExercise) {
        ui.click("notes-lock")
        ui.click("nav-today", scroll = false)
        ui.awaitUnprotected()
    }
}
