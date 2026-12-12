package org.vaachak.reader.study

import org.vaachak.study.core.ReaderSourceAnchor
import org.vaachak.study.core.vault.NoteDraft
import org.vaachak.study.core.vault.NoteView
import org.vaachak.study.core.vault.NotebookView

internal const val NOTE_TITLE_LIMIT = 1024
internal const val NOTE_BODY_LIMIT = 65536
internal const val NOTE_EXCERPT_LIMIT = 16384
internal const val NOTE_QUERY_LIMIT = 128

internal class NoteEditorState(val original: NoteView?, val draft: NoteDraft, val anchor: ReaderSourceAnchor?,
                               val editing: Boolean = original == null) {
    val dirty: Boolean get() {
        val old = original?.draft
        return draft.title != old?.title.orEmpty() || draft.body != old?.body.orEmpty() ||
            draft.excerpt != old?.excerpt.orEmpty() || draft.ink != old?.ink
    }
    val linked get() = original?.linked == true || anchor != null
    fun withDraft(value: NoteDraft) = NoteEditorState(original, value, anchor, editing)
    fun beginEdit() = NoteEditorState(original, draft, anchor, true)
}

internal class NotebookEditorState(val original: NotebookView?, val title: String) {
    val dirty get() = title != original?.title.orEmpty()
    fun withTitle(value: String) = NotebookEditorState(original, value)
}
