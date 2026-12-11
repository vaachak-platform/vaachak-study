package org.vaachak.study.core.vault

import java.util.UUID
import kotlinx.coroutines.CancellationException
import org.vaachak.study.core.EpubSession
import org.vaachak.study.core.EpubTarget
import org.vaachak.study.core.LibraryRepository
import org.vaachak.study.core.LibraryDocument
import org.vaachak.study.core.PdfReaderSession
import org.vaachak.study.core.ReaderSourceAnchor
import org.vaachak.study.core.StudyDatabase

/** No generated string representation of private note content. */
internal class NoteText(val title: String, val body: String, val excerpt: String = "") {
    fun payload(anchor: ReaderSourceAnchor? = null) = VaultPayload(title, body, excerpt,
        anchor?.let(VaultNoteAnchors::encode).orEmpty(), anchor?.edition?.sha256.orEmpty())
}

internal sealed interface NoteSourceResolution {
    data object Standalone : NoteSourceResolution
    data object Missing : NoteSourceResolution
    data object Changed : NoteSourceResolution
    data object Unavailable : NoteSourceResolution
    class Pdf(val anchor: ReaderSourceAnchor.Pdf, val page: Int) : NoteSourceResolution
    class Epub(val anchor: ReaderSourceAnchor.Epub, val target: EpubTarget) : NoteSourceResolution
}

/** Internal integration boundary. Consumers must publish through VaultLifecycle.publish. */
internal class VaultLinkedNotes(
    private val db: StudyDatabase,
    private val session: VaultSession,
    private val repository: VaultRepository,
    private val library: LibraryRepository,
) {
    suspend fun createPdf(token: VaultSessionToken, notebook: UUID, text: NoteText,
                          reader: PdfReaderSession, page: Int): UUID {
        session.requireCurrent(token)
        return createLinked(token, notebook, text, reader.anchor(page))
    }

    suspend fun createEpub(token: VaultSessionToken, notebook: UUID, text: NoteText,
                           reader: EpubSession, target: EpubTarget): UUID {
        session.requireCurrent(token)
        return createLinked(token, notebook, text, reader.source.anchor(target))
    }

    suspend fun createFromAnchor(token: VaultSessionToken, notebook: UUID, text: NoteText,
                                 anchor: ReaderSourceAnchor): UUID {
        require(anchor.edition.profileId == token.profile.toString()) { "Source profile mismatch" }
        requireCurrentProfile(token)
        val edition = anchor.edition
        val document = db.library().find(edition.profileId, edition.documentId)
            ?: throw VaultReferenceUnavailable()
        if (document.pendingRemoval || document.sha256 != edition.sha256) throw VaultReferenceUnavailable()
        val resolved = resolveReader(anchor, document)
        if (resolved !is NoteSourceResolution.Pdf && resolved !is NoteSourceResolution.Epub) {
            throw VaultReferenceUnavailable()
        }
        requireCurrentProfile(token)
        return createLinked(token, notebook, text, anchor)
    }

    private suspend fun createLinked(token: VaultSessionToken, notebook: UUID, text: NoteText,
                                     anchor: ReaderSourceAnchor): UUID {
        session.requireCurrent(token)
        require(anchor.edition.profileId == token.profile.toString()) { "Source profile mismatch" }
        return repository.createNote(token, notebook, text.payload(anchor), UUID.fromString(anchor.edition.documentId))
    }

    suspend fun edit(token: VaultSessionToken, id: UUID, expected: Long, text: NoteText): Long {
        val old = repository.readNote(token, id) ?: throw VaultReferenceUnavailable()
        if (old.identity.revision != expected) throw VaultConflict()
        val previous = old.payload
        return repository.updateNote(token, id, expected, VaultPayload(text.title, text.body, text.excerpt,
            previous.locator, previous.sourceSha256, previous.details))
    }

    suspend fun resolve(token: VaultSessionToken, id: UUID): NoteSourceResolution {
        val note = repository.readNote(token, id) ?: throw VaultReferenceUnavailable()
        val anchor = note.sourceAnchor()
        return if (anchor == null) NoteSourceResolution.Standalone else resolveAnchor(token, anchor)
    }

    private suspend fun resolveAnchor(token: VaultSessionToken, anchor: ReaderSourceAnchor): NoteSourceResolution {
        val edition = anchor.edition
        val document = db.library().find(edition.profileId, edition.documentId)
        requireCurrentProfile(token)
        val result = when {
            document == null || document.pendingRemoval -> NoteSourceResolution.Missing
            document.sha256 != edition.sha256 -> NoteSourceResolution.Changed
            else -> resolveReader(anchor, document)
        }
        requireCurrentProfile(token)
        return result
    }

    private suspend fun requireCurrentProfile(token: VaultSessionToken) {
        session.requireCurrent(token)
        if (db.library().active(token.profile.toString()) != 1) throw VaultSessionExpired()
        session.requireCurrent(token)
    }

    private suspend fun resolveReader(anchor: ReaderSourceAnchor, document: LibraryDocument):
        NoteSourceResolution = try {
        when (anchor) {
            is ReaderSourceAnchor.Pdf -> {
                if (document.format != "PDF") NoteSourceResolution.Changed else {
                    library.openPdf(document.profileId, document.id).use { reader ->
                        NoteSourceResolution.Pdf(anchor, reader.resolve(anchor))
                    }
                }
            }
            is ReaderSourceAnchor.Epub -> {
                if (document.format != "EPUB") NoteSourceResolution.Changed else {
                    val reader = library.openEpub(document)
                    try { NoteSourceResolution.Epub(anchor, reader.source.resolve(anchor)) }
                    finally { reader.close() }
                }
            }
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        // Missing private copy, invalid source range, unsupported or corrupt edition: no fallback jump.
        NoteSourceResolution.Unavailable
    }
}
