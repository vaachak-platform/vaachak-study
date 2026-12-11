package org.vaachak.study.core

import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import java.util.concurrent.atomic.AtomicBoolean

/** A profile-bound logical reader handle. Each page uses a separate isolated native exchange. */
class PdfReaderSession internal constructor(
    private val repository: PdfLibraryAccess,
    val document: LibraryDocument,
    val pageCount: Int,
) : AutoCloseable {
    private val closed = AtomicBoolean(false)
    val initialPage: Int = restoredPdfPage(document.readingPosition, pageCount)
    val textRanges = PdfTextRanges(this)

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

    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.VANILLA_ICE_CREAM)
    val textAvailable: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM

    suspend fun bookmarks(): List<Int> {
        requireOpen()
        val pages = repository.bookmarkPages(document)
        requireOpen()
        return pages.filter { it in 0 until pageCount }
    }

    suspend fun setBookmark(page: Int, selected: Boolean) {
        requireOpen()
        require(page in 0 until pageCount)
        repository.setBookmark(document, page, selected)
        requireOpen()
    }

    suspend fun pageText(page: Int): PdfPageText {
        requireOpen(textRequired = true)
        require(page in 0 until pageCount)
        val reply = repository.text(document, pageCount, PdfTextRequest(page, 1, null))
        requireOpen()
        return PdfPageText(page, checkNotNull(reply.text), reply.truncated)
    }

    suspend fun search(query: String, firstPage: Int = 0): PdfSearchResult {
        requireOpen(textRequired = true)
        return searchPdfWindow(query, firstPage, pageCount) { request ->
            requireOpen()
            repository.text(document, pageCount, request).also { requireOpen() }
        }
    }

    suspend fun anchor(page: Int): ReaderSourceAnchor.Pdf {
        requireOpen()
        require(page in 0 until pageCount)
        repository.authorizeAnchor(document)
        requireOpen()
        return ReaderSourceAnchor.Pdf(document.readerEdition(), page)
    }

    suspend fun resolve(anchor: ReaderSourceAnchor.Pdf): Int {
        val page = anchor.pageFor(document.readerEdition(), pageCount)
        this.anchor(page)
        return page
    }

    override fun close() {
        closed.set(true)
    }

    private fun requireOpen(textRequired: Boolean = false) {
        ensureImport(!closed.get(), "PDF reader session is closed.")
        if (textRequired) ensureImport(textAvailable, "PDF text tools require Android 15 or newer.")
    }
}
