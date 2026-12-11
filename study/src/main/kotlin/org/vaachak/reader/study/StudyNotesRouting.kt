package org.vaachak.reader.study

import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.UUID
import org.vaachak.study.core.Profile
import org.vaachak.study.core.ReaderSourceAnchor

/** Only ephemeral reader references and an opaque, active-profile notebook suggestion. */
internal class StudyNotesRouting(private val model: NotesUiModel, window: Window?) {
    val privacy = window?.let(::NotesPrivacy)
    private var anchor by mutableStateOf<ReaderSourceAnchor?>(null)
    private var source by mutableStateOf<ReaderSourceAnchor?>(null)
    private val entry = LinkedEntryPolicy()

    fun select(current: Destination, next: Destination): Boolean {
        val leavingNotes = current == Destination.NOTES && next != current
        if (leavingNotes && !canLeaveNotes()) return false
        if (leavingNotes) model.close()
        anchor = null
        source = null
        entry.cancel()
        return true
    }

    private fun canLeaveNotes(): Boolean {
        if (model.busy) return false
        val dirty = model.dirty
        if (dirty) model.cancelEditor()
        return !dirty
    }

    fun profileChanged(active: String?) {
        entry.profileChanged(active)
        if (anchor?.edition?.profileId != active) anchor = null
        if (source?.edition?.profileId != active) source = null
    }

    fun interruptPending() {
        anchor = null
        entry.cancel()
    }

    fun takeQuickEntry(value: ReaderSourceAnchor) = anchor == value && entry.take(value.edition.profileId)
    fun acknowledge(value: ReaderSourceAnchor) {
        if (anchor == value) entry.acknowledge(value.edition.profileId)
    }

    fun interrupt(value: ReaderSourceAnchor) {
        if (anchor == value) { anchor = null; entry.cancel() }
    }

    fun returnToReader(value: ReaderSourceAnchor, select: (Destination) -> Unit, notebook: UUID? = null) {
        if (anchor != value || model.busy || model.dirty) return
        if (notebook != null) entry.saved(value.edition.profileId, notebook)
        select(Destination.LIBRARY)
        // select() must have consumed the pending route before any new reader is opened.
        if (anchor == null) source = value
    }

    fun route(active: String?, select: (Destination) -> Unit) = NotesRoute(
        anchor?.takeIf { it.edition.profileId == active }?.let {
            LinkedNoteContext(it, entry.suggestion(active), this, select)
        },
        source?.takeIf { it.edition.profileId == active },
        fromReader = { value ->
            if (value.edition.profileId == active) {
                select(Destination.NOTES)
                anchor = value
                entry.request(value.edition.profileId)
            }
        },
        openSource = { value ->
            if (value.edition.profileId == active) { select(Destination.LIBRARY); source = value }
        },
        dismissSource = { source = null },
    )
}

@Composable
internal fun LibraryOrLinkedSource(profile: Profile, wide: Boolean, actions: LibraryActions) {
    val route = LocalNotesRoute.current
    val source = route?.source
    if (source != null && source.edition.profileId == profile.id && LocalNotesPrivacy.current?.active != true) {
        LinkedNoteReader(source, actions, route.dismissSource)
    } else LibraryScreen(profile, wide, actions)
}
