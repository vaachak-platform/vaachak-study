package org.vaachak.reader.study

import java.util.UUID
import org.vaachak.study.core.ReaderSourceAnchor
import org.vaachak.study.core.vault.NoteDraft

internal fun NotesUiModel.startNote(anchor: ReaderSourceAnchor?) = guarded {
    if (notebook != null) editor = NoteEditorState(null, NoteDraft("", ""), anchor)
}

internal fun NotesUiModel.openNote(id: UUID) = task({ note(id) }) {
    editor = NoteEditorState(it, it.draft, null)
    clearSearch()
}

internal fun NotesUiModel.draft(value: NoteDraft) = guarded {
    editor?.takeIf { it.editing }?.let { editor = it.withDraft(value) }
}

internal fun NotesUiModel.beginEdit() = guarded { editor = editor?.beginEdit() }

internal fun NotesUiModel.saveNote(onSaved: ((UUID) -> Unit)? = null) {
    val state = editor ?: return
    val parent = state.original?.notebook ?: notebook?.id
    if (parent == null || state.draft.title.isBlank() || !state.editing) return
    task({
        val original = state.original
        if (original == null) createNote(parent, state.draft, state.anchor)
        else { updateNote(original.id, original.revision, state.draft); original.id }
    }) { id ->
        editor = null
        if (onSaved == null) openNote(id) else onSaved(id)
    }
}

internal fun NotesUiModel.cancelEditor() = guarded {
    if (dirty) confirmation = NotesConfirmation.DISCARD else discard()
}

internal fun NotesUiModel.discard() = guarded {
    val parent = editor?.original?.notebook
    editor = null
    notebookEdit = null
    confirmation = null
    // Refresh saved contents even when returning to the already selected notebook.
    if (parent != null) browseNotes(parent)
}
