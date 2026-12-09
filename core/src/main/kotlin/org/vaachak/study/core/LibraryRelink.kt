package org.vaachak.study.core

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.LinkOption
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Restore the exact previously admitted edition, never replace a present copy or mutate its row. */
class LibraryRelink internal constructor(
    private val db: StudyDatabase,
    private val app: Context,
    private val io: CoroutineDispatcher,
    private val mutex: Mutex,
    private val root: File,
) {
    suspend fun restoreUri(profile: String, id: String, uri: Uri) {
        ensureImport(uri.scheme == "content", "Choose a document using the system file picker.")
        restoreStream(profile, id) {
            app.contentResolver.openInputStream(uri) ?: throw ImportFailure("Selected file unavailable.")
        }
    }

    suspend fun restoreStream(profile: String, id: String, open: () -> InputStream) = withContext(io) {
        mutex.withLock {
            val document = authorizedDocument(profile, id)
            val destination = missingDestination(document)
            val directory = checkNotNull(destination.parentFile)
            recoverLibrary(db.library(), directory, profile)
            val stage = File(directory, "${UUID.randomUUID()}.part")
            try {
                val copied = open().use { DocumentInput.copy(it, stage, document.sizeBytes) }
                ensureImport(copied.sha256 == document.sha256 && copied.size == document.sizeBytes,
                    "Different edition. Select the exact original file.")
                currentCoroutineContext().ensureActive()
                withContext(NonCancellable) { publish(document, stage) }
            } finally {
                DocumentInput.cleanupStage(stage) {
                    android.util.Log.w("StudyLibrary", "Relink staging cleanup deferred.")
                }
            }
        }
    }

    private suspend fun publish(expected: LibraryDocument, stage: File) = db.withTransaction {
        val current = authorizedDocument(expected.profileId, expected.id)
        ensureImport(current.sha256 == expected.sha256 && current.sizeBytes == expected.sizeBytes &&
            current.format == expected.format, "Document edition changed.")
        val destination = missingDestination(current)
        // Same directory as the fsynced stage. No REPLACE_EXISTING, no document-row changes.
        Files.move(stage.toPath(), destination.toPath())
        Unit
    }

    private suspend fun authorizedDocument(profile: String, id: String): LibraryDocument {
        val dao = db.library()
        ensureImport(dao.active(ProfileRules.id(profile)) == 1, "Profile changed. Retry in the active profile.")
        val document = dao.find(profile, ProfileRules.id(id)) ?: throw ImportFailure("Document not found.")
        ensureImport(!document.pendingRemoval && document.sizeBytes in 1..LibraryRules.MAX_BYTES,
            "Document unavailable.")
        return document
    }

    private fun missingDestination(document: LibraryDocument): File {
        val directory = File(root.canonicalFile, ProfileRules.id(document.profileId))
        ensureImport(directory.canonicalFile == directory.absoluteFile, "Unsafe library directory.")
        ensureImport(directory.isDirectory || directory.mkdirs(), "Local library storage unavailable.")
        val destination = File(directory, "${ProfileRules.id(document.id)}.document")
        ensureImport(!Files.exists(destination.toPath(), LinkOption.NOFOLLOW_LINKS),
            "Private copy already exists. Relink only restores missing copies.")
        return destination
    }
}
