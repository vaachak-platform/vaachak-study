package org.vaachak.study.core

/** Edition identity is the hash recorded at private-copy import, not a mutable filename. */
data class ReaderEdition(val profileId: String, val documentId: String, val sha256: String) {
    init {
        ProfileRules.id(profileId)
        ProfileRules.id(documentId)
        require(Regex("[0-9a-f]{64}").matches(sha256))
    }
}

private const val MAX_SOURCE_LOCATOR_LENGTH = 12_000

sealed interface ReaderSourceAnchor {
    val edition: ReaderEdition
    data class Pdf(override val edition: ReaderEdition, val page: Int) : ReaderSourceAnchor {
        init { require(page >= 0) }
    }
    /** The admitted Readium locator is approximate, not a precise text-selection range. */
    data class Epub(override val edition: ReaderEdition, val locator: String) : ReaderSourceAnchor {
        init { require(locator.length in 1..MAX_SOURCE_LOCATOR_LENGTH) }
    }
}

internal fun LibraryDocument.readerEdition() = ReaderEdition(profileId, id, sha256)

internal fun ReaderSourceAnchor.Pdf.pageFor(expected: ReaderEdition, count: Int): Int {
    require(edition == expected && page in 0 until count) { "PDF source position is unavailable." }
    return page
}
