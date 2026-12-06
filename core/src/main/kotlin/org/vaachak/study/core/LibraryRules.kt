package org.vaachak.study.core

import java.util.Locale

enum class DocumentFilter { ALL, PDF, EPUB }
enum class DocumentSort { RECENT, TITLE }

object LibraryRules {
    const val MAX_BYTES = 512L * 1024 * 1024
    const val MAX_NAME = 180
    const val MAX_POSITION = 4096

    fun filename(value: String?): String = clean(value?.substringAfterLast('/')?.substringAfterLast('\\'))
        ?: "Document"

    fun clean(value: String?): String? = value?.filterNot { it.isISOControl() ||
        Character.getType(it) == Character.FORMAT.toInt() }?.trim()?.take(MAX_NAME)?.ifBlank { null }

    fun title(filename: String): String = filename.substringBeforeLast('.').ifBlank { "Document" }

    fun visible(documents: List<LibraryDocument>, filter: DocumentFilter, search: String,
                sort: DocumentSort): List<LibraryDocument> {
        val query = search.trim()
        val matching = documents.filter { document ->
            (filter == DocumentFilter.ALL || document.format == filter.name) &&
                listOfNotNull(document.title, document.author, document.filename).any {
                    it.contains(query, ignoreCase = true)
                }
        }
        return when (sort) {
            DocumentSort.RECENT -> matching.sortedWith(compareByDescending<LibraryDocument> { it.addedAt }
                .thenBy { it.id })
            DocumentSort.TITLE -> matching.sortedWith(compareBy<LibraryDocument> { it.title.lowercase(Locale.ROOT) }
                .thenBy { it.id })
        }
    }
}
