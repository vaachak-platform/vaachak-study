package org.vaachak.reader.study

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.UUID
import org.vaachak.study.core.vault.NoteMatches
import org.vaachak.study.core.vault.NoteSummary
import org.vaachak.study.core.vault.NotebookView
import org.vaachak.study.core.vault.NotesFailure
import org.vaachak.study.core.vault.NotesPage
import org.vaachak.study.core.vault.NotesSession
import org.vaachak.study.core.vault.ProtectedNotes

internal enum class NotesConfirmation { DELETE_NOTE, DELETE_NOTEBOOK, DISCARD }

/** No saved-state or persistent drafts. Revocation replaces all decrypted state synchronously. */
internal class NotesUiModel(internal val access: ProtectedNotes) {
    var opened by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var message by mutableStateOf<String?>(null)
    var notebooks by mutableStateOf(NotesPage<NotebookView>(emptyList(), null))
    var notebook by mutableStateOf<NotebookView?>(null)
    var notes by mutableStateOf(NotesPage<NoteSummary>(emptyList(), null))
    var editor by mutableStateOf<NoteEditorState?>(null)
    var notebookEdit by mutableStateOf<NotebookEditorState?>(null)
    var confirmation by mutableStateOf<NotesConfirmation?>(null)
    var queryText by mutableStateOf("")
    var matches by mutableStateOf<NoteMatches?>(null)
    internal var searchGeneration = 0L
    internal var exporting = false
    internal var profile: UUID? = null
    private var onRevoked: (() -> Unit)? = null
    val dirty get() = editor?.dirty == true || notebookEdit?.dirty == true

    fun enter(id: String, browse: Boolean = true, revoked: (() -> Unit)? = null): Boolean {
        if (!access.open(id, ::clear)) {
            message = "Notes unavailable. Return to an active unlocked profile and retry."
            return false
        }
        val ready = access.guarded {
            opened = true
            profile = UUID.fromString(id)
            message = null
            onRevoked = revoked
        }
        if (ready && browse) browseNotebooks()
        return ready
    }

    fun close() { access.close() }

    private fun clear() {
        val warning = if (exporting) "Export interrupted. Check the destination for partial data."
        else if (dirty) "Notes locked. Unsaved changes were discarded." else null
        opened = false
        busy = false
        profile = null
        exporting = false
        notebooks = NotesPage(emptyList(), null)
        notebook = null
        notes = NotesPage(emptyList(), null)
        editor = null
        notebookEdit = null
        confirmation = null
        clearSearch()
        message = warning
        val notify = onRevoked
        onRevoked = null
        notify?.invoke()
    }

    internal fun guarded(action: () -> Unit) {
        if (!busy && opened) access.guarded(action)
    }

    internal fun <T> task(action: suspend NotesSession.() -> T,
                         onFailure: ((NotesFailure) -> Unit)? = null, publish: (T) -> Unit) {
        if (!opened || busy) return
        if (!access.guarded { busy = true; message = null }) return
        access.run(action, { result ->
            busy = false
            publish(result)
        }, { failure ->
            busy = false
            if (onFailure != null) onFailure(failure) else message = failureMessage(failure)
        })
    }
}

private fun failureMessage(failure: NotesFailure) = when (failure) {
    NotesFailure.CONFLICT -> "Saved revision changed or notebook is not empty. Reopen and retry."
    NotesFailure.UNAVAILABLE -> "Record or key unavailable. No replacement was created."
    NotesFailure.INVALID -> "Input or source is invalid, or exceeds its limit."
    NotesFailure.FAILED -> "Protected operation failed. Your saved data was not reset."
}
