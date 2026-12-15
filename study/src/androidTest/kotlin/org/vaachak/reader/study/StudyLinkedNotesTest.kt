package org.vaachak.reader.study

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.lifecycle.ViewModelProvider
import org.vaachak.study.core.ReaderSourceAnchor
import androidx.compose.ui.test.performScrollToKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.vaachak.study.core.ImportResult
import org.vaachak.study.core.LibraryDocument
import org.vaachak.study.core.LibraryRepository
import org.vaachak.study.core.StudyDatabase

@RunWith(AndroidJUnit4::class)
class StudyLinkedNotesTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>(effectContext = StandardTestDispatcher())

    @Test fun pdfNoteReturnsToDisplayedPage() = withNotesProfile(rule) {
        val ui = NotesExercise(rule)
        withDocument("s02/text.pdf") { document ->
            openLibraryDocument(ui, document, "pdf-open")
            ui.awaitTag("pdf-raster")
            ui.click("pdf-next", scroll = false)
            ui.awaitText("Saved page 2")
            ui.click("pdf-create-note", scroll = false)
            createLinked(ui)
            ui.awaitTag("pdf-reader")
            ui.awaitText("Saved page 2")
            ui.click("pdf-back", scroll = false)
            verifySavedLink(ui)
            ui.awaitTag("pdf-reader")
            ui.awaitText("Saved page 2")
            ui.click("pdf-back", scroll = false)
            ui.awaitUnprotected()
        }
    }

    @Test fun epubNoteReturnsToAdmittedChapter() = withNotesProfile(rule) {
        val ui = NotesExercise(rule)
        withDocument("s024d/long.epub") { document ->
            openLibraryDocument(ui, document, "epub-open")
            ui.awaitText("Reading position saved · approximate")
            ui.click("epub-next", scroll = false)
            ui.awaitText("Chapter 2 of 2")
            ui.awaitText("Reading position saved · approximate")
            ui.click("epub-create-note", scroll = false)
            createLinked(ui)
            ui.awaitTag("epub-reader")
            ui.awaitText("Chapter 2 of 2")
            ui.click("epub-back", scroll = false)
            verifySavedLink(ui)
            ui.awaitTag("epub-reader")
            ui.awaitText("Chapter 2 of 2")
            ui.awaitText("Reading position saved · approximate")
            ui.click("epub-back", scroll = false)
            ui.awaitUnprotected()
        }
    }

    @Test fun todayResumesSavedPdfPosition() = withNotesProfile(rule) {
        val ui = NotesExercise(rule)
        // Import through the fixture database before subscribing to Today again.
        ui.click("nav-library", scroll = false)
        rule.onNodeWithTag("today-empty-session").assertDoesNotExist()
        withDocument("s02/text.pdf") { document ->
            ui.click("nav-today", scroll = false)
            ui.awaitTag("today-read-${document.id}")
            ui.click("today-read-${document.id}")
            ui.awaitTag("pdf-raster")
            val strip = rule.onNodeWithTag("pdf-action-strip").fetchSemanticsNode().boundsInRoot
            val canvas = rule.onNodeWithTag("pdf-canvas").fetchSemanticsNode().boundsInRoot
            val footer = rule.onNodeWithTag("pdf-footer").fetchSemanticsNode().boundsInRoot
            check(strip.bottom <= canvas.top && canvas.bottom <= footer.top && canvas.height > 0f)
            ui.click("pdf-next", scroll = false)
            ui.awaitText("Saved page 2")
            ui.click("pdf-back", scroll = false)
            ui.click("today-read-${document.id}")
            ui.awaitText("Saved page 2")
            ui.awaitTag("pdf-raster")
            ui.click("pdf-back", scroll = false)
        }
    }

    @Test fun protectedPdfMarkupAndSourceReturn() = withNotesProfile(rule) {
        val ui = NotesExercise(rule)
        withDocument("s02/text.pdf") { document ->
            openLibraryDocument(ui, document, "pdf-open")
            ui.awaitTag("pdf-raster")
            ui.awaitText("Saved page 1")
            ui.click("pdf-create-note", scroll = false)
            createInkLinked(ui, "notes-linked-markup", "Synthetic PDF markup")
            ui.awaitTag("ink-pdf-ready")
            InkTestInput(rule).gesture(ui, false)
            ui.awaitText("2/6000 points · 1/256 strokes")
            ui.click("ink-tool-eraser")
            InkTestInput(rule).gesture(ui, true)
            ui.awaitText("4/6000 points · 2/256 strokes")
            ui.click("notes-save-note", scroll = false)
            ui.awaitTag("pdf-reader")
            ui.awaitText("Saved page 1")
            ui.click("pdf-back", scroll = false)
            ui.openNotes()
            ui.clickText("Synthetic notebook")
            ui.clickText("Synthetic PDF markup · Handwritten")
            ui.awaitTag("ink-pdf-ready")
            ui.awaitText("Handwritten note · 2 strokes")
            ui.click("notes-source")
            ui.awaitTag("pdf-reader")
            ui.awaitText("Saved page 1")
            ui.click("pdf-back", scroll = false)
        }
    }

    @Test fun epubLinkedHandwritingReturnsToChapter() = withNotesProfile(rule) {
        val ui = NotesExercise(rule)
        withDocument("s024d/long.epub") { document ->
            openLibraryDocument(ui, document, "epub-open")
            ui.awaitText("Reading position saved · approximate")
            ui.click("epub-next", scroll = false)
            ui.awaitText("Chapter 2 of 2")
            ui.awaitText("Reading position saved · approximate")
            ui.click("epub-create-note", scroll = false)
            createInkLinked(ui, "notes-linked-ink", "Synthetic EPUB ink")
            InkTestInput(rule).gesture(ui, false)
            ui.awaitText("2/6000 points · 1/256 strokes")
            ui.click("notes-save-note", scroll = false)
            ui.awaitTag("epub-reader")
            ui.awaitText("Chapter 2 of 2")
            ui.click("epub-back", scroll = false)
        }
    }

    private fun createInkLinked(ui: NotesExercise, type: String, title: String) {
        openInkContext(ui, type)
        ui.type("notes-title", title)
        ui.click("notes-new-notebook")
        ui.type("notes-notebook-title", "Synthetic notebook")
        ui.click("notes-save-notebook")
        ui.awaitText("Notebook: Synthetic notebook")
        ui.click("ink-details")
        ui.click("ink-finger")
        ui.assertProtected()
    }

    private fun openInkContext(ui: NotesExercise, type: String) {
        try {
            ui.awaitTag("linked-note-context")
            ui.awaitTag("notes-enter")
            // Reader dialog disposal can precede the activity regaining window focus.
            rule.waitUntil(NOTES_UI_TIMEOUT) { rule.runOnIdle { rule.activity.hasWindowFocus() } }
            ui.click("notes-enter")
            ui.click(type)
        } catch (failure: androidx.compose.ui.test.ComposeTimeoutException) {
            throw IllegalStateException(inkAdmissionState(), failure)
        }
    }

    /** State flags only: never include notes, source identifiers, locators or error contents. */
    private fun inkAdmissionState(): String = rule.runOnIdle {
        val activity = rule.activity
        val model = ViewModelProvider(activity)[StudyViewModel::class.java].notesUi
        val editor = model.editor
        "Linked ink admission: focused=${activity.hasWindowFocus()}, opened=${model.opened}, " +
            "busy=${model.busy}, editor=${editor != null}, pdf=${editor?.anchor is ReaderSourceAnchor.Pdf}, " +
            "messagePresent=${model.message != null}"
    }

    private fun createLinked(ui: NotesExercise) {
        ui.awaitTag("notes-enter")
        ui.click("notes-enter")
        ui.type("notes-title", "Synthetic title")
        ui.type("notes-body", "Synthetic body")
        ui.click("notes-new-notebook")
        ui.type("notes-notebook-title", "Synthetic notebook")
        ui.click("notes-save-notebook")
        ui.awaitText("Notebook: Synthetic notebook")
        ui.awaitText("Linked reader position (not exact text selection).")
        ui.assertProtected()
        ui.click("notes-save-note", scroll = false)
    }

    private fun verifySavedLink(ui: NotesExercise) {
        ui.awaitUnprotected()
        ui.openNotes()
        ui.clickText("Synthetic notebook")
        ui.clickText("Synthetic title")
        ui.awaitText("Synthetic body")
        ui.click("notes-source")
    }

    private fun openLibraryDocument(ui: NotesExercise, document: LibraryDocument, tag: String) {
        ui.click("nav-library", scroll = false)
        ui.awaitTag("library-results")
        rule.onNodeWithTag("library-results").performScrollToKey(document.id)
        ui.click("document-${document.id}", scroll = false)
        ui.click(tag)
    }

    private fun withDocument(asset: String, exercise: (LibraryDocument) -> Unit) {
        val registry = InstrumentationRegistry.getInstrumentation()
        val db = StudyDatabase.open(registry.targetContext)
        val library = LibraryRepository(db, registry.targetContext, Dispatchers.IO)
        try {
            val document = runBlocking {
                val profile = db.profiles().observe().first().single { it.active }
                (library.importStream(profile.id, asset.substringAfterLast('/')) {
                    registry.context.assets.open(asset)
                } as ImportResult.Added).document
            }
            try { exercise(document) } finally {
                runBlocking { library.remove(document.profileId, document.id) }
            }
        } finally { db.close() }
    }
}
