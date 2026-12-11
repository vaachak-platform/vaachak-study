package org.vaachak.reader.study

internal fun NotesUiModel.ask(kind: NotesConfirmation) = guarded { confirmation = kind }
internal fun NotesUiModel.cancelConfirmation() = guarded { confirmation = null }

internal fun NotesUiModel.confirm() {
    val kind = confirmation ?: return
    cancelConfirmation()
    when (kind) {
        NotesConfirmation.DISCARD -> discard()
        NotesConfirmation.DELETE_NOTE -> deleteNote()
        NotesConfirmation.DELETE_NOTEBOOK -> deleteNotebook()
    }
}

internal fun NotesUiModel.deleteNote() {
    val note = editor?.original ?: return
    task({ deleteNote(note.id, note.revision) }) { editor = null; browseNotes(note.notebook) }
}

internal fun NotesUiModel.deleteNotebook() {
    val current = notebook ?: return
    task({ deleteNotebook(current.id, current.revision) }) { browseNotebooks() }
}
