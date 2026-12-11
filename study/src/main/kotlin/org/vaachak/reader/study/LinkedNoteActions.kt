package org.vaachak.reader.study

import java.util.UUID
import org.vaachak.study.core.ReaderSourceAnchor
import org.vaachak.study.core.vault.NoteDraft
import org.vaachak.study.core.vault.NotebookView

internal fun NotesUiModel.startLinkedDraft(anchor: ReaderSourceAnchor, suggested: UUID?) {
    guarded { editor = NoteEditorState(null, NoteDraft("", ""), anchor) }
    linkedNotebookPage(suggested = suggested)
}

internal fun NotesUiModel.linkedNotebookPage(after: UUID? = null, suggested: UUID? = null) =
    task({ notebooks(after) }) { page ->
        notebooks = page
        if (notebook == null) notebook = page.items.firstOrNull { it.id == suggested }
    }

internal fun NotesUiModel.chooseLinkedNotebook(item: NotebookView) = guarded {
    // Choice must come from the authenticated page, not a caller-supplied plaintext record.
    notebook = notebooks.items.firstOrNull { it.id == item.id }
}

internal fun NotesUiModel.saveLinkedNotebook() {
    val value = notebookEdit?.title ?: return
    if (value.isBlank()) return
    task({ notebook(createNotebook(value)) }) {
        notebook = it
        notebookEdit = null
    }
}

internal fun NotesUiModel.cancelLinkedNotebook() = guarded { notebookEdit = null }
