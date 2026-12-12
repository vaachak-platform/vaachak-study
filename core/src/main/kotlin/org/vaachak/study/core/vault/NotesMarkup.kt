package org.vaachak.study.core.vault

import java.util.UUID
import org.vaachak.study.core.PdfPageRaster
import org.vaachak.study.core.ReaderSourceAnchor

/** Access only through the protected Notes session; no ordinary reader or file-cache handoff. */
suspend fun NotesSession.markupRaster(anchor: ReaderSourceAnchor.Pdf): PdfPageRaster =
    linked.markupRaster(token, anchor)

suspend fun NotesSession.markupRaster(id: UUID): PdfPageRaster {
    val saved = note(id)
    val geometry = saved.draft.ink?.pdf ?: throw VaultReferenceUnavailable()
    val anchor = (source(id) as? NotesSource.Available)?.anchor as? ReaderSourceAnchor.Pdf
        ?: throw VaultReferenceUnavailable()
    val raster = markupRaster(anchor)
    require(geometry == InkPdfGeometry(raster.sourceWidth, raster.sourceHeight)) { "PDF geometry changed" }
    return raster
}
