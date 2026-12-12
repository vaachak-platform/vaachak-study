package org.vaachak.reader.study

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import org.vaachak.study.core.vault.NoteDraft

@Composable
internal fun SavedNoteDetail(model: NotesUiModel, state: NoteEditorState, route: NotesRoute?, export: NotesExportUi) {
    Text(state.draft.title, style = MaterialTheme.typography.titleLarge)
    Text(state.draft.body)
    state.draft.ink?.let { SavedInkPreview(it) }
    if (state.draft.excerpt.isNotEmpty()) {
        Text("Excerpt", style = MaterialTheme.typography.titleMedium)
        Text(state.draft.excerpt)
    }
    Text(if (state.linked) "Linked reader position (not exact text selection)." else "Standalone note")
    NoteSavedActions(model, state, route, export)
    NoteButton("Back to notebook", "notes-cancel", action = model::cancelEditor)
}

@Composable
internal fun NoteDraftFields(draft: NoteDraft, change: (NoteDraft) -> Unit) {
    OutlinedTextField(draft.title, { change(NoteDraft(it.take(NOTE_TITLE_LIMIT), draft.body, draft.excerpt)) },
        Modifier.fillMaxWidth().testTag("notes-title"), label = { Text("Title (required)") }, singleLine = true)
    OutlinedTextField(draft.body, { change(NoteDraft(draft.title, it.take(NOTE_BODY_LIMIT), draft.excerpt)) },
        Modifier.fillMaxWidth().testTag("notes-body"), label = { Text("Note") }, minLines = 4, maxLines = 8)
    var expanded by remember { mutableStateOf(draft.excerpt.isNotEmpty()) }
    NoteButton(if (expanded) "Hide excerpt" else "Add optional excerpt", "notes-excerpt-toggle") {
        expanded = !expanded
    }
    if (expanded) OutlinedTextField(draft.excerpt,
        { change(NoteDraft(draft.title, draft.body, it.take(NOTE_EXCERPT_LIMIT))) },
        Modifier.fillMaxWidth().testTag("notes-excerpt"), label = { Text("Optional excerpt") }, maxLines = 4)
}

@Composable
private fun NoteSavedActions(model: NotesUiModel, state: NoteEditorState, route: NotesRoute?, export: NotesExportUi) {
    NoteButton("Edit note", "notes-edit-note", action = model::beginEdit)
    if (state.linked && route != null) {
        NoteButton("Open original source", "notes-source") { model.openSource(route.openSource) }
    }
    if (state.draft.ink == null) {
        NoteButton("Export saved note", "notes-export", action = export::formats)
        export.Consent()
    } else Text("Ink PNG export is not available in this implementation slice.")
    Text("Manage saved note", style = MaterialTheme.typography.titleMedium)
    NoteButton("Delete note", "notes-delete-note") { model.ask(NotesConfirmation.DELETE_NOTE) }
}

@Composable
internal fun NotesConfirm(model: NotesUiModel, kind: NotesConfirmation, afterDiscard: (() -> Unit)? = null) {
    Text(when (kind) {
        NotesConfirmation.DELETE_NOTE -> "Delete this saved note? This is a logical deletion, not secure erasure."
        NotesConfirmation.DELETE_NOTEBOOK -> "Delete this notebook only if empty? Notes will not be cascaded."
        NotesConfirmation.DISCARD -> "Discard unsaved changes? Saved notes remain unchanged."
    })
    NoteButton(when (kind) {
        NotesConfirmation.DELETE_NOTE -> "Delete note"
        NotesConfirmation.DELETE_NOTEBOOK -> "Delete empty notebook"
        NotesConfirmation.DISCARD -> "Discard changes"
    }, "notes-confirm") {
        model.confirm()
        if (kind == NotesConfirmation.DISCARD) afterDiscard?.invoke()
    }
    NoteButton("Keep", "notes-keep", action = model::cancelConfirmation)
}
