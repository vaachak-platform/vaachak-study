package org.vaachak.study.core

import java.util.concurrent.atomic.AtomicBoolean

/** A profile-bound logical reader handle. Each page uses a separate isolated native exchange. */
class PdfReaderSession internal constructor(
    private val repository: PdfLibraryAccess,
    val document: LibraryDocument,
    val pageCount: Int,
) : AutoCloseable {
    private val closed = AtomicBoolean(false)
    val initialPage: Int = restoredPdfPage(document.readingPosition, pageCount)

    suspend fun render(pageIndex: Int, maxWidth: Int, maxHeight: Int): PdfPageRaster {
        requireOpen()
        require(pageIndex in 0 until pageCount)
        val page = repository.render(document, pageCount, PdfRasterSpec(pageIndex, maxWidth, maxHeight))
        requireOpen()
        return page
    }

    /** Only call for a page that has actually been displayed. Positions are zero-based. */
    suspend fun savePage(pageIndex: Int) {
        requireOpen()
        require(pageIndex in 0 until pageCount)
        repository.savePage(document, pageIndex)
    }

    override fun close() {
        closed.set(true)
    }

    private fun requireOpen() {
        ensureImport(!closed.get(), "PDF reader session is closed.")
    }
}
