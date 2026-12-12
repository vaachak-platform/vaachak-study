package org.vaachak.reader.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable
internal fun PrivateNoteEditorLayout(model: NotesUiModel, state: NoteEditorState) {
    if (state.draft.ink != null) {
        PrivateInkEditor(model, state)
        return
    }
    Column(Modifier.fillMaxSize().padding(16.dp).testTag("private-note-editor"),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (state.original == null) "New note" else "Edit note", style = MaterialTheme.typography.titleLarge)
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            model.message?.let { Text(it, Modifier.testTag("notes-message")) }
            NoteDraftFields(state.draft, model::draft)
            Text(if (state.linked) "Linked reader position (not exact text selection)." else "Standalone note")
            Text("Save before leaving. Backgrounding, locking or changing profiles discards unsaved edits.")
            NoteButton("Lock notes", "notes-lock") { model.close() }
        }
        NoteButton("Save note", "notes-save-note", state.draft.title.isNotBlank()) { model.saveNote() }
        NoteButton("Cancel / back", "notes-cancel", action = model::cancelEditor)
    }
}
