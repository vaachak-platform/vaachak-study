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
internal class NoteText(val title: String, val body: String, val excerpt: String = "", val ink: InkPage? = null) {
    val kind get() = if (ink == null) VaultKind.NOTE else VaultKind.INK
    fun payload(anchor: ReaderSourceAnchor? = null) = VaultPayload(title, body, excerpt,
        anchor?.let(VaultNoteAnchors::encode).orEmpty(), anchor?.edition?.sha256.orEmpty(),
        ink?.let(InkCodec::encode).orEmpty())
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
            ?.takeUnless { it.pendingRemoval || it.sha256 != edition.sha256 }
            ?: throw VaultReferenceUnavailable()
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
        text.ink?.pdf?.let { geometry ->
            require(anchor is ReaderSourceAnchor.Pdf) { "PDF markup requires PDF source" }
            val raster = markupRaster(token, anchor)
            require(geometry == InkPdfGeometry(raster.sourceWidth, raster.sourceHeight)) { "PDF geometry changed" }
        }
        return repository.createNote(token, notebook, text.payload(anchor),
            UUID.fromString(anchor.edition.documentId), text.kind)
    }

    suspend fun edit(token: VaultSessionToken, id: UUID, expected: Long, text: NoteText): Long {
        val old = repository.readNote(token, id) ?: throw VaultReferenceUnavailable()
        if (old.identity.revision != expected) throw VaultConflict()
        require((old.identity.kind == VaultKind.INK) == (text.ink != null)) { "Note kind cannot change" }
        val previous = old.payload
        return repository.updateNote(token, id, expected, VaultPayload(text.title, text.body, text.excerpt,
            previous.locator, previous.sourceSha256, text.ink?.let(InkCodec::encode) ?: previous.details))
    }

    suspend fun resolve(token: VaultSessionToken, id: UUID): NoteSourceResolution {
        val note = repository.readNote(token, id) ?: throw VaultReferenceUnavailable()
        val anchor = note.sourceAnchor()
        return if (anchor == null) NoteSourceResolution.Standalone else resolveAnchor(token, anchor)
    }

    suspend fun markupRaster(token: VaultSessionToken, anchor: ReaderSourceAnchor.Pdf):
        org.vaachak.study.core.PdfPageRaster {
        require(anchor.edition.profileId == token.profile.toString()) { "Source profile mismatch" }
        requireCurrentProfile(token)
        val edition = anchor.edition
        val document = db.library().find(edition.profileId, edition.documentId)
            ?.takeUnless { it.pendingRemoval || it.sha256 != edition.sha256 || it.format != "PDF" }
            ?: throw VaultReferenceUnavailable()
        val raster = library.openPdf(document.profileId, document.id).use { reader ->
            reader.render(reader.resolve(anchor), MARKUP_EDGE, MARKUP_EDGE)
        }
        InkPdfGeometry(raster.sourceWidth, raster.sourceHeight)
        requireCurrentProfile(token)
        return raster
    }

    private companion object { const val MARKUP_EDGE = 1600 }

    internal suspend fun resolveAnchor(token: VaultSessionToken, anchor: ReaderSourceAnchor): NoteSourceResolution {
        require(anchor.edition.profileId == token.profile.toString()) { "Source profile mismatch" }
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
            is ReaderSourceAnchor.Pdf -> resolvePdf(library, anchor, document)
            is ReaderSourceAnchor.Epub -> resolveEpub(library, anchor, document)
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        // Missing private copy, invalid source range, unsupported or corrupt edition: no fallback jump.
        NoteSourceResolution.Unavailable
    }
}

private suspend fun resolvePdf(
    library: LibraryRepository, anchor: ReaderSourceAnchor.Pdf, document: LibraryDocument,
): NoteSourceResolution {
    if (document.format != "PDF") return NoteSourceResolution.Changed
    return library.openPdf(document.profileId, document.id).use { reader ->
        NoteSourceResolution.Pdf(anchor, reader.resolve(anchor))
    }
}

private suspend fun resolveEpub(
    library: LibraryRepository, anchor: ReaderSourceAnchor.Epub, document: LibraryDocument,
): NoteSourceResolution {
    if (document.format != "EPUB") return NoteSourceResolution.Changed
    val reader = library.openEpub(document)
    return try { NoteSourceResolution.Epub(anchor, reader.source.resolve(anchor)) }
    finally { reader.close() }
}
