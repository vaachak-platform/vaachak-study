package org.vaachak.study.core.vault

import java.io.OutputStream
import java.util.UUID

suspend fun NotesSession.find(text: String): NoteMatches {
    val result = search.find(token, text)
    return NoteMatches(result.hits.map { NoteMatch(it.id, it.notebook, it.title) }, result.incomplete)
}

suspend fun NotesSession.source(id: UUID): NotesSource = when (val result = linked.resolve(token, id)) {
    NoteSourceResolution.Standalone -> NotesSource.Standalone
    NoteSourceResolution.Missing -> NotesSource.Missing
    NoteSourceResolution.Changed -> NotesSource.Changed
    NoteSourceResolution.Unavailable -> NotesSource.Unavailable
    is NoteSourceResolution.Pdf -> NotesSource.Available(result.anchor)
    is NoteSourceResolution.Epub -> NotesSource.Available(result.anchor)
}

suspend fun NotesSession.write(ticket: NoteExportTicket, open: () -> OutputStream) {
    require(ticket.profile == token.profile) { "Export profile mismatch" }
    val format = when (ticket.type) {
        NotesExportType.TEXT -> NoteExportFormat.TEXT
        NotesExportType.MARKDOWN -> NoteExportFormat.MARKDOWN
        NotesExportType.PNG -> NoteExportFormat.PNG
    }
    export.write(token, ticket.id, ticket.revision, format, open)
}
