package org.vaachak.reader.study

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.vaachak.study.core.vault.NoteDraft
import org.vaachak.study.core.vault.NotesExportType

@Composable
internal fun NoteEditor(model: NotesUiModel, state: NoteEditorState, route: NotesRoute?, export: NotesExportUi) {
    NoteDraftFields(state.draft, model::draft)
    Text(if (state.linked) "Linked reader position (not exact text selection)." else "Standalone note")
    Text("Save before leaving. Backgrounding, locking or changing profiles discards unsaved edits.")
    NoteButton("Save note", "notes-save-note", state.draft.title.isNotBlank(), model::saveNote)
    NoteButton("Cancel / back", "notes-cancel", action = model::cancelEditor)
    if (state.original != null && !state.dirty) NoteSavedActions(model, state, route, export)
}

@Composable
private fun NoteDraftFields(draft: NoteDraft, change: (NoteDraft) -> Unit) {
    OutlinedTextField(draft.title, { change(NoteDraft(it.take(NOTE_TITLE_LIMIT), draft.body, draft.excerpt)) },
        Modifier.fillMaxWidth().testTag("notes-title"), label = { Text("Title") }, singleLine = true)
    OutlinedTextField(draft.body, { change(NoteDraft(draft.title, it.take(NOTE_BODY_LIMIT), draft.excerpt)) },
        Modifier.fillMaxWidth().testTag("notes-body"), label = { Text("Note") }, minLines = 4, maxLines = 8)
    OutlinedTextField(draft.excerpt, { change(NoteDraft(draft.title, draft.body, it.take(NOTE_EXCERPT_LIMIT))) },
        Modifier.fillMaxWidth().testTag("notes-excerpt"), label = { Text("Optional excerpt") }, maxLines = 4)
}

@Composable
private fun NoteSavedActions(model: NotesUiModel, state: NoteEditorState, route: NotesRoute?, export: NotesExportUi) {
    if (state.linked && route != null) {
        NoteButton("Open original source", "notes-source") { model.openSource(route.openSource) }
    }
    NoteButton("Delete note", "notes-delete-note") { model.ask(NotesConfirmation.DELETE_NOTE) }
    NoteButton("Export text", "notes-export-text") { export.request(NotesExportType.TEXT) }
    NoteButton("Export Markdown", "notes-export-markdown") { export.request(NotesExportType.MARKDOWN) }
    export.Consent()
}

@Composable
internal fun NotesConfirm(model: NotesUiModel, kind: NotesConfirmation) {
    Text(when (kind) {
        NotesConfirmation.DELETE_NOTE -> "Delete this saved note? This is a logical deletion, not secure erasure."
        NotesConfirmation.DELETE_NOTEBOOK -> "Delete this notebook only if empty? Notes will not be cascaded."
        NotesConfirmation.DISCARD -> "Discard unsaved changes? Saved notes remain unchanged."
    })
    NoteButton("Confirm", "notes-confirm", action = model::confirm)
    NoteButton("Keep", "notes-keep", action = model::cancelConfirmation)
}
