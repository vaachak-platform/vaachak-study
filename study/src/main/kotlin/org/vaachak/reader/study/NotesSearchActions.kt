package org.vaachak.reader.study

import org.vaachak.study.core.ReaderSourceAnchor
import org.vaachak.study.core.vault.NotesSource
import org.vaachak.study.core.vault.find
import org.vaachak.study.core.vault.source

internal fun NotesUiModel.changeQuery(value: String) = guarded {
    queryText = value.take(NOTE_QUERY_LIMIT)
    matches = null
    searchGeneration++
}

internal fun NotesUiModel.find() {
    val value = queryText
    if (value.isBlank()) return
    task({ find(value) }) { matches = it; searchGeneration++ }
}

internal val NotesUiModel.searchVersion get() = searchGeneration
internal fun NotesUiModel.expireSearch(generation: Long) {
    if (opened) access.guarded { if (generation == searchGeneration) clearSearch() }
}

internal fun NotesUiModel.clearSearch() {
    queryText = ""
    matches = null
    searchGeneration++
}

internal fun NotesUiModel.openSource(onSource: (ReaderSourceAnchor) -> Unit) {
    val note = editor?.original ?: return
    if (dirty) return
    task({ source(note.id) }) { result ->
        when (result) {
            is NotesSource.Available -> onSource(result.anchor)
            NotesSource.Missing -> message = "Original source record is missing. Your saved note is retained."
            NotesSource.Changed -> message = "Different edition. Your note is retained; no automatic relocation."
            NotesSource.Unavailable -> message = "Original source unavailable. " +
                "Restore the exact private copy from Library when possible."
            NotesSource.Standalone -> message = "This note has no linked source."
        }
    }
}
