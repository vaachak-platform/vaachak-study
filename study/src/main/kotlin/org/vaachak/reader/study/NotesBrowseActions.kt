package org.vaachak.reader.study

import java.util.UUID
import org.vaachak.study.core.vault.NotebookView
import org.vaachak.study.core.vault.NotesPage

internal fun NotesUiModel.browseNotebooks(after: UUID? = null) = task({ notebooks(after) }) {
    notebooks = it
    notebook = null
    notes = NotesPage(emptyList(), null)
    editor = null
    notebookEdit = null
    clearSearch()
}

internal fun NotesUiModel.browseNotes(id: UUID, after: UUID? = null) = task({ notebook(id) to notes(id, after) }) {
    notebook = it.first
    notes = it.second
    editor = null
    notebookEdit = null
    clearSearch()
}

internal fun NotesUiModel.editNotebook(existing: NotebookView? = null) = guarded {
    notebookEdit = NotebookEditorState(existing, existing?.title.orEmpty())
}

internal fun NotesUiModel.notebookTitle(title: String) = guarded {
    notebookEdit = notebookEdit?.withTitle(title.take(NOTE_TITLE_LIMIT))
}

internal fun NotesUiModel.saveNotebook() {
    val draft = notebookEdit ?: return
    if (draft.title.isBlank()) return
    task({
        val old = draft.original
        if (old == null) createNotebook(draft.title)
        else { renameNotebook(old.id, old.revision, draft.title); old.id }
    }) { id -> notebookEdit = null; browseNotes(id) }
}
