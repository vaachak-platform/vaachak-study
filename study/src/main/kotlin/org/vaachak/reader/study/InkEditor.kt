package org.vaachak.reader.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.vaachak.study.core.vault.InkEraser
import org.vaachak.study.core.vault.InkHistory
import org.vaachak.study.core.vault.InkLimits
import org.vaachak.study.core.vault.InkPage
import org.vaachak.study.core.vault.InkPaper
import org.vaachak.study.core.vault.InkWidth
import org.vaachak.study.core.vault.NoteDraft

@Composable
internal fun PrivateInkEditor(model: NotesUiModel, state: NoteEditorState) {
    Column(Modifier.fillMaxSize().padding(16.dp).testTag("private-note-editor"),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (state.draft.ink?.pdf == null) "Handwritten note" else "PDF page markup",
            style = MaterialTheme.typography.titleLarge)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            if (StudyLayout.wide(maxWidth.value, LocalDensity.current.fontScale)) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        InkMetadata(model, state)
                        InkPrivacyNotice(model)
                    }
                    Column(Modifier.weight(2f).verticalScroll(rememberScrollState())) { InkWorkspace(model, state) }
                }
            } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                InkEditorFields(model, state)
                InkPrivacyNotice(model)
            }
        }
        NoteButton("Save note", "notes-save-note", state.draft.title.isNotBlank()) { model.saveNote() }
        NoteButton("Cancel / back", "notes-cancel", action = model::cancelEditor)
    }
}

@Composable
internal fun InkEditorFields(model: NotesUiModel, state: NoteEditorState) {
    InkMetadata(model, state)
    InkWorkspace(model, state)
}

@Composable
private fun InkMetadata(model: NotesUiModel, state: NoteEditorState) {
    val draft = state.draft
    val page = requireNotNull(draft.ink)
    model.message?.let { Text(it, Modifier.testTag("notes-message")) }
    Text(model.notebook?.title?.let { "Notebook: $it" } ?: "Handwritten note")
    Text(if (state.linked) "Linked reader position (not exact text selection)." else "Standalone note")
    var expanded by remember { mutableStateOf(true) }
    NoteButton(if (expanded) "Hide details" else "Title and caption", "ink-details") { expanded = !expanded }
    if (expanded) {
        OutlinedTextField(draft.title, { model.draft(NoteDraft(it.take(NOTE_TITLE_LIMIT), draft.body, ink = page)) },
            Modifier.fillMaxWidth().testTag("notes-title"), label = { Text("Title (required)") }, singleLine = true)
        OutlinedTextField(draft.body, { model.draft(NoteDraft(draft.title, it.take(NOTE_BODY_LIMIT), ink = page)) },
            Modifier.fillMaxWidth().testTag("notes-body"), label = { Text("Optional typed caption") }, maxLines = 3)
        if (state.original == null && page.strokes.isEmpty() && page.pdf == null) {
            NoteButton("Text note", "ink-to-text") { model.chooseText() }
        }
    }
}

@Composable
private fun InkPrivacyNotice(model: NotesUiModel) {
    Text("Save before leaving. Locking or backgrounding discards unsaved changes.")
    NoteButton("Lock notes", "notes-lock") { model.close() }
}

@Composable
private fun InkWorkspace(model: NotesUiModel, state: NoteEditorState) {
    val page = requireNotNull(state.draft.ink)
    val history = remember(state.original?.id, state.anchor) { InkHistory(page) }
    var options by remember { mutableStateOf(InkOptions()) }
    var limit by remember { mutableStateOf(false) }
    val commit: (InkPage) -> Boolean = { next ->
        var accepted = false
        model.guarded {
            limit = false
            model.inkPage(history.commit(next))
            accepted = model.editor?.draft?.ink == next
        }
        accepted
    }
    // Pass values, not the stable identity of a mutable history object, across the composable boundary.
    val availability = InkHistoryAvailability(history.canUndo, history.canRedo)
    InkToolbar(options, availability, { options = it }, { model.guarded { model.inkPage(history.undo()) } },
        { model.guarded { model.inkPage(history.redo()) } })
    if (page.pdf == null) {
        NoteButton(if (page.paper == InkPaper.RULED) "Paper: Ruled" else "Paper: Blank", "ink-paper") {
            commit(page.withPaper(if (page.paper == InkPaper.RULED) InkPaper.BLANK else InkPaper.RULED))
        }
    }
    if (limit) Text("Ink limit reached. This gesture was cancelled; saved ink is unchanged.")
    Text("${page.pointCount}/${InkLimits.MAX_POINTS} points · ${page.strokes.size}/${InkLimits.MAX_STROKES} strokes")
    if (page.pdf == null) InkSurface(page, options, true, InkCanvasCallbacks(commit) { limit = true })
    else InkMarkupSurface(model, state, options, commit) { limit = true }
}

private data class InkHistoryAvailability(val canUndo: Boolean, val canRedo: Boolean)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InkToolbar(options: InkOptions, availability: InkHistoryAvailability, change: (InkOptions) -> Unit,
                       undo: () -> Unit, redo: () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        CanvasTool.entries.forEach { tool ->
            InkChoice(tool.name.lowercase().replaceFirstChar { it.uppercase() }, "ink-tool-${tool.name.lowercase()}",
                tool == options.tool) {
                change(InkOptions(tool, options.width, options.eraser, options.finger, options.zoom))
            }
        }
        OutlinedButton(undo, Modifier.heightIn(min = 48.dp).testTag("ink-undo"), enabled = availability.canUndo) {
            Text("Undo")
        }
        OutlinedButton(redo, Modifier.heightIn(min = 48.dp).testTag("ink-redo"), enabled = availability.canRedo) {
            Text("Redo")
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (options.tool == CanvasTool.ERASER) InkEraser.entries.forEach { size ->
            InkChoice(size.name.lowercase(), "ink-eraser-${size.name.lowercase()}", size == options.eraser) {
                change(InkOptions(options.tool, options.width, size, options.finger, options.zoom))
            }
        } else InkWidth.entries.forEach { size ->
            InkChoice(size.name.lowercase(), "ink-width-${size.name.lowercase()}", size == options.width) {
                change(InkOptions(options.tool, size, options.eraser, options.finger, options.zoom))
            }
        }
        InkChoice("Finger ${if (options.finger) "on" else "off"}", "ink-finger", options.finger) {
            change(InkOptions(options.tool, options.width, options.eraser, !options.finger, options.zoom))
        }
        InkChoice("Zoom ${options.zoom}×", "ink-zoom", options.zoom > 1) {
            val zoom = if (options.zoom == 1) 2 else 1
            change(InkOptions(options.tool, options.width, options.eraser, options.finger, zoom))
        }
    }
}

@Composable
private fun InkChoice(label: String, tag: String, selected: Boolean, action: () -> Unit) {
    val modifier = Modifier.heightIn(min = 48.dp).testTag(tag)
    if (selected) Button(action, modifier) { Text("✓ $label") }
    else OutlinedButton(action, modifier) { Text(label) }
}

@Composable
internal fun SavedInkPreview(model: NotesUiModel, state: NoteEditorState) {
    val page = requireNotNull(state.draft.ink)
    Text("Handwritten note · ${page.strokes.size} strokes")
    val options = remember { InkOptions() }
    if (page.pdf == null) InkSurface(page, options, false, InkCanvasCallbacks({ false }, {}))
    else InkMarkupSurface(model, state, options, { false }, {})
}

@Composable
internal fun InkSurface(page: InkPage, options: InkOptions, editable: Boolean,
                        callbacks: InkCanvasCallbacks, raster: org.vaachak.study.core.PdfPageRaster? = null) {
    val colors = MaterialTheme.colorScheme.surface.toArgb() to MaterialTheme.colorScheme.onSurface.toArgb()
    AndroidView(factory = { InkCanvasView(it) },
        modifier = Modifier.fillMaxWidth().height(420.dp).testTag("ink-canvas"),
        update = { it.configure(page, options, InkAppearance(colors, raster), editable, callbacks) })
}
