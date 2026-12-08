package org.vaachak.study.core

import androidx.room.withTransaction
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal sealed interface EpubResume {
    data object Empty : EpubResume
    data object Invalid : EpubResume
    data class Saved(val location: EpubLocation) : EpubResume
}

internal data class EpubSavedBookmark(val id: String, val resume: EpubResume)
internal data class EpubReadingState(val resume: EpubResume, val bookmarks: List<EpubSavedBookmark>)

/** Data-only foundation. No renderer, parser, or user-facing opening path is registered here. */
internal class EpubReadingStore(
    private val db: StudyDatabase,
    private val ioDispatcher: CoroutineDispatcher,
    private val mutex: Mutex,
    private val root: File,
) {
    private val documents = db.library()
    private val bookmarks = db.epubBookmarks()

    suspend fun authorize(profile: String, id: String): EpubIdentity = withContext(ioDispatcher) {
        mutex.withLock {
            val document = db.withTransaction { requireDocument(profile, id) }
            val identity = identity(document)
            EpubSourceVerification.verify(root, identity, document.sizeBytes)
            db.withTransaction { requireSame(document) }
            identity
        }
    }

    // The spine must come from the future trusted prepared-publication adapter, never from user input.
    suspend fun load(identity: EpubIdentity, spine: Set<String>): EpubReadingState = verified(identity) { document ->
        val records = bookmarks.list(identity.profile, identity.document, identity.sha256)
        EpubReadingState(read(identity, spine, document.readingPosition), records.map {
            EpubSavedBookmark(it.id, read(identity, spine, it.locator))
        })
    }

    suspend fun save(identity: EpubIdentity, spine: Set<String>, location: EpubLocation) {
        val record = validatedRecord(identity, spine, location)
        verified(identity) {
            check(documents.updatePosition(identity.profile, identity.document, record) == 1)
        }
    }

    suspend fun addBookmark(identity: EpubIdentity, spine: Set<String>, location: EpubLocation): String {
        val record = validatedRecord(identity, spine, location)
        return verified(identity) {
            val existing = bookmarks.list(identity.profile, identity.document, identity.sha256)
            existing.firstOrNull { it.locator == record }?.id ?: run {
                ensureImport(existing.size < MAX_BOOKMARKS, "EPUB bookmark limit reached.")
                val id = UUID.randomUUID().toString()
                bookmarks.insert(EpubBookmark(id, identity.document, identity.profile, identity.sha256, record,
                    System.currentTimeMillis()))
                id
            }
        }
    }

    suspend fun removeBookmark(identity: EpubIdentity, id: String): Boolean = verified(identity) {
        bookmarks.remove(identity.profile, identity.document, identity.sha256, ProfileRules.id(id)) == 1
    }

    private suspend fun requireDocument(profile: String, id: String): LibraryDocument {
        ensureImport(documents.active(ProfileRules.id(profile)) == 1, "Profile changed. Reopen the EPUB.")
        val document = documents.find(profile, ProfileRules.id(id)) ?: throw ImportFailure("EPUB not found.")
        ensureImport(document.format == "EPUB" && !document.pendingRemoval, "EPUB is unavailable.")
        return document
    }

    private suspend fun requireSame(expected: LibraryDocument): LibraryDocument {
        val current = requireDocument(expected.profileId, expected.id)
        ensureImport(identity(current) == identity(expected) && current.sizeBytes == expected.sizeBytes,
            "EPUB identity changed. Reopen the document.")
        return current
    }

    private suspend fun <T> verified(identity: EpubIdentity, action: suspend (LibraryDocument) -> T): T =
        withContext(ioDispatcher) {
            mutex.withLock {
                val document = db.withTransaction { requireDocument(identity.profile, identity.document) }
                ensureImport(identity(document) == identity, "EPUB identity changed. Reopen the document.")
                // Rehash outside the DB transaction; share the library mutex with import and removal.
                EpubSourceVerification.verify(root, identity, document.sizeBytes)
                currentCoroutineContext().ensureActive()
                db.withTransaction { action(requireSame(document)) }
            }
        }

    private fun identity(document: LibraryDocument) = EpubIdentity(document.profileId, document.id, document.sha256)

    private companion object {
        const val MAX_BOOKMARKS = 256
    }
}

private fun validatedRecord(identity: EpubIdentity, spine: Set<String>, location: EpubLocation): String {
    val record = EpubLocatorCodec.encode(identity, spine, location)
    EpubLocatorJson.validate(location)
    return record
}

private fun read(identity: EpubIdentity, spine: Set<String>, record: String?): EpubResume {
    if (record == null) return EpubResume.Empty
    return try {
        val location = EpubLocatorCodec.decode(identity, spine, record)
        EpubLocatorJson.validate(location)
        EpubResume.Saved(location)
    } catch (_: IllegalArgumentException) {
        // Do not erase or silently relocate an invalid or stale persisted position.
        EpubResume.Invalid
    }
}
