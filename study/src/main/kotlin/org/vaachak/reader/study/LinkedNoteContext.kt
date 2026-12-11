package org.vaachak.reader.study

import java.util.UUID
import org.vaachak.study.core.ReaderSourceAnchor

/** Memory-only route; no document title, note body, or saved state. */
internal class LinkedNoteContext(
    val anchor: ReaderSourceAnchor,
    val suggestedNotebook: UUID?,
    private val routing: StudyNotesRouting,
    private val select: (Destination) -> Unit,
) {
    fun takeQuickEntry() = routing.takeQuickEntry(anchor)
    fun acknowledge() = routing.acknowledge(anchor)
    fun saved(notebook: UUID) { routing.returnToReader(anchor, select, notebook) }
    fun cancel() { routing.returnToReader(anchor, select) }
    fun revoked() { routing.interrupt(anchor) }
}
