package org.vaachak.reader.study

import java.io.OutputStream
import org.vaachak.study.core.vault.NoteExportTicket
import org.vaachak.study.core.vault.NotesExportType
import org.vaachak.study.core.vault.write

internal fun NotesUiModel.exportTicket(type: NotesExportType): NoteExportTicket? {
    var ticket: NoteExportTicket? = null
    guarded {
        val id = profile
        val state = editor
        val note = state?.original
        val canExport = !dirty && state?.editing == false && state.draft.ink == null
        val matchingFormat = (note?.draft?.ink != null) == (type == NotesExportType.PNG)
        val allowed = canExport && matchingFormat
        if (id != null && note != null && allowed) {
            ticket = NoteExportTicket(id, note.id, note.revision, type)
        }
    }
    return ticket
}

internal fun NotesUiModel.export(ticket: NoteExportTicket, open: () -> OutputStream) {
    if (!opened || busy) return
    guarded { exporting = true }
    task({ write(ticket, open) }, onFailure = {
        exporting = false
        message = "Export failed or was partial. Check the destination."
    }) {
        exporting = false
        close()
        message = "Export completed. External copies are not protected by Study."
    }
}
