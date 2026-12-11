package org.vaachak.reader.study

import org.vaachak.study.core.LibraryDocument

private const val MAX_TODAY_DOCUMENTS = 3

/** Saved positions first, then most recently imported; there is no last-read timestamp in Room v7. */
internal fun todayReadingChoices(profile: String, documents: List<LibraryDocument>): List<LibraryDocument> =
    documents.filter { it.profileId == profile && !it.pendingRemoval && supportedReader(it.format) }
        .sortedWith(compareByDescending<LibraryDocument> { it.readingPosition != null }
            .thenByDescending { it.addedAt }.thenBy { it.id }).take(MAX_TODAY_DOCUMENTS)

private fun supportedReader(format: String) = format == "PDF" || format == "EPUB"
