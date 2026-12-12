package org.vaachak.reader.study

import org.vaachak.study.core.ReaderSourceAnchor
import org.vaachak.study.core.vault.InkPage
import org.vaachak.study.core.vault.InkPaper
import org.vaachak.study.core.vault.InkPdfGeometry
import org.vaachak.study.core.vault.NoteDraft
import org.vaachak.study.core.vault.markupRaster

internal fun NotesUiModel.chooseMarkup() {
    val state = editor ?: return
    val anchor = state.anchor as? ReaderSourceAnchor.Pdf ?: return
    val draft = state.draft
    val newDraft = state.original == null && state.editing
    val canConvert = draft.ink == null && draft.excerpt.isEmpty()
    if (newDraft && canConvert) {
        task({
            val raster = markupRaster(anchor)
            InkPage(InkPaper.BLANK, pdf = InkPdfGeometry(raster.sourceWidth, raster.sourceHeight))
        }) { page -> this.draft(NoteDraft(draft.title, draft.body, ink = page)) }
    }
}
