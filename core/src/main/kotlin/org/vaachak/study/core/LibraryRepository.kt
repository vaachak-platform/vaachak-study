package org.vaachak.study.core

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.room.withTransaction
import java.io.File
import java.io.InputStream
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

sealed interface ImportResult {
    data class Added(val document: LibraryDocument) : ImportResult
    data class Duplicate(val document: LibraryDocument) : ImportResult
}

class LibraryRepository(
    private val db: StudyDatabase,
    context: Context,
    private val ioDispatcher: CoroutineDispatcher,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val app = context.applicationContext
    private val dao = db.library()
    private val mutex = Mutex()
    private val root = File(app.noBackupFilesDir, "study-documents-v1")
    private val pdfAccess = PdfLibraryAccess(db, app, ioDispatcher, mutex, root)
    internal val epubReading = EpubReadingStore(db, ioDispatcher, mutex, root)

    private val epubAccess = EpubLibraryAccess(app, db, epubReading, root, ioDispatcher)
    val organizer = LibraryOrganizer(db)
    val relink = LibraryRelink(db, app, ioDispatcher, mutex, root)

    suspend fun openEpub(document: LibraryDocument): EpubSession = epubAccess.open(document)

    fun observe(profile: String) = dao.observe(ProfileRules.id(profile))

    suspend fun importUri(profile: String, uri: Uri): ImportResult = withContext(ioDispatcher) {
        if (uri.scheme != "content") throw ImportFailure("Choose a document using the system file picker.")
        val resolver = app.contentResolver
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
        importStream(profile, name) {
            resolver.openInputStream(uri) ?: throw ImportFailure("The selected file is unavailable.")
        }
    }

    suspend fun importStream(profile: String, name: String?, open: () -> InputStream): ImportResult =
        withContext(ioDispatcher) {
            mutex.withLock {
                requireActive(profile)
                val directory = directory(profile)
                recoverLibrary(dao, directory, profile)
                val id = UUID.randomUUID().toString()
                val stage = File(directory, "$id.part")
                try {
                    val copied = open().use { DocumentInput.copy(it, stage) }
                    val existing = dao.duplicate(profile, copied.sha256)
                    if (existing != null) {
                        requireActive(profile)
                        ensureImport(!existing.pendingRemoval, "Complete the pending removal before importing again.")
                        ImportResult.Duplicate(existing)
                    } else {
                        val meta = DocumentValidation.inspect(stage) { PdfProbeClient.inspect(app, it) }
                        val filename = LibraryRules.filename(name)
                        val document = LibraryDocument(id, profile, copied.sha256, meta.format, filename,
                            meta.title ?: LibraryRules.title(filename), meta.author, copied.size,
                            clock())
                        currentCoroutineContext().ensureActive()
                        withContext(NonCancellable) { publish(document, stage, directory) }
                        ImportResult.Added(document)
                    }
                } finally {
                    // A failed stage cleanup is retried by recover, never exposed as a library entry.
                    DocumentInput.cleanupStage(stage) {
                        Log.w("StudyLibrary", "Staging cleanup deferred until the next import.")
                    }
                }
            }
        }

    suspend fun openPdf(profile: String, id: String): PdfReaderSession = pdfAccess.open(profile, id)

    private suspend fun publish(document: LibraryDocument, stage: File, directory: File) {
        db.withTransaction {
            requireActive(document.profileId)
            val finalFile = File(directory, "${document.id}.document")
            ensureImport(!finalFile.exists() && stage.renameTo(finalFile), "Could not store the private copy.")
            // If the database transaction fails or the process stops, the next operation removes
            // the unreferenced copy. Never delete a file on an ambiguous commit outcome.
            dao.insert(document)
        }
    }

    suspend fun remove(profile: String, id: String) = withContext(ioDispatcher) {
        mutex.withLock {
            ProfileRules.id(id)
            val directory = directory(profile)
            db.withTransaction {
                requireActive(profile)
                check(dao.markRemoval(profile, id) == 1) { "Document not found" }
            }
            withContext(NonCancellable) {
                val file = File(directory, "$id.document")
                ensureImport(!file.exists() || file.delete(), "Removal incomplete. Retry from document details.")
                check(dao.finishRemoval(profile, id) == 1)
            }
        }
    }

    suspend fun savePosition(profile: String, id: String, position: String) {
        require(position.isNotBlank() && position.length <= LibraryRules.MAX_POSITION)
        db.withTransaction {
            requireActive(profile)
            val document = dao.find(profile, ProfileRules.id(id)) ?: throw ImportFailure("Document not found.")
            ensureImport(document.format != "EPUB" && !position.startsWith("epub:"),
                "EPUB positions require the edition-bound reading store.")
            check(dao.updatePosition(profile, id, position) == 1)
        }
    }

    private suspend fun requireActive(profile: String) {
        ensureImport(dao.active(ProfileRules.id(profile)) == 1, "Profile changed. Retry in the active profile.")
    }

    private fun directory(profile: String): File {
        val path = File(root, ProfileRules.id(profile))
        if (!path.isDirectory && !path.mkdirs()) throw ImportFailure("Local library storage is unavailable.")
        return path
    }

}
