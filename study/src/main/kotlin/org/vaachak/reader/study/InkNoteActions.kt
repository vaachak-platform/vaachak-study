package org.vaachak.reader.study

import org.vaachak.study.core.vault.InkPage
import org.vaachak.study.core.vault.NoteDraft

internal fun NotesUiModel.startInkNote() = guarded {
    if (notebook != null) editor = NoteEditorState(null, NoteDraft("", "", ink = InkPage()), null)
}

internal fun NotesUiModel.chooseInk() = guarded {
    val state = editor ?: return@guarded
    val draft = state.draft
    val newDraft = state.original == null && state.editing
    val canConvert = draft.ink == null && draft.excerpt.isEmpty()
    if (newDraft && canConvert) {
        editor = state.withDraft(NoteDraft(draft.title, draft.body, ink = InkPage()))
    }
}

internal fun NotesUiModel.chooseText() = guarded {
    val state = editor ?: return@guarded
    val draft = state.draft
    val ink = draft.ink ?: return@guarded
    val emptyHandwriting = ink.strokes.isEmpty() && ink.pdf == null
    if (state.original == null && state.editing && emptyHandwriting) {
        editor = state.withDraft(NoteDraft(draft.title, draft.body))
    }
}

internal fun NotesUiModel.inkPage(page: InkPage) = guarded {
    val state = editor ?: return@guarded
    if (state.editing && state.draft.ink != null) {
        editor = state.withDraft(NoteDraft(state.draft.title, state.draft.body, ink = page))
    }
}
