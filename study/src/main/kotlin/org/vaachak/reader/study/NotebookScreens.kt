package org.vaachak.reader.study

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.util.UUID

@Composable
internal fun NotebookBrowser(model: NotesUiModel, route: NotesRoute?) {
    if (route?.anchor != null) Text("Choose a notebook for the linked reader position.")
    NoteButton("New notebook", "notes-new-notebook") { model.editNotebook() }
    NotesSearch(model)
    if (model.notebooks.items.isEmpty()) Text("No notebooks on this page")
    model.notebooks.items.forEach { item ->
        NoteButton(item.title, "notes-notebook-${item.id}") { model.browseNotes(item.id) }
    }
    NotesPaging(model.notebooks.next, { model.browseNotebooks() }, { model.browseNotebooks(it) })
}

@Composable
internal fun NotebookContents(model: NotesUiModel, route: NotesRoute?) {
    val item = model.notebook ?: return
    Text(item.title)
    NoteButton("All notebooks", "notes-all-notebooks") { model.browseNotebooks() }
    NoteButton("Rename notebook", "notes-rename-notebook") { model.editNotebook(item) }
    NoteButton("Delete empty notebook", "notes-delete-notebook") { model.ask(NotesConfirmation.DELETE_NOTEBOOK) }
    val anchor = route?.anchor
    NoteButton(if (anchor != null) "New linked note" else "New note", "notes-new-note") {
        model.startNote(anchor)
        route?.consumeAnchor?.invoke()
    }
    if (model.notes.items.isEmpty()) Text("No notes on this page")
    model.notes.items.forEach { note ->
        NoteButton(note.title, "notes-note-${note.id}") { model.openNote(note.id) }
    }
    NotesPaging(model.notes.next, { model.browseNotes(item.id) }, { model.browseNotes(item.id, it) })
}

@Composable
private fun NotesPaging(next: UUID?, first: () -> Unit, more: (UUID) -> Unit) {
    NoteButton("First page", "notes-first-page", action = first)
    if (next != null) NoteButton("Next page", "notes-next-page") { more(next) }
}

@Composable
internal fun NotebookEditor(model: NotesUiModel, state: NotebookEditorState) {
    OutlinedTextField(state.title, model::notebookTitle, Modifier.fillMaxWidth().testTag("notes-notebook-title"),
        label = { Text("Notebook title") }, singleLine = true)
    NoteButton("Save notebook", "notes-save-notebook", state.title.isNotBlank(), model::saveNotebook)
    NoteButton("Cancel", "notes-cancel", action = model::cancelEditor)
    Text("Unsaved changes are discarded if Study loses access to this protected screen.")
}

@Composable
private fun NotesSearch(model: NotesUiModel) {
    OutlinedTextField(model.queryText, model::changeQuery, Modifier.fillMaxWidth().testTag("notes-search-query"),
        label = { Text("Search private notes") }, singleLine = true)
    NoteButton("Search", "notes-search", model.queryText.isNotBlank(), model::find)
    model.matches?.let { result ->
        if (result.incomplete) Text("Limited search: at most 500 records and 20 matches. Refine your query.")
        if (result.items.isEmpty()) Text("No matches")
        result.items.forEach { hit ->
            NoteButton(hit.title, "notes-hit-${hit.id}") {
                if (hit.notebook == null) model.browseNotes(hit.id) else model.openNote(hit.id)
            }
        }
    }
}
