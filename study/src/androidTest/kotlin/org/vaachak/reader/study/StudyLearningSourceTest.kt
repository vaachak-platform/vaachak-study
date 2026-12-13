package org.vaachak.reader.study

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToKey
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.vaachak.study.core.ImportResult
import org.vaachak.study.core.LibraryRepository
import org.vaachak.study.core.StudyDatabase
import org.vaachak.study.core.vault.QuestionDraft

@RunWith(AndroidJUnit4::class)
class StudyLearningSourceTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun readerLinkedQuestionAndUnavailablePracticeSource() = withNotesProfile(rule) {
        val ui = NotesExercise(rule)
        // Import before subscribing to Library (same fixture ordering as StudyLinkedNotesTest).
        val registry = InstrumentationRegistry.getInstrumentation()
        val db = StudyDatabase.open(registry.targetContext)
        val library = LibraryRepository(db, registry.targetContext, Dispatchers.IO)
        try {
            val document = runBlocking {
                val profile = db.profiles().observe().first().single { it.active }
                (library.importStream(profile.id, "learning-source.pdf") {
                    registry.context.assets.open("s02/text.pdf")
                } as ImportResult.Added).document
            }
            var removed = false
            try {
                createLinkedQuestion(ui, document.id)
                val model = rule.runOnIdle { ViewModelProvider(rule.activity)[StudyViewModel::class.java].learningUi }
                rule.waitUntil(NOTES_UI_TIMEOUT) { rule.runOnIdle { !model.busy } }
                val entry = rule.runOnIdle {
                    check(model.message == null) { "Linked question save did not succeed" }
                    checkNotNull(model.data).questions.single()
                }
                val question = entry.content as QuestionDraft
                assertEquals("Linked synthetic prompt", question.prompt)
                assertTrue(question.source != null)
                ui.awaitTag("learning-question-${entry.id}")
                // Remove only our synthetic original; the frozen question remains available.
                runBlocking { library.remove(document.profileId, document.id) }
                removed = true
                verifyMissingSource(ui, entry.id.toString())
            } finally {
                if (!removed) runBlocking { library.remove(document.profileId, document.id) }
            }
        } finally { db.close() }
    }

    private fun createLinkedQuestion(ui: NotesExercise, documentId: String) {
        ui.click("nav-library", scroll = false)
        ui.awaitTag("library-results")
        rule.onNodeWithTag("library-results").performScrollToKey(documentId)
        ui.click("document-${documentId}", scroll = false)
        ui.click("pdf-open")
        ui.awaitTag("pdf-raster")
        ui.awaitText("Saved page 1")
        ui.click("pdf-create-card")
        ui.awaitTag("learning-enter")
        ui.click("learning-enter")
        ui.click("learning-linked-question")
        ui.type("learning-topic", "Source topic")
        ui.type("learning-prompt", "Linked synthetic prompt")
        ui.type("learning-option-0", "A")
        ui.type("learning-option-1", "B")
        ui.click("learning-key-0")
        ui.type("learning-explain", "Source explanation")
        ui.click("learning-save-question")
        // The prompt is already present in the editor. Wait for the saved bank, not editor text.
        ui.awaitTag("learning-new-question")
        ui.awaitText("Linked synthetic prompt")
    }

    private fun verifyMissingSource(ui: NotesExercise, entryId: String) {
        ui.click("learning-question-$entryId")
        ui.click("learning-source-$entryId")
        ui.awaitText("Original source missing. Learning content retained.")
        ui.click("learning-cancel")
        ui.click("learning-discard")
        ui.click("learning-hub")
        ui.click("learning-practice-setup")
        ui.click("learning-start-practice")
        ui.click("learning-answer-0")
        ui.click("learning-check-answer")
        ui.click("learning-practice-source")
        ui.click("learning-practice-source-cancel")
        ui.click("learning-practice-source")
        ui.click("learning-practice-source-confirm")
        ui.awaitText("Original source unavailable. Practice remains open.")
        ui.click("learning-practice-next")
        ui.awaitText("Practice · 1 / 1")
        ui.click("learning-hub")
        ui.click("learning-lock")
        ui.click("nav-today", scroll = false)
        ui.awaitUnprotected()
    }
}
