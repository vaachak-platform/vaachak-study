package org.vaachak.study.core

import android.content.Context
import androidx.room.withTransaction
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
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

    suspend fun open(profile: String, id: String): PdfReaderSession = withContext(ioDispatcher) {
        mutex.withLock {
            val document = requirePdf(profile, id)
            val count = PdfProbeClient.inspect(app, pdfFile(document))
            requireSamePdf(document)
            PdfReaderSession(this@PdfLibraryAccess, document, count)
        }
    }

    suspend fun render(document: LibraryDocument, count: Int, spec: PdfRasterSpec): PdfPageRaster =
        withContext(ioDispatcher) {
            mutex.withLock {
                requireSamePdf(document)
                val page = PdfProbeClient.render(app, pdfFile(document), spec, count)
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

    private fun pdfFile(document: LibraryDocument): File {
        val directory = File(root.canonicalFile, ProfileRules.id(document.profileId))
        val file = File(directory, "${ProfileRules.id(document.id)}.document")
        ensureImport(file.canonicalFile == file.absoluteFile && file.isFile && file.length() == document.sizeBytes,
            "Private PDF copy is missing or invalid.")
        return file
    }
}
