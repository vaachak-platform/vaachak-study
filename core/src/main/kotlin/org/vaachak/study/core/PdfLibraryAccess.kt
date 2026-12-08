package org.vaachak.study.core

import android.content.Context
import androidx.room.withTransaction
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** All path resolution and authorization stay in the host, under the existing library mutex. */
internal class PdfLibraryAccess(
    private val db: StudyDatabase,
    private val app: Context,
    private val ioDispatcher: CoroutineDispatcher,
    private val mutex: Mutex,
    private val root: File,
) {
    private val dao = db.library()
    private val bookmarks = db.pdfBookmarks()

    suspend fun open(profile: String, id: String): PdfReaderSession = withContext(ioDispatcher) {
        mutex.withLock {
            val document = requirePdf(profile, id)
            val count = PdfProbeClient.inspect(app, pdfFile(root, document))
            requireSamePdf(document)
            PdfReaderSession(this@PdfLibraryAccess, document, count)
        }
    }

    suspend fun render(document: LibraryDocument, count: Int, spec: PdfRasterSpec): PdfPageRaster =
        withContext(ioDispatcher) {
            mutex.withLock {
                requireSamePdf(document)
                val page = PdfProbeClient.render(app, pdfFile(root, document), spec, count)
                requireSamePdf(document)
                currentCoroutineContext().ensureActive()
                page
            }
        }

    suspend fun savePage(document: LibraryDocument, page: Int) {
        db.withTransaction {
            requireSamePdf(document)
            check(dao.updatePosition(document.profileId, document.id, "pdf:v1:$page") == 1)
        }
    }

    suspend fun text(document: LibraryDocument, count: Int, request: PdfTextRequest): PdfTextReply =
        withContext(ioDispatcher) {
            mutex.withLock {
                requireSamePdf(document)
                currentCoroutineContext().ensureActive()
                // Finish an issued bounded exchange even if the tools panel leaves composition.
                val reply = withContext(NonCancellable) {
                    PdfProbeClient.text(app, pdfFile(root, document), request, count)
                }
                requireSamePdf(document)
                currentCoroutineContext().ensureActive()
                reply
            }
        }

    suspend fun bookmarkPages(document: LibraryDocument): List<Int> = bookmarkTransaction(document) {
        bookmarks.pages(document.profileId, document.id, document.sha256)
    }

    suspend fun setBookmark(document: LibraryDocument, page: Int, selected: Boolean): Unit =
        bookmarkTransaction(document) {
            val pages = bookmarks.pages(document.profileId, document.id, document.sha256)
            if (selected && page !in pages) {
                ensureImport(pages.size < MAX_PDF_BOOKMARKS, "PDF bookmark limit reached.")
                bookmarks.insert(PdfBookmark(document.id, document.profileId, document.sha256, page))
            } else if (!selected && page in pages) {
                check(bookmarks.remove(document.profileId, document.id, document.sha256, page) == 1)
            }
        }

    suspend fun authorizeAnchor(document: LibraryDocument) = withContext(ioDispatcher) {
        mutex.withLock {
            requireSamePdf(document)
            val file = pdfFile(root, document)
            verifyPdfEdition(file, document.sizeBytes, document.sha256) { currentCoroutineContext().ensureActive() }
            requireSamePdf(document)
        }
    }

    private suspend fun <T> bookmarkTransaction(document: LibraryDocument, action: suspend () -> T): T =
        withContext(ioDispatcher) {
            mutex.withLock {
                db.withTransaction {
                    requireSamePdf(document)
                    pdfFile(root, document)
                    action()
                }
            }
        }

    private suspend fun requirePdf(profile: String, id: String): LibraryDocument {
        ensureImport(dao.active(ProfileRules.id(profile)) == 1, "Profile changed. Reopen the PDF.")
        val document = dao.find(profile, ProfileRules.id(id)) ?: throw ImportFailure("PDF not found.")
        ensureImport(document.format == "PDF" && !document.pendingRemoval, "PDF is unavailable.")
        return document
    }

    private suspend fun requireSamePdf(expected: LibraryDocument) {
        val current = requirePdf(expected.profileId, expected.id)
        ensureImport(current.sha256 == expected.sha256 && current.sizeBytes == expected.sizeBytes,
            "PDF identity changed. Reopen the document.")
    }

    private companion object { const val MAX_PDF_BOOKMARKS = 256 }
}

private fun pdfFile(root: File, document: LibraryDocument): File {
    val directory = File(root.canonicalFile, ProfileRules.id(document.profileId))
    val file = File(directory, "${ProfileRules.id(document.id)}.document")
    ensureImport(file.canonicalFile == file.absoluteFile && file.isFile && file.length() == document.sizeBytes,
        "Private PDF copy is missing or invalid.")
    return file
}
