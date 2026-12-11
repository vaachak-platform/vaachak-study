package org.vaachak.study.core.vault

import java.util.Base64
import org.vaachak.study.core.EpubIdentity
import org.vaachak.study.core.EpubLocatorCodec
import org.vaachak.study.core.ReaderEdition
import org.vaachak.study.core.ReaderSourceAnchor
import org.vaachak.study.core.utf8

/** Existing encrypted payload fields; wire version is independent of Room. */
internal object VaultNoteAnchors {
    private const val PDF_PREFIX = "pdf:v1:"
    private const val EPUB_PREFIX = "epub:v1:"
    private const val MAX_LOCATOR = 12_000
    private const val EPUB_FIELDS = 8
    private const val HREF_FIELD = 6

    fun encode(anchor: ReaderSourceAnchor): String = when (anchor) {
        is ReaderSourceAnchor.Pdf -> "$PDF_PREFIX${anchor.page}"
        is ReaderSourceAnchor.Epub -> anchor.locator.also { epub(anchor.edition, it) }
    }

    fun decode(edition: ReaderEdition, locator: String): ReaderSourceAnchor = when {
        locator.startsWith(PDF_PREFIX) -> {
            val page = locator.removePrefix(PDF_PREFIX).toIntOrNull()
            require(page != null && page >= 0 && locator == "$PDF_PREFIX$page") { "Invalid PDF note anchor" }
            ReaderSourceAnchor.Pdf(edition, page)
        }
        locator.startsWith(EPUB_PREFIX) -> epub(edition, locator)
        else -> throw IllegalArgumentException("Unsupported note anchor")
    }

    // Structural decoding only. A real admitted session must subsequently validate the spine and position.
    private fun epub(edition: ReaderEdition, locator: String): ReaderSourceAnchor.Epub {
        require(locator.length in 1..MAX_LOCATOR) { "Invalid EPUB note anchor" }
        val fields = locator.split(':')
        require(fields.size == EPUB_FIELDS) { "Invalid EPUB note anchor" }
        val href = utf8(Base64.getUrlDecoder().decode(fields[HREF_FIELD]))
        val identity = EpubIdentity(edition.profileId, edition.documentId, edition.sha256)
        EpubLocatorCodec.decode(identity, setOf(href), locator)
        return ReaderSourceAnchor.Epub(edition, locator)
    }
}

internal fun VaultRecord.sourceAnchor(): ReaderSourceAnchor? {
    val source = identity.source ?: return null
    val edition = ReaderEdition(identity.profile.toString(), source.toString(), payload.sourceSha256)
    return VaultNoteAnchors.decode(edition, payload.locator)
}
