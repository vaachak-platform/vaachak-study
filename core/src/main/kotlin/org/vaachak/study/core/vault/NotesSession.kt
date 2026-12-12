package org.vaachak.study.core.vault

import java.util.UUID
import org.vaachak.study.core.ReaderSourceAnchor

/** No generated toString of private content. All values are transient. */
class NotebookView(val id: UUID, val revision: Long, val title: String)
class NoteSummary(val id: UUID, val title: String, val linked: Boolean,
                  val handwritten: Boolean = false)
class NoteView(val id: UUID, val notebook: UUID, val revision: Long, val draft: NoteDraft, val linked: Boolean)
class NotesPage<T>(val items: List<T>, val next: UUID?)
class NoteMatch(val id: UUID, val notebook: UUID?, val title: String)
class NoteMatches(val items: List<NoteMatch>, val incomplete: Boolean)

enum class NotesExportType { TEXT, MARKDOWN, PNG }
/** An opaque in-memory picker handoff; contains no private strings or plaintext. */
class NoteExportTicket(val profile: UUID, val id: UUID, val revision: Long, val type: NotesExportType)

sealed interface NotesSource {
    data object Standalone : NotesSource
    data object Missing : NotesSource
    data object Changed : NotesSource
    data object Unavailable : NotesSource
    class Available(val anchor: ReaderSourceAnchor) : NotesSource
}

/** Public scoped operations only; construction and authorization remain internal. */
class NotesSession internal constructor(
    private val repository: VaultRepository,
    internal val linked: VaultLinkedNotes,
    internal val search: VaultNoteSearch,
    internal val export: VaultNoteExport,
    internal val token: VaultSessionToken,
) {
    suspend fun notebooks(after: UUID? = null): NotesPage<NotebookView> {
        val page = repository.listNotebooks(token, VaultPageRequest(after))
        return NotesPage(page.records.map { it.notebookView() }, page.nextAfter)
    }

    suspend fun notes(notebook: UUID, after: UUID? = null): NotesPage<NoteSummary> {
        val page = repository.listNotes(token, notebook, VaultPageRequest(after))
        val summaries = page.records.map {
            NoteSummary(it.identity.record, it.payload.title, it.identity.source != null,
                it.identity.kind == VaultKind.INK)
        }
        return NotesPage(summaries, page.nextAfter)
    }

    suspend fun notebook(id: UUID): NotebookView =
        repository.readNotebook(token, id)?.notebookView() ?: throw VaultReferenceUnavailable()

    suspend fun note(id: UUID): NoteView =
        repository.readNote(token, id)?.noteView() ?: throw VaultReferenceUnavailable()

    suspend fun createNotebook(title: String): UUID = repository.createNotebook(token, notebookTitle(title))
    suspend fun renameNotebook(id: UUID, expected: Long, title: String): Long =
        repository.renameNotebook(token, id, expected, notebookTitle(title))
    suspend fun deleteNotebook(id: UUID, expected: Long) = repository.deleteNotebook(token, id, expected)

    suspend fun createNote(notebook: UUID, draft: NoteDraft, anchor: ReaderSourceAnchor?): UUID {
        require(draft.ink?.pdf == null || anchor is ReaderSourceAnchor.Pdf) { "PDF markup requires PDF source" }
        val text = draft.text()
        return if (anchor == null) repository.createNote(token, notebook, text.payload(), kind = text.kind)
        else linked.createFromAnchor(token, notebook, text, anchor)
    }

    suspend fun updateNote(id: UUID, expected: Long, draft: NoteDraft): Long =
        linked.edit(token, id, expected, draft.text())

    suspend fun deleteNote(id: UUID, expected: Long) = repository.deleteNote(token, id, expected)

}

class NoteDraft(val title: String, val body: String, val excerpt: String = "", val ink: InkPage? = null) {
    internal fun text(): NoteText {
        require(title.isNotBlank()) { "Note title required" }
        return NoteText(title.trim(), body, excerpt, ink)
    }
}

private fun VaultRecord.notebookView() = NotebookView(identity.record, identity.revision, payload.title)
private fun VaultRecord.noteView(): NoteView {
    val notebook = identity.parent ?: throw VaultReferenceUnavailable()
    return NoteView(identity.record, notebook, identity.revision,
        NoteDraft(payload.title, payload.body, payload.excerpt,
            if (identity.kind == VaultKind.INK) InkCodec.decode(payload.details) else null), identity.source != null)
}

private fun notebookTitle(title: String): String = title.trim().also { require(it.isNotEmpty()) }
